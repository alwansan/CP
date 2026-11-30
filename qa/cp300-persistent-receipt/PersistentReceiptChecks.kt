package com.alwansan.cinemana.composelab

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.APPEND
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

private val session="a".repeat(32)
private val clock="b".repeat(32)
private val first=ShotTicket(session,"c".repeat(32),100)
private val second=ShotTicket(session,"d".repeat(32),100)
private val img=byteArrayOf(1,2,3,4)
private val app=ObservedWindow(7,0,7,CompactWindowSample(CP298_TARGET,1,2,true,true,0,0,640,1160))
private val snapshot=CaptureSnapshot(listOf(DisplayIdentity(0,1,0,640,1160,2)),listOf(0),listOf(app))
private fun pin(dir:Path)=LedgerPin(dir,clock,listOf(first,second))
private fun issue(t:ShotTicket=first):IssuedCapture {
    val ticks=(101L..106L).iterator()
    return captureReceipt(t,{ticks.nextLong()},{snapshot},{CapturedFrame(img,0,CaptureScope.FULL_DISPLAY,640,1160)})
}
private fun bytes(p:Path)=Files.readAllBytes(p)
private fun sha(b:ByteArray)=MessageDigest.getInstance("SHA-256").digest(b)
private fun entry(prev:ByteArray,id:String):ByteArray {
    val raw=id.toByteArray(Charsets.US_ASCII)
    return raw+sha(prev+raw)
}
private fun assertRaw(v:PersistentVerdict,rr:List<ByteArray>,ii:List<ByteArray>,dd:ByteArray?=null) {
    check(!v.visualQualified && v.rawReceipts.size==rr.size && v.rawImages.size==ii.size)
    rr.forEachIndexed { i,b -> check(v.rawReceipts[i].contentEquals(b)) }
    ii.forEachIndexed { i,b -> check(v.rawImages[i].contentEquals(b)) }
    check((v.rawDiagnostic==null && dd==null) || (dd!=null && v.rawDiagnostic!!.contentEquals(dd)))
    v.archive?.let { dir ->
        rr.forEachIndexed { i,b -> check(bytes(dir.resolve("receipt-$i.bin")).contentEquals(b)) }
        ii.forEachIndexed { i,b -> check(bytes(dir.resolve("image-$i.bin")).contentEquals(b)) }
        dd?.let { check(bytes(dir.resolve("raw-diagnostic.bin")).contentEquals(it)) }
        check(Files.readString(dir.resolve("verdict.txt")).contains("accepted=${v.accepted}\n"))
        check(Files.readString(dir.resolve("verdict.txt")).contains("visual_qualified=false"))
    }
}

fun main(args:Array<String>) {
    if(args.isNotEmpty()) {
        val p=pin(Path.of(args[1])); val shot=args[2]
        when(args[0]) {
            "child-claim" -> println(SessionJournal(p).claim(shot,clock).status.name)
            "child-halt" -> {
                check(SessionJournal(p).claim(shot,clock).status==ClaimStatus.CLAIMED)
                // Actual new JVM, deliberate abrupt termination only of the synthetic child.
                Runtime.getRuntime().halt(0)
            }
            "child-verify" -> {
                val v=PersistentReceiptGate(p,Path.of(args[3])).verifyIssued(shot,clock,110,issue())
                check(v.accepted && !v.visualQualified); println("CHILD_ACCEPTED")
            }
            else -> error("unknown child mode")
        }
        return
    }
    val root=Files.createTempDirectory("cp300-checks-").toRealPath()
    val archive=Files.createDirectory(root.resolve("archive"))
    val wire=issue().receipt!!; val wire2=issue(second).receipt!!
    var n=0; var dirNo=0
    fun case(name:String,action:()->Unit) { action(); n++; println("PASS $name") }
    fun newPin():LedgerPin=pin(root.resolve("ledger-${dirNo++}")).also { SessionJournal.initializeNew(it) }
    fun primary(p:LedgerPin)=p.directory.resolve("primary.bin")
    fun mirror(p:LedgerPin)=p.directory.resolve("mirror.bin")
    fun verify(p:LedgerPin,shot:String=first.shot,rr:List<ByteArray> = listOf(wire),ii:List<ByteArray> = listOf(img),
        domain:String=clock,now:Long=110,reason:String="accepted",status:ClaimStatus=ClaimStatus.CLAIMED,
        diag:ByteArray?=null):PersistentVerdict {
        val v=PersistentReceiptGate(p,archive).verify(shot,domain,now,rr,ii,diag)
        check(v.accepted==(reason=="accepted") && v.reason==reason && v.claim.status==status) { "$reason vs ${v.reason}, ${v.claim}" }
        assertRaw(v,rr,ii,diag); check(v.archive!=null)
        check((v.cp299!=null)==(status==ClaimStatus.CLAIMED))
        return v
    }
    fun child(p:LedgerPin,mode:String,shot:String=first.shot):Process {
        val java=Path.of(System.getProperty("java.home"),"bin","java").toString()
        return ProcessBuilder(java,"-cp",System.getProperty("java.class.path"),
            "com.alwansan.cinemana.composelab.PersistentReceiptChecksKt",mode,p.directory.toString(),shot,archive.toString())
            .redirectErrorStream(true).start()
    }
    fun finishChild(p:Process):String {
        if(!p.waitFor(15,TimeUnit.SECONDS)) { p.destroyForcibly(); error("child timed out") }
        val out=p.inputStream.bufferedReader().readText().trim()
        check(p.exitValue()==0) { "child failed ${p.exitValue()} $out" }; return out
    }
    case("fresh explicit initialization and exact mirrored header") {
        val p=newPin(); check(bytes(primary(p)).contentEquals(p.header()) && bytes(mirror(p)).contentEquals(p.header()))
    }
    case("accepted only after persistent claim; new gate instance rejects replay") {
        val p=newPin(); val v=verify(p)
        check(v.cp299!!.accepted && bytes(primary(p)).size==p.header().size+64)
        check(bytes(primary(p)).contentEquals(bytes(mirror(p))))
        verify(p,reason="ledger: SPENT",status=ClaimStatus.SPENT)
    }
    case("independent second ticket after first consumption") {
        val p=newPin(); verify(p); verify(p,second.shot,listOf(wire2))
        check(bytes(primary(p)).size==p.header().size+128)
        verify(p,second.shot,listOf(wire2),reason="ledger: SPENT",status=ClaimStatus.SPENT)
    }
    case("actual new JVM accepts; parent rejects across process boundary") {
        val p=newPin(); check(finishChild(child(p,"child-verify"))=="CHILD_ACCEPTED")
        verify(p,reason="ledger: SPENT",status=ClaimStatus.SPENT)
    }
    case("abrupt child halt after forced claim never reopens ticket") {
        val p=newPin(); check(finishChild(child(p,"child-halt")).isEmpty())
        verify(p,reason="ledger: SPENT",status=ClaimStatus.SPENT)
    }
    case("two competing JVMs produce exactly one claim") {
        val p=newPin(); val a=child(p,"child-claim"); val b=child(p,"child-claim")
        check(setOf(finishChild(a),finishChild(b))==setOf("CLAIMED","SPENT"))
        verify(p,reason="ledger: SPENT",status=ClaimStatus.SPENT)
    }
    case("failed image binding consumes and retains raw bytes") {
        val p=newPin(); verify(p,ii=listOf(byteArrayOf(1,2,3,5)),reason="image binding mismatch")
        verify(p,reason="ledger: SPENT",status=ClaimStatus.SPENT)
    }
    case("missing receipt consumes before original gate") {
        val p=newPin(); verify(p,rr=emptyList(),reason="missing or duplicate receipt/image")
        verify(p,reason="ledger: SPENT",status=ClaimStatus.SPENT)
    }
    case("duplicate receipts retained exactly; no resubmission") {
        val p=newPin(); verify(p,rr=listOf(wire,wire2),reason="missing or duplicate receipt/image")
        verify(p,reason="ledger: SPENT",status=ClaimStatus.SPENT)
    }
    case("stale age remains original CP299 rejection") {
        val p=newPin(); verify(p,now=first.issuedNs+RECEIPT_MAX_AGE_NS+1,reason="stale or future receipt")
        verify(p,reason="ledger: SPENT",status=ClaimStatus.SPENT)
    }
    case("unknown shot never claims a registered ticket") {
        val p=newPin(); verify(p,shot="e".repeat(32),reason="ledger: UNKNOWN_SHOT",status=ClaimStatus.UNKNOWN_SHOT)
        check(bytes(primary(p)).contentEquals(p.header())); verify(p)
    }
    case("foreign independent clock domain rejects and latches instance") {
        val p=newPin(); val g=PersistentReceiptGate(p,archive)
        val v=g.verify(first.shot,"f".repeat(32),110,listOf(wire),listOf(img))
        check(!v.accepted && v.claim.status==ClaimStatus.WRONG_CLOCK && v.claim.quarantineRequired)
        assertRaw(v,listOf(wire),listOf(img)); check(bytes(primary(p)).contentEquals(p.header()))
        val again=g.verify(first.shot,clock,110,listOf(wire),listOf(img))
        check(!again.accepted && again.claim.status==ClaimStatus.UNAVAILABLE)
    }
    case("changed issuance manifest rejects without modifying ledger") {
        val p=newPin(); val changed=LedgerPin(p.directory,clock,listOf(first.copy(issuedNs=99),second))
        verify(changed,reason="ledger: UNAVAILABLE",status=ClaimStatus.UNAVAILABLE)
        check(bytes(primary(p)).contentEquals(p.header()))
    }
    case("changed clock pin cannot reopen existing ledger") {
        val p=newPin(); val other="f".repeat(32); val changed=LedgerPin(p.directory,other,p.tickets)
        verify(changed,domain=other,reason="ledger: UNAVAILABLE",status=ClaimStatus.UNAVAILABLE)
    }
    case("changed session pin cannot reopen existing ledger") {
        val p=newPin(); val changed=LedgerPin(p.directory,clock,p.tickets.map { it.copy(session="f".repeat(32)) })
        verify(changed,reason="ledger: UNAVAILABLE",status=ClaimStatus.UNAVAILABLE)
    }
    case("foreign session receipt still rejected by CP299 and consumed") {
        val p=newPin(); val other=issue(first.copy(session="f".repeat(32))).receipt!!
        verify(p,rr=listOf(other),reason="ticket mismatch")
        verify(p,reason="ledger: SPENT",status=ClaimStatus.SPENT)
    }
    case("transfer of evidence cannot select or relocate authority") {
        val p=newPin(); verify(p)
        val relocated=pin(Files.createDirectory(root.resolve("relocated")))
        Files.copy(primary(p),primary(relocated)); Files.copy(mirror(p),mirror(relocated))
        verify(relocated,reason="ledger: UNAVAILABLE",status=ClaimStatus.UNAVAILABLE)
        verify(p,reason="ledger: SPENT",status=ClaimStatus.SPENT)
    }
    case("missing authority cannot be implicitly initialized") {
        val p=pin(root.resolve("missing-ledger")); verify(p,reason="ledger: UNAVAILABLE",status=ClaimStatus.UNAVAILABLE)
        check(!Files.exists(p.directory))
    }
    case("explicit reinitialization refuses existing authority") {
        val p=newPin(); verify(p); val original=bytes(primary(p))
        check(runCatching { SessionJournal.initializeNew(p) }.isFailure)
        check(bytes(primary(p)).contentEquals(original)); verify(p,reason="ledger: SPENT",status=ClaimStatus.SPENT)
    }
    case("missing mirror rejects, no auto-repair") {
        val p=newPin(); Files.delete(mirror(p))
        verify(p,reason="ledger: UNAVAILABLE",status=ClaimStatus.UNAVAILABLE)
        check(!Files.exists(mirror(p)) && bytes(primary(p)).contentEquals(p.header()))
    }
    case("missing primary rejects, no auto-repair") {
        val p=newPin(); Files.delete(primary(p))
        verify(p,reason="ledger: UNAVAILABLE",status=ClaimStatus.UNAVAILABLE)
        check(!Files.exists(primary(p)) && bytes(mirror(p)).contentEquals(p.header()))
    }
    case("one-sided partial append rejects and preserves both originals") {
        val p=newPin(); Files.write(primary(p),byteArrayOf(4,5),APPEND)
        val before=bytes(primary(p)); verify(p,reason="ledger: UNAVAILABLE",status=ClaimStatus.UNAVAILABLE)
        check(bytes(primary(p)).contentEquals(before) && bytes(mirror(p)).contentEquals(p.header()))
    }
    case("aligned one-sided rollback rejected, no repair") {
        val p=newPin(); verify(p); Files.write(mirror(p),p.header())
        val before=bytes(primary(p)); verify(p,second.shot,listOf(wire2),reason="ledger: UNAVAILABLE",status=ClaimStatus.UNAVAILABLE)
        check(bytes(primary(p)).contentEquals(before) && bytes(mirror(p)).contentEquals(p.header()))
    }
    case("matching partial tails rejected by decoder") {
        val p=newPin(); for(f in listOf(primary(p),mirror(p))) Files.write(f,byteArrayOf(1),APPEND)
        verify(p,reason="ledger: UNAVAILABLE",status=ClaimStatus.UNAVAILABLE)
    }
    case("matching but corrupt hash chains rejected") {
        val p=newPin(); val bad=entry(sha(p.header()),first.shot).also { it[63]=(it[63].toInt() xor 1).toByte() }
        for(f in listOf(primary(p),mirror(p))) Files.write(f,bad,APPEND)
        verify(p,reason="ledger: UNAVAILABLE",status=ClaimStatus.UNAVAILABLE)
    }
    case("matching journal with unknown shot even valid chain rejects") {
        val p=newPin(); val bad=entry(sha(p.header()),"f".repeat(32))
        for(f in listOf(primary(p),mirror(p))) Files.write(f,bad,APPEND)
        verify(p,reason="ledger: UNAVAILABLE",status=ClaimStatus.UNAVAILABLE)
    }
    case("matching journal with duplicate valid chained entry rejects") {
        val p=newPin(); val a=entry(sha(p.header()),first.shot); val b=entry(a.copyOfRange(32,64),first.shot)
        for(f in listOf(primary(p),mirror(p))) Files.write(f,a+b,APPEND)
        verify(p,reason="ledger: UNAVAILABLE",status=ClaimStatus.UNAVAILABLE)
    }
    case("oversized mirrored journals rejected") {
        val p=newPin(); for(f in listOf(primary(p),mirror(p))) Files.write(f,ByteArray(129),APPEND)
        verify(p,reason="ledger: UNAVAILABLE",status=ClaimStatus.UNAVAILABLE)
    }
    case("symlink journal rejected") {
        val p=newPin(); Files.delete(mirror(p)); Files.createSymbolicLink(mirror(p),primary(p))
        verify(p,reason="ledger: UNAVAILABLE",status=ClaimStatus.UNAVAILABLE)
        check(Files.isSymbolicLink(mirror(p)))
    }
    case("hardlink alias journal rejected") {
        val p=newPin(); Files.delete(mirror(p)); Files.createLink(mirror(p),primary(p))
        verify(p,reason="ledger: UNAVAILABLE",status=ClaimStatus.UNAVAILABLE)
        check(Files.isSameFile(primary(p),mirror(p)))
    }
    case("symlinked authority directory rejected") {
        val p=newPin(); val link=root.resolve("link-ledger"); Files.createSymbolicLink(link,p.directory)
        verify(pin(link),reason="ledger: UNAVAILABLE",status=ClaimStatus.UNAVAILABLE)
    }
    case("archive failure consumes ticket; raw bytes retained in result") {
        val p=newPin(); val v=PersistentReceiptGate(p,root.resolve("missing-archive")).verify(first.shot,clock,110,listOf(wire),listOf(img))
        check(!v.accepted && v.claim.status==ClaimStatus.CLAIMED && v.archive==null && v.cp299==null)
        assertRaw(v,listOf(wire),listOf(img)); verify(p,reason="ledger: SPENT",status=ClaimStatus.SPENT)
    }
    case("diagnostic submission retained and consumed") {
        val p=newPin(); val diag="raw failure".toByteArray()
        verify(p,diag=diag,reason="serialization diagnostic present")
        verify(p,reason="ledger: SPENT",status=ClaimStatus.SPENT)
    }
    case("actual CP299 encoding failure retains observations and image") {
        val p=newPin(); val ticks=(101L..106L).iterator()
        val bad=snapshot.copy(windows=listOf(app.copy(sample=app.sample.copy(owner="x".repeat(70000)))))
        val issued=captureReceipt(first,{ticks.nextLong()},{bad},{CapturedFrame(img,0,CaptureScope.FULL_DISPLAY,640,1160)})
        check(issued.receipt==null && issued.serializationError!=null && issued.attempt.after.value==bad)
        val v=PersistentReceiptGate(p,archive).verifyIssued(first.shot,clock,110,issued)
        check(!v.accepted && v.claim.status==ClaimStatus.CLAIMED && v.rawDiagnostic!=null)
        check(String(v.rawDiagnostic).contains("x".repeat(70000)))
        assertRaw(v,emptyList(),listOf(img),v.rawDiagnostic)
        verify(p,reason="ledger: SPENT",status=ClaimStatus.SPENT)
    }
    case("pin defensively freezes registration manifest") {
        val input=mutableListOf(first,second); val p=LedgerPin(root.resolve("frozen"),clock,input)
        input.clear(); check(p.tickets.size==2)
        check(runCatching { (p.tickets as MutableList).clear() }.isFailure)
        SessionJournal.initializeNew(p); verify(p)
    }
    case("raw submitted arrays are copied independently") {
        val p=newPin(); val r=wire.copyOf(); val b=img.copyOf()
        val v=verify(p,rr=listOf(r),ii=listOf(b)); r.fill(0); b.fill(0)
        assertRaw(v,listOf(wire),listOf(img))
    }
    println("CP_300_PERSISTENT_RECEIPT_PASS cases=$n synthetic=true android_runtime=false visual_qualified=false")
}
