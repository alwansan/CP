package com.alwansan.cinemana.composelab

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import javax.imageio.ImageIO

fun main() {
    val root=Files.createTempDirectory("cp301-checks-").toRealPath()
    val ticket=ShotTicket("a".repeat(32),"b".repeat(32),100)
    val app=ObservedWindow(7,0,7,CompactWindowSample(CP298_TARGET,1,2,true,true,0,0,640,1160))
    val s=CaptureSnapshot(listOf(DisplayIdentity(0,1,0,640,1160,2)),listOf(0),listOf(app))
    val data=ByteArray(640*1160*4) { i -> ((i*13 xor (i/256)) and 255).toByte() }
    fun frame(b:ByteArray=data,id:Int?=0,w:Int=640,h:Int=1160)=CapturedFrame(FrozenRgba(b),id,CaptureScope.FULL_DISPLAY,w,h)
    val original=frame(); val goodPng=ByteArrayOutputStream().also { encodeFrozenPng(original,it) }.toByteArray()
    val changed=data.copyOf().also { it[it.size-3]=(it[it.size-3].toInt() xor 1).toByte() }
    val swappedPng=ByteArrayOutputStream().also { encodeFrozenPng(frame(changed),it) }.toByteArray()
    var n=0
    fun case(name:String,block:()->Unit) { block(); n++; println("PASS $name") }
    fun run(f:CapturedFrame<FrozenRgba>?=original,before:CaptureSnapshot?=s,after:CaptureSnapshot?=s,
        archive:Path=root,enc:(CapturedFrame<FrozenRgba>,OutputStream)->Unit=::encodeFrozenPng,
        failAt:String?=null,gate:RetainedCaptureOnce=RetainedCaptureOnce(ticket,archive)):RetainedResult {
        val ticks=(101L..106L).iterator(); var count=0; val order=mutableListOf<String>()
        val r=gate.run({ticks.nextLong()},{
            val phase=if(count++==0) "before" else "after"; order.add(phase)
            if(failAt==phase) throw IllegalStateException(phase)
            if(phase=="before") before else after
        },{order.add("capture"); if(failAt=="capture") throw IllegalStateException("capture"); f},
        {v,out -> order.add("encode"); check(v===f); enc(v,out)})
        check(order==if(r.encodeCalls==1) listOf("before","capture","after","encode") else listOf("before","capture","after"))
        check(!r.visualQualified && r.encodeCalls in 0..1)
        r.archive?.let { p ->
            r.retained?.let { check(Files.readAllBytes(p.resolve("retained-rgba.bin")).contentEquals(it.payload.copyBytes())) }
            if(Files.exists(p.resolve("encoded-attempt.bin"))) check(Files.readAllBytes(p.resolve("encoded-attempt.bin")).contentEquals(r.rawEncodedBytes()))
            check(Files.readString(p.resolve("observations.txt")).contains("visual_qualified=false"))
        }
        return r
    }
    fun rejected(r:RetainedResult,calls:Int) {
        check(!r.eligibleForReceiptCheck && r.encodeCalls==calls && !r.visualQualified)
        val sub=r.submission(); check(sub.receipts.isEmpty() && sub.diagnostic!=null)
        check(String(sub.diagnostic).contains("reason=${r.reason}"))
        check(sub.images.size==if(r.rawEncodedBytes()==null) 0 else 1)
        val v=ReceiptGate(listOf(ticket),root).verify(ticket.shot,110,sub.receipts,sub.images,sub.diagnostic)
        check(!v.accepted && !v.visualQualified)
    }
    case("same object encoded only after both observations, original CP299 accepts") {
        val r=run(); check(r.eligibleForReceiptCheck && r.encodeCalls==1 && r.retained===original)
        val sub=r.submission(); val receipt=decodeReceipt(sub.receipts.single()); val png=sub.images.single()
        check(receipt.ticket==ticket && receipt.attempt.before.value==s && receipt.attempt.after.value==s)
        check(receipt.attempt.frame.value!!.displayId==original.displayId)
        check(receipt.attempt.frame.value.payload.sha256==MessageDigest.getInstance("SHA-256").digest(png).joinToString(""){"%02x".format(it.toInt() and 255)})
        check(png.contentEquals(goodPng) && receipt.attempt.frame.endNs==104L && receipt.attempt.after.endNs==106L)
        check(Files.readAllBytes(r.archive!!.resolve("receipt-attempt.bin")).contentEquals(sub.receipts.single()))
        val v=ReceiptGate(listOf(ticket),root).verify(ticket.shot,110,sub.receipts,sub.images,sub.diagnostic)
        check(v.accepted && !v.visualQualified)
        // An independent standard JDK PNG decoder confirms real PNG pixel data including alpha.
        val decoded=ImageIO.read(ByteArrayInputStream(png)); check(decoded.width==640 && decoded.height==1160)
        for(y in 0 until 1160) for(x in 0 until 640) {
            val i=(y*640+x)*4; val expected=((data[i+3].toInt() and 255) shl 24) or
                ((data[i].toInt() and 255) shl 16) or ((data[i+1].toInt() and 255) shl 8) or (data[i+2].toInt() and 255)
            check(decoded.getRGB(x,y)==expected)
        }
    }
    case("producer buffer mutated during after observation cannot change retained frame") {
        val mutable=data.copyOf(); val ticks=(101L..106L).iterator(); var obs=0
        val r=RetainedCaptureOnce(ticket,root).run({ticks.nextLong()},{if(obs++==1) mutable.fill(0);s},{frame(mutable)})
        check(r.eligibleForReceiptCheck && r.retained!!.payload.copyBytes().contentEquals(data))
        check(r.rawEncodedBytes()!!.contentEquals(goodPng))
    }
    case("encoder accessor mutation cannot change retained frame") {
        val r=run(enc={f,o-> f.payload.copyBytes().fill(0); encodeFrozenPng(f,o)})
        check(r.eligibleForReceiptCheck && r.rawEncodedBytes()!!.contentEquals(goodPng))
    }
    case("returned output and receipt copies cannot mutate subsequent submission") {
        val r=run(); val a=r.submission(); a.receipts.single().fill(0); a.images.single().fill(0); r.rawEncodedBytes()!!.fill(0)
        val b=r.submission(); check(b.images.single().contentEquals(goodPng)); check(decodeReceipt(b.receipts.single()).ticket==ticket)
    }
    case("different frame valid PNG rejected even with same geometry") { rejected(run(enc={_,o->o.write(swappedPng)}),1) }
    case("non-PNG bytes retained and rejected") { val r=run(enc={_,o->o.write(byteArrayOf(1,2,3))}); rejected(r,1); check(r.rawEncodedBytes()!!.contentEquals(byteArrayOf(1,2,3))) }
    case("truncated PNG rejected and retained") { val b=goodPng.copyOf(goodPng.size-1); val r=run(enc={_,o->o.write(b)}); rejected(r,1); check(r.rawEncodedBytes()!!.contentEquals(b)) }
    case("PNG with trailing bytes rejected") { rejected(run(enc={_,o->o.write(goodPng+byteArrayOf(1))}),1) }
    case("PNG CRC corruption rejected") { val b=goodPng.copyOf(); b[32]=(b[32].toInt() xor 1).toByte(); rejected(run(enc={_,o->o.write(b)}),1) }
    case("empty output rejected") { rejected(run(enc={_,_->}),1) }
    case("partial stream on encoder exception retained without retry") {
        val r=run(enc={_,o->o.write(goodPng,0,17); throw IOExceptionFixture()}); rejected(r,1); check(r.rawEncodedBytes()!!.contentEquals(goodPng.copyOf(17)))
    }
    case("encoder assertion after valid bytes rejects without retry") { val r=run(enc={_,o->o.write(goodPng); throw AssertionError("fixture")}); rejected(r,1); check(r.rawEncodedBytes()!!.contentEquals(goodPng)) }
    case("bounded output retains prefix and rejects oversized stream") {
        val r=run(enc={_,o->o.write(ByteArray(4*1024*1024+1){42})}); rejected(r,1); check(r.rawEncodedBytes()!!.size==4*1024*1024 && r.rawEncodedBytes()!!.all{it==42.toByte()})
    }
    case("failed after observation retains raw frame and never encodes") { val r=run(failAt="after"); rejected(r,0); check(r.retained===original && r.attempt!!.after.error!=null) }
    case("missing before still captures and observes after but never encodes") { val r=run(before=null); rejected(r,0); check(r.retained===original && r.attempt!!.after.value==s) }
    case("capture exception preserves observations and no encoding") { val r=run(failAt="capture"); rejected(r,0); check(r.retained==null && r.attempt!!.before.value==s && r.attempt.after.value==s) }
    case("missing capture preserves observations and no encoding") { val r=run(f=null); rejected(r,0); check(r.retained==null && r.attempt!!.after.value==s) }
    case("focus identity change rejects before encoding") { rejected(run(after=s.copy(windows=listOf(app.copy(id=8,rootWindowId=8)))),0) }
    case("unknown display target not inferred from pixels") { rejected(run(f=frame(id=null)),0) }
    case("wrong frame dimensions rejected without encoding") { rejected(run(f=frame(w=639)),0) }
    case("invalid packed bytes retained without encoding") { val r=run(f=frame(b=byteArrayOf(1,2,3))); rejected(r,0); check(r.retained!!.payload.copyBytes().contentEquals(byteArrayOf(1,2,3))) }
    case("broken clock after capture retains frame and available observations") {
        var calls=0; var observed=0
        val r=RetainedCaptureOnce(ticket,root).run({if(calls++==3) error("clock") else 101L+calls},{observed++;s},{original})
        rejected(r,0); check(r.retained===original && r.attempt==null && observed==1); check(String(r.submission().diagnostic!!).contains("observations=[CaptureSnapshot"))
    }
    case("missing archive root fails closed and retains in-memory original") { val r=run(archive=root.resolve("absent")); rejected(r,0); check(r.archive==null && r.retained===original) }
    case("success cannot recapture with same one-shot object") { val g=RetainedCaptureOnce(ticket,root); check(run(gate=g).eligibleForReceiptCheck); check(runCatching { run(gate=g) }.isFailure) }
    case("failed encoder cannot recapture with same one-shot object") { val g=RetainedCaptureOnce(ticket,root); rejected(run(gate=g,enc={_,_->error("fixture")}),1); check(runCatching { run(gate=g) }.isFailure) }
    case("receipt serialization failure retains post-bracket encoded output") {
        // Oversized owner of a nonfocused same-app window survives original policy but exceeds writeUTF.
        val huge=ObservedWindow(8,0,8,CompactWindowSample("x".repeat(70000),3,-1,false,false,0,0,1,1))
        val r=run(before=s.copy(windows=listOf(app,huge)),after=s.copy(windows=listOf(app,huge)))
        rejected(r,1); check(r.rawEncodedBytes()!!.contentEquals(goodPng)); check(r.attempt!!.identityChecksPassed)
        check(String(r.submission().diagnostic!!).contains("x".repeat(70000)))
    }
    case("final archive collision blocks eligible receipt and does not overwrite") {
        val isolated=Files.createDirectory(root.resolve("collision")); val r=run(archive=isolated,enc={f,o->
            val p=Files.list(isolated).use{it.findFirst().get()}; Files.writeString(p.resolve("outcome.txt"),"fixture sentinel"); encodeFrozenPng(f,o)
        }); rejected(r,1); check(r.rawEncodedBytes()!!.contentEquals(goodPng)); check(Files.readString(r.archive!!.resolve("outcome.txt"))=="fixture sentinel")
    }
    case("archive diagnostics bind retained and encoded byte hashes") {
        fun sha(b:ByteArray)=MessageDigest.getInstance("SHA-256").digest(b).joinToString(""){"%02x".format(it.toInt() and 255)}
        val r=run(); val text=Files.readString(r.archive!!.resolve("outcome.txt"))
        check(text.contains("retainedSha256=${sha(data)}"))
        check(text.contains("encodedSha256=${sha(goodPng)}"))
        val failed=run(enc={_,o->o.write(byteArrayOf(1,2,3));error("fixture")})
        rejected(failed,1)
        val failText=Files.readString(failed.archive!!.resolve("outcome.txt"))
        check(failText.contains("retainedSha256=${sha(data)}") && failText.contains("encodedSha256=${sha(byteArrayOf(1,2,3))}"))
    }
    case("reentrant call during encode cannot recapture") {
        val g=RetainedCaptureOnce(ticket,root); var reentered=false
        val r=run(gate=g,enc={f,o->
            check(runCatching { g.run({error("unexpected clock")},{reentered=true;s},{reentered=true;original}) }.isFailure)
            encodeFrozenPng(f,o)
        }); check(r.eligibleForReceiptCheck && !reentered && r.encodeCalls==1)
    }
    println("CP_301_RETAINED_FRAME_PASS cases=$n synthetic=true android_runtime=false visual_qualified=false")
}
private class IOExceptionFixture:RuntimeException("encoder fixture")
