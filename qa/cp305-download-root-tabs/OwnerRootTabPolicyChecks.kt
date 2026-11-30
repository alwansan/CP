package com.alwansan.cinemana.composelab

fun main() {
    var checks=0
    fun expect(label:String, expected:Boolean, actual:Boolean) {
        check(expected==actual) { "$label expected=$expected actual=$actual" }
        checks++
    }
    val ordinaryStates=listOf("connecting","reading","observed","changed","busy","timeout","invalid","disconnected","unavailable-terminal")
    val settled=listOf("","COMMITTED","ROLLED_BACK","INVALID","UNAVAILABLE","REJECTED")
    for(state in ordinaryStates) for(result in settled) {
        expect("ordinary $state/$result",true,ownerRootTabSwitchAllowed(false,false,state,result))
        expect("member transition $state/$result",false,ownerRootTabSwitchAllowed(true,false,state,result))
        expect("mutation or item lock $state/$result",false,ownerRootTabSwitchAllowed(false,true,state,result))
        expect("both locks $state/$result",false,ownerRootTabSwitchAllowed(true,true,state,result))
    }
    for(member in listOf(false,true)) for(mutation in listOf(false,true)) {
        for(result in settled+"UNKNOWN") expect("creating $member/$mutation/$result",false,
            ownerRootTabSwitchAllowed(member,mutation,"creating",result))
        for(state in ordinaryStates) expect("unknown $member/$mutation/$state",false,
            ownerRootTabSwitchAllowed(member,mutation,state,"UNKNOWN"))
    }
    expect("observed before create",true,ownerRootTabSwitchAllowed(false,false,"observed",""))
    expect("owner published creating",false,ownerRootTabSwitchAllowed(false,false,"creating",""))
    expect("owner published uncertain outcome",false,ownerRootTabSwitchAllowed(false,false,"unavailable-terminal","UNKNOWN"))
    expect("settled result followed by read",true,ownerRootTabSwitchAllowed(false,false,"reading","COMMITTED"))
    println("CP305_ROOT_TAB_POLICY_PASS checks=$checks source_only=true android_runtime=false visual_qualified=false")
}
