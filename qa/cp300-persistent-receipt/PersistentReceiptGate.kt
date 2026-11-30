package com.alwansan.cinemana.composelab

import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.LinkOption.NOFOLLOW_LINKS
import java.nio.file.Path
import java.nio.file.StandardOpenOption.*
import java.security.MessageDigest
import java.util.Collections

// CP300: one independently pinned authority directory, never selected by receipt data.
// Journal is append-only under cooperating local writers. No authentication/anti-rollback guarantee.
private const val RECORD_BYTES = 64
private val localMutex = Any()
private fun hash(bytes:ByteArray)=MessageDigest.getInstance("SHA-256").digest(bytes)
private fun FileChannel.writeAll(bytes:ByteArray) {
    val buf=ByteBuffer.wrap(bytes)
    while(buf.hasRemaining()) check(write(buf)>0) { "short journal write" }
}
private fun FileChannel.readExact(max:Int):ByteArray {
    val n=size(); require(n in 0..max.toLong()) { "journal size" }
    val b=ByteBuffer.allocate(n.toInt()); position(0)
    while(b.hasRemaining()) check(read(b)>0) { "short journal read" }
    require(size()==n) { "journal changed during read" }
    return b.array()
}
private fun forceDirectory(path:Path) { FileChannel.open(path,READ).use { it.force(true) } }
private fun newFile(path:Path,bytes:ByteArray) {
    FileChannel.open(path,WRITE,CREATE_NEW,NOFOLLOW_LINKS).use { it.writeAll(bytes); it.force(true) }
}

internal class LedgerPin(val directory:Path,val clockDomain:String,tickets:List<ShotTicket>) {
    val tickets:List<ShotTicket> = Collections.unmodifiableList(tickets.sortedBy { it.shot })
    val session=this.tickets.firstOrNull()?.session ?: error("no registered ticket")
    init {
        require(directory.isAbsolute && directory.normalize()==directory && directory.parent!=null)
        require(clockDomain.matches(Regex("[a-f0-9]{32}")))
        require(this.tickets.size in 1..4096 && this.tickets.all { it.session==session })
        require(this.tickets.map { it.shot }.distinct().size==this.tickets.size)
    }
    // Exact path, independent clock-domain identity, session and complete registered manifest.
    fun header():ByteArray=ByteArrayOutputStream().also { b ->
        DataOutputStream(b).use { d ->
            d.writeInt(0x43503330); d.writeInt(1); d.writeUTF(directory.toString())
            d.writeUTF(clockDomain); d.writeUTF(session); d.writeInt(tickets.size)
            tickets.forEach { d.writeUTF(it.shot); d.writeLong(it.issuedNs) }
        }
    }.toByteArray()
}
internal enum class ClaimStatus { CLAIMED, SPENT, UNKNOWN_SHOT, WRONG_CLOCK, UNAVAILABLE }
internal data class JournalClaim(val status:ClaimStatus,val detail:String) {
    val quarantineRequired get()=status==ClaimStatus.UNAVAILABLE || status==ClaimStatus.WRONG_CLOCK
}
internal class SessionJournal(private val pin:LedgerPin) {
    private val header=pin.header()
    private val tickets=pin.tickets.associateBy { it.shot }
    private val primary=pin.directory.resolve("primary.bin")
    private val mirror=pin.directory.resolve("mirror.bin")
    private var quarantined=false
    companion object {
        // Explicit creation for a NEW authority-issued session only. Never used for resume.
        // Failure leaves partial data in place; never delete/recreate or repair either copy.
        fun initializeNew(pin:LedgerPin):SessionJournal=synchronized(localMutex) {
            require(pin.directory.parent.toRealPath()==pin.directory.parent)
            Files.createDirectory(pin.directory)
            val h=pin.header()
            newFile(pin.directory.resolve("primary.bin"),h)
            newFile(pin.directory.resolve("mirror.bin"),h)
            forceDirectory(pin.directory); forceDirectory(pin.directory.parent)
            SessionJournal(pin)
        }
    }
    private fun decode(bytes:ByteArray):Pair<Set<String>,ByteArray> {
        require(bytes.size>=header.size && bytes.copyOfRange(0,header.size).contentEquals(header)) { "pinned header mismatch" }
        require((bytes.size-header.size)%RECORD_BYTES==0) { "partial record" }
        var prev=hash(header); val spent=mutableSetOf<String>()
        for(offset in header.size until bytes.size step RECORD_BYTES) {
            val id=bytes.copyOfRange(offset,offset+32)
            val shot=String(id,Charsets.US_ASCII)
            require(shot in tickets && spent.add(shot)) { "unknown or duplicate journal entry" }
            prev=hash(prev+id)
            require(bytes.copyOfRange(offset+32,offset+64).contentEquals(prev)) { "journal chain mismatch" }
        }
        return spent to prev
    }
    /** Only a trusted clock authority supplies observedClockDomain. Resume never creates files.
     * A successful claim is synced before any CP299 decision; interrupted dual write fails closed.
     * Cooperating writers use an exclusive OS lock; caller must bound process lifetime externally. */
    fun claim(shot:String,observedClockDomain:String):JournalClaim=synchronized(localMutex) {
        if(quarantined) return@synchronized JournalClaim(ClaimStatus.UNAVAILABLE,"journal quarantined")
        if(observedClockDomain!=pin.clockDomain) {
            quarantined=true
            return@synchronized JournalClaim(ClaimStatus.WRONG_CLOCK,"independent clock domain mismatch")
        }
        try {
            require(pin.directory.toRealPath()==pin.directory) { "ledger location mismatch" }
            require(Files.isRegularFile(primary,NOFOLLOW_LINKS) && Files.isRegularFile(mirror,NOFOLLOW_LINKS) &&
                !Files.isSameFile(primary,mirror)) { "missing, aliased or nonregular journal" }
            FileChannel.open(primary,READ,WRITE,NOFOLLOW_LINKS).use { p ->
                p.lock().use {
                    FileChannel.open(mirror,READ,WRITE,NOFOLLOW_LINKS).use { m ->
                        val max=header.size+tickets.size*RECORD_BYTES
                        val before=p.readExact(max); val other=m.readExact(max)
                        require(before.contentEquals(other)) { "journal copies disagree" }
                        val (spent,prev)=decode(before)
                        if(shot !in tickets) return@synchronized JournalClaim(ClaimStatus.UNKNOWN_SHOT,"unregistered shot")
                        if(shot in spent) return@synchronized JournalClaim(ClaimStatus.SPENT,"already consumed")
                        val id=shot.toByteArray(Charsets.US_ASCII); val entry=id+hash(prev+id)
                        p.position(before.size.toLong()); p.writeAll(entry); p.force(true)
                        m.position(before.size.toLong()); m.writeAll(entry); m.force(true)
                        val after=before+entry
                        require(p.readExact(max).contentEquals(after) && m.readExact(max).contentEquals(after)) { "journal readback mismatch" }
                        JournalClaim(ClaimStatus.CLAIMED,"both journals appended, forced and read back")
                    }
                }
            }
        } catch(e:Exception) {
            quarantined=true
            JournalClaim(ClaimStatus.UNAVAILABLE,"${e.javaClass.simpleName}: ${e.message}")
        }
    }
}

internal data class PersistentVerdict(val accepted:Boolean,val reason:String,val claim:JournalClaim,
    val archive:Path?,val cp299:ReceiptVerdict?,val rawReceipts:List<ByteArray>,val rawImages:List<ByteArray>,
    val rawDiagnostic:ByteArray?) { val visualQualified get()=false }

/** Transfer is evidence-only: the caller supplies the independent authority pin, never the receipt.
 * CP300 envelope is authoritative; nested CP299 verdict alone must never be used as approval. */
internal class PersistentReceiptGate(private val pin:LedgerPin,private val archiveRoot:Path) {
    private val journal=SessionJournal(pin)
    fun verifyIssued(shot:String,observedClockDomain:String,nowNs:Long,issued:IssuedCapture):PersistentVerdict {
        val diag=issued.serializationError?.let {
            val a=issued.attempt
            "serialization=$it\nbefore=${a.before}\nframe=${a.frame}\nafter=${a.after}\nproblems=${a.problems}\n".toByteArray(Charsets.UTF_8)
        }
        return verify(shot,observedClockDomain,nowNs,listOfNotNull(issued.receipt),
            listOfNotNull(issued.attempt.frame.value?.payload),diag)
    }
    fun verify(shot:String,observedClockDomain:String,nowNs:Long,receipts:List<ByteArray>,images:List<ByteArray>,
        diagnostic:ByteArray?=null):PersistentVerdict {
        val rr=receipts.map { it.copyOf() }; val ii=images.map { it.copyOf() }; val dd=diagnostic?.copyOf()
        val claim=journal.claim(shot,observedClockDomain)
        var dir:Path?=null; var inner:ReceiptVerdict?=null
        fun result(ok:Boolean,reason:String)=PersistentVerdict(ok,reason,claim,dir,inner,rr,ii,dd)
        try {
            require(archiveRoot.isAbsolute && archiveRoot.toRealPath()==archiveRoot) { "archive root not pinned" }
            dir=Files.createTempDirectory(archiveRoot,"cp300-")
            forceDirectory(archiveRoot)
            rr.forEachIndexed { i,b -> newFile(dir.resolve("receipt-$i.bin"),b) }
            ii.forEachIndexed { i,b -> newFile(dir.resolve("image-$i.bin"),b) }
            dd?.let { newFile(dir.resolve("raw-diagnostic.bin"),it) }
            newFile(dir.resolve("authority-header.bin"),pin.header())
            // Length-delimited context; no path selection from any received input.
            val ctx=ByteArrayOutputStream().also { b -> DataOutputStream(b).use { d ->
                d.writeUTF(shot); d.writeUTF(observedClockDomain); d.writeLong(nowNs)
                d.writeUTF(claim.status.name); d.writeUTF(claim.detail); d.writeBoolean(claim.quarantineRequired)
            } }.toByteArray()
            newFile(dir.resolve("submission.bin"),ctx); forceDirectory(dir)
            if(claim.status==ClaimStatus.CLAIMED) {
                // Fresh per-call original gate only after a successful persistent one-shot claim.
                inner=ReceiptGate(pin.tickets,dir).verify(shot,nowNs,rr,ii,dd)
            }
            val reason=if(claim.status!=ClaimStatus.CLAIMED) "ledger: ${claim.status.name}" else inner!!.reason
            val ok=claim.status==ClaimStatus.CLAIMED && inner!!.accepted
            newFile(dir.resolve("verdict.txt"),"accepted=$ok\nreason=$reason\nvisual_qualified=false\n".toByteArray(Charsets.UTF_8))
            forceDirectory(dir)
            return result(ok,reason)
        } catch(e:Exception) {
            // Original raw objects/copies and partial archive survive ordinary failures; never retry the shot.
            return result(false,"archive or verification failure: ${e.javaClass.simpleName}")
        }
    }
}
