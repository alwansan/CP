package cp.qa.accountlists

// Tokens are supplied by the synthetic caller, never derived from row content.
class Owner
class RowKey

enum class Scope { FAVORITES, WATCH_LATER, WATCHED, SUBSCRIPTIONS, INBOX }
data class Generation(val owner: Owner, val scope: Scope, val number: Long)
data class Row(val key: RowKey?, val title: String)
enum class Continuation { MORE, END, UNKNOWN }
enum class Unknown { UNKNOWN }
data class InboxFacts(val total: Int?, val unread: Unknown = Unknown.UNKNOWN)
data class InboxRowFacts(val read: Unknown = Unknown.UNKNOWN, val delivery: Unknown = Unknown.UNKNOWN)
data class DisplayRow(val row: Row, val inbox: InboxRowFacts?)

enum class Status { IDLE, LOADING, VISIBLE_EMPTY, CONTENT, UNAVAILABLE, ERROR, PARTIAL_UNAVAILABLE, PARTIAL_ERROR, HIDDEN }
sealed interface Payload {
    data class Rows(val rows: List<Row>, val inboxTotal: Int?, val continuation: Continuation) : Payload
    object Unavailable : Payload
    object Error : Payload
}
data class Page(val generation: Generation, val index: Int, val payload: Payload)
data class View(val generation: Generation?, val status: Status, val rows: List<DisplayRow>,
                val inbox: InboxFacts?, val continuation: Continuation, val nextPage: Int?) {
    val visibleCount: Int get() = rows.size
}

// Single-threaded, in-memory display ledger. Observations are not requests or commands.
class ListProjection(private val owner: Owner) {
    private val thread = Thread.currentThread()
    private var high = -1L
    private var generation: Generation? = null
    private var status = Status.IDLE
    private var rows = emptyList<Row>()
    private var total: Int? = null
    private var continuation = Continuation.UNKNOWN
    private var next: Int? = null

    private fun confined() { check(Thread.currentThread() === thread) }

    fun observeGeneration(g: Generation): Boolean {
        confined()
        if (g.owner !== owner || g.number <= high) return false
        high = g.number
        generation = g
        status = Status.LOADING
        rows = emptyList()
        total = null
        continuation = Continuation.UNKNOWN
        next = 0
        return true
    }

    fun hide(g: Generation): Boolean {
        confined()
        if (g != generation) return false
        generation = null
        status = Status.HIDDEN
        rows = emptyList()
        total = null
        continuation = Continuation.UNKNOWN
        next = null
        return true
    }

    fun observe(page: Page): Boolean {
        confined()
        val g = generation ?: return false
        if (page.generation != g || page.index != next) return false
        when (val p = page.payload) {
            Payload.Unavailable, Payload.Error -> {
                status = if (p === Payload.Unavailable) {
                    if (page.index == 0) Status.UNAVAILABLE else Status.PARTIAL_UNAVAILABLE
                } else {
                    if (page.index == 0) Status.ERROR else Status.PARTIAL_ERROR
                }
                next = null
                continuation = Continuation.UNKNOWN
            }
            is Payload.Rows -> {
                val incoming = p.rows.toList()
                val count = rows.size.toLong() + incoming.size
                if (count > Int.MAX_VALUE) return false
                if (g.scope != Scope.INBOX && p.inboxTotal != null) return false
                if (p.inboxTotal != null && total != null && p.inboxTotal != total) return false
                val knownTotal = p.inboxTotal ?: total
                if (knownTotal != null && knownTotal.toLong() < count) return false
                if (p.continuation == Continuation.MORE && page.index == Int.MAX_VALUE) return false
                val keys = rows.mapNotNull { it.key }.toHashSet()
                if (incoming.any { it.key != null && !keys.add(it.key) }) return false
                rows = rows + incoming
                total = knownTotal
                status = if (rows.isEmpty()) Status.VISIBLE_EMPTY else Status.CONTENT
                continuation = p.continuation
                next = if (continuation == Continuation.MORE) page.index + 1 else null
            }
        }
        return true
    }

    fun view(): View {
        confined()
        val inbox = generation?.scope == Scope.INBOX
        return View(generation, status, rows.map { DisplayRow(it, if (inbox) InboxRowFacts() else null) },
            if (inbox) InboxFacts(total) else null, continuation, next)
    }
}
