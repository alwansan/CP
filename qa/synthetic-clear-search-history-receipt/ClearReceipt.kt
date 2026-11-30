package cp.qa.clearreceipt

// Synthetic display ledger only; no command, callback, persistence or original owner.
enum class Phase { IDLE, CONFIRMING, DISMISSED, WAITING, COMMITTED, FAILED, CANCELLED, UNAVAILABLE }
enum class Result { COMMITTED, FAILED, CANCELLED, UNAVAILABLE }
enum class Provenance { SUPPLIED_OWNER, UNVERIFIED }
enum class Snapshot { UNKNOWN, EMPTY, NONEMPTY, UNAVAILABLE }
enum class Hint { JOB_FINISHED, LEGACY_SUCCESS_TEXT, DIALOG_DISMISSED }
sealed interface Event {
    data class Open(val ticket: Long) : Event
    data class Confirm(val ticket: Long) : Event
    data class Dismiss(val ticket: Long) : Event
    data class Visibility(val visible: Boolean) : Event
    data class Signal(val owner: String, val ticket: Long, val hint: Hint) : Event
    data class Receipt(val owner: String, val ticket: Long, val provenance: Provenance, val result: Result) : Event
    data class Observed(val owner: String, val generation: Long, val snapshot: Snapshot) : Event
}
data class Ledger(val owner: String, val visible: Boolean = true, val ticket: Long = 0,
                  val phase: Phase = Phase.IDLE, val confirmedIntents: Long = 0,
                  val generation: Long = 0, val snapshot: Snapshot = Snapshot.UNKNOWN) {
    init { require(owner.isNotBlank()) }
    val confirmationVisible: Boolean get() = visible && phase == Phase.CONFIRMING
    val display: Phase? get() = if (visible) phase else null
    val successVisible: Boolean get() = display == Phase.COMMITTED
    fun accept(e: Event): Ledger = when (e) {
        is Event.Open -> if (visible && e.ticket > ticket && phase != Phase.WAITING && phase != Phase.UNAVAILABLE && phase != Phase.CONFIRMING)
            copy(ticket = e.ticket, phase = Phase.CONFIRMING) else this
        is Event.Confirm -> if (confirmationVisible && e.ticket == ticket)
            copy(phase = Phase.WAITING, confirmedIntents = confirmedIntents + 1) else this
        is Event.Dismiss -> if (phase == Phase.CONFIRMING && e.ticket == ticket)
            copy(phase = Phase.DISMISSED) else this
        is Event.Visibility -> copy(visible = e.visible, phase = if (!e.visible && phase == Phase.CONFIRMING)
            Phase.DISMISSED else phase)
        is Event.Signal -> this // Even matching terminal-job/message/dismissal hints are not receipts.
        is Event.Receipt -> if ((phase == Phase.WAITING || phase == Phase.UNAVAILABLE) && e.owner == owner && e.ticket == ticket &&
            e.provenance == Provenance.SUPPLIED_OWNER) copy(phase = when (e.result) {
                Result.COMMITTED -> Phase.COMMITTED
                Result.FAILED -> Phase.FAILED
                Result.CANCELLED -> Phase.CANCELLED
                Result.UNAVAILABLE -> Phase.UNAVAILABLE
            }) else this
        is Event.Observed -> if (e.owner == owner && e.generation > generation)
            copy(generation = e.generation, snapshot = e.snapshot) else this
    }
}
