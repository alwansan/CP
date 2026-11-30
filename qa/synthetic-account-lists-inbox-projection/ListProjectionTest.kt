package cp.qa.accountlists

private var assertions = 0
private var cases = 0
private fun expect(value: Boolean) { assertions++; check(value) { "assertion $assertions" } }
private fun case(name: String, block: () -> Unit) {
    val before = assertions
    block(); cases++
    println("CASE $name checks=${assertions-before}")
}
private fun page(g: Generation, n: Int, rows: List<Row> = emptyList(), total: Int? = null,
                 more: Continuation = Continuation.END) = Page(g, n, Payload.Rows(rows, total, more))
private fun reject(p: ListProjection, report: Page) {
    val before = p.view(); expect(!p.observe(report)); expect(p.view() == before)
}
private fun rejectGeneration(p: ListProjection, g: Generation) {
    val before = p.view(); expect(!p.observeGeneration(g)); expect(p.view() == before)
}
private fun facts(p: ListProjection, total: Int?, visible: Int) {
    val v = p.view()
    expect(v.inbox == InboxFacts(total)); expect(v.visibleCount == visible)
    expect(v.rows.all { it.inbox == InboxRowFacts() })
}
fun main() {
    case("scope_and_initial_states") {
        for (scope in Scope.values()) {
            val o = Owner(); val p = ListProjection(o); val g = Generation(o, scope, 0)
            expect(p.view().status == Status.IDLE); expect(p.view().inbox == null)
            reject(p, page(g, 0)); expect(p.observeGeneration(g)); expect(p.view().status == Status.LOADING)
            expect(p.view().nextPage == 0); expect(p.view().visibleCount == 0)
            expect(p.view().inbox == if (scope == Scope.INBOX) InboxFacts(null) else null)
            expect(p.observe(page(g, 0))); expect(p.view().status == Status.VISIBLE_EMPTY)
            expect(p.view().continuation == Continuation.END); expect(p.view().nextPage == null)
            reject(p, page(g, 0)); reject(p, page(g, 1))
        }
    }
    case("owner_scope_generation") {
        val o = Owner(); val p = ListProjection(o); val foreign = Owner()
        for (scope in Scope.values()) {
            val g = Generation(o, scope, scope.ordinal.toLong())
            expect(p.observeGeneration(g)); rejectGeneration(p, g)
            rejectGeneration(p, Generation(o, scope, -1)); rejectGeneration(p, Generation(foreign, scope, 99))
            for (other in Scope.values()) if (scope != other) reject(p, page(g.copy(scope = other), 0))
            reject(p, page(g.copy(owner = foreign), 0)); reject(p, page(g.copy(number = g.number + 1), 0))
            reject(p, page(g.copy(number = g.number - 1), 0)); expect(p.observe(page(g, 0, listOf(Row(null, "fixture")))))
            expect(p.view().visibleCount == 1)
        }
        val back = Generation(o, Scope.FAVORITES, 5)
        expect(p.observeGeneration(back)); expect(p.view().visibleCount == 0)
        reject(p, page(back.copy(number = 0), 0)); rejectGeneration(p, back.copy(number = 0))
    }
    case("ordered_pages_and_replay") {
        val o = Owner(); val p = ListProjection(o); val g = Generation(o, Scope.WATCH_LATER, 0)
        val rows = List(4) { Row(RowKey(), "fixture") }
        expect(p.observeGeneration(g)); reject(p, page(g, -1)); reject(p, page(g, 2))
        for (i in rows.indices) {
            val c = if (i == rows.lastIndex) Continuation.END else Continuation.MORE
            val report = page(g, i, listOf(rows[i]), more = c)
            expect(p.observe(report)); expect(p.view().rows.map { it.row } == rows.take(i+1))
            reject(p, report); reject(p, page(g, i+2))
        }
        reject(p, page(g, 4)); expect(p.view().nextPage == null); expect(p.view().inbox == null)
    }
    case("supplied_identity_only") {
        val o = Owner(); val p = ListProjection(o); val g = Generation(o, Scope.INBOX, 0)
        val a = RowKey(); val b = RowKey(); val x = Row(null, "same"); val y = Row(null, "same")
        expect(p.observeGeneration(g)); reject(p, page(g, 0, listOf(Row(a,"one"), Row(a,"two"))))
        expect(p.observe(page(g, 0, listOf(Row(a,"same"), x, y), 8, Continuation.MORE)))
        reject(p, page(g, 1, listOf(Row(a,"changed")), 8)); reject(p, page(g, 1, listOf(Row(b,"x"), Row(b,"x")), 8))
        expect(p.observe(page(g, 1, listOf(Row(b,"same"), x), 8)))
        expect(p.view().rows.map { it.row.key } == listOf(a, null, null, b, null)); facts(p, 8, 5)
        expect(p.observeGeneration(g.copy(number = 1))); expect(p.observe(page(g.copy(number = 1), 0, listOf(Row(a,"same")))))
        facts(p, null, 1)
    }
    case("inbox_total_and_unknowns") {
        val o = Owner(); val p = ListProjection(o); val g = Generation(o, Scope.INBOX, 0)
        expect(p.observeGeneration(g)); reject(p, page(g, 0, total = -1)); reject(p, page(g, 0, listOf(Row(null,"x")), 0))
        expect(p.observe(page(g, 0, List(32) { Row(null,"synthetic") }, 100, Continuation.MORE))); facts(p, 100, 32)
        reject(p, page(g, 1, total = 99)); reject(p, page(g, 1, List(69) { Row(null,"x") }))
        expect(p.observe(page(g, 1, listOf(Row(null,"x"))))); facts(p, 100, 33)
        val next = g.copy(number = 1); expect(p.observeGeneration(next)); facts(p, null, 0)
        expect(p.observe(page(next, 0, emptyList(), 7))); facts(p, 7, 0); expect(p.view().status == Status.VISIBLE_EMPTY)
        val zero = g.copy(number = 2); expect(p.observeGeneration(zero)); expect(p.observe(page(zero, 0, total = 0))); facts(p, 0, 0)
        val unknown = g.copy(number = 3); expect(p.observeGeneration(unknown)); expect(p.observe(page(unknown, 0, listOf(Row(null,"x")), more = Continuation.MORE))); facts(p, null, 1)
        expect(p.observe(page(unknown, 1, total = 8))); facts(p, 8, 1)
        for (scope in Scope.values().filter { it != Scope.INBOX }) {
            val other = Generation(o, scope, 4L + scope.ordinal); expect(p.observeGeneration(other))
            reject(p, page(other, 0, total = 0)); expect(p.observe(page(other, 0))); expect(p.view().inbox == null)
        }
    }
    case("error_unavailable_and_partial") {
        for (scope in Scope.values()) for (failure in listOf(Payload.Error, Payload.Unavailable)) for (prior in 0..2) {
            val o = Owner(); val p = ListProjection(o); val g = Generation(o, scope, 0)
            expect(p.observeGeneration(g))
            if (prior > 0) expect(p.observe(page(g, 0, List(prior-1) { Row(null,"fixture") }, if (scope == Scope.INBOX) 5 else null, Continuation.MORE)))
            val before = p.view(); val n = if (prior == 0) 0 else 1; val report = Page(g, n, failure)
            expect(p.observe(report)); val v = p.view()
            val expected = when (failure) {
                Payload.Error -> if (prior == 0) Status.ERROR else Status.PARTIAL_ERROR
                else -> if (prior == 0) Status.UNAVAILABLE else Status.PARTIAL_UNAVAILABLE
            }
            expect(v.status == expected); expect(v.rows == before.rows); expect(v.inbox == before.inbox)
            expect(v.nextPage == null); expect(v.continuation == Continuation.UNKNOWN)
            reject(p, report); reject(p, page(g, n)); reject(p, page(g, n+1))
            val newer = g.copy(number = 1); expect(p.observeGeneration(newer)); reject(p, report)
            expect(p.view().status == Status.LOADING); expect(p.view().visibleCount == 0)
        }
    }
    case("continuation_and_empty") {
        for (scope in Scope.values()) for (c in Continuation.values()) for (count in 0..2) {
            val o = Owner(); val p = ListProjection(o); val g = Generation(o, scope, 0)
            expect(p.observeGeneration(g)); expect(p.observe(page(g, 0, List(count) { Row(null,"fixture") }, more = c)))
            expect(p.view().status == if (count == 0) Status.VISIBLE_EMPTY else Status.CONTENT)
            expect(p.view().continuation == c); expect(p.view().nextPage == if (c == Continuation.MORE) 1 else null)
            if (c == Continuation.MORE) expect(p.observe(page(g, 1))) else reject(p, page(g, 1))
            expect(p.view().visibleCount == count); reject(p, page(g, 0))
        }
    }
    case("hide_and_reentry") {
        val o = Owner(); val p = ListProjection(o); val g = Generation(o, Scope.INBOX, 0)
        expect(p.observeGeneration(g)); expect(p.observe(page(g, 0, listOf(Row(null,"x")), 9, Continuation.MORE)))
        val before = p.view(); expect(!p.hide(g.copy(number = 1))); expect(p.view() == before)
        expect(p.hide(g)); expect(p.view().status == Status.HIDDEN); expect(p.view().generation == null); expect(p.view().inbox == null); expect(p.view().visibleCount == 0)
        expect(!p.hide(g)); reject(p, page(g, 1)); rejectGeneration(p, g)
        val next = g.copy(number = 1); expect(p.observeGeneration(next)); reject(p, Page(g, 1, Payload.Error)); facts(p, null, 0)
        expect(p.observe(page(next, 0))); facts(p, null, 0)
    }
    case("copy_and_repeated_display") {
        val o = Owner(); val p = ListProjection(o); val g = Generation(o, Scope.INBOX, 0)
        val input = mutableListOf(Row(null,"a"), Row(null,"b")); expect(p.observeGeneration(g))
        expect(p.observe(page(g, 0, input, 9, Continuation.MORE))); val before = p.view(); input.clear()
        expect(p.view() == before); (p.view().rows as MutableList).clear(); expect(p.view() == before)
        repeat(100) { expect(p.view() == before) }
        expect(p.observe(page(g, 1, listOf(Row(null,"c"))))); expect(before.visibleCount == 2); facts(p, 9, 3)
    }
    case("bounds_and_thread") {
        val o = Owner(); val p = ListProjection(o); val g = Generation(o, Scope.INBOX, Long.MAX_VALUE)
        rejectGeneration(p, g.copy(number = Long.MIN_VALUE)); expect(p.observeGeneration(g)); rejectGeneration(p, g)
        val failures = BooleanArray(4)
        val t = Thread {
            val actions = listOf<() -> Any>({ p.view() }, { p.observeGeneration(g) }, { p.observe(page(g, 0)) }, { p.hide(g) })
            actions.forEachIndexed { i, a -> try { a() } catch (_: IllegalStateException) { failures[i] = true } }
        }
        t.start(); t.join(); expect(failures.all { it }); expect(p.view().status == Status.LOADING)
        expect(p.observe(page(g, 0, total = Int.MAX_VALUE))); facts(p, Int.MAX_VALUE, 0)
        expect(p.hide(g)); rejectGeneration(p, g.copy(number = Long.MIN_VALUE)); rejectGeneration(p, g)
    }
    println("CP_ACCOUNT_LIST_INBOX_DISPLAY_JVM_PASS cases=$cases assertions=$assertions runtime=JVM source=synthetic actions=none")
}
