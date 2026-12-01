package com.alwansan.cinemana.composelab

/** Presentation only; never derives a transport or file-readiness state. */
internal data class OwnerTransferProgress(val percent:Int,val fraction:Float)

internal fun ownerTransferProgress(bytes:Long,total:Long):OwnerTransferProgress? {
    if(total<=0L||bytes<0L||bytes>total)return null
    // Find the largest p for which bytes >= ceil(p * total / 100).
    // Splitting total avoids overflow even at Long.MAX_VALUE.
    val whole=total/100L
    val remainder=total%100L
    var low=0
    var high=100
    while(low<high){
        val mid=(low+high+1)/2
        val threshold=whole*mid+(remainder*mid+99L)/100L
        if(bytes>=threshold)low=mid else high=mid-1
    }
    val fraction=if(bytes==total)1f else
        (bytes.toDouble()/total.toDouble()).toFloat().coerceAtMost(Float.fromBits(0x3f7fffff))
    return OwnerTransferProgress(low,fraction)
}
