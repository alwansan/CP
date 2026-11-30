package cp.qa.player

// Synthetic scalar contract only. No original player, media, Android or I/O.
data class HostKey(val owner: Long, val episode: Long, val epoch: Long)
enum class Phase { IDLE, BUFFERING, READY, ENDED, ERROR }
data class Sample(
    val host: HostKey, val sequence: Long, val phase: Phase,
    val positionMs: Long?, val durationMs: Long?, val playing: Boolean,
    val speedMilli: Int?, val captionsAvailable: Boolean
)
data class Display(
    val host: HostKey, val sequence: Long, val phase: Phase,
    val positionMs: Long?, val durationMs: Long?, val progressPermille: Int?,
    val playing: Boolean, val speedMilli: Int?, val captionsAvailable: Boolean
)
sealed interface Surface {
    object NoHost : Surface
    data class Legacy(val host: HostKey, val identity: Long) : Surface
    data class Overlay(val legacy: Legacy, val display: Display) : Surface
}

// All operations are confined to the creating thread. Lease identity is by
// reference, not a caller-controlled numeric token. No action/callback API.
class PlayerProjection {
    class Lease internal constructor(internal val host: HostKey)
    private val thread = Thread.currentThread()
    private var legacy: Surface.Legacy? = null
    private var highestEpoch = 0L
    private var lifeSequence = 0L
    private var active = false
    private var lease: Lease? = null
    private var surfaceReady = false
    private var display: Display? = null

    private fun confined() = check(Thread.currentThread() === thread) { "wrong owner thread" }
    private fun invalidate() { lease = null; surfaceReady = false; display = null }
    private fun validHost(key: HostKey) = key.owner > 0 && key.episode > 0 && key.epoch > 0
    private fun current(token: Lease) = active && lease === token && legacy?.host == token.host

    // The supplied identities belong to this synthetic harness, not Android views.
    fun install(key: HostKey, legacyIdentity: Long): Boolean {
        confined()
        if (!validHost(key) || key.epoch <= highestEpoch || legacyIdentity <= 0) return false
        invalidate()
        highestEpoch = key.epoch
        legacy = Surface.Legacy(key, legacyIdentity)
        lifeSequence = 0L
        active = false
        return true
    }
    fun lifecycle(key: HostKey, sequence: Long, isActive: Boolean): Boolean {
        confined()
        if (legacy?.host != key || sequence <= lifeSequence) return false
        lifeSequence = sequence
        active = isActive
        if (!active) invalidate()
        return true
    }
    fun destroy(key: HostKey, sequence: Long): Boolean {
        confined()
        if (legacy?.host != key || sequence <= lifeSequence) return false
        invalidate()
        legacy = null
        active = false
        lifeSequence = sequence
        return true
    }
    fun open(key: HostKey): Lease? {
        confined()
        if (!active || legacy?.host != key || lease != null) return null
        return Lease(key).also { lease = it }
    }
    fun ready(token: Lease): Boolean {
        confined()
        if (!current(token) || surfaceReady) return false
        surfaceReady = true
        return true
    }
    fun publish(token: Lease, sample: Sample): Boolean {
        confined()
        if (!current(token) || sample.host != token.host || sample.sequence <= 0 ||
            sample.sequence <= (display?.sequence ?: 0L)) return false
        // Synthetic policy: unknown duration/position/speed stays unknown;
        // bounded arithmetic, not a mapping of original ExoPlayer state codes.
        val p = sample.positionMs
        val d = sample.durationMs
        val speed = sample.speedMilli
        if ((p != null && p < 0) || (d != null && d !in 1..Long.MAX_VALUE/1000) ||
            (p != null && d != null && p > d) || (speed != null && speed !in 250..4000) ||
            (sample.playing && sample.phase != Phase.READY)) {
            invalidate() // malformed current sample: fail closed to legacy
            return false
        }
        val progress = if (p == null || d == null) null else (p * 1000 / d).toInt()
        display = Display(sample.host, sample.sequence, sample.phase, p, d, progress,
            sample.playing, speed, sample.captionsAvailable)
        return true
    }
    fun close(token: Lease): Boolean {
        confined()
        if (!current(token)) return false
        invalidate()
        return true
    }
    fun surface(): Surface {
        confined()
        val original = legacy ?: return Surface.NoHost
        val frame = display
        return if (active && lease != null && surfaceReady && frame != null)
            Surface.Overlay(original, frame) else original
    }
}
