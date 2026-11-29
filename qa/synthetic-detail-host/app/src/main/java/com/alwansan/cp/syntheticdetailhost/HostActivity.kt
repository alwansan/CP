package com.alwansan.cp.syntheticdetailhost

import android.os.Bundle
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.MutableLiveData
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.testTag

// Separate fixture. One already-existing local owner. No production classes, requests or commands.
class LocalOwner {
    val values = MutableLiveData("Initial local detail")
    fun emit(title: String) { values.value = title }
}
class HostActivity : FragmentActivity() {
    val owner = LocalOwner()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(FrameLayout(this).apply { id = CONTAINER })
        if (savedInstanceState == null) replaceDetail()
    }
    fun replaceDetail() {
        supportFragmentManager.beginTransaction().replace(CONTAINER, HostFragment(), "detail").commitNow()
    }
    fun detail() = supportFragmentManager.findFragmentByTag("detail") as HostFragment
    companion object { private const val CONTAINER = 0x123457 }
}
class HostFragment : Fragment() {
    lateinit var host: FrameLayout
        private set
    lateinit var legacy: TextView
        private set
    var deliveries = 0
        private set
    var mount: DetailMount? = null
        private set
    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View {
        host = FrameLayout(requireContext())
        legacy = TextView(requireContext()).apply {
            textSize = 20f
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }
        host.addView(legacy, FrameLayout.LayoutParams(-1,-1))
        return host
    }
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val a = requireActivity() as HostActivity
        // Exactly one fixture source observer, already required by the legacy view.
        // New presentation consumes its scalar projection, never subscribes or loads again.
        a.owner.values.observe(viewLifecycleOwner) { title ->
            deliveries++
            legacy.text = title
            mount?.accept(title)
        }
        viewLifecycleOwner.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) { rollback() }
            override fun onDestroy(owner: LifecycleOwner) { rollback() }
        })
    }
    fun stage(holdCommit: Boolean = false): DetailMount? {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (mount != null || !viewLifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) ||
            !host.isAttachedToWindow || !host.isShown || legacy.parent !== host ||
            host.childCount != 1 || legacy.visibility != View.VISIBLE) return null
        val created = DetailMount(host, legacy, viewLifecycleOwner, legacy.text.toString(), holdCommit)
        mount = created
        try { created.start(); return created }
        catch (failure: RuntimeException) { rollback(); throw failure }
    }
    fun rollback() {
        val retired = mount ?: return
        mount = null
        retired.close()
    }
    override fun onDestroyView() { rollback(); super.onDestroyView() }
}

// Actual UI handoff and rollback only. Test latch holds the staged view for an explicit witness.
// The Compose view inherits the ORIGINAL Fragment ViewTree owners, never changes host tags.
class DetailMount(
    private val host: FrameLayout,
    private val legacy: TextView,
    private val life: LifecycleOwner,
    initial: String,
    private var held: Boolean
) : ViewTreeObserver.OnPreDrawListener {
    private val savedVisibility = legacy.visibility
    private val savedAccessibility = legacy.importantForAccessibility
    val native = ComposeView(host.context)
    private var title by mutableStateOf(initial)
    var composed = false
        private set
    var committed = false
        private set
    var closed = false
        private set
    var deliveries = 0
        private set
    private var observer: ViewTreeObserver? = null
    fun start() {
        check(Looper.myLooper() == Looper.getMainLooper())
        native.id = View.generateViewId()
        native.isSaveEnabled = false
        native.visibility = View.INVISIBLE
        native.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        native.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        native.setContent {
            MaterialTheme {
                Text(title, Modifier.testTag("native-detail-title"))
                SideEffect { composed = true }
            }
        }
        host.addView(native, FrameLayout.LayoutParams(-1,-1))
        observer = host.viewTreeObserver
        observer!!.addOnPreDrawListener(this)
    }
    fun releaseCommit() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (closed) return
        held = false
        host.invalidate()
    }
    fun accept(next: String): Boolean {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (closed || !life.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) return false
        if (title != next) { title = next; deliveries++ }
        return true
    }
    override fun onPreDraw(): Boolean {
        if (closed || committed || held) return true
        if (!life.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) ||
            !host.isShown || !host.hasWindowFocus() || !composed ||
            native.width <= 0 || native.height <= 0) return true
        check(legacy.parent === host && native.parent === host && host.childCount == 2)
        check(legacy.visibility == savedVisibility && native.visibility == View.INVISIBLE)
        // A single main-thread transfer; discard this traversal before drawing either state.
        legacy.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        legacy.visibility = View.INVISIBLE
        native.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
        native.visibility = View.VISIBLE
        committed = true
        return false
    }
    fun close() {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (closed) return
        closed = true
        observer?.let { if (it.isAlive) it.removeOnPreDrawListener(this) }
        if (host.viewTreeObserver.isAlive) host.viewTreeObserver.removeOnPreDrawListener(this)
        observer = null
        native.visibility = View.GONE
        native.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        try { native.disposeComposition() }
        finally {
            if (native.parent === host) host.removeView(native)
            legacy.visibility = savedVisibility
            legacy.importantForAccessibility = savedAccessibility
        }
    }
}
