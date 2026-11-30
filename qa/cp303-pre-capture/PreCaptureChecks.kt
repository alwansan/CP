package com.alwansan.cinemana.composelab

import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.APPEND
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.util.concurrent.TimeUnit

private val domain="c".repeat(32)
private val t=ShotTicket("a".repeat(32),"b".repeat(32),100)
private val t2=t.copy(shot="d".repeat(32))
private val app=ObservedWindow(7,0,7,CompactWindowSample(CP298_TARGET,1,2,true,true,0,0,640,1160))
private val snapshot=CaptureSnapshot(listOf(DisplayIdentity(0,1,0,640,1160,2)),listOf(0),listOf(app))
private val frame=CapturedFrame(FrozenRgba(ByteArray(640*1160*4){(it xor (it/256)).toByte()}),0,CaptureScope.FULL_DISPLAY,640,1160)
private class Fixture(val dir:Path, init:Boolean=true) {
    val source=dir.resolve("source"); val transfer=dir.resolve("transfer"); val archive=dir.resolve("archive")
    val pin=CaptureSessionPin(dir.resolve("session"),domain,listOf(t,t2))
    init { if(init) { Files.createDirectory(source); Files.createDirectory(transfer); Files.createDirectory(archive); pin.initializeNew() } }
    fun gate(ticket:ShotTicket=t,src:Path=source,tr:Path=transfer,ar:Path=archive)=PreCaptureGate(pin,ticket,src,tr,ar)
    fun preFile(name:String)=pin.pre.directory.resolve(name)
    fun postFile(name:String)=pin.post.directory.resolve(name)
    fun assertSpent(ticket:ShotTicket=t) { check(SessionJournal(pin.pre).claim(ticket.shot,domain).status==ClaimStatus.SPENT) }
    fun assertPostUntouched() { check(Files.readAllBytes(postFile("primary.bin")).contentEquals(pin.post.header()));check(Files.readAllBytes(postFile("mirror.bin")).contentEquals(pin.post.header())) }
    fun attempt(g:PreCaptureGate=gate(),d:String=domain,start:Long=100,after:CaptureSnapshot?=snapshot,
        enc:(CapturedFrame<FrozenRgba>,OutputStream)->Unit=::encodeFrozenPng, failCapture:Boolean=false):AdmissionVerdict {
        var tick=start; var obs=0
        return g.run(d,{tick++},{if(obs++==0)snapshot else after},{if(failCapture) error("fixture capture") else frame},enc)
    }
}
private fun denied(f:Fixture,g:PreCaptureGate=f.gate(),d:String=domain,status:ClaimStatus=ClaimStatus.SPENT):AdmissionVerdict {
    var callbacks=0
    val v=g.run(d,{callbacks++;100},{callbacks++;snapshot},{callbacks++;frame},{_,_->callbacks++})
    check(!v.accepted && !v.visualQualified && v.preClaim.status==status && callbacks==0 && v.retained==null && v.handoff==null)
    return v
}
fun main(args:Array<String>) {
    if(args.isNotEmpty()) {
        val f=Fixture(Path.of(args[1]),false); var time=100L
        val mode=args[0]
        val v=f.gate().run(domain,{
            if(mode=="halt-before") Runtime.getRuntime().halt(0)
            time++
        },{snapshot},{
            Files.writeString(f.dir.resolve("capture-marker"),"one",CREATE_NEW)
            if(mode=="halt-capture") Runtime.getRuntime().halt(0)
            frame
        })
        check(!v.visualQualified); println("${v.preClaim.status}:${v.accepted}")
        return
    }
    val root=Files.createTempDirectory("cp303-checks-").toRealPath(); var n=0
    fun case(name:String,body:(Fixture)->Unit) { body(Fixture(Files.createTempDirectory(root,"fixture-"))); n++;println("PASS $name") }
    fun child(f:Fixture,mode:String):Process=ProcessBuilder(Path.of(System.getProperty("java.home"),"bin","java").toString(),"-cp",System.getProperty("java.class.path"),"com.alwansan.cinemana.composelab.PreCaptureChecksKt",mode,f.dir.toString()).redirectErrorStream(true).start()
    fun finish(p:Process):String { if(!p.waitFor(30,TimeUnit.SECONDS)){p.destroyForcibly();error("child timeout")};val s=p.inputStream.bufferedReader().readText().trim();check(p.exitValue()==0){s};return s }
    case("durable pre claim precedes every callback and full chain accepts") { f ->
        var ticks=100L; var calls=0
        val v=f.gate().run(domain,{
            check(Files.readAllBytes(f.preFile("primary.bin")).size==f.pin.pre.header().size+64)
            check(Files.readAllBytes(f.preFile("primary.bin")).contentEquals(Files.readAllBytes(f.preFile("mirror.bin"))))
            ticks++
        },{snapshot},{calls++; f.assertPostUntouched();frame})
        check(v.accepted && !v.visualQualified && v.handoff!!.accepted && calls==1 && v.admittedNs==100L && v.submittedNs==107L)
        f.assertSpent();check(SessionJournal(f.pin.post).claim(t.shot,domain).status==ClaimStatus.SPENT)
    }
    case("new gate cannot repeat capture after acceptance") { f->check(f.attempt().accepted);denied(f) }
    case("same gate cannot repeat capture") { f->val g=f.gate();check(f.attempt(g).accepted);denied(f,g) }
    case("separate registered shot can complete") { f->check(f.attempt().accepted);check(f.attempt(f.gate(t2)).accepted);f.assertSpent(t2) }
    case("capture exception consumes pre and post and retains observations") { f->val v=f.attempt(failCapture=true);check(!v.accepted && v.retained!!.attempt!!.after.value==snapshot && v.handoff!!.persistent.claim.status==ClaimStatus.CLAIMED);denied(f) }
    case("missing after consumes pre and post") { f->val v=f.attempt(after=null);check(!v.accepted && v.retained!!.retained===frame && v.handoff!!.persistent.claim.status==ClaimStatus.CLAIMED);denied(f) }
    case("encoder failure consumes pre and post retains encoded prefix") { f->val v=f.attempt(enc={_,o->o.write(byteArrayOf(1,2));error("fixture")});check(!v.accepted && v.handoff!!.persistent.rawImages.single().contentEquals(byteArrayOf(1,2)));denied(f) }
    case("expired ticket burns capture slot without observation") { f->var called=0;val v=f.gate().run(domain,{t.issuedNs+RECEIPT_MAX_AGE_NS+1},{called++;snapshot},{called++;frame});check(!v.accepted && v.abandonSession && called==0);f.assertPostUntouched();denied(f) }
    case("wrong clock domain invokes no callbacks") { f->val v=denied(f,d="e".repeat(32),status=ClaimStatus.WRONG_CLOCK);check(v.abandonSession);f.assertPostUntouched() }
    case("clock throws before observation burns pre slot") { f->var called=0;val v=f.gate().run(domain,{error("clock")},{called++;snapshot},{called++;frame});check(!v.accepted && v.abandonSession && called==0);f.assertPostUntouched();denied(f) }
    case("clock failure after encoding cannot accept valid receipt") { f->var c=0;val v=f.gate().run(domain,{if(c==7) error("last clock") else 100L+c++},{snapshot},{frame});check(!v.accepted && v.abandonSession && v.retained!!.eligibleForReceiptCheck && v.handoff!!.persistent.reason=="stale or future receipt");denied(f) }
    case("missing pre mirror rejects before all callbacks") { f->Files.delete(f.preFile("mirror.bin"));val v=denied(f,status=ClaimStatus.UNAVAILABLE);check(v.abandonSession && !Files.exists(f.preFile("mirror.bin")));f.assertPostUntouched() }
    case("partial pre record rejects without repair") { f->Files.write(f.preFile("primary.bin"),byteArrayOf(1),APPEND);val before=Files.readAllBytes(f.preFile("primary.bin"));denied(f,status=ClaimStatus.UNAVAILABLE);check(Files.readAllBytes(f.preFile("primary.bin")).contentEquals(before));f.assertPostUntouched() }
    case("missing post mirror burns pre and never observes") { f->Files.delete(f.postFile("mirror.bin"));var callbacks=0;val v=f.gate().run(domain,{callbacks++;100},{callbacks++;snapshot},{callbacks++;frame});check(!v.accepted && v.abandonSession && callbacks==0 && !Files.exists(f.postFile("mirror.bin")));denied(f) }
    case("post stage already consumed cannot start capture") { f->check(SessionJournal(f.pin.post).claim(t.shot,domain).status==ClaimStatus.CLAIMED);var callbacks=0;val v=f.gate().run(domain,{callbacks++;100},{callbacks++;snapshot},{callbacks++;frame});check(!v.accepted && v.abandonSession && callbacks==0);denied(f) }
    case("corrupt matching post chain rejects before callbacks") { f->for(name in listOf("primary.bin","mirror.bin"))Files.write(f.postFile(name),ByteArray(64),APPEND);var callbacks=0;val v=f.gate().run(domain,{callbacks++;100},{callbacks++;snapshot},{callbacks++;frame});check(!v.accepted && v.abandonSession && callbacks==0);denied(f) }
    case("stage journal substitution rejects via pinned headers") { f->for(name in listOf("primary.bin","mirror.bin"))Files.write(f.preFile(name),Files.readAllBytes(f.postFile(name)));denied(f,status=ClaimStatus.UNAVAILABLE) }
    case("missing or overlapping archive roots burn pre without capture") { f->var callbacks=0;val v=f.gate(src=f.dir.resolve("absent")).run(domain,{callbacks++;100},{callbacks++;snapshot},{callbacks++;frame});check(!v.accepted && callbacks==0);denied(f);val v2=f.gate(t2,tr=f.source).run(domain,{callbacks++;100},{callbacks++;snapshot},{callbacks++;frame});check(!v2.accepted && callbacks==0);f.assertSpent(t2);f.assertPostUntouched() }
    case("explicit reinitialization of used or partial session refuses") { f->check(f.attempt().accepted);check(runCatching{f.pin.initializeNew()}.isFailure);denied(f);val p=CaptureSessionPin(f.dir.resolve("partial"),domain,listOf(t));Files.createDirectory(p.root);check(runCatching{p.initializeNew()}.isFailure);check(!Files.exists(p.pre.directory)) }
    case("unknown ticket context rejected at construction") { f->check(runCatching{f.gate(t.copy(issuedNs=99))}.isFailure);f.assertPostUntouched() }
    case("real new JVM halts before observation then restart cannot capture") { f->check(finish(child(f,"halt-before")).isEmpty());check(!Files.exists(f.dir.resolve("capture-marker")));denied(f);f.assertPostUntouched() }
    case("real new JVM halts inside capture then restart cannot recapture") { f->check(finish(child(f,"halt-capture")).isEmpty());check(Files.readString(f.dir.resolve("capture-marker"))=="one");denied(f);f.assertPostUntouched() }
    case("two real JVMs compete and exactly one enters capture") { f->val a=child(f,"race");val b=child(f,"race");check(setOf(finish(a),finish(b))==setOf("CLAIMED:true","SPENT:false"));check(Files.readString(f.dir.resolve("capture-marker"))=="one");denied(f) }
    println("CP_303_PRE_CAPTURE_PASS cases=$n synthetic=true android_runtime=false visual_qualified=false")
}
