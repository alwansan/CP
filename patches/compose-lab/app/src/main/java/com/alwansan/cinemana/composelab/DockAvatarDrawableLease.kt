package com.alwansan.cinemana.composelab

import android.graphics.drawable.Drawable
import android.os.Looper

/**
 * One foreground presentation lease for the already-owned original drawable.
 * The hidden Material view stays hidden and owns the image request, hierarchy,
 * and drawable. The normal visibility signal activates its existing controller.
 * Chain (never discard) its callback so asynchronous image/fade invalidations
 * also redraw the Compose canvas. No URI, decoding, second controller, polling,
 * or retained callback after pause, replacement, or close.
 */
internal class DockAvatarDrawableLease(
    private val owner: Drawable.Callback,
    private val redraw: () -> Unit
) {
    private var held: Drawable? = null
    private val forwarding = object : Drawable.Callback {
        override fun invalidateDrawable(who: Drawable) {
            owner.invalidateDrawable(who)
            if (held === who && who.callback === this) redraw()
        }
        override fun scheduleDrawable(who: Drawable, what: Runnable, `when`: Long) {
            owner.scheduleDrawable(who,what,`when`)
        }
        override fun unscheduleDrawable(who: Drawable, what: Runnable) {
            owner.unscheduleDrawable(who,what)
        }
    }

    fun sync(drawable: Drawable?) {
        check(Looper.myLooper() == Looper.getMainLooper())
        if (held !== drawable || (drawable != null && drawable.callback !== forwarding)) {
            // If Android replaced or reclaimed its callback, do not overwrite it.
            release(drawable)
            if (drawable == null) return
            check(drawable.callback === owner) { "original avatar drawable callback not owned by ImageView" }
            held = drawable
            drawable.callback = forwarding
            redraw()
        }
        if (drawable != null && !drawable.isVisible) {
            drawable.setVisible(true,false)
            redraw()
        }
    }

    // Called while the legacy view is still invisible. On a foreground close,
    // hand its already-visible drawable back without detaching/reloading it.
    fun release(current: Drawable?, keepVisible: Boolean = false) {
        check(Looper.myLooper() == Looper.getMainLooper())
        val drawable = held ?: return
        held = null
        if (drawable.callback === forwarding) {
            val stillOwned = drawable === current
            drawable.callback = if (stillOwned) owner else null
            if ((!stillOwned || !keepVisible) && drawable.isVisible) drawable.setVisible(false,false)
        }
        redraw()
    }
}
