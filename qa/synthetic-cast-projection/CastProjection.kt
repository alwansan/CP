package cp.qa.castdisplay

// Synthetic IDs only. No Android, network, media, provider or service dependency.
data class Host(val owner: Long, val epoch: Long)
enum class Route { CAST, DLNA }
enum class Phase { UNKNOWN, UNAVAILABLE, CONNECTING, CONNECTED, DISCONNECTED }
data class Scope(val route: Route, val generation: Long, val session: Long?)
data class Sample(val host: Host, val scope: Scope, val sequence: Long, val phase: Phase)
data class Frame(val scope: Scope, val sequence: Long, val phase: Phase)
sealed interface Surface {
    object NoHost : Surface
    data class Legacy(val host: Host, val identity: Long) : Surface
    data class Overlay(val legacy: Legacy, val frame: Frame) : Surface
}

// One local host, one route/session scope, one reference-identity lease.
// Sequence and terminal-state watermarks survive close/pause within a scope.
// This is a proposed synthetic policy, not a mapping of original SDK states.
class CastProjection {
    class Lease internal constructor(internal val host: Host, internal val scope: Scope)
    private val thread = Thread.currentThread()
    private var legacy: Surface.Legacy? = null
    private var epoch = 0L
    private var life = 0L
    private var active = false
    private var scope: Scope? = null
    private var generation = 0L
    private var sequence = 0L
    private var last: Phase? = null
    private var lease: Lease? = null
    private var ready = false
    private var frame: Frame? = null

    private fun confined() = check(Thread.currentThread() === thread) { "wrong owner thread" }
    private fun invalidate() { lease = null; ready = false; frame = null }
    private fun resetScope() { invalidate(); scope = null; generation = 0; sequence = 0; last = null }
    private fun current(token: Lease) = active && lease === token && legacy?.host == token.host && scope == token.scope

    fun install(host: Host, identity: Long): Boolean {
        confined()
        if (host.owner <= 0 || host.epoch <= epoch || identity <= 0) return false
        resetScope()
        epoch = host.epoch; life = 0; active = false
        legacy = Surface.Legacy(host, identity)
        return true
    }
    fun lifecycle(host: Host, revision: Long, visible: Boolean): Boolean {
        confined()
        if (legacy?.host != host || revision <= life) return false
        life = revision; active = visible
        if (!active) invalidate()
        return true
    }
    fun destroy(host: Host, revision: Long): Boolean {
        confined()
        if (legacy?.host != host || revision <= life) return false
        resetScope(); legacy = null; active = false; life = revision
        return true
    }
    // Explicit replacement: never adopt identity from incoming samples.
    fun bind(host: Host, next: Scope): Boolean {
        confined()
        if (!active || legacy?.host != host || next.generation <= generation ||
            (next.session != null && next.session <= 0)) return false
        invalidate(); scope = next; generation = next.generation; sequence = 0; last = null
        return true
    }
    fun open(host: Host, expected: Scope): Lease? {
        confined()
        if (!active || legacy?.host != host || scope != expected || lease != null) return null
        return Lease(host, expected).also { lease = it }
    }
    fun ready(token: Lease): Boolean {
        confined()
        if (!current(token) || ready) return false
        ready = true
        return true
    }
    private fun valid(phase: Phase, session: Long?): Boolean {
        if (session == null) return phase == Phase.UNKNOWN || phase == Phase.UNAVAILABLE
        if (phase == Phase.UNAVAILABLE) return false
        if (last == Phase.DISCONNECTED) return phase == Phase.DISCONNECTED
        if (last == Phase.CONNECTED && phase == Phase.CONNECTING) return false
        return true
    }
    fun publish(token: Lease, sample: Sample): Boolean {
        confined()
        if (!current(token) || sample.host != token.host || sample.scope != token.scope ||
            sample.sequence <= sequence) return false
        sequence = sample.sequence // Consume a fresh malformed revision; never replay it.
        if (!valid(sample.phase, token.scope.session)) { invalidate(); return false }
        // UNKNOWN is displayed honestly, but cannot erase connected/terminal history.
        if (sample.phase != Phase.UNKNOWN) last = sample.phase
        frame = Frame(token.scope, sample.sequence, sample.phase)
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
        val f = frame
        return if (active && lease != null && ready && f != null) Surface.Overlay(original, f) else original
    }
}
