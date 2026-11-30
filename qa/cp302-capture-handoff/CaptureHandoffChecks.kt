package com.alwansan.cinemana.composelab

import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest

fun main() {
    val root=Files.createTempDirectory("cp302-checks-").toRealPath()
    val domain="c".repeat(32); val t=ShotTicket("a".repeat(32),"b".repeat(32),100)
    val t2=t.copy(shot="d".repeat(32))
    val app=ObservedWindow(7,0,7,CompactWindowSample(CP298_TARGET,1,2,true,true,0,0,640,1160))
    val snapshot=CaptureSnapshot(listOf(DisplayIdentity(0,1,0,640,1160,2)),listOf(0),listOf(app))
    val pixels=ByteArray(640*1160*4){(it xor (it/256)).toByte()}
    val frame=CapturedFrame(FrozenRgba(pixels),0,CaptureScope.FULL_DISPLAY,640,1160)
    var count=0
    class Fixture {
        val dir=Files.createTempDirectory(root,"fixture-")
        val source=Files.createDirectory(dir.resolve("source")); val transfer=Files.createDirectory(dir.resolve("transfer")); val authority=Files.createDirectory(dir.resolve("authority"))
        val pin=LedgerPin(dir.resolve("ledger"),domain,listOf(t,t2)).also{SessionJournal.initializeNew(it)}
        fun capture(ticket:ShotTicket=t,after:CaptureSnapshot?=snapshot,enc:(CapturedFrame<FrozenRgba>,OutputStream)->Unit=::encodeFrozenPng):RetainedResult {
            val ticks=(101L..106L).iterator(); var i=0
            return RetainedCaptureOnce(ticket,source).run({ticks.nextLong()},{if(i++==0)snapshot else after},{frame},enc)
        }
        fun gate(ticket:ShotTicket=t,tr:Path=transfer,auth:Path=authority)=CaptureHandoff(pin,ticket,source,tr,auth)
        fun spent(ticket:ShotTicket=t) { check(SessionJournal(pin).claim(ticket.shot,domain).status==ClaimStatus.SPENT) }
    }
    fun case(name:String,fn:(Fixture)->Unit){fn(Fixture());count++;println("PASS $name")}
    fun rejected(v:HandoffVerdict,claim:ClaimStatus=ClaimStatus.CLAIMED) {check(!v.accepted && !v.visualQualified && v.persistent.claim.status==claim); check(!v.persistent.accepted)}
    case("complete CP301 to CP300 chain and matching raw sidecars") { f ->
        val r=f.capture(); val v=f.gate().submit(r,domain,110); check(v.accepted && !v.visualQualified && v.persistent.accepted && v.persistent.cp299!!.accepted)
        val dir=v.archive!!; val original=r.archive!!
        for(name in listOf("retained-rgba.bin","observations.txt","encoded-attempt.bin","receipt-attempt.bin","outcome.txt")) check(Files.readAllBytes(dir.resolve("source-$name")).contentEquals(Files.readAllBytes(original.resolve(name))))
        check(Files.readAllBytes(dir.resolve("memory-rgba.bin")).contentEquals(pixels))
        val sub=r.submission(); check(Files.readAllBytes(v.persistent.archive!!.resolve("receipt-0.bin")).contentEquals(sub.receipts.single()))
        check(Files.readAllBytes(v.persistent.archive.resolve("image-0.bin")).contentEquals(sub.images.single()))
        for(line in Files.readAllLines(dir.resolve("SHA256SUMS.txt"))) { val (hash,size,name)=line.split(" "); val b=Files.readAllBytes(dir.resolve(name)); check(b.size==size.toInt() && MessageDigest.getInstance("SHA-256").digest(b).joinToString(""){"%02x".format(it.toInt() and 255)}==hash) }
        f.spent()
    }
    case("new handoff object replay rejected by persistent gate") { f->val r=f.capture();check(f.gate().submit(r,domain,110).accepted);rejected(f.gate().submit(r,domain,110),ClaimStatus.SPENT) }
    case("same handoff instance cannot resubmit") { f->val r=f.capture();val g=f.gate();check(g.submit(r,domain,110).accepted);check(runCatching{g.submit(r,domain,110)}.isFailure) }
    case("distinct registered ticket can independently complete") { f->check(f.gate().submit(f.capture(),domain,110).accepted);check(f.gate(t2).submit(f.capture(t2),domain,110).accepted);f.spent(t2) }
    case("failed encoder consumes ticket and preserves partial bytes") { f->val r=f.capture(enc={_,o->o.write(byteArrayOf(1,2,3));error("fixture")});val v=f.gate().submit(r,domain,110);rejected(v);check(v.persistent.rawReceipts.isEmpty());check(v.persistent.rawImages.single().contentEquals(byteArrayOf(1,2,3)));check(Files.readAllBytes(v.archive!!.resolve("memory-rgba.bin")).contentEquals(pixels));f.spent() }
    case("failed after observation consumes without eligible receipt") { f->val r=f.capture(after=null);val v=f.gate().submit(r,domain,110);rejected(v);check(v.persistent.rawImages.isEmpty() && v.persistent.rawDiagnostic!=null);f.spent() }
    case("wrong ticket result consumes expected not foreign ticket") { f->val r=f.capture(t2);val v=f.gate().submit(r,domain,110);rejected(v);check(v.reason.contains("wrong ticket context"));f.spent();check(SessionJournal(f.pin).claim(t2.shot,domain).status==ClaimStatus.CLAIMED) }
    case("missing producer raw sidecar suppresses receipt") { f->val r=f.capture();Files.delete(r.archive!!.resolve("retained-rgba.bin"));val v=f.gate().submit(r,domain,110);rejected(v);check(v.persistent.rawReceipts.isEmpty() && Files.readAllBytes(v.archive!!.resolve("memory-rgba.bin")).contentEquals(pixels));f.spent() }
    case("changed original sidecar copied verbatim and rejected") { f->val r=f.capture();val p=r.archive!!.resolve("encoded-attempt.bin");val bad=byteArrayOf(7);Files.write(p,bad);val v=f.gate().submit(r,domain,110);rejected(v);check(Files.readAllBytes(p).contentEquals(bad));check(Files.readAllBytes(v.archive!!.resolve("source-encoded-attempt.bin")).contentEquals(bad));f.spent() }
    case("missing outcome rejects even intact receipt and PNG") { f->val r=f.capture();Files.delete(r.archive!!.resolve("outcome.txt"));rejected(f.gate().submit(r,domain,110));f.spent() }
    case("changed observation notes rejected and retained verbatim") { f->val r=f.capture();val p=r.archive!!.resolve("observations.txt");val bad="foreign notes".toByteArray();Files.write(p,bad);val v=f.gate().submit(r,domain,110);rejected(v);check(Files.readAllBytes(v.archive!!.resolve("source-observations.txt")).contentEquals(bad));f.spent() }
    case("changed outcome notes rejected despite matching image") { f->val r=f.capture();Files.writeString(r.archive!!.resolve("outcome.txt"),"foreign outcome");rejected(f.gate().submit(r,domain,110));f.spent() }
    case("symlink sidecar rejected without following") { f->val r=f.capture();val p=r.archive!!.resolve("observations.txt");Files.delete(p);Files.createSymbolicLink(p,r.archive.resolve("outcome.txt"));rejected(f.gate().submit(r,domain,110));check(Files.isSymbolicLink(p));f.spent() }
    case("transfer root failure still consumes and retains original object") { f->val r=f.capture();val v=f.gate(tr=f.dir.resolve("absent")).submit(r,domain,110);rejected(v);check(v.archive==null && v.original===r && v.persistent.rawImages.single().contentEquals(r.rawEncodedBytes()));f.spent() }
    case("authority archive failure does not promote inner evidence") { f->val r=f.capture();val v=f.gate(auth=f.dir.resolve("absent")).submit(r,domain,110);rejected(v);check(v.archive!=null && v.persistent.archive==null && v.persistent.cp299==null);f.spent() }
    case("stale receipt rejected by CP300 original age policy") { f->val v=f.gate().submit(f.capture(),domain,t.issuedNs+RECEIPT_MAX_AGE_NS+1);rejected(v);check(v.persistent.reason=="stale or future receipt");f.spent() }
    case("wrong independent clock domain rejects and requires quarantine") { f->val v=f.gate().submit(f.capture(),"e".repeat(32),110);rejected(v,ClaimStatus.WRONG_CLOCK);check(v.persistent.claim.quarantineRequired && v.persistent.cp299==null) }
    case("missing authority journal rejects without reinit") { f->val p=f.pin.directory.resolve("mirror.bin");Files.delete(p);val v=f.gate().submit(f.capture(),domain,110);rejected(v,ClaimStatus.UNAVAILABLE);check(!Files.exists(p) && v.persistent.claim.quarantineRequired) }
    println("CP_302_HANDOFF_PASS cases=$count synthetic=true android_runtime=false visual_qualified=false")
}
