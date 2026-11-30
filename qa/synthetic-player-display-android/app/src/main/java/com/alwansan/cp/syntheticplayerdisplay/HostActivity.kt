package com.alwansan.cp.syntheticplayerdisplay

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import cp.qa.player.*

/** Test-only adapter. No original player, callback, media, I/O, controls or production route. */
class HostActivity : Activity() {
    private val projection = PlayerProjection()
    lateinit var root: FrameLayout
        private set
    var key = HostKey(11, 21, 1)
        private set
    var legacy: TextView? = null
        private set
    var stage: TextView? = null
        private set
    private var lease: PlayerProjection.Lease? = null
    private var life = 0L
    private var lastAccepted = 0L
    private var resumed = false
    private var focused = false
    var active = false
        private set
    var pauseCount = 0
        private set
    var stopCount = 0
        private set
    var destroyCount = 0
        private set
    private var hidden = false
    private var hadFocus = false
    private var originalAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
    private var originalVisibility = View.VISIBLE
    private var originalFocusable = true
    private var originalTouchFocusable = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = FrameLayout(this)
        root.setBackgroundColor(Color.rgb(15, 23, 42))
        setContentView(root)
        check(install(key, 101L))
    }
    private fun panel(label: String, background: Int, foreground: Int): TextView =
        TextView(this).apply {
            text = label
            setTextColor(foreground)
            setBackgroundColor(background)
            textSize = 23f
            gravity = Gravity.CENTER
            setPadding(28, 28, 28, 28)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }
    private fun attach(view: View) {
        root.addView(view, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
    }
    fun install(newKey: HostKey, identity: Long): Boolean {
        if (destroyCount != 0 || !projection.install(newKey, identity)) return false
        dropStage()
        legacy?.let { root.removeView(it) }
        key = newKey
        life = 0L
        active = false
        val view = panel("LEGACY owner=${key.owner} episode=${key.episode} epoch=${key.epoch}",
            Color.rgb(31, 41, 55), Color.WHITE)
        view.id = View.generateViewId()
        view.isFocusableInTouchMode = true
        view.isFocusable = true
        originalAccessibility = view.importantForAccessibility
        originalVisibility = view.visibility
        originalFocusable = view.isFocusable
        originalTouchFocusable = view.isFocusableInTouchMode
        legacy = view
        attach(view)
        view.requestFocus()
        syncActive()
        return true
    }
    private fun syncActive() {
        if (!::root.isInitialized || legacy == null || destroyCount != 0) return
        val next = resumed && focused
        if (active == next) return
        check(projection.lifecycle(key, ++life, next))
        active = next
        if (!next) dropStage()
    }
    override fun onResume() {
        super.onResume()
        resumed = true
        syncActive()
    }
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        focused = hasFocus
        syncActive()
    }
    override fun onPause() {
        resumed = false
        pauseCount++
        syncActive()
        super.onPause()
    }
    override fun onStop() {
        stopCount++
        check(!active && stage == null && lease == null)
        super.onStop()
    }
    override fun onDestroy() {
        check(projection.destroy(key, ++life))
        active = false
        dropStage()
        root.removeAllViews()
        legacy = null
        destroyCount++
        super.onDestroy()
    }
    fun open(): PlayerProjection.Lease? {
        if (!active || lease != null) return null
        val token = projection.open(key) ?: return null
        val view = panel("STAGED", Color.rgb(7, 79, 78), Color.WHITE)
        view.id = View.generateViewId()
        view.visibility = View.INVISIBLE
        view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        view.isFocusable = false
        stage = view
        attach(view)
        lease = token
        lastAccepted = 0L
        return token
    }
    fun ready(token: PlayerProjection.Lease): Boolean {
        val v = stage ?: return false
        if (lease !== token || !v.isAttachedToWindow || v.width <= 0 || v.height <= 0) return false
        if (!projection.ready(token)) return false
        render()
        return true
    }
    fun publish(token: PlayerProjection.Lease, sample: Sample): Boolean {
        val currentNew = active && lease === token && sample.host == key &&
            sample.sequence > 0 && sample.sequence > lastAccepted
        val ok = projection.publish(token, sample)
        if (ok) {
            lastAccepted = sample.sequence
            render()
        } else if (currentNew) {
            // Within this host's active lease only, a newer rejected sample means
            // the contract invalidated its lease. Old/foreign samples cannot hide a valid frame.
            check(projection.surface() is Surface.Legacy)
            dropStage()
        }
        return ok
    }
    private fun render() {
        val frame = projection.surface() as? Surface.Overlay ?: return
        val old = checkNotNull(legacy)
        val overlay = checkNotNull(stage)
        if (!hidden) {
            hadFocus = old.hasFocus()
            old.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            old.visibility = View.GONE
            old.isFocusableInTouchMode = false
            old.isFocusable = false
            hidden = true
        }
        val d = frame.display
        overlay.text = "OVERLAY owner=${d.host.owner} episode=${d.host.episode} epoch=${d.host.epoch}\n" +
            "sequence=${d.sequence} phase=${d.phase}\n" +
            "position=${d.positionMs ?: "unknown"} duration=${d.durationMs ?: "unknown"}\n" +
            "progress=${d.progressPermille ?: "unknown"} playing=${d.playing}\n" +
            "speed=${d.speedMilli ?: "unknown"} captionsAvailable=${d.captionsAvailable}"
        overlay.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        overlay.visibility = View.VISIBLE
    }
    private fun dropStage() {
        stage?.let {
            it.visibility = View.GONE
            it.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            root.removeView(it)
        }
        stage = null
        lease = null
        lastAccepted = 0L
        if (hidden) {
            legacy?.let {
                it.visibility = originalVisibility
                it.importantForAccessibility = originalAccessibility
                it.isFocusable = originalFocusable
                it.isFocusableInTouchMode = originalTouchFocusable
                if (hadFocus) it.requestFocus()
            }
        }
        hidden = false
        hadFocus = false
    }
    fun close(token: PlayerProjection.Lease): Boolean {
        if (!projection.close(token)) return false
        dropStage()
        return true
    }
    fun state(): Surface = projection.surface()
    fun hasLease(): Boolean = lease != null
    @Deprecated("Platform Back for this private targetSdk 32 fixture")
    override fun onBackPressed() {
        val token = lease
        if (token != null) check(close(token)) else super.onBackPressed()
    }
}

/** Same private fixture package, only used to cause actual Android pause/stop. */
class CoverActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply { text = "SYNTHETIC COVER"; textSize = 25f })
    }
}
