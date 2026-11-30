package com.alwansan.cinemana.composelab

/** Presentation admission only. The owner still decides whether any command
 * is admitted, committed or unknown. Ordinary reads do not lock root tabs. */
internal fun ownerRootTabSwitchAllowed(memberTransition:Boolean,mutationLocked:Boolean,
    state:String,createStatus:String):Boolean =
    !memberTransition && !mutationLocked && state!="creating" && createStatus!="UNKNOWN"
