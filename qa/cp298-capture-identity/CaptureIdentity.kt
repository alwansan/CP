package com.alwansan.cinemana.composelab

/** CP298 pure capture-time contract, not an Android observer or visual verdict. */
internal const val CP298_TARGET = "com.alwansan.cinemana.composelab"
internal const val CP298_MAX_BRACKET_NS = 5_000_000_000L
internal data class DisplayIdentity(val id:Int, val modeId:Int, val rotation:Int,
    val logicalWidth:Int, val logicalHeight:Int, val state:Int)
internal data class ObservedWindow(val id:Int, val displayId:Int, val rootWindowId:Int?,
    val sample:CompactWindowSample)
internal data class CaptureSnapshot(val displays:List<DisplayIdentity>,
    val windowDisplayIds:List<Int>, val windows:List<ObservedWindow>)
internal enum class CaptureScope { FULL_DISPLAY, WINDOW_ONLY, UNKNOWN }
internal data class CapturedFrame<T>(val payload:T, val displayId:Int?, val scope:CaptureScope,
    val width:Int, val height:Int)
internal data class CaptureStep<T>(val startNs:Long, val endNs:Long, val value:T?, val error:String?)
internal data class CaptureAttempt<T>(val before:CaptureStep<CaptureSnapshot>,
    val frame:CaptureStep<CapturedFrame<T>>, val after:CaptureStep<CaptureSnapshot>,
    val problems:List<String>) {
    val identityChecksPassed:Boolean get() = problems.isEmpty()
    val visualQualified:Boolean get() = false
}

private fun <T:Any> step(clock:()->Long, action:()->T?):CaptureStep<T> {
    val start=clock()
    var value:T?=null
    var error:String?=null
    try {
        value=action()
        if(value==null) error="missing result"
    } catch(e:Exception) { error=e.javaClass.simpleName }
      catch(e:AssertionError) { error=e.javaClass.simpleName }
    return CaptureStep(start,clock(),value,error)
}

/** Only after separate disposable guest admission. Caller persists all available
 * observations and payload before asserting; no retries or capture substitution. */
internal fun <T:Any> bracketCapture(clock:()->Long, observe:()->CaptureSnapshot?,
    screenshot:()->CapturedFrame<T>?):CaptureAttempt<T> {
    // Freeze each list at observation time; an observer may reuse its buffers.
    fun snapshot():CaptureSnapshot? = observe()?.let {
        it.copy(displays=it.displays.toList(),windowDisplayIds=it.windowDisplayIds.toList(),
            windows=it.windows.toList())
    }
    val before=step(clock,::snapshot)
    val frame=step(clock,screenshot)
    val after=step(clock,::snapshot) // even on missing/failed capture; before encoding or disk IO
    val problems=mutableListOf<String>()
    val steps=listOf(before,frame,after)
    steps.forEachIndexed { i,s ->
        if(s.error!=null || s.value==null) problems.add("step $i unavailable: ${s.error}")
        if(s.startNs<0 || s.endNs<s.startNs) problems.add("step $i invalid monotonic interval")
    }
    if(before.endNs>frame.startNs || frame.endNs>after.startNs ||
        after.endNs<before.startNs || before.startNs<0 ||
        (before.startNs>=0 && after.endNs>=before.startNs &&
            after.endNs-before.startNs>CP298_MAX_BRACKET_NS)) problems.add("invalid or too long capture bracket")
    fun checkSnapshot(label:String,s:CaptureSnapshot?):ObservedWindow? {
        if(s==null) return null
        val d=s.displays.singleOrNull()
        if(d==null || d.id!=0 || d.modeId<=0 || d.rotation!=0 || d.state!=2 ||
            d.logicalWidth!=640 || d.logicalHeight!=1160) problems.add("$label display admission")
        if(s.windowDisplayIds!=listOf(0) || s.windows.any { it.displayId!=0 || it.id<0 } ||
            s.windows.map { it.id }.distinct().size!=s.windows.size) problems.add("$label window display or ID ambiguity")
        compactWindowProblem(s.windows.map { it.sample },CP298_TARGET,1)?.let {
            problems.add("$label original gate: $it")
        }
        val focused=s.windows.filter { it.sample.focused }.singleOrNull()
        val active=s.windows.filter { it.sample.active }.singleOrNull()
        if(focused==null || active==null || focused.id!=active.id ||
            focused.rootWindowId!=focused.id || focused.sample.owner!=CP298_TARGET) {
            problems.add("$label focused/active/root window identity")
            return null
        }
        return focused
    }
    val b=checkSnapshot("before",before.value)
    val a=checkSnapshot("after",after.value)
    if(b!=null && a!=null && (b.id!=a.id || b.displayId!=a.displayId ||
            b.rootWindowId!=a.rootWindowId || b.sample!=a.sample)) problems.add("focused window/app changed")
    if(before.value!=null && after.value!=null && before.value.displays!=after.value.displays)
        problems.add("display identity or geometry changed")
    frame.value?.let { f ->
        if(f.scope!=CaptureScope.FULL_DISPLAY || f.displayId!=0 || f.width!=640 || f.height!=1160 ||
            b?.displayId!=f.displayId || a?.displayId!=f.displayId) problems.add("capture target/scope/size mismatch")
    }
    return CaptureAttempt(before,frame,after,problems.toList())
}
