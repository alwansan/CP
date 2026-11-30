package com.alwansan.cinemana.composelab

fun main() {
    val target="com.alwansan.cinemana.composelab"
    val app=CompactWindowSample(target,1,2,true,true,0,0,640,1160)
    val bar=CompactWindowSample("com.android.systemui",3,4,false,false,0,0,640,48)
    val nav=bar.copy(top=1112,bottom=1160)
    val hidden=app.copy(owner="other",layer=1,active=false,focused=false)
    val anr=CompactWindowSample("android",3,5,true,true,40,350,600,800)
    val dialog=app.copy(layer=3,left=20,top=100,right=620,bottom=1060)
    fun accept(name:String, windows:List<CompactWindowSample>) { check(compactWindowProblem(windows,target,1)==null){name}; println("PASS accept $name") }
    fun reject(name:String, windows:List<CompactWindowSample>) { check(compactWindowProblem(windows,target,1)!=null){name}; println("PASS reject $name") }
    accept("lab with system bars and background",listOf(bar,nav,app,hidden))
    accept("own real dialog",listOf(bar,nav,dialog,app.copy(active=false,focused=false)))
    reject("system ANR focused",listOf(anr,app.copy(active=false,focused=false)))
    reject("system ANR overlays despite lab focus",listOf(anr.copy(active=false,focused=false),app))
    reject("unknown overlay",listOf(anr.copy(owner=null,active=false,focused=false),app))
    reject("empty list",emptyList())
    reject("ambiguous focus",listOf(app,anr))
    reject("foreign active",listOf(app.copy(active=false),anr.copy(focused=false)))
    reject("unidentified focused",listOf(app.copy(owner=null)))
    reject("bad bounds",listOf(app.copy(right=0)))
    reject("wrong window type",listOf(app.copy(type=3)))
    println("CP_291_WINDOW_POLICY_PASS cases=11 synthetic=true android_runtime=false")
}
