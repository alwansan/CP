package com.alwansan.cinemana.composelab

import android.animation.ValueAnimator
import android.app.Activity
import android.app.Application
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.Menu
import android.view.View
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.ImageView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import java.util.function.IntConsumer
import java.util.function.IntSupplier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * First actual Home host integration seam. Opt-in only by the signed in-package
 * instrumentation; no intent, manifest, preference or automatic activation.
 * The original Material menu remains the authoritative controller, not a
 * second visible, touchable or accessible dock. Platform-only boundary avoids
 * mixing the original and relocated AndroidX types.
 *
 * Reuse the original account image owner. When its Material parent is hidden,
 * a scoped foreground drawable visibility/callback lease preserves Fresco's
 * natural image lifecycle. Local avatar parity and device parity remain gated.
 */
class HomeDockMount private constructor(
    private val activity: Activity,
    private val nav: FrameLayout,
    private val legacy: View,
    private val menu: Menu,
    private val ids: IntArray,
    private val readSelected: IntSupplier,
    private val dispatch: IntConsumer,
    private val avatar: ImageView
) : AutoCloseable, Application.ActivityLifecycleCallbacks, ViewTreeObserver.OnPreDrawListener {
    companion object {
        // API 22+ original Home enables LayoutTransition. A disappearing
        // child can keep its parent after removeView, even across destruction.
        // Rollback is a synchronous ownership transfer, not a dock animation.
        // Restore the exact original transition (including its configuration)
        // before returning; no change to normal navigation or Compose motion.
        internal inline fun <T> withoutRollbackTransition(nav: FrameLayout, block: () -> T): T {
            val transition = nav.layoutTransition
            if (transition == null) return block()
            nav.layoutTransition = null
            try { return block() }
            finally { nav.layoutTransition = transition }
        }

        @JvmStatic fun attach(
            activity: Activity, nav: FrameLayout, legacy: View, menu: Menu,
            ids: IntArray, readSelected: IntSupplier, dispatch: IntConsumer, avatar: ImageView
        ): AutoCloseable {
            check(Looper.myLooper() == Looper.getMainLooper())
            check(activity.hasWindowFocus() && !activity.isFinishing && !activity.isDestroyed)
            check(nav.isAttachedToWindow && nav.isShown && nav.childCount == 1 &&
                nav.getChildAt(0) === legacy && legacy.visibility == View.VISIBLE)
            check(ids.size == 5 && ids.toSet().size == 5 && menu.size() == 5)
            for (i in ids.indices) {
                val item = menu.getItem(i)
                check(item.itemId == ids[i] && item.order == i && item.isEnabled && item.isVisible)
            }
            check(avatar.isAttachedToWindow && avatar.drawable != null && avatar.width > 0 && avatar.height > 0)
            val profile = nav.findViewById<View>(ids[4])
            check(avatar.parent === profile)
            val mount = HomeDockMount(activity,nav,legacy,menu,ids.copyOf(),readSelected,dispatch,avatar)
            try { mount.start(); return mount }
            catch (failure: Throwable) { mount.close(); throw failure }
        }
    }

    private class DockOwners : SavedStateRegistryOwner {
        override val lifecycle = LifecycleRegistry(this)
        private val controller = SavedStateRegistryController.create(this)
        override val savedStateRegistry get() = controller.savedStateRegistry
        init {
            controller.performAttach()
            controller.performRestore(null)
            lifecycle.currentState = Lifecycle.State.CREATED
        }
    }

    private val owners = DockOwners()
    private val scope = CoroutineScope(SupervisorJob() + AndroidUiDispatcher.Main)
    private val recomposer = Recomposer(scope.coroutineContext)
    private val view = ComposeView(activity)
    private val observer = nav.viewTreeObserver
    private val legacyVisibility = legacy.visibility
    private val legacyAccessibility = legacy.importantForAccessibility
    private var selected by mutableStateOf(actualSelected())
    private var direction by mutableStateOf(actualDirection())
    private var motion by mutableStateOf(animationsEnabled())
    private var avatarRevision by mutableStateOf(0L)
    private var composed = false
    private var mounted = false
    private var closed = false
    private var registered = false
    private var requests = 0
    private val avatarLease = DockAvatarDrawableLease(avatar) {
        // Drawable invalidations normally arrive on main; do not change
        // snapshot state from an unexpected background callback.
        if (Looper.myLooper() == Looper.getMainLooper()) {
            if (mounted && !closed && owners.lifecycle.currentState == Lifecycle.State.RESUMED)
                avatarRevision++
        } else view.post {
            if (mounted && !closed && owners.lifecycle.currentState == Lifecycle.State.RESUMED)
                avatarRevision++
        }
    }

    private fun syncAvatarLease() {
        val eligible = mounted && !closed && nav.isShown && view.isShown &&
            avatar.isAttachedToWindow && avatar.windowVisibility == View.VISIBLE &&
            owners.lifecycle.currentState == Lifecycle.State.RESUMED
        if (!eligible) {
            avatarLease.release(avatar.drawable)
            return
        }
        check(avatar.parent === nav.findViewById<View>(ids[4])) { "original avatar owner replaced" }
        // Exact audited Fresco root; leave the existing guest vector untouched.
        // Do not access private Fresco methods/fields or issue another image URI.
        avatarLease.sync(avatar.drawable?.takeIf {
            it.javaClass.name == "com.facebook.drawee.generic.RootDrawable"
        })
    }

    private fun actualSelected(): HomeDockRoute {
        val id = readSelected.asInt
        val index = ids.indexOf(id)
        check(index in ids.indices && index != 3 &&
            menu.getItem(index).isChecked &&
            ids.indices.count { menu.getItem(it).isChecked } == 1) { "unacknowledged legacy selection" }
        return HomeDockRoute.values()[index]
    }
    private fun actualDirection() = if (nav.layoutDirection == View.LAYOUT_DIRECTION_RTL)
        LayoutDirection.Rtl else LayoutDirection.Ltr
    private fun animationsEnabled() = Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled()

    private fun start() {
        // Use an explicit relocated recomposer and scoped owners. Do not replace
        // any ViewTree tags or lifecycle on the original decor/fragment tree.
        owners.lifecycle.currentState = Lifecycle.State.RESUMED
        view.id = View.generateViewId()
        view.isSaveEnabled = false
        view.visibility = View.INVISIBLE
        view.setViewTreeLifecycleOwner(owners)
        view.setViewTreeSavedStateRegistryOwner(owners)
        view.setParentCompositionContext(recomposer)
        scope.launch { recomposer.runRecomposeAndApplyChanges() }
        view.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    HomeDock(selected, ::request, motion = motion, accountIcon = {
                        Canvas(Modifier.fillMaxSize()) {
                            // Read snapshot revision in the draw phase, not in
                            // composition; forward owner invalidations only.
                            // The same original view draws, no bitmap or URI copy.
                            if (avatarRevision >= 0L && avatar.width > 0 && avatar.height > 0) {
                                drawIntoCanvas { canvas ->
                                    val c = canvas.nativeCanvas
                                    val save = c.save()
                                    try {
                                        c.scale(size.width / avatar.width, size.height / avatar.height)
                                        avatar.draw(c)
                                    } finally { c.restoreToCount(save) }
                                }
                            }
                        }
                    })
                }
            }
            SideEffect { composed = true }
        }
        activity.application.registerActivityLifecycleCallbacks(this)
        registered = true
        observer.addOnPreDrawListener(this)
        nav.addView(view, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
    }

    private fun request(route: HomeDockRoute) {
        if (closed || !mounted || !activity.hasWindowFocus() ||
            owners.lifecycle.currentState != Lifecycle.State.RESUMED) return
        // Exactly one original menu dispatch, including original reselection
        // and dynamic Downloads listener. Never select an optimistic route.
        val id = ids[route.ordinal]
        check(menu.findItem(id)?.isEnabled == true)
        requests++
        Log.i("CPNativeUi","CP_HOME_HOST_REQUEST key="+route.key+" requests="+requests)
        dispatch.accept(id)
        selected = actualSelected()
        Log.i("CPNativeUi","CP_HOME_HOST_ACK key="+selected.key+" requests="+requests)
    }

    override fun onPreDraw(): Boolean {
        if (closed) return true
        try {
            if (!nav.isShown) {
                avatarLease.release(avatar.drawable)
                return true
            }
            check(legacy.parent === nav && view.parent === nav && nav.childCount == 2)
            selected = actualSelected()
            direction = actualDirection()
            motion = animationsEnabled()
            if (!mounted && composed && view.width > 0 && view.height > 0 && activity.hasWindowFocus()) {
                // Atomic on the main thread; skip this traversal so there is
                // never a frame with two active docks.
                legacy.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                legacy.visibility = View.INVISIBLE
                view.visibility = View.VISIBLE
                mounted = true
                Log.i("CPNativeUi","CP_HOME_HOST_MOUNTED legacy=hidden owner=original motion="+motion)
                return false
            }
            if (mounted) {
                check(legacy.visibility == View.INVISIBLE && view.visibility == View.VISIBLE)
                syncAvatarLease()
            }
            return true
        } catch (failure: Throwable) {
            Log.e("CPNativeUi","CP_HOME_HOST_ROLLBACK preDraw",failure)
            nav.post { close() }
            return false
        }
    }

    override fun close() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (closed) return
        closed = true
        if (observer.isAlive) observer.removeOnPreDrawListener(this)
        if (nav.viewTreeObserver.isAlive) nav.viewTreeObserver.removeOnPreDrawListener(this)
        if (registered) activity.application.unregisterActivityLifecycleCallbacks(this)
        // Restore the same controller and icon, not a rebuilt menu.
        val originalTransition = nav.layoutTransition
        withoutRollbackTransition(nav) {
            view.visibility = View.GONE
            try {
                avatarLease.release(avatar.drawable, keepVisible = legacyVisibility == View.VISIBLE &&
                    nav.isShown && !activity.isDestroyed && avatar.windowVisibility == View.VISIBLE &&
                    owners.lifecycle.currentState == Lifecycle.State.RESUMED)
            } finally {
                try { view.disposeComposition() }
                finally {
                    if (view.parent === nav) nav.removeView(view)
                    legacy.visibility = legacyVisibility
                    legacy.importantForAccessibility = legacyAccessibility
                    owners.lifecycle.currentState = Lifecycle.State.DESTROYED
                    recomposer.cancel()
                    scope.cancel()
                }
            }
        }
        Log.i("CPNativeUi","CP_HOME_HOST_CLOSE_STATE parentNull="+(view.parent == null)+
            " attached="+view.isAttachedToWindow+" childIndex="+nav.indexOfChild(view)+
            " transitionRestored="+(nav.layoutTransition === originalTransition)+
            " compositionDisposed="+(!view.hasComposition)+
            " ownerDestroyed="+(owners.lifecycle.currentState == Lifecycle.State.DESTROYED)+
            " scopeCancelled="+(scope.coroutineContext[kotlinx.coroutines.Job]?.isCancelled == true))
        Log.i("CPNativeUi","CP_HOME_HOST_UNMOUNTED legacy=restored requests="+requests)
    }
    override fun onActivityCreated(a: Activity, b: Bundle?) {}
    override fun onActivityStarted(a: Activity) {
        if (a === activity && !closed) owners.lifecycle.currentState = Lifecycle.State.STARTED
    }
    override fun onActivityResumed(a: Activity) {
        if (a === activity && !closed) {
            owners.lifecycle.currentState = Lifecycle.State.RESUMED
            // Original Home.onResume refreshes the image in the same turn;
            // the next real traversal observes its current drawable.
            if (mounted) view.invalidate()
        }
    }
    override fun onActivityPaused(a: Activity) {
        if (a === activity && !closed) {
            owners.lifecycle.currentState = Lifecycle.State.STARTED
            avatarLease.release(avatar.drawable)
        }
    }
    override fun onActivityStopped(a: Activity) {
        if (a === activity && !closed) {
            owners.lifecycle.currentState = Lifecycle.State.CREATED
            avatarLease.release(avatar.drawable)
        }
    }
    override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
    override fun onActivityDestroyed(a: Activity) { if (a === activity) close() }
}
