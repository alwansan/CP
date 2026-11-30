package cp.qa.backup

/** Synthetic display ledger only. No dispatcher, callback, URI, file or owner API. */
class BackupProjection(private val owner: Owner) {
    class Owner
    class ViewLease internal constructor()
    class Attempt(val ordinal: Long, val kind: Kind)
    enum class Kind { EXPORT_FOLDER, EXPORT_DOCUMENT, IMPORT }
    enum class Decision { ACCEPT, DECLINE }
    enum class Phase {
        INTENT_RECORDED, CONFIRMATION_REQUIRED, PICKER_OPEN, SELECTION_REPORTED,
        SNAPSHOTTING, EXPORT_WRITING, EXPORTED, EXPORT_UNCERTAIN,
        VALIDATING, VALIDATED, VALIDATION_REJECTED, COMMITTING, COMMIT_UNKNOWN,
        COMMITTED, PROJECTING, PROJECTION_REPORTED, PROJECTION_INCOMPLETE,
        CANCELLED, REJECTED
    }
    data class Display(val kind: Kind?, val lastKnown: Phase?, val decision: Decision?,
                       val unverified: Boolean, val ownerReady: Boolean, val startEnabled: Boolean) {
        val confirmationEnabled: Boolean get() = !unverified && !ownerReady &&
            lastKnown == Phase.CONFIRMATION_REQUIRED && decision == null
    }

    private val thread = Thread.currentThread()
    private var lease: ViewLease? = null
    private var viewRevision = 0L
    private var ownerSequence = 0L
    private var lastOrdinal = 0L
    private var attempt: Attempt? = null
    private var phase: Phase? = null
    private var decision: Decision? = null
    private var unverified = false
    private var ready = false

    private fun confined() { check(Thread.currentThread() === thread) }
    private fun canStart() = ready && ownerSequence < Long.MAX_VALUE && lastOrdinal < Long.MAX_VALUE
    private fun terminal(p: Phase?) = p in setOf(Phase.EXPORTED, Phase.EXPORT_UNCERTAIN,
        Phase.VALIDATION_REJECTED, Phase.COMMIT_UNKNOWN, Phase.PROJECTION_REPORTED,
        Phase.PROJECTION_INCOMPLETE, Phase.CANCELLED, Phase.REJECTED)

    fun attach(revision: Long): ViewLease? {
        confined()
        if (revision <= viewRevision) return null
        viewRevision = revision
        return ViewLease().also { lease = it }
    }
    fun detach(view: ViewLease): Boolean {
        confined()
        if (view !== lease) return false
        lease = null
        return true // Never changes the observed owner attempt or readiness.
    }
    fun display(view: ViewLease): Display? {
        confined()
        return if (view === lease) Display(attempt?.kind, phase, decision, unverified, ready, canStart()) else null
    }

    /** Supplied owner readiness is independent from outcome, not proof of rollback or cleanup. */
    fun ownerReady(from: Owner, key: Attempt?, sequence: Long): Boolean {
        confined()
        if (from !== owner || key !== attempt || sequence <= ownerSequence || ready) return false
        if (attempt != null && !terminal(phase) && !unverified) return false
        ownerSequence = sequence
        ready = true
        return true
    }

    /** Local explicit gesture receipt only. No action is emitted. */
    fun recordIntent(view: ViewLease, key: Attempt): Boolean {
        confined()
        if (view !== lease || !canStart() || key.ordinal <= lastOrdinal) return false
        lastOrdinal = key.ordinal
        attempt = key
        phase = Phase.INTENT_RECORDED
        decision = null
        unverified = false
        ready = false
        return true
    }
    /** An explicit decision, not an assertion that a real dialog or picker executed. */
    fun recordDecision(view: ViewLease, key: Attempt, value: Decision): Boolean {
        confined()
        if (view !== lease || key !== attempt || key.kind != Kind.IMPORT || ready || unverified ||
            phase != Phase.CONFIRMATION_REQUIRED || decision != null) return false
        decision = value
        return true
    }

    /** Facts are supplied independently by a synthetic owner. No result contains a URI or bytes. */
    fun observe(from: Owner, key: Attempt, sequence: Long, next: Phase): Boolean {
        confined()
        if (from !== owner || key !== attempt || ready || unverified || terminal(phase) ||
            sequence <= ownerSequence) return false
        ownerSequence = sequence // A malformed fresh current report cannot be overtaken by an older one.
        if (!allowed(key.kind, phase, next)) {
            unverified = true // Keep last known phase, not a false rollback/success claim.
            return false
        }
        phase = next
        return true
    }

    private fun allowed(kind: Kind, previous: Phase?, next: Phase): Boolean = when (previous) {
        Phase.INTENT_RECORDED -> next == Phase.REJECTED ||
            if (kind == Kind.IMPORT) next == Phase.CONFIRMATION_REQUIRED else next == Phase.PICKER_OPEN
        Phase.CONFIRMATION_REQUIRED -> next == Phase.CANCELLED || next == Phase.REJECTED ||
            (decision == Decision.ACCEPT && next == Phase.PICKER_OPEN)
        Phase.PICKER_OPEN -> next in setOf(Phase.SELECTION_REPORTED, Phase.CANCELLED, Phase.REJECTED)
        Phase.SELECTION_REPORTED -> if (kind == Kind.IMPORT) next == Phase.VALIDATING else next == Phase.SNAPSHOTTING
        Phase.SNAPSHOTTING -> next in setOf(Phase.EXPORT_WRITING, Phase.EXPORT_UNCERTAIN)
        Phase.EXPORT_WRITING -> next in setOf(Phase.EXPORTED, Phase.EXPORT_UNCERTAIN)
        Phase.VALIDATING -> next in setOf(Phase.VALIDATED, Phase.VALIDATION_REJECTED)
        Phase.VALIDATED -> next in setOf(Phase.COMMITTING, Phase.VALIDATION_REJECTED)
        Phase.COMMITTING -> next in setOf(Phase.COMMITTED, Phase.COMMIT_UNKNOWN)
        Phase.COMMITTED -> next in setOf(Phase.PROJECTING, Phase.PROJECTION_INCOMPLETE)
        Phase.PROJECTING -> next in setOf(Phase.PROJECTION_REPORTED, Phase.PROJECTION_INCOMPLETE)
        else -> false
    }
}
