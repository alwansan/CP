package com.alwansan.cinemana.composelab

/** Android-independent fail-closed policy for the compact QA capture, not app UI. */
internal data class CompactWindowSample(
    val owner:String?, val type:Int, val layer:Int, val active:Boolean, val focused:Boolean,
    val left:Int, val top:Int, val right:Int, val bottom:Int
)

internal fun compactWindowProblem(windows:List<CompactWindowSample>, target:String, applicationType:Int):String? {
    val focused=windows.filter { it.focused }
    val active=windows.filter { it.active }
    val app=focused.singleOrNull() ?: return "expected one focused window, found ${focused.size}"
    if(app.owner!=target || app.type!=applicationType) return "focused window not the lab application: $app"
    if(active.singleOrNull()!=app) return "active window not the focused lab window: $active"
    if(app.right<=app.left || app.bottom<=app.top) return "invalid lab window bounds: $app"
    // Ignore thin system bars outside the inner 80% of the focused app/dialog.
    // Any foreign/unknown higher window touching the inner area rejects capture.
    // This is additional evidence, not a replacement for human screenshot review.
    val dx=(app.right-app.left)/10
    val dy=(app.bottom-app.top)/10
    val foreign=windows.firstOrNull {
        it.owner!=target && it.layer>=app.layer &&
        it.right>it.left && it.bottom>it.top &&
        it.left<app.right-dx && it.right>app.left+dx &&
        it.top<app.bottom-dy && it.bottom>app.top+dy
    }
    return foreign?.let { "foreign or unidentified window intersects lab interior: $it" }
}
