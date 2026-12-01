package com.alwansan.cinemana.composelab

import java.math.BigInteger
import java.util.Random

fun main(){
    var valid=0
    var invalid=0
    val hundred=BigInteger.valueOf(100L)
    fun verify(bytes:Long,total:Long){
        val result=ownerTransferProgress(bytes,total) ?: error("unexpected null: $bytes/$total")
        val expected=BigInteger.valueOf(bytes).multiply(hundred).divide(BigInteger.valueOf(total)).toInt()
        check(result.percent==expected){"percent $bytes/$total: ${result.percent} != $expected"}
        check(result.fraction in 0f..1f)
        check((result.fraction==1f)==(bytes==total))
        check((result.percent==100)==(bytes==total))
        if(bytes==0L)check(result.fraction==0f) else check(result.fraction>0f)
        valid++
    }
    for(total in 1L..300L)for(bytes in 0L..total)verify(bytes,total)
    val totals=listOf(1L,2L,99L,100L,101L,999L,1000L,1001L,Int.MAX_VALUE.toLong(),
        Int.MAX_VALUE.toLong()+1L,(1L shl 53)-1L,1L shl 53,(1L shl 53)+1L,Long.MAX_VALUE-1L,Long.MAX_VALUE)
    for(total in totals){
        for(percent in 0..100){
            val threshold=BigInteger.valueOf(total).multiply(BigInteger.valueOf(percent.toLong()))
                .add(BigInteger.valueOf(99L)).divide(hundred).longValueExact()
            verify(threshold,total)
            if(threshold>0L)verify(threshold-1L,total)
            if(threshold<total)verify(threshold+1L,total)
        }
    }
    val random=Random(324L)
    repeat(100_000){
        val total=(random.nextLong() and Long.MAX_VALUE).coerceAtLeast(1L)
        val bytes=(random.nextLong() and Long.MAX_VALUE)%total
        verify(bytes,total)
        verify(total,total)
    }
    for((bytes,total) in listOf(0L to 0L,0L to -1L,-1L to 100L,101L to 100L,
        Long.MAX_VALUE to 1L,Long.MIN_VALUE to Long.MAX_VALUE,1L to Long.MIN_VALUE)){
        check(ownerTransferProgress(bytes,total)==null);invalid++
    }
    val former29=((29.0/100.0)*100.0).toInt()
    val formerNear=((Long.MAX_VALUE-1L).toDouble()/Long.MAX_VALUE.toDouble()*100.0).toInt()
    check(former29==28&&ownerTransferProgress(29L,100L)?.percent==29)
    check(formerNear==100&&ownerTransferProgress(Long.MAX_VALUE-1L,Long.MAX_VALUE)?.percent==99)
    println("CP324_OWNER_TRANSFER_PROGRESS_PASS valid=$valid invalid=$invalid seed=324 former29=$former29 formerNear=$formerNear exact29=29 exactNear=99")
}
