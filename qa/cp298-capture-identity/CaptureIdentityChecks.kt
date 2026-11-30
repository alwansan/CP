package com.alwansan.cinemana.composelab

fun main() {
    val app=ObservedWindow(7,0,7,CompactWindowSample(CP298_TARGET,1,2,true,true,0,0,640,1160))
    val bar=ObservedWindow(8,0,8,CompactWindowSample("com.android.systemui",3,3,false,false,0,0,640,40))
    val display=DisplayIdentity(0,1,0,640,1160,2)
    val base=CaptureSnapshot(listOf(display),listOf(0),listOf(app,bar))
    val image=CapturedFrame("synthetic pixels",0,CaptureScope.FULL_DISPLAY,640,1160)
    var count=0
    fun attempt(b:CaptureSnapshot?=base,a:CaptureSnapshot?=base,f:CapturedFrame<String>?=image,
        times:List<Long> = listOf(1,2,3,4,5,6),failAt:String?=null):CaptureAttempt<String> {
        val calls=mutableListOf<String>()
        val ticks=times.iterator()
        var observed=0
        val result=bracketCapture({ticks.next()},{
            val phase=if(observed++==0) "before" else "after"
            calls.add(phase)
            if(failAt==phase) throw IllegalStateException("fixture failure")
            if(phase=="before") b else a
        },{
            calls.add("capture")
            if(failAt=="capture") throw IllegalStateException("fixture failure")
            f
        })
        check(calls==listOf("before","capture","after")) { "unexpected order $calls" }
        check(!result.visualQualified)
        return result
    }
    fun accept(name:String,r:CaptureAttempt<String>) { check(r.identityChecksPassed) { "$name ${r.problems}" }; count++; println("PASS accept $name") }
    fun reject(name:String,r:CaptureAttempt<String>,problem:String) { check(!r.identityChecksPassed && r.problems.any { problem in it }) { "$name ${r.problems}" }; count++; println("PASS reject $name") }
    accept("same actual IDs and display",attempt())
    val dialog=app.copy(id=11,rootWindowId=11,sample=app.sample.copy(layer=4,left=20,top=100,right=620,bottom=1060))
    val dialogState=base.copy(windows=listOf(dialog,bar,app.copy(sample=app.sample.copy(active=false,focused=false))))
    accept("same dialog identity",attempt(dialogState,dialogState))
    reject("same package and bounds different ID",attempt(a=base.copy(windows=listOf(app.copy(id=9,rootWindowId=9),bar))),"focused window/app changed")
    reject("root mismatch",attempt(a=base.copy(windows=listOf(app.copy(rootWindowId=9),bar))),"root window identity")
    reject("root missing",attempt(a=base.copy(windows=listOf(app.copy(rootWindowId=null),bar))),"root window identity")
    reject("duplicate ID",attempt(a=base.copy(windows=listOf(app,bar.copy(id=7)))),"ID ambiguity")
    reject("negative window ID",attempt(a=base.copy(windows=listOf(app.copy(id=-1,rootWindowId=-1),bar))),"ID ambiguity")
    reject("window on wrong display",attempt(a=base.copy(windows=listOf(app.copy(displayId=1),bar))),"ID ambiguity")
    reject("unexpected window display map",attempt(a=base.copy(windowDisplayIds=listOf(0,1))),"ID ambiguity")
    reject("multiple displays",attempt(a=base.copy(displays=listOf(display,display.copy(id=1)))),"display admission")
    reject("wrong logical display",attempt(a=base.copy(displays=listOf(display.copy(id=1)))),"display admission")
    reject("mode changed",attempt(a=base.copy(displays=listOf(display.copy(modeId=2)))),"display identity")
    reject("rotation changed",attempt(a=base.copy(displays=listOf(display.copy(rotation=1)))),"display identity")
    reject("display not on",attempt(a=base.copy(displays=listOf(display.copy(state=1)))),"display admission")
    reject("same ID bounds changed",attempt(a=base.copy(windows=listOf(app.copy(sample=app.sample.copy(left=1)),bar))),"focused window/app changed")
    reject("foreign overlay",attempt(a=base.copy(windows=listOf(app,bar.copy(sample=bar.sample.copy(top=300,bottom=800))))),"original gate")
    reject("foreign focused app",attempt(a=base.copy(windows=listOf(app.copy(sample=app.sample.copy(owner="android")),bar))),"original gate")
    reject("window-only screenshot",attempt(f=image.copy(scope=CaptureScope.WINDOW_ONLY)),"capture target")
    reject("unverified display target",attempt(f=image.copy(displayId=null)),"capture target")
    reject("different capture display",attempt(f=image.copy(displayId=1)),"capture target")
    reject("wrong image dimensions",attempt(f=image.copy(height=1159)),"capture target")
    reject("nonmonotonic step",attempt(times=listOf(1,2,3,2,5,6)),"invalid monotonic")
    reject("overlapping timing",attempt(times=listOf(1,4,3,5,6,7)),"capture bracket")
    reject("long bracket",attempt(times=listOf(1,2,3,4,5,CP298_MAX_BRACKET_NS+2)),"too long")
    val failedBefore=attempt(failAt="before")
    reject("before observer throws",failedBefore,"step 0 unavailable")
    check(failedBefore.frame.value==image && failedBefore.after.value==base)
    val failedCapture=attempt(failAt="capture")
    reject("capture throws retains both observations",failedCapture,"step 1 unavailable")
    check(failedCapture.before.value==base && failedCapture.after.value==base)
    val failedAfter=attempt(failAt="after")
    reject("after observer throws retains image",failedAfter,"step 2 unavailable")
    check(failedAfter.frame.value==image)
    reject("null screenshot",attempt(f=null),"step 1 unavailable")
    reject("missing before",attempt(b=null),"step 0 unavailable")
    val mutableWindows=mutableListOf(app,bar)
    val reused=base.copy(windows=mutableWindows)
    val ticks=listOf(1L,2L,3L,4L,5L,6L).iterator()
    val aliased=bracketCapture({ticks.next()},{reused},{
        mutableWindows[0]=app.copy(id=19,rootWindowId=19)
        image
    })
    reject("reused mutable observation buffers",aliased,"focused window/app changed")
    check(aliased.before.value?.windows?.first()?.id==7)
    val assertTicks=listOf(1L,2L,3L,4L,5L,6L).iterator()
    var observations=0
    val assertion=bracketCapture<String>({assertTicks.next()},{observations++;base},{throw AssertionError("fixture")})
    reject("capture assertion retains after observation",assertion,"step 1 unavailable")
    check(observations==2 && assertion.after.value==base)
    println("CP_298_CAPTURE_IDENTITY_PASS cases=$count synthetic=true android_runtime=false visual_qualified=false")
}
