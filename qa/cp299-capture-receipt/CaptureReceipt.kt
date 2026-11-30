package com.alwansan.cinemana.composelab

import java.io.*
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.security.MessageDigest

// CP299: pure JVM wire format, not authentication or an Android capture adapter.
internal const val RECEIPT_MAX_AGE_NS = 30_000_000_000L
private const val MAGIC = 0x43503239
private const val MAX_WIRE = 1_048_576
internal data class ShotTicket(val session:String, val shot:String, val issuedNs:Long) {
    init {
        require(session.matches(Regex("[a-f0-9]{32}")) && shot.matches(Regex("[a-f0-9]{32}")))
        require(issuedNs>=0)
    }
}
internal data class ImageBinding(val bytes:Int, val sha256:String)
private fun binding(b:ByteArray)=ImageBinding(b.size,MessageDigest.getInstance("SHA-256")
    .digest(b).joinToString("") { "%02x".format(it.toInt() and 255) })
internal data class CaptureReceipt(val ticket:ShotTicket, val attempt:CaptureAttempt<ImageBinding>)

// Fixed order/version, length-delimited text, explicit presence tags, no maps or Java deserialization.
private fun DataOutputStream.flag(v:Boolean)=writeByte(if(v) 1 else 0)
private fun DataInputStream.flag():Boolean=when(readUnsignedByte()) {0->false;1->true;else->error("invalid flag")}
private fun <T:Any> DataOutputStream.opt(v:T?, emit:DataOutputStream.(T)->Unit) { flag(v!=null); if(v!=null) emit(v) }
private fun <T:Any> DataInputStream.opt(read:DataInputStream.()->T):T?=if(flag()) read(this) else null
private fun <T> DataOutputStream.items(v:List<T>, emit:DataOutputStream.(T)->Unit) { writeInt(v.size); v.forEach { emit(it) } }
private fun <T> DataInputStream.items(read:DataInputStream.()->T):List<T> { val n=readInt(); require(n in 0..4096); return List(n) { read(this) } }
private fun DataOutputStream.snapshot(s:CaptureSnapshot) {
    items(s.displays) { d -> listOf(d.id,d.modeId,d.rotation,d.logicalWidth,d.logicalHeight,d.state).forEach(::writeInt) }
    items(s.windowDisplayIds) { writeInt(it) }
    items(s.windows) { w ->
        writeInt(w.id); writeInt(w.displayId); opt(w.rootWindowId) { writeInt(it) }
        val a=w.sample; opt(a.owner) { writeUTF(it) }; writeInt(a.type); writeInt(a.layer)
        flag(a.active); flag(a.focused); listOf(a.left,a.top,a.right,a.bottom).forEach(::writeInt)
    }
}
private fun DataInputStream.snapshot()=CaptureSnapshot(
    items { DisplayIdentity(readInt(),readInt(),readInt(),readInt(),readInt(),readInt()) },
    items { readInt() },items {
        ObservedWindow(readInt(),readInt(),opt { readInt() },CompactWindowSample(opt { readUTF() },
            readInt(),readInt(),flag(),flag(),readInt(),readInt(),readInt(),readInt()))
    })
private fun <T:Any> DataOutputStream.step(s:CaptureStep<T>, emit:DataOutputStream.(T)->Unit) {
    writeLong(s.startNs); writeLong(s.endNs); opt(s.error) { writeUTF(it) }; opt(s.value,emit)
}
private fun <T:Any> DataInputStream.step(read:DataInputStream.()->T):CaptureStep<T> {
    val start=readLong(); val end=readLong(); val error=opt { readUTF() }
    return CaptureStep(start,end,opt(read),error)
}
internal fun encodeReceipt(r:CaptureReceipt):ByteArray {
    val out=ByteArrayOutputStream()
    DataOutputStream(out).use { d -> with(d) {
        writeInt(MAGIC); writeInt(1); writeUTF(r.ticket.session); writeUTF(r.ticket.shot); writeLong(r.ticket.issuedNs)
        val a=r.attempt; step(a.before) { snapshot(it) }
        step(a.frame) { f -> opt(f.displayId) { writeInt(it) }; writeUTF(f.scope.name)
            writeInt(f.width); writeInt(f.height); writeInt(f.payload.bytes); writeUTF(f.payload.sha256) }
        step(a.after) { snapshot(it) }; items(a.problems) { writeUTF(it) }
    } }
    return out.toByteArray()
}
internal fun decodeReceipt(raw:ByteArray):CaptureReceipt {
    require(raw.size in 1..MAX_WIRE)
    val r=DataInputStream(ByteArrayInputStream(raw)).use { d -> with(d) {
        require(readInt()==MAGIC && readInt()==1)
        val ticket=ShotTicket(readUTF(),readUTF(),readLong())
        val before=step { snapshot() }
        val frame=step { val id=opt { readInt() }; val scope=CaptureScope.valueOf(readUTF())
            val w=readInt(); val h=readInt(); val n=readInt(); val hash=readUTF()
            require(n>=0 && hash.matches(Regex("[0-9a-f]{64}")))
            CapturedFrame(ImageBinding(n,hash),id,scope,w,h) }
        val after=step { snapshot() }; val problems=items { readUTF() }
        require(read()==-1); CaptureReceipt(ticket,CaptureAttempt(before,frame,after,problems))
    } }
    require(encodeReceipt(r).contentEquals(raw)) // rejects noncanonical encodings
    return r
}
internal data class IssuedCapture(val attempt:CaptureAttempt<ByteArray>, val receipt:ByteArray?,
    val serializationError:String?)
internal fun captureReceipt(ticket:ShotTicket, clock:()->Long, observe:()->CaptureSnapshot?,
    screenshot:()->CapturedFrame<ByteArray>?):IssuedCapture {
    val a=bracketCapture(clock,observe) { screenshot()?.let { it.copy(payload=it.payload.copyOf()) } }
    val f=a.frame.value?.let { CapturedFrame(binding(it.payload),it.displayId,it.scope,it.width,it.height) }
    return try {
        val raw=encodeReceipt(CaptureReceipt(ticket,CaptureAttempt(a.before,
            CaptureStep(a.frame.startNs,a.frame.endNs,f,a.frame.error),a.after,a.problems)))
        IssuedCapture(a,raw,null)
    } catch(e:Exception) { IssuedCapture(a,null,e.javaClass.simpleName) }
}

internal data class ReceiptVerdict(val accepted:Boolean,val reason:String,val archive:Path?,
    val rawReceipts:List<ByteArray>,val rawImages:List<ByteArray>,val rawDiagnostic:ByteArray?) { val visualQualified get()=false }
/** Trusted session registers independent tickets; consumes even failed submissions, no retry substitution.
 * Same monotonic clock domain throughout; in-memory ledger, not restart durable. Owned archive parent. */
internal class ReceiptGate(tickets:List<ShotTicket>, private val archiveRoot:Path) {
    private val expected=tickets.associateBy { it.shot }
    private val spent=mutableSetOf<String>()
    init { require(tickets.isNotEmpty() && expected.size==tickets.size && tickets.map { it.session }.distinct().size==1) }
    fun verifyIssued(shot:String,nowNs:Long,issued:IssuedCapture):ReceiptVerdict {
        // Full structured observations are normally in the wire. If encoding failed,
        // retain their diagnostic representation and the original attempt in IssuedCapture.
        val diagnostic=issued.serializationError?.let {
            val a=issued.attempt
            "serialization=$it\nbefore=${a.before}\nframe=${a.frame}\nafter=${a.after}\nproblems=${a.problems}\n".toByteArray(Charsets.UTF_8)
        }
        return verify(shot,nowNs,listOfNotNull(issued.receipt),listOfNotNull(issued.attempt.frame.value?.payload),diagnostic)
    }
    @Synchronized fun verify(shot:String,nowNs:Long,receipts:List<ByteArray>,images:List<ByteArray>,
        diagnostic:ByteArray?=null):ReceiptVerdict {
        val rr=receipts.map { it.copyOf() }; val ii=images.map { it.copyOf() }; val dd=diagnostic?.copyOf()
        var dir:Path?=null
        val t=expected[shot]; val fresh=t!=null && spent.add(shot)
        fun finish(reason:String):ReceiptVerdict=ReceiptVerdict(reason=="accepted",reason,dir,rr,ii,dd)
        try {
            dir=Files.createTempDirectory(archiveRoot,"cp299-")
            rr.forEachIndexed { i,b -> Files.write(dir!!.resolve("receipt-$i.bin"),b,CREATE_NEW) }
            ii.forEachIndexed { i,b -> Files.write(dir!!.resolve("image-$i.bin"),b,CREATE_NEW) }
            dd?.let { Files.write(dir!!.resolve("raw-diagnostic.bin"),it,CREATE_NEW) }
            Files.writeString(dir!!.resolve("expected.txt"),"ticket=$t\nnowNs=$nowNs\nfresh=$fresh\n",CREATE_NEW)
        } catch(e:Exception) { return finish("archive failure: ${e.javaClass.simpleName}") }
        fun decide():String {
            if(t==null || !fresh) return "unknown or spent shot"
            if(rr.size!=1 || ii.size!=1) return "missing or duplicate receipt/image"
            if(dd!=null) return "serialization diagnostic present"
            val r=try { decodeReceipt(rr.single()) } catch(e:Exception) { return "invalid receipt" }
            if(r.ticket!=t) return "ticket mismatch"
            val a=r.attempt; val f=a.frame.value ?: return "missing frame"
            if(nowNs<t.issuedNs || nowNs-t.issuedNs>RECEIPT_MAX_AGE_NS || a.before.startNs<t.issuedNs ||
                a.after.endNs>nowNs) return "stale or future receipt"
            if(ii.single().isEmpty() || f.payload!=binding(ii.single())) return "image binding mismatch"
            if(a.problems.isNotEmpty() || listOf(a.before,a.frame,a.after).any { it.error!=null || it.value==null })
                return "failed capture bracket"
            // Re-evaluate the pinned original policy from recorded values, never infer IDs from bytes.
            val times=listOf(a.before.startNs,a.before.endNs,a.frame.startNs,a.frame.endNs,a.after.startNs,a.after.endNs).iterator()
            var n=0
            val replay=bracketCapture({times.next()},{if(n++==0) a.before.value else a.after.value},{f})
            if(!replay.identityChecksPassed || replay!=a) return "bracket policy mismatch"
            return "accepted"
        }
        val reason=decide()
        return try {
            Files.writeString(dir!!.resolve("verdict.txt"),"$reason\nvisual_qualified=false\n",CREATE_NEW)
            finish(reason)
        } catch(e:Exception) { finish("archive verdict failure: ${e.javaClass.simpleName}") }
    }
}
