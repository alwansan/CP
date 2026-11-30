package cp.qa.clearreceipt

private const val OWNER = "fixture-owner"
private var assertions = 0
private var cases = 0
private fun expect(value: Boolean, reason: String) { assertions++; check(value) { reason } }
private fun case(name: String, block: () -> Unit) { block(); cases++; println("PASS $name") }
private fun start() = Ledger(OWNER)
private fun open() = start().accept(Event.Open(1))
private fun waiting() = open().accept(Event.Confirm(1))
private fun receipt(result: Result, ticket: Long = 1, owner: String = OWNER,
                    provenance: Provenance = Provenance.SUPPLIED_OWNER) = Event.Receipt(owner, ticket, provenance, result)
private fun expected(result: Result) = when (result) {
    Result.COMMITTED -> Phase.COMMITTED
    Result.FAILED -> Phase.FAILED
    Result.CANCELLED -> Phase.CANCELLED
    Result.UNAVAILABLE -> Phase.UNAVAILABLE
}
fun main() {
    case("intent-and-confirmation") {
        val s = start()
        expect(s.accept(Event.Confirm(1)) == s, "no implicit confirmation")
        expect(s.accept(Event.Open(0)) == s, "positive ticket required")
        val o = open()
        expect(o.confirmationVisible && o.confirmedIntents == 0L && !o.successVisible, "open is intent only")
        expect(o.accept(Event.Open(2)) == o, "no second dialog")
        expect(o.accept(Event.Confirm(2)) == o, "wrong confirmation")
        expect(o.accept(receipt(Result.COMMITTED)) == o, "premature receipt")
        val w = waiting()
        expect(!w.confirmationVisible && w.confirmedIntents == 1L && w.phase == Phase.WAITING, "confirm once")
        expect(w.accept(Event.Confirm(1)) == w && w.accept(Event.Open(2)) == w, "no repeat while waiting")
    }
    case("local-dismiss-and-hidden-confirmation") {
        val o = open()
        expect(o.accept(Event.Dismiss(2)) == o, "wrong dismiss")
        for (d in listOf(o.accept(Event.Dismiss(1)), o.accept(Event.Visibility(false)))) {
            expect(d.phase == Phase.DISMISSED && d.confirmedIntents == 0L, "no confirmed request")
            expect(!d.confirmationVisible && !d.successVisible, "dismiss not success")
            val r = d.accept(Event.Visibility(true))
            expect(r.accept(Event.Confirm(1)) == r, "old confirmation rejected")
            expect(r.accept(receipt(Result.COMMITTED)) == r, "no receipt for dismissed intent")
            expect(r.accept(Event.Open(1)) == r, "no ticket reuse")
            expect(r.accept(Event.Open(2)).confirmationVisible, "explicit fresh intent")
        }
    }
    case("non-authoritative-hints-and-observations") {
        for (hint in Hint.entries) for (snapshot in Snapshot.entries) for (visible in listOf(true, false)) {
            val w = waiting().accept(Event.Visibility(visible))
            val events = listOf(Event.Signal(OWNER, 1, hint), Event.Observed(OWNER, 1, snapshot))
            for (order in listOf(events, events.reversed())) {
                var s = w
                for (e in order) { s = s.accept(e); expect(s.phase == Phase.WAITING && !s.successVisible, "hint/snapshot not receipt") }
                expect(s.snapshot == snapshot && s.confirmedIntents == 1L, "independent observation")
                expect(s.accept(Event.Visibility(true)).phase == Phase.WAITING, "reopen not success")
            }
        }
    }
    case("receipt-admission-matrix") {
        for (owner in listOf(OWNER, "wrong-owner")) for (ticket in listOf(0L, 1L, 2L))
            for (p in Provenance.entries) for (r in Result.entries) for (visible in listOf(true, false)) {
                val w = waiting().accept(Event.Visibility(visible))
                val s = w.accept(receipt(r, ticket, owner, p))
                val admitted = owner == OWNER && ticket == 1L && p == Provenance.SUPPLIED_OWNER
                expect(s.phase == if (admitted) expected(r) else Phase.WAITING, "exact receipt admission")
                expect(s.successVisible == (admitted && visible && r == Result.COMMITTED), "success predicate")
                expect(s.confirmedIntents == 1L && s.snapshot == Snapshot.UNKNOWN, "receipt not another intent or refresh")
                if (!admitted) expect(s == w, "ignored receipt has no effect")
            }
    }
    case("late-result-and-no-reissue") {
        for (r in Result.entries) {
            val w = waiting()
            val h = w.accept(Event.Visibility(false))
            expect(h.display == null && h.phase == Phase.WAITING, "hide is not owner cancellation")
            expect(h.accept(Event.Dismiss(1)) == h && h.accept(Event.Confirm(1)) == h, "no local repeat/cancel")
            val t = h.accept(receipt(r))
            expect(t.display == null && t.phase == expected(r), "late receipt retained without visible notice")
            val v = t.accept(Event.Visibility(true))
            expect(v.display == expected(r) && v.confirmedIntents == 1L, "same in-memory request on reopen")
            expect(v.successVisible == (r == Result.COMMITTED), "correct reopened result")
            expect(v.accept(Event.Confirm(1)) == v && v.accept(Event.Open(1)) == v, "no automatic repeat")
        }
    }
    case("first-authoritative-terminal-wins") {
        for (first in Result.entries.filter { it != Result.UNAVAILABLE }) for (late in Result.entries) {
            val t = waiting().accept(receipt(first))
            expect(t.accept(receipt(late)) == t, "duplicate or conflicting receipt ignored")
            val o = t.accept(Event.Open(2))
            expect(o.phase == Phase.CONFIRMING && !o.successVisible && o.confirmedIntents == 1L, "explicit fresh intent resets notice")
            val w = o.accept(Event.Confirm(2))
            expect(w.confirmedIntents == 2L && w.phase == Phase.WAITING, "second explicit confirmation")
            expect(w.accept(receipt(late)) == w, "old result cannot complete new ticket")
            expect(w.accept(receipt(late, 2)).phase == expected(late), "matching new result")
        }
    }
    case("unavailable-is-not-terminal") {
        val u = waiting().accept(receipt(Result.UNAVAILABLE))
        expect(u.phase == Phase.UNAVAILABLE && !u.successVisible, "unavailable is unknown outcome")
        expect(u.accept(Event.Open(2)) == u && u.accept(Event.Confirm(1)) == u, "no retry while outcome unknown")
        expect(u.accept(receipt(Result.UNAVAILABLE)) == u, "duplicate unavailable")
        expect(u.accept(receipt(Result.COMMITTED, 2)) == u, "wrong late ticket")
        expect(u.accept(receipt(Result.COMMITTED, provenance = Provenance.UNVERIFIED)) == u, "unverified late result")
        for (r in Result.entries.filter { it != Result.UNAVAILABLE }) for (visible in listOf(true, false)) {
            val s = u.accept(Event.Visibility(visible)).accept(receipt(r))
            expect(s.phase == expected(r) && s.confirmedIntents == 1L, "late owner terminal resolves same ticket")
            expect(s.successVisible == (visible && r == Result.COMMITTED), "late success only if visible")
        }
    }
    case("refresh-independent-of-receipt") {
        for (r in Result.entries) for (snapshot in Snapshot.entries) {
            val t = waiting().accept(receipt(r))
            val s = t.accept(Event.Observed(OWNER, 2, snapshot))
            expect(s.snapshot == snapshot && s.phase == expected(r), "refresh neither proves nor erases receipt")
            for (bad in listOf(Event.Observed(OWNER, 1, Snapshot.EMPTY), Event.Observed(OWNER, 2, Snapshot.EMPTY),
                Event.Observed("wrong-owner", 3, Snapshot.EMPTY))) expect(s.accept(bad) == s, "stale or wrong owner observation")
            expect(s.accept(Event.Observed(OWNER, 3, Snapshot.NONEMPTY)).phase == expected(r), "new insertion not receipt rollback")
        }
    }
    case("no-receipt-in-inactive-phases") {
        for (s in listOf(start(), open(), open().accept(Event.Dismiss(1)))) for (r in Result.entries) {
            expect(s.accept(receipt(r, s.ticket)) == s, "no receipt without active confirmation")
            expect(!s.successVisible, "inactive not success")
        }
    }
    println("CP_SYNTHETIC_CLEAR_RECEIPT_PASS cases=$cases assertions=$assertions receipt_matrix=96 hint_observation_orders=48 terminal_pairs=12 runtime=JVM owner=synthetic")
}
