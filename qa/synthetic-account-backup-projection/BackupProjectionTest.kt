package cp.qa.backup

import cp.qa.backup.BackupProjection.*
import cp.qa.backup.BackupProjection.Kind.*
import cp.qa.backup.BackupProjection.Phase.*
import cp.qa.backup.BackupProjection.Decision.*

private var checks = 0
private var cases = 0
private fun expect(value: Boolean) { checks++; check(value) { "assertion $checks" } }
private fun case(name: String, body: () -> Unit) {
    val before = checks
    body(); cases++; println("PASS $name checks=${checks - before}")
}
private class Fixture(val kind: Kind) {
    val owner = Owner()
    val model = BackupProjection(owner)
    var view = model.attach(1)!!
    val key = Attempt(1, kind)
    var seq = 1L
    init { expect(model.ownerReady(owner, null, seq)); expect(model.recordIntent(view, key)) }
    fun event(p: Phase) = model.observe(owner, key, ++seq, p)
    fun show() = model.display(view)!!
    fun advance(vararg phases: Phase) { phases.forEach { expect(event(it)) } }
    fun pick() {
        if (kind == IMPORT) {
            advance(CONFIRMATION_REQUIRED); expect(model.recordDecision(view, key, ACCEPT))
        }
        advance(PICKER_OPEN, SELECTION_REPORTED)
    }
    fun validating() { pick(); advance(VALIDATING) }
    fun committed() { validating(); advance(VALIDATED, COMMITTING, COMMITTED) }
    fun release() = model.ownerReady(owner, key, ++seq)
}
private val terminals = setOf(EXPORTED, EXPORT_UNCERTAIN, VALIDATION_REJECTED, COMMIT_UNKNOWN,
    PROJECTION_REPORTED, PROJECTION_INCOMPLETE, CANCELLED, REJECTED)

// Independent expected graph. A path is an ordered list of supplied facts, not an operation.
private data class Node(val path: List<Phase>, val outgoing: Set<Phase>, val consent: Decision? = null)
private fun graph(kind: Kind): List<Node> {
    val import = kind == IMPORT
    val prefix = if (import) listOf(CONFIRMATION_REQUIRED) else emptyList()
    val picker = prefix + PICKER_OPEN
    val selected = picker + SELECTION_REPORTED
    val nodes = mutableListOf(Node(emptyList(), setOf(REJECTED, if (import) CONFIRMATION_REQUIRED else PICKER_OPEN)))
    if (import) {
        nodes += Node(prefix, setOf(CANCELLED, REJECTED))
        nodes += Node(prefix, setOf(CANCELLED, REJECTED), DECLINE)
        nodes += Node(prefix, setOf(CANCELLED, REJECTED, PICKER_OPEN), ACCEPT)
    }
    nodes += Node(picker, setOf(SELECTION_REPORTED, CANCELLED, REJECTED))
    nodes += Node(selected, setOf(if (import) VALIDATING else SNAPSHOTTING))
    if (import) {
        val v = selected + VALIDATING
        val valid = v + VALIDATED
        val commit = valid + COMMITTING
        val committed = commit + COMMITTED
        val projecting = committed + PROJECTING
        nodes += listOf(Node(v, setOf(VALIDATED, VALIDATION_REJECTED)),
            Node(valid, setOf(COMMITTING, VALIDATION_REJECTED)), Node(commit, setOf(COMMITTED, COMMIT_UNKNOWN)),
            Node(committed, setOf(PROJECTING, PROJECTION_INCOMPLETE)),
            Node(projecting, setOf(PROJECTION_REPORTED, PROJECTION_INCOMPLETE)))
    } else {
        val snapshot = selected + SNAPSHOTTING
        nodes += Node(snapshot, setOf(EXPORT_WRITING, EXPORT_UNCERTAIN))
        nodes += Node(snapshot + EXPORT_WRITING, setOf(EXPORTED, EXPORT_UNCERTAIN))
    }
    // Exercise terminal absorption for every reachable terminal path.
    return nodes + nodes.flatMap { n -> n.outgoing.filter { it in terminals }.map { Node(n.path + it, emptySet(), n.consent) } }
}
private fun Fixture.follow(node: Node) {
    for (p in node.path) {
        if (kind == IMPORT && p == PICKER_OPEN) expect(model.recordDecision(view, key, ACCEPT))
        advance(p)
    }
    if (show().lastKnown == CONFIRMATION_REQUIRED && node.consent != null)
        expect(model.recordDecision(view, key, node.consent))
}

fun main() {
    case("initial readiness and repeated display") {
        val o = Owner(); val m = BackupProjection(o); val v = m.attach(1)!!; val k = Attempt(1, IMPORT)
        expect(!m.display(v)!!.startEnabled); expect(!m.recordIntent(v, k)); expect(!m.ownerReady(Owner(), null, 99))
        expect(!m.ownerReady(o, null, 0)); expect(m.ownerReady(o, null, 1)); expect(!m.ownerReady(o, null, 2))
        repeat(100) { expect(m.display(v) == Display(null, null, null, false, true, true)) }
        expect(m.recordIntent(v, k)); repeat(100) { expect(m.display(v)!!.lastKnown == INTENT_RECORDED) }
        expect(!m.recordIntent(v, Attempt(2, EXPORT_FOLDER))); expect(!m.ownerReady(o, null, 2))
    }
    case("explicit import confirmation and cancellation") {
        val f = Fixture(IMPORT); expect(!f.model.recordDecision(f.view, f.key, ACCEPT))
        f.advance(CONFIRMATION_REQUIRED); expect(f.show().confirmationEnabled)
        expect(f.model.recordDecision(f.view, f.key, DECLINE)); expect(!f.show().confirmationEnabled)
        expect(!f.model.recordDecision(f.view, f.key, ACCEPT)); f.advance(CANCELLED)
        expect(!f.show().startEnabled); expect(f.release()); expect(f.show().lastKnown == CANCELLED)
        expect(f.show().startEnabled); expect(f.model.recordIntent(f.view, Attempt(2, IMPORT)))
        expect(f.show().decision == null)
    }
    case("export snapshot and explicit alternative document") {
        val f = Fixture(EXPORT_FOLDER); f.pick(); f.advance(SNAPSHOTTING, EXPORT_UNCERTAIN)
        val alt = Attempt(2, EXPORT_DOCUMENT); expect(!f.model.recordIntent(f.view, alt))
        expect(f.release()); expect(f.show().lastKnown == EXPORT_UNCERTAIN)
        expect(f.model.recordIntent(f.view, alt)); expect(f.show().kind == EXPORT_DOCUMENT)
        expect(!f.event(EXPORTED)); expect(f.model.observe(f.owner, alt, ++f.seq, PICKER_OPEN))
        expect(f.model.observe(f.owner, alt, ++f.seq, SELECTION_REPORTED))
        expect(f.model.observe(f.owner, alt, ++f.seq, SNAPSHOTTING))
        expect(f.model.observe(f.owner, alt, ++f.seq, EXPORT_WRITING))
        expect(f.model.observe(f.owner, alt, ++f.seq, EXPORTED))
        expect(!f.show().startEnabled)
    }
    case("commit is not projection and partial result retained") {
        val f = Fixture(IMPORT); f.committed(); expect(f.show().lastKnown == COMMITTED)
        expect(!f.show().startEnabled); expect(!f.release()); f.advance(PROJECTING, PROJECTION_INCOMPLETE)
        expect(!f.show().startEnabled); expect(f.release()); expect(f.show().lastKnown == PROJECTION_INCOMPLETE)
        expect(!f.event(PROJECTION_REPORTED)); expect(f.show().lastKnown == PROJECTION_INCOMPLETE)
    }
    case("hidden view does not cancel owner and late UI is rejected") {
        val f = Fixture(IMPORT); f.advance(CONFIRMATION_REQUIRED); val old = f.view
        expect(f.model.detach(old)); expect(f.model.display(old) == null)
        expect(!f.model.recordDecision(old, f.key, ACCEPT)); expect(!f.model.recordIntent(old, Attempt(2, IMPORT)))
        expect(f.model.attach(1) == null); f.view = f.model.attach(2)!!
        expect(f.show().confirmationEnabled); expect(!f.model.detach(old))
        expect(f.model.recordDecision(f.view, f.key, ACCEPT)); expect(f.model.detach(f.view))
        f.advance(PICKER_OPEN, SELECTION_REPORTED, VALIDATING, VALIDATED, COMMITTING, COMMITTED, PROJECTING, PROJECTION_REPORTED)
        expect(f.release()); f.view = f.model.attach(3)!!
        expect(f.show().lastKnown == PROJECTION_REPORTED); expect(f.show().startEnabled)
    }
    case("foreign keys and stale owner sequence") {
        val f = Fixture(EXPORT_FOLDER); val fake = Attempt(1, EXPORT_FOLDER)
        expect(!f.model.observe(Owner(), f.key, Long.MAX_VALUE, PICKER_OPEN))
        expect(!f.model.observe(f.owner, fake, Long.MAX_VALUE, PICKER_OPEN))
        expect(!f.model.observe(f.owner, f.key, 1, PICKER_OPEN)); f.advance(PICKER_OPEN)
        expect(!f.model.observe(f.owner, f.key, f.seq, CANCELLED)); expect(f.show().lastKnown == PICKER_OPEN)
        f.advance(CANCELLED); expect(f.release()); expect(!f.model.recordIntent(f.view, fake))
        val fresh = Attempt(2, IMPORT); expect(f.model.recordIntent(f.view, fresh))
        expect(!f.model.observe(f.owner, f.key, Long.MAX_VALUE, CONFIRMATION_REQUIRED))
        expect(f.model.observe(f.owner, fresh, ++f.seq, CONFIRMATION_REQUIRED))
        expect(!f.model.recordDecision(f.view, fake, ACCEPT))
        expect(f.model.observe(f.owner, fresh, ++f.seq, CANCELLED))
        expect(!f.model.ownerReady(f.owner, f.key, Long.MAX_VALUE))
        expect(!f.model.ownerReady(f.owner, null, Long.MAX_VALUE))
        expect(!f.model.ownerReady(f.owner, Attempt(2, IMPORT), Long.MAX_VALUE))
        expect(f.model.ownerReady(f.owner, fresh, ++f.seq)); expect(f.show().startEnabled)
    }
    case("malformed fresh current event fails closed") {
        val f = Fixture(IMPORT); f.committed(); val known = f.show().lastKnown
        expect(!f.event(EXPORTED)); expect(f.show().unverified); expect(f.show().lastKnown == known)
        expect(!f.show().startEnabled); expect(!f.model.observe(f.owner, f.key, f.seq - 1, PROJECTING))
        expect(!f.event(PROJECTING)); expect(!f.model.ownerReady(f.owner, f.key, f.seq - 2))
        expect(f.release()); expect(f.show().unverified); expect(f.show().lastKnown == COMMITTED)
        expect(f.model.recordIntent(f.view, Attempt(2, EXPORT_FOLDER))); expect(!f.show().unverified)
    }
    var pairs = 0
    case("exhaustive declared phase graph") {
        for (kind in Kind.entries) for (node in graph(kind)) for (next in Phase.entries) {
            val f = Fixture(kind); f.follow(node); val prior = f.show(); pairs++
            val accepted = f.event(next); expect(accepted == (next in node.outgoing))
            val now = f.show()
            if (accepted) { expect(now.lastKnown == next); expect(!now.unverified) }
            else { expect(now.lastKnown == prior.lastKnown); expect(now.unverified == (prior.lastKnown !in terminals)) }
            expect(!now.startEnabled)
        }
    }
    case("revision and ordinal bounds") {
        val o = Owner(); val m = BackupProjection(o); expect(m.attach(0) == null); expect(m.attach(-1) == null)
        val first = m.attach(1)!!; val v = m.attach(Long.MAX_VALUE)!!
        expect(m.display(first) == null); expect(m.display(ViewLease()) == null); expect(!m.detach(ViewLease())); expect(m.attach(Long.MAX_VALUE) == null); expect(m.attach(Long.MIN_VALUE) == null)
        expect(m.ownerReady(o, null, 1)); expect(!m.recordIntent(v, Attempt(0, IMPORT)))
        val k = Attempt(Long.MAX_VALUE, EXPORT_FOLDER); expect(m.recordIntent(v, k))
        expect(m.observe(o, k, Long.MAX_VALUE - 1, REJECTED)); expect(m.ownerReady(o, k, Long.MAX_VALUE))
        expect(!m.display(v)!!.startEnabled); expect(m.display(v)!!.ownerReady)
        expect(!m.recordIntent(v, Attempt(Long.MIN_VALUE, IMPORT))); expect(!m.recordIntent(v, Attempt(Long.MAX_VALUE, IMPORT)))
        val exhausted = BackupProjection(o); val ev = exhausted.attach(1)!!
        expect(exhausted.ownerReady(o, null, Long.MAX_VALUE)); expect(!exhausted.display(ev)!!.startEnabled)
        expect(!exhausted.recordIntent(ev, Attempt(1, IMPORT)))
    }
    case("foreign thread cannot use public operations") {
        val f = Fixture(IMPORT); val actions = listOf<() -> Any?>({ f.model.attach(2) }, { f.model.detach(f.view) },
            { f.model.display(f.view) }, { f.model.ownerReady(f.owner, f.key, 2) }, { f.model.recordIntent(f.view, Attempt(2, IMPORT)) },
            { f.model.recordDecision(f.view, f.key, ACCEPT) }, { f.model.observe(f.owner, f.key, 2, CONFIRMATION_REQUIRED) })
        var rejected = 0
        val t = Thread { for (a in actions) try { a() } catch (_: IllegalStateException) { rejected++ } }
        t.start(); t.join(); expect(rejected == actions.size); expect(f.show().lastKnown == INTENT_RECORDED)
    }
    println("CP_ACCOUNT_BACKUP_DISPLAY_JVM_PASS cases=$cases assertions=$checks phase_pairs=$pairs runtime=JVM source=synthetic actions=none")
}
