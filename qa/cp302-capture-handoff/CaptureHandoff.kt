package com.alwansan.cinemana.composelab

import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardOpenOption.*
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

private fun sha302(b:ByteArray)=MessageDigest.getInstance("SHA-256").digest(b).joinToString(""){ "%02x".format(it.toInt() and 255) }
private fun syncDir302(p:Path) { FileChannel.open(p,READ).use { it.force(true) } }
private fun write302(p:Path,b:ByteArray) {
    FileChannel.open(p,CREATE_NEW,WRITE,NOFOLLOW_LINKS).use { c ->
        val buf=ByteBuffer.wrap(b); while(buf.hasRemaining()) check(c.write(buf)>0)
        c.force(true)
    }
    check(read302(p,b.size).contentEquals(b))
}
private fun read302(p:Path,max:Int):ByteArray {
    require(Files.isRegularFile(p,NOFOLLOW_LINKS)) { "nonregular sidecar" }
    return FileChannel.open(p,READ,NOFOLLOW_LINKS).use { c ->
        val n=c.size(); require(n in 0..max.toLong()) { "sidecar size" }
        val b=ByteBuffer.allocate(n.toInt()); while(b.hasRemaining()) check(c.read(b)>0)
        require(c.size()==n); b.array()
    }
}
internal data class HandoffVerdict(val accepted:Boolean,val reason:String,val archive:Path?,
    val persistent:PersistentVerdict,val original:RetainedResult) { val visualQualified get()=false }

/** CP302 accepts only trusted in-process CP301 results, not imported or caller-authored receipts.
 * Caller independently admits source, clock and capture ticket; no Android or capture retry here. */
internal class CaptureHandoff(private val pin:LedgerPin,private val expected:ShotTicket,
    private val sourceRoot:Path,private val transferRoot:Path,private val authorityArchive:Path) {
    private val used=AtomicBoolean(false)
    init { require(pin.tickets.contains(expected)) { "unregistered expected ticket" } }
    fun submit(result:RetainedResult,domain:String,nowNs:Long):HandoffVerdict {
        check(used.compareAndSet(false,true)) { "handoff already attempted" }
        val sub=result.submission(); val raw=result.retained?.payload?.copyBytes()
        var dir:Path?=null; var fault:String?=null
        val manifest=mutableListOf<String>()
        fun save(name:String,bytes:ByteArray) { write302(dir!!.resolve(name),bytes); manifest.add("${sha302(bytes)} ${bytes.size} $name") }
        try {
            require(transferRoot.isAbsolute && transferRoot.toRealPath()==transferRoot)
            dir=Files.createTempDirectory(transferRoot,"cp302-"); syncDir302(transferRoot)
            save("authority-header.bin",pin.header())
            save("context.txt","ticket=$expected\ndomain=$domain\nnowNs=$nowNs\nproducerReason=${result.reason}\nvisual_qualified=false\n".toByteArray())
            raw?.let { save("memory-rgba.bin",it) }
            sub.receipts.forEachIndexed { i,b->save("memory-receipt-$i.bin",b) }
            sub.images.forEachIndexed { i,b->save("memory-image-$i.bin",b) }
            sub.diagnostic?.let { save("memory-diagnostic.bin",it) }
            // Copy original available sidecars without altering them, then check the exact successful set.
            val src=result.archive ?: error("missing producer archive")
            require(sourceRoot.isAbsolute && sourceRoot.toRealPath()==sourceRoot && src.parent==sourceRoot && src.toRealPath()==src)
            val copied=mutableMapOf<String,ByteArray>()
            for(name in listOf("retained-rgba.bin","observations.txt","encoded-attempt.bin","receipt-attempt.bin","outcome.txt")) {
                val p=src.resolve(name)
                if(Files.exists(p,NOFOLLOW_LINKS)) {
                    val b=read302(p,8*1024*1024); copied[name]=b; save("source-$name",b)
                }
            }
            if(result.eligibleForReceiptCheck) {
                val a=result.attempt ?: error("missing bracket")
                val f=result.retained ?: error("missing frame")
                require(a.frame.value===f && a.identityChecksPassed && result.encodeCalls==1)
                require(sub.receipts.size==1 && sub.images.size==1 && sub.diagnostic==null)
                val png=sub.images.single(); val wire=sub.receipts.single()
                val r=decodeReceipt(wire)
                require(r.ticket==expected) { "wrong ticket context" }
                val mapped=CaptureAttempt(a.before,CaptureStep(a.frame.startNs,a.frame.endNs,
                    CapturedFrame(ImageBinding(png.size,sha302(png)),f.displayId,f.scope,f.width,f.height),a.frame.error),a.after,a.problems)
                require(r.attempt==mapped) { "receipt differs from retained bracket" }
                checkFrozenPng(f,png)
                // Match the CP301 success diagnostics exactly; do not merely check that notes exist.
                fun note(reason:String,encoded:ByteArray?,calls:Int) =
                    "ticket=$expected\nreason=$reason\nobservations=${listOf(a.before.value,a.after.value)}\nattempt=$a\nretained=$f\nretainedSha256=${sha302(raw!!)}\nencodedSize=${encoded?.size}\nencodedSha256=${encoded?.let(::sha302)}\nencodeCalls=$calls\nvisual_qualified=false\n".toByteArray(Charsets.UTF_8)
                require(copied["retained-rgba.bin"]?.contentEquals(raw!!)==true &&
                    copied["encoded-attempt.bin"]?.contentEquals(png)==true &&
                    copied["receipt-attempt.bin"]?.contentEquals(wire)==true &&
                    copied["observations.txt"]?.contentEquals(note("not completed",null,0))==true &&
                    copied["outcome.txt"]?.contentEquals(note("ready for receipt check",png,1))==true) { "missing or changed producer sidecar" }
            }
            write302(dir.resolve("SHA256SUMS.txt"),(manifest.joinToString("\n")+"\n").toByteArray()); syncDir302(dir)
        } catch(e:Exception) { fault="handoff failure: ${e.javaClass.simpleName}: ${e.message}" }
          catch(e:AssertionError) { fault="handoff assertion: ${e.javaClass.simpleName}" }
        val canSubmit=fault==null && result.eligibleForReceiptCheck
        val diagnostic=if(canSubmit) null else ("CP302 ${fault ?: result.reason}\n".toByteArray()+(sub.diagnostic ?: byteArrayOf()))
        // Consume the independently expected ticket, not one selected by received evidence.
        // A transfer failure suppresses eligible wire; preserve any submitted image and diagnostic.
        val persistent=PersistentReceiptGate(pin,authorityArchive).verify(expected.shot,domain,nowNs,
            if(canSubmit) sub.receipts else emptyList(),sub.images,diagnostic)
        var accepted=canSubmit && persistent.accepted
        var reason=fault ?: persistent.reason
        try {
            if(dir!=null) {
                write302(dir.resolve("verdict.txt"),"accepted=$accepted\nreason=$reason\nclaim=${persistent.claim.status}\nauthorityArchive=${persistent.archive}\nvisual_qualified=false\n".toByteArray()); syncDir302(dir)
            }
        } catch(e:Exception) { accepted=false; reason="handoff verdict archive failure: ${e.javaClass.simpleName}" }
        return HandoffVerdict(accepted,reason,dir,persistent,result)
    }
}
