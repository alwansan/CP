package com.alwansan.cinemana.composelab

import java.nio.file.Files

fun main() {
    val root=Files.createTempDirectory("cp299-checks-")
    val t=ShotTicket("a".repeat(32),"b".repeat(32),100)
    val t2=t.copy(shot="c".repeat(32))
    val app=ObservedWindow(7,0,7,CompactWindowSample(CP298_TARGET,1,2,true,true,0,0,640,1160))
    val s=CaptureSnapshot(listOf(DisplayIdentity(0,1,0,640,1160,2)),listOf(0),listOf(app))
    val img=byteArrayOf(1,2,3,4)
    fun issue(ticket:ShotTicket=t, b:ByteArray=img, after:CaptureSnapshot?=s, display:Int?=0,
        start:Long=101, missing:Boolean=false):IssuedCapture {
        val ticks=(start..start+5).iterator(); var n=0
        return captureReceipt(ticket,{ticks.nextLong()},{if(n++==0) s else after},
            {if(missing) null else CapturedFrame(b,display,CaptureScope.FULL_DISPLAY,640,1160)})
    }
    val good=issue(); val wire=good.receipt!!; val r=decodeReceipt(wire)
    check(encodeReceipt(r).contentEquals(wire)); check(r.attempt.frame.value!!.payload.sha256=="9f64a747e1b97f131fabb6b447296c9b6f0201e79fb3c5356e6c77e89b6a806a")
    var count=0
    fun verify(name:String, receipts:List<ByteArray> = listOf(wire), images:List<ByteArray> = listOf(img),
        reason:String="accepted", now:Long=110, shot:String=t.shot, gate:ReceiptGate=ReceiptGate(listOf(t,t2),root)) {
        val v=gate.verify(shot,now,receipts,images)
        check(v.reason==reason && v.accepted==(reason=="accepted") && !v.visualQualified) { "$name: ${v.reason}" }
        if(v.archive!=null && !reason.startsWith("archive failure")) {
            receipts.forEachIndexed { i,b -> check(Files.readAllBytes(v.archive.resolve("receipt-$i.bin")).contentEquals(b)) }
            images.forEachIndexed { i,b -> check(Files.readAllBytes(v.archive.resolve("image-$i.bin")).contentEquals(b)) }
            check(Files.readString(v.archive.resolve("verdict.txt")).contains("visual_qualified=false"))
        }
        check(v.rawReceipts.size==receipts.size && v.rawImages.size==images.size)
        count++; println("PASS $name")
    }
    verify("canonical round trip and known SHA256")
    verify("missing receipt",emptyList(),reason="missing or duplicate receipt/image")
    verify("missing image",images=emptyList(),reason="missing or duplicate receipt/image")
    verify("duplicate receipt",listOf(wire,wire),reason="missing or duplicate receipt/image")
    verify("duplicate image",images=listOf(img,img),reason="missing or duplicate receipt/image")
    verify("old session",listOf(issue(t.copy(session="d".repeat(32))).receipt!!),reason="ticket mismatch")
    verify("wrong shot",listOf(issue(t2).receipt!!),reason="ticket mismatch")
    verify("old ticket",listOf(issue(t.copy(issuedNs=99)).receipt!!),reason="ticket mismatch")
    verify("expired",reason="stale or future receipt",now=t.issuedNs+RECEIPT_MAX_AGE_NS+1)
    verify("future",reason="stale or future receipt",now=104)
    verify("pre-ticket capture",listOf(issue(start=99).receipt!!),reason="stale or future receipt")
    verify("changed same-size image",images=listOf(byteArrayOf(1,2,3,5)),reason="image binding mismatch")
    verify("swapped capture image",images=listOf(issue(t2,byteArrayOf(5,6,7,8)).attempt.frame.value!!.payload),reason="image binding mismatch")
    verify("truncated image",images=listOf(img.copyOf(3)),reason="image binding mismatch")
    verify("empty image",listOf(issue(b=byteArrayOf()).receipt!!),listOf(byteArrayOf()),"image binding mismatch")
    verify("truncated wire",listOf(wire.copyOf(wire.size-1)),reason="invalid receipt")
    verify("trailing wire",listOf(wire+0.toByte()),reason="invalid receipt")
    verify("wrong version",listOf(wire.copyOf().also { it[7]=2 }),reason="invalid receipt")
    val f=r.attempt.frame.value
    fun changed(b:ImageBinding)=encodeReceipt(r.copy(attempt=r.attempt.copy(frame=r.attempt.frame.copy(value=f.copy(payload=b)))))
    verify("wrong digest",listOf(changed(f.payload.copy(sha256="0".repeat(64)))),reason="image binding mismatch")
    verify("wrong length",listOf(changed(f.payload.copy(bytes=5))),reason="image binding mismatch")
    verify("bad digest syntax",listOf(changed(f.payload.copy(sha256="Z".repeat(64)))),reason="invalid receipt")
    val failed=issue(after=s.copy(windows=listOf(app.copy(id=8,rootWindowId=8))))
    verify("failed bracket retains image and both snapshots",listOf(failed.receipt!!),reason="failed capture bracket")
    val failedRecord=decodeReceipt(failed.receipt)
    check(failedRecord.attempt.before.value==s && failedRecord.attempt.after.value!!.windows.single().id==8)
    verify("forged success flag still fails original policy",listOf(encodeReceipt(failedRecord.copy(attempt=failedRecord.attempt.copy(problems=emptyList())))),reason="bracket policy mismatch")
    verify("unknown capture display",listOf(issue(display=null).receipt!!),reason="failed capture bracket")
    val missing=issue(missing=true)
    check(decodeReceipt(missing.receipt!!).attempt.after.value==s)
    verify("missing capture preserves observations",listOf(missing.receipt),emptyList(),"missing or duplicate receipt/image")
    verify("unknown shot",shot="e".repeat(32),reason="unknown or spent shot")
    val g=ReceiptGate(listOf(t,t2),root)
    verify("first use",gate=g); verify("replay same shot",gate=g,reason="unknown or spent shot")
    val g2=ReceiptGate(listOf(t),root)
    verify("failure consumes ticket",emptyList(),reason="missing or duplicate receipt/image",gate=g2)
    verify("no replacement after failure",reason="unknown or spent shot",gate=g2)
    val mutable=img.copyOf(); val frozen=issue(b=mutable); mutable[0]=99
    verify("capture copies mutable bytes",listOf(frozen.receipt!!),listOf(frozen.attempt.frame.value!!.payload))
    verify("archive failure fails closed",reason="archive failure: NoSuchFileException",gate=ReceiptGate(listOf(t),root.resolve("absent")))
    verify("noncanonical presence tag",listOf(wire.copyOf().also { it[100]=2 }),reason="invalid receipt")
    val g3=ReceiptGate(listOf(t,t2),root)
    verify("distinct ticket one",gate=g3)
    verify("distinct ticket two",listOf(issue(t2).receipt!!),shot=t2.shot,gate=g3)
    verify("cross-shot receipt replay",listOf(issue(t2).receipt!!),reason="ticket mismatch")
    val ticks=(101L..106L).iterator(); val bad=CaptureSnapshot(s.displays,s.windowDisplayIds,listOf(app.copy(sample=app.sample.copy(owner="x".repeat(70000)))))
    val unencodable=captureReceipt(t,{ticks.nextLong()},{bad},{CapturedFrame(img,0,CaptureScope.FULL_DISPLAY,640,1160)})
    check(unencodable.receipt==null && unencodable.serializationError!=null && unencodable.attempt.after.value==bad)
    val fallback=ReceiptGate(listOf(t),root).verifyIssued(t.shot,110,unencodable)
    check(!fallback.accepted && fallback.rawDiagnostic!=null && fallback.archive!=null)
    check(Files.readAllBytes(fallback.archive.resolve("raw-diagnostic.bin")).contentEquals(fallback.rawDiagnostic))
    check(Files.readAllBytes(fallback.archive.resolve("image-0.bin")).contentEquals(img))
    check(String(fallback.rawDiagnostic).contains("x".repeat(70000)))
    count++; println("PASS serialization failure retains diagnostic and exact bytes")
    check(runCatching { ReceiptGate(listOf(t,t),root) }.isFailure)
    count++; println("PASS duplicate ticket registration rejected")
    println("CP_299_CAPTURE_RECEIPT_PASS cases=$count synthetic=true android_runtime=false visual_qualified=false")
}
