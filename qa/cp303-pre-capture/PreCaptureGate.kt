package com.alwansan.cinemana.composelab

import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.StandardOpenOption.READ
import java.security.MessageDigest

/** CP303 fixed independently provisioned root. Partial initialization is never repaired. */
internal class CaptureSessionPin(val root:Path, val domain:String, tickets:List<ShotTicket>) {
    val pre=LedgerPin(root.resolve("capture-v1"),domain,tickets)
    val post=LedgerPin(root.resolve("receipt-v1"),domain,pre.tickets)
    init { require(root.isAbsolute && root.normalize()==root && root.parent!=null) }
    fun initializeNew() {
        require(root.parent.toRealPath()==root.parent)
        Files.createDirectory(root)
        SessionJournal.initializeNew(pre)
        SessionJournal.initializeNew(post)
        FileChannel.open(root,READ).use { it.force(true) }
        FileChannel.open(root.parent,READ).use { it.force(true) }
    }
}

// Read-only check of pinned CP300 v1 format under its primary journal lock.
// Does not claim a receipt. Direct competing use of lower-level gates is not authorized.
private fun requireUnusedPost(pin:LedgerPin,shot:String) {
    require(pin.directory.toRealPath()==pin.directory) { "post ledger location" }
    val p=pin.directory.resolve("primary.bin"); val m=pin.directory.resolve("mirror.bin")
    require(Files.isRegularFile(p,NOFOLLOW_LINKS) && Files.isRegularFile(m,NOFOLLOW_LINKS) && !Files.isSameFile(p,m)) { "post ledger absent or aliased" }
    val header=pin.header(); val max=header.size+64*pin.tickets.size
    fun read(c:FileChannel):ByteArray {
        val n=c.size(); require(n in header.size.toLong()..max.toLong())
        val b=ByteBuffer.allocate(n.toInt()); c.position(0)
        while(b.hasRemaining()) check(c.read(b)>0)
        require(c.size()==n); return b.array()
    }
    fun hash(b:ByteArray)=MessageDigest.getInstance("SHA-256").digest(b)
    FileChannel.open(p,READ,NOFOLLOW_LINKS).use { pc ->
        pc.lock(0,Long.MAX_VALUE,true).use {
            FileChannel.open(m,READ,NOFOLLOW_LINKS).use { mc ->
                val b=read(pc); require(b.contentEquals(read(mc))) { "post mirrors disagree" }
                require(b.copyOfRange(0,header.size).contentEquals(header) && (b.size-header.size)%64==0) { "post header/record mismatch" }
                val allowed=pin.tickets.map { it.shot }.toSet(); val spent=mutableSetOf<String>(); var prev=hash(header)
                for(i in header.size until b.size step 64) {
                    val id=b.copyOfRange(i,i+32); val s=String(id,Charsets.US_ASCII)
                    require(s in allowed && spent.add(s)) { "post entry invalid" }
                    prev=hash(prev+id); require(prev.contentEquals(b.copyOfRange(i+32,i+64))) { "post chain mismatch" }
                }
                require(shot !in spent) { "post ticket already consumed" }
            }
        }
    }
}

internal data class AdmissionVerdict(val accepted:Boolean,val reason:String,val preClaim:JournalClaim,
    val admittedNs:Long?,val submittedNs:Long?,val retained:RetainedResult?,val handoff:HandoffVerdict?,
    val abandonSession:Boolean) { val visualQualified get()=false }

/** Single synchronous entry point for cooperating callers. Durable pre-claim precedes every
 * callback including clock; no recovery path grants a second capture. CP302 outer verdict
 * is necessary but not sufficient. Preserve source evidence and bound lifetime externally. */
internal class PreCaptureGate(private val pin:CaptureSessionPin,private val ticket:ShotTicket,
    private val source:Path,private val transfer:Path,private val authorityArchive:Path) {
    private val pre=SessionJournal(pin.pre)
    init { require(ticket in pin.pre.tickets) { "unregistered capture ticket" } }
    fun run(observedDomain:String,clock:()->Long,observe:()->CaptureSnapshot?,
        capture:()->CapturedFrame<FrozenRgba>?,encoder:(CapturedFrame<FrozenRgba>,OutputStream)->Unit=::encodeFrozenPng):AdmissionVerdict {
        val claim=pre.claim(ticket.shot,observedDomain)
        var admitted:Long?=null; var submitted:Long?=null; var retained:RetainedResult?=null; var handoff:HandoffVerdict?=null
        fun result(ok:Boolean,why:String,abandon:Boolean=false)=AdmissionVerdict(ok,why,claim,admitted,submitted,retained,handoff,abandon)
        if(claim.status!=ClaimStatus.CLAIMED) return result(false,"pre: ${claim.status}",claim.quarantineRequired)
        // Failures after a claim burn the capture slot even before any observation.
        try {
            require(pin.root.toRealPath()==pin.root)
            requireUnusedPost(pin.post,ticket.shot)
            val roots=listOf(pin.root,source,transfer,authorityArchive)
            require(roots.all { it.isAbsolute && it.toRealPath()==it && Files.isDirectory(it) }) { "invalid roots" }
            require(roots.indices.all { i->roots.indices.all { j->i==j || !roots[i].startsWith(roots[j]) } }) { "overlapping roots" }
        } catch(e:Exception) { return result(false,"preflight: ${e.javaClass.simpleName}: ${e.message}",true) }
        var last=ticket.issuedNs; var clockFault=false
        fun tick():Long {
            try {
                val n=clock(); require(n>=last) { "clock reversed" }; last=n; return n
            } catch(e:Exception) { clockFault=true; throw e }
              catch(e:AssertionError) { clockFault=true; throw e }
        }
        try {
            admitted=tick()
            require(admitted-ticket.issuedNs<=RECEIPT_MAX_AGE_NS) { "expired before capture" }
        } catch(e:Exception) { return result(false,"admission time: ${e.message}",true) }
          catch(e:AssertionError) { return result(false,"admission clock assertion",true) }
        try {
            retained=RetainedCaptureOnce(ticket,source).run(::tick,observe,capture,encoder)
            // Invalid final time must not let an otherwise good encoded receipt be accepted.
            submitted=try { tick() } catch(e:Exception) { -1L } catch(e:AssertionError) { -1L }
            if(clockFault) submitted=-1L
            handoff=CaptureHandoff(pin.post,ticket,source,transfer,authorityArchive).submit(retained,observedDomain,requireNotNull(submitted))
            val abandon=clockFault || handoff.persistent.claim.quarantineRequired
            return result(!abandon && handoff.accepted,if(clockFault) "clock failure; abandon session" else handoff.reason,abandon)
        } catch(e:Exception) { return result(false,"capture/handoff: ${e.javaClass.simpleName}",true) }
          catch(e:AssertionError) { return result(false,"capture/handoff assertion",true) }
    }
}
