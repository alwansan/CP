package com.alwansan.cinemana.composelab

import java.io.*
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption.CREATE_NEW
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.CRC32
import java.util.zip.DeflaterOutputStream
import java.util.zip.Inflater

// CP301: synthetic RGBA8, row-major, unpremultiplied, tightly packed. No Android adapter.
internal class FrozenRgba(bytes:ByteArray) {
    private val data=bytes.copyOf()
    val size get()=data.size
    fun copyBytes()=data.copyOf()
    override fun toString()="FrozenRgba(size=$size)"
}
private const val MAX_PNG=4*1024*1024
private val signature=byteArrayOf(-119,80,78,71,13,10,26,10)
private fun digest(b:ByteArray)=MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it.toInt() and 255) }
private fun DataOutputStream.chunk(type:String,data:ByteArray) {
    val name=type.toByteArray(Charsets.US_ASCII)
    writeInt(data.size); write(name); write(data)
    writeInt(CRC32().also { it.update(name); it.update(data) }.value.toInt())
}
private fun dimensions(f:CapturedFrame<FrozenRgba>) {
    require(f.width==640 && f.height==1160 && f.payload.size==640*1160*4) { "invalid packed RGBA size" }
}
/** Deliberately narrow lossless PNG profile: RGBA8, filter 0, no ancillary chunks. */
internal fun encodeFrozenPng(f:CapturedFrame<FrozenRgba>,output:OutputStream) {
    dimensions(f)
    val raw=f.payload.copyBytes(); val data=ByteArrayOutputStream()
    DeflaterOutputStream(data).use { z ->
        for(y in 0 until f.height) { z.write(0); z.write(raw,y*f.width*4,f.width*4) }
    }
    val ihdr=ByteArrayOutputStream().also { b -> DataOutputStream(b).use { d ->
        d.writeInt(f.width); d.writeInt(f.height); d.write(byteArrayOf(8,6,0,0,0))
    } }.toByteArray()
    val d=DataOutputStream(output)
    d.write(signature); d.chunk("IHDR",ihdr); d.chunk("IDAT",data.toByteArray()); d.chunk("IEND",byteArrayOf()); d.flush()
}
/** Reject different pixels, wrong geometry, malformed/chunk CRC/trailing bytes, extra zlib data.
 * Validates only the narrow profile above, not general PNG or display provenance. */
internal fun checkFrozenPng(f:CapturedFrame<FrozenRgba>,png:ByteArray) {
    dimensions(f); require(png.size in 1..MAX_PNG)
    val d=DataInputStream(ByteArrayInputStream(png))
    fun exact(n:Int)=ByteArray(n).also { d.readFully(it) }
    fun chunk(type:String):ByteArray {
        val n=d.readInt(); require(n in 0..MAX_PNG && n<=d.available()-8)
        val name=exact(4); require(String(name,Charsets.US_ASCII)==type)
        val b=exact(n); val crc=CRC32().also { it.update(name); it.update(b) }.value.toInt()
        require(d.readInt()==crc) { "PNG CRC mismatch" }; return b
    }
    require(exact(8).contentEquals(signature))
    val h=chunk("IHDR"); require(h.size==13)
    val hd=DataInputStream(ByteArrayInputStream(h))
    require(hd.readInt()==f.width && hd.readInt()==f.height && ByteArray(5).also { hd.readFully(it) }.contentEquals(byteArrayOf(8,6,0,0,0)))
    val compressed=chunk("IDAT"); require(chunk("IEND").isEmpty() && d.read()==-1)
    val stride=f.width*4; val pixels=f.payload.copyBytes(); val row=ByteArray(stride+1)
    val inflater=Inflater()
    try {
        inflater.setInput(compressed)
        for(y in 0 until f.height) {
            var pos=0
            while(pos<row.size) { val n=inflater.inflate(row,pos,row.size-pos); require(n>0) { "short PNG data" }; pos+=n }
            require(row[0]==0.toByte()) { "unsupported PNG filter" }
            for(x in 0 until stride) require(row[x+1]==pixels[y*stride+x]) { "PNG pixel mismatch" }
        }
        val extra=ByteArray(1)
        require(inflater.inflate(extra)==0 && inflater.finished() && inflater.remaining==0) { "extra or incomplete PNG data" }
    } finally { inflater.end() }
}
// Retain a bounded prefix on a streaming encoder failure; never retry or replace it.
private class BoundedPng:OutputStream() {
    private val data=ByteArrayOutputStream()
    override fun write(b:Int) { require(data.size()<MAX_PNG) { "PNG limit" }; data.write(b) }
    override fun write(b:ByteArray,off:Int,len:Int) {
        require(off>=0 && len>=0 && off<=b.size-len)
        val n=minOf(len,MAX_PNG-data.size()); data.write(b,off,n); require(n==len) { "PNG limit" }
    }
    fun bytes()=data.toByteArray()
}
internal data class FrameSubmission(val receipts:List<ByteArray>,val images:List<ByteArray>,val diagnostic:ByteArray?)
internal class RetainedResult(val attempt:CaptureAttempt<FrozenRgba>?,val retained:CapturedFrame<FrozenRgba>?,
    val archive:Path?,val reason:String,private val wire:ByteArray?,private val output:ByteArray?,
    private val diagnostic:ByteArray,val encodeCalls:Int) {
    val eligibleForReceiptCheck get()=reason=="ready for receipt check" && wire!=null && output!=null
    val visualQualified get()=false
    fun rawEncodedBytes()=output?.copyOf()
    // Failed/partial output is diagnostic evidence, never an eligible receipt. Use CP300 for actual consumption.
    fun submission()=FrameSubmission(if(eligibleForReceiptCheck) listOf(wire!!.copyOf()) else emptyList(),
        listOfNotNull(output?.copyOf()),if(eligibleForReceiptCheck) null else diagnostic.copyOf())
}
/** One invocation per instance; independent authority must enforce unique tickets across instances/processes.
 * Caller supplies observed metadata (no display inference). Freeze frame at capture callback return;
 * CP298 after-observation completes before disk I/O, encoding or receipt serialization. */
internal class RetainedCaptureOnce(private val ticket:ShotTicket,private val archiveRoot:Path) {
    private val used=AtomicBoolean(false)
    fun run(clock:()->Long,observe:()->CaptureSnapshot?,capture:()->CapturedFrame<FrozenRgba>?,
        encoder:(CapturedFrame<FrozenRgba>,OutputStream)->Unit=::encodeFrozenPng):RetainedResult {
        check(used.compareAndSet(false,true)) { "capture already attempted" }
        var retained:CapturedFrame<FrozenRgba>?=null
        var a:CaptureAttempt<FrozenRgba>?=null
        var dir:Path?=null; var output:ByteArray?=null; var wire:ByteArray?=null; var calls=0
        var reason="not completed"
        val observations=mutableListOf<CaptureSnapshot?>()
        fun diagnostics()="ticket=$ticket\nreason=$reason\nobservations=$observations\nattempt=$a\nretained=$retained\nretainedSha256=${retained?.payload?.copyBytes()?.let(::digest)}\nencodedSize=${output?.size}\nencodedSha256=${output?.let(::digest)}\nencodeCalls=$calls\nvisual_qualified=false\n".toByteArray(Charsets.UTF_8)
        fun save(name:String,b:ByteArray) { Files.write(dir!!.resolve(name),b,CREATE_NEW) }
        try {
            a=bracketCapture(clock,{
                val s=observe()?.let { it.copy(displays=it.displays.toList(),windowDisplayIds=it.windowDisplayIds.toList(),windows=it.windows.toList()) }
                observations.add(s); s
            },{ capture().also { retained=it } })
        } catch(e:Exception) { reason="bracket exception: ${e.javaClass.simpleName}" }
          catch(e:AssertionError) { reason="bracket assertion: ${e.javaClass.simpleName}" }
        try {
            require(archiveRoot.isAbsolute && archiveRoot.toRealPath()==archiveRoot)
            dir=Files.createTempDirectory(archiveRoot,"cp301-")
            retained?.let { save("retained-rgba.bin",it.payload.copyBytes()) }
            save("observations.txt",diagnostics())
            if(a!=null && !a.identityChecksPassed) reason="capture bracket rejected"
            if(a!=null && a.identityChecksPassed) {
                val f=a.frame.value!!
                require(f===retained) { "retained frame identity mismatch" }
                dimensions(f)
                val sink=BoundedPng()
                try { calls++; encoder(f,sink) } finally { output=sink.bytes() }
                checkFrozenPng(f,output!!)
                val b=ImageBinding(output.size,digest(output))
                val mapped=CaptureAttempt(a.before,CaptureStep(a.frame.startNs,a.frame.endNs,
                    CapturedFrame(b,f.displayId,f.scope,f.width,f.height),a.frame.error),a.after,a.problems)
                wire=encodeReceipt(CaptureReceipt(ticket,mapped))
                require(decodeReceipt(wire)==CaptureReceipt(ticket,mapped))
                reason="ready for receipt check"
            }
        } catch(e:Exception) { reason="capture encoding/archive failure: ${e.javaClass.simpleName}" }
          catch(e:AssertionError) { reason="capture encoding/archive assertion: ${e.javaClass.simpleName}" }
        try {
            if(dir!=null) {
                output?.let { save("encoded-attempt.bin",it) }
                wire?.let { save("receipt-attempt.bin",it) }
                save("outcome.txt",diagnostics())
            }
        } catch(e:Exception) { reason="final archive failure: ${e.javaClass.simpleName}" }
        return RetainedResult(a,retained,dir,reason,wire,output,diagnostics(),calls)
    }
}
