package com.alwansan.cinemana.appearancehost

import android.app.Activity
import android.app.Application
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Layout
import android.util.Log
import android.view.View
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Dormant, read-only presentation seam. This module is NOT assembled into
 * Cinemana and has no manifest/intent/preference/default activation there.
 * Keep the original Activity, ScrollView, header/back and all row identities.
 * No click/performClick, callback, theme mutation, preference read, IPC or IO.
 * The fixture entry is for the separate non-production package only.
 */
class AppearancePresetMount private constructor(
    private val activity: Activity,
    private val content: FrameLayout,
    private val scroll: ScrollView,
    private val body: LinearLayout,
    private val header: FrameLayout,
    private val rows: List<TextView>,
    private val specs: List<RowSpec>,
    private val direction: LayoutDirection
) : AutoCloseable, Application.ActivityLifecycleCallbacks,
    ViewTreeObserver.OnPreDrawListener, ViewTreeObserver.OnWindowFocusChangeListener {
    private data class RowSpec(
        val label: PresetLabel, val foreground: Int, val background: Int,
        val textPx: Float, val startPx: Int, val topPx: Int, val endPx: Int, val bottomPx: Int,
        val paragraphDirection: TextDirection,
        val widthPx: Int, val heightPx: Int, val baselinePx: Int, val cornerRadiusPx: Float
    )

    companion object {
        @JvmStatic fun attachReadOnly(activity: Activity): AutoCloseable {
            check(activity.packageName == "com.cinemana.pro")
            check(activity.javaClass.name == "com.shabakaty.cinemana.ca1.ThemeStudio142")
            return attachKnownHost(activity)
        }

        internal fun attachFixture(activity: Activity): AutoCloseable {
            check(activity.packageName == "com.alwansan.cinemana.appearanceprobe")
            check(activity.javaClass.name == "com.alwansan.cinemana.appearanceprobe.FixtureActivity")
            return attachKnownHost(activity)
        }

        private fun snapshot(rows: List<TextView>): List<RowSpec> {
            val labels = presetLabels(rows.map { it.text.toString() })
            return rows.mapIndexed { index, row ->
                check(row.tag == "ca1_theme142_preset_" + index)
                check(row.isEnabled && row.isClickable && row.typeface?.isBold == true)
                check(row.textSize.isFinite() && row.textSize > 0)
                val drawable = row.background as? GradientDrawable
                    ?: error("unrecognized original row background")
                val surface = drawable.color?.defaultColor ?: error("missing original row color")
                check(drawable.cornerRadii == null)
                val radius = drawable.cornerRadius
                check(radius.isFinite() && radius >= 0f)
                check(row.width > 0 && row.height > 0 && row.baseline in 1 until row.height)
                // Preserve the actual resolved paragraph direction of each original
                // TextView, not the RTL/LTR layout direction of the containing body.
                val layout = row.layout ?: error("missing original text layout")
                check(layout.lineCount == 1)
                val paragraphDirection = when (layout.getParagraphDirection(0)) {
                    Layout.DIR_LEFT_TO_RIGHT -> TextDirection.Ltr
                    Layout.DIR_RIGHT_TO_LEFT -> TextDirection.Rtl
                    else -> error("unrecognized original paragraph direction")
                }
                RowSpec(labels[index], row.currentTextColor, surface, row.textSize,
                    row.paddingStart, row.paddingTop, row.paddingEnd, row.paddingBottom, paragraphDirection,
                    row.width, row.height, row.baseline, radius)
            }
        }

        private fun attachKnownHost(activity: Activity): AppearancePresetMount {
            check(Looper.myLooper() == Looper.getMainLooper())
            check(activity.hasWindowFocus() && !activity.isFinishing && !activity.isDestroyed)
            val content = activity.findViewById<FrameLayout>(android.R.id.content)
                ?: error("missing original content")
            check(content.childCount == 1)
            val scroll = content.getChildAt(0) as? ScrollView ?: error("unexpected original scroll")
            check(scroll.childCount == 1 && scroll.isFillViewport)
            val body = scroll.getChildAt(0) as? LinearLayout ?: error("unexpected original body")
            check(body.orientation == LinearLayout.VERTICAL && body.childCount == 4 &&
                body.layoutTransition == null && body.isAttachedToWindow && body.isShown)
            val header = body.getChildAt(0) as? FrameLayout ?: error("unexpected header")
            check(header.childCount == 2 && header.getChildAt(0) is TextView &&
                header.getChildAt(1) is ImageButton &&
                header.getChildAt(1).tag == "ca1_theme142_back" && header.isShown)
            val rows = (1..3).map { body.getChildAt(it) as? TextView ?: error("unexpected preset") }
            check(rows.all { it.isAttachedToWindow && it.isShown && it.visibility == View.VISIBLE &&
                it.width > 0 && it.height > 0 })
            val direction = if (body.layoutDirection == View.LAYOUT_DIRECTION_RTL)
                LayoutDirection.Rtl else LayoutDirection.Ltr
            val mount = AppearancePresetMount(activity,content,scroll,body,header,rows,snapshot(rows),direction)
            try { mount.start(); return mount }
            catch (failure: Throwable) { mount.close(); throw failure }
        }
    }

    private class Owners : SavedStateRegistryOwner {
        override val lifecycle = LifecycleRegistry(this)
        private val controller = SavedStateRegistryController.create(this)
        override val savedStateRegistry get() = controller.savedStateRegistry
        init {
            controller.performAttach()
            controller.performRestore(null)
            lifecycle.currentState = Lifecycle.State.CREATED
        }
    }

    private val owners = Owners()
    private val scope = CoroutineScope(SupervisorJob() + AndroidUiDispatcher.Main)
    private val recomposer = Recomposer(scope.coroutineContext)
    private val view = ComposeView(activity)
    private val observer = body.viewTreeObserver
    private val oldAccessibility = rows.map { it.importantForAccessibility }
    private val oldVisibility = rows.map { it.visibility }
    private var composed = false
    private val geometryMeasured = BooleanArray(3)
    private var geometryCompatible = true
    private var hidden = false
    private var closed = false
    private var registered = false
    private var closeRequested = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val deferredClose = Runnable { close() }

    private fun start() {
        owners.lifecycle.currentState = Lifecycle.State.RESUMED
        view.id = View.generateViewId()
        view.isSaveEnabled = false
        view.visibility = View.INVISIBLE
        view.setViewTreeLifecycleOwner(owners)
        view.setViewTreeSavedStateRegistryOwner(owners)
        view.setParentCompositionContext(recomposer)
        scope.launch { recomposer.runRecomposeAndApplyChanges() }
        view.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides direction) {
                PresetRows(specs)
            }
            SideEffect { composed = true }
        }
        activity.application.registerActivityLifecycleCallbacks(this)
        registered = true
        observer.addOnPreDrawListener(this)
        observer.addOnWindowFocusChangeListener(this)
        body.addView(view, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
    }

    @Composable private fun PresetRows(values: List<RowSpec>) {
        val density = LocalDensity.current
        Column(Modifier.fillMaxWidth()) {
            values.forEachIndexed { index, row ->
                with(density) {
                    // No clickable/selectable: this gate observes the original
                    // selected marker and deliberately cannot apply a preset.
                    Text(row.label.text,
                        modifier = Modifier.fillMaxWidth()
                            .background(Color(row.background), RoundedCornerShape(row.cornerRadiusPx.toDp()))
                            .semantics { selected = row.label.selected }
                            .testTag("cp-appearance-preset-" + index)
                            .layout { measurable, constraints ->
                                // The original TextView resolves includeFontPadding, gravity,
                                // and its actual single-line font metrics. Match its measured
                                // rectangle and baseline, not Compose's inherited line height
                                // or a screenshot-specific pixel offset.
                                val compatibleConstraints = constraints.hasBoundedWidth &&
                                    constraints.maxWidth == row.widthPx &&
                                    row.heightPx in constraints.minHeight..constraints.maxHeight
                                val child = measurable.measure(if (compatibleConstraints)
                                    constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
                                    else constraints)
                                val childBaseline = child[FirstBaseline]
                                val top = if (childBaseline in 1 until child.height)
                                    row.baselinePx - childBaseline else -1
                                val valid = compatibleConstraints && child.width == row.widthPx &&
                                    top >= 0 && top + child.height <= row.heightPx
                                geometryMeasured[index] = valid
                                if (!valid) {
                                    // A layout mismatch must never render a substitute or crash
                                    // the original host: pre-draw suppresses it and rolls back.
                                    geometryCompatible = false
                                    layout(constraints.minWidth, constraints.minHeight) {}
                                } else {
                                    layout(row.widthPx, row.heightPx) {
                                        child.placeRelative(0, top)
                                        if (activity.packageName == "com.alwansan.cinemana.appearanceprobe") {
                                            Log.i("CPAppearanceHost", "CP_APPEARANCE_MEASURE index=$index originalWidth=${row.widthPx} originalHeight=${row.heightPx} originalBaseline=${row.baselinePx} childHeight=${child.height} childBaseline=$childBaseline placedTop=$top")
                                        }
                                    }
                                }
                            }
                            .padding(start = row.startPx.toDp(), end = row.endPx.toDp()),
                        color = Color(row.foreground), fontSize = row.textPx.toSp(),
                        fontWeight = FontWeight.Bold, textAlign = TextAlign.Start,
                        style = LocalTextStyle.current.copy(textDirection = row.paragraphDirection))
                }
            }
        }
    }

    // Window focus callbacks and Activity lifecycle callbacks can arrive after
    // pre-draw observes an exit (e.g. the untouched header calls finish()).
    // Never authorize a frame from an inactive host. Defer structural cleanup
    // out of traversal on the main looper, not on a possibly detached body.
    private fun logExit(reason: String, focus: Boolean, finishing: Boolean,
        destroyed: Boolean, suppressFrame: Boolean) {
        Log.i("CPAppearanceHost", "CP_APPEARANCE_HOST_EXIT reason=" + reason +
            " focus=" + focus + " finishing=" + finishing + " destroyed=" + destroyed +
            " hidden=" + hidden + " frameSuppressed=" + suppressFrame)
    }

    private fun lifecycleExit(reason: String, defer: Boolean,
        focus: Boolean = activity.hasWindowFocus(),
        finishing: Boolean = activity.isFinishing, destroyed: Boolean = activity.isDestroyed) {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (closed) return
        if (!closeRequested) {
            closeRequested = true
            logExit(reason, focus, finishing, destroyed, defer)
            if (defer) check(mainHandler.post(deferredClose))
        }
        if (!defer) close()
    }

    override fun onPreDraw(): Boolean {
        if (closed) return true
        if (closeRequested) return false
        var guard = "active_host"
        try {
            val focus = activity.hasWindowFocus()
            val finishing = activity.isFinishing
            val destroyed = activity.isDestroyed
            val exitReason = when {
                destroyed -> "PRE_DRAW_DESTROYED"
                finishing -> "PRE_DRAW_FINISHING"
                !focus -> "PRE_DRAW_FOCUS_LOST"
                else -> null
            }
            if (exitReason != null) {
                lifecycleExit(exitReason, true, focus, finishing, destroyed)
                return false
            }
            // The active-host predicate is still mandatory for all rendering.
            check(focus && !finishing && !destroyed)
            guard = "host_shape"
            check(content.childCount == 1 && content.getChildAt(0) === scroll &&
                scroll.childCount == 1 && scroll.getChildAt(0) === body &&
                body.childCount == 5 && body.layoutTransition == null &&
                body.getChildAt(0) === header && header.isShown && body.getChildAt(4) === view &&
                rows.indices.all { body.getChildAt(it + 1) === rows[it] })
            guard = "original_snapshot"
            check(snapshot(rows) == specs)
            guard = "geometry"
            check(geometryCompatible)
            if (hidden) check(geometryMeasured.all { it })
            guard = "layout_direction"
            check((body.layoutDirection == View.LAYOUT_DIRECTION_RTL) == (direction == LayoutDirection.Rtl))
            guard = "surface_transition"
            if (!hidden && composed && geometryMeasured.all { it } && view.width > 0 && view.height > 0) {
                hidden = true
                rows.forEach {
                    it.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    it.visibility = View.GONE
                }
                view.visibility = View.VISIBLE
                Log.i("CPAppearanceHost","CP_APPEARANCE_HOST_MOUNTED readOnly=true rows=3 header=original")
                // Suppress the transition frame: never draw both surfaces.
                return false
            }
            if (hidden) check(view.visibility == View.VISIBLE && rows.all {
                it.visibility == View.GONE &&
                    it.importantForAccessibility == View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            })
            return true
        } catch (failure: Throwable) {
            Log.e("CPAppearanceHost", "CP_APPEARANCE_HOST_REJECT guard=" + guard +
                " focus=" + activity.hasWindowFocus() + " finishing=" + activity.isFinishing +
                " destroyed=" + activity.isDestroyed)
            Log.e("CPAppearanceHost","CP_APPEARANCE_HOST_ABORT",failure)
            closeRequested = true
            check(mainHandler.post(deferredClose))
            return false
        }
    }

    override fun close() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (closed) return
        if (!closeRequested) {
            closeRequested = true
            logExit("EXPLICIT", activity.hasWindowFocus(), activity.isFinishing,
                activity.isDestroyed, false)
        }
        closed = true
        mainHandler.removeCallbacks(deferredClose)
        if (observer.isAlive) {
            observer.removeOnPreDrawListener(this)
            observer.removeOnWindowFocusChangeListener(this)
        }
        if (body.viewTreeObserver.isAlive) {
            body.viewTreeObserver.removeOnPreDrawListener(this)
            body.viewTreeObserver.removeOnWindowFocusChangeListener(this)
        }
        if (registered) {
            activity.application.unregisterActivityLifecycleCallbacks(this)
            registered = false
        }
        val transition = body.layoutTransition
        if (transition != null) body.layoutTransition = null
        try {
            view.visibility = View.GONE
            try { view.disposeComposition() }
            finally {
                try {
                    if (view.parent === body) body.removeView(view)
                } finally {
                    try {
                        if (hidden) rows.forEachIndexed { index, row ->
                            row.visibility = oldVisibility[index]
                            row.importantForAccessibility = oldAccessibility[index]
                        }
                    } finally {
                        try { owners.lifecycle.currentState = Lifecycle.State.DESTROYED }
                        finally {
                            try { recomposer.cancel() }
                            finally { scope.cancel() }
                        }
                    }
                }
            }
        } finally { if (transition != null) body.layoutTransition = transition }
        Log.i("CPAppearanceHost","CP_APPEARANCE_HOST_CLOSED parentNull="+(view.parent == null)+
            " attached="+view.isAttachedToWindow+" disposed="+(!view.hasComposition)+
            " ownerDestroyed="+(owners.lifecycle.currentState == Lifecycle.State.DESTROYED)+
            " scopeCancelled="+(scope.coroutineContext[Job]?.isCancelled == true))
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        if (!hasFocus) lifecycleExit("WINDOW_FOCUS_LOST", false, focus = hasFocus)
    }
    override fun onActivityCreated(a: Activity, b: Bundle?) {}
    override fun onActivityStarted(a: Activity) {}
    override fun onActivityResumed(a: Activity) {}
    override fun onActivityPaused(a: Activity) { if (a === activity) lifecycleExit("ACTIVITY_PAUSED", false) }
    override fun onActivityStopped(a: Activity) { if (a === activity) lifecycleExit("ACTIVITY_STOPPED", false) }
    override fun onActivitySaveInstanceState(a: Activity, b: Bundle) {}
    override fun onActivityDestroyed(a: Activity) { if (a === activity) lifecycleExit("ACTIVITY_DESTROYED", false) }
}
