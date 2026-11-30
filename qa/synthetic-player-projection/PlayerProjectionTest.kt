package cp.qa.player

private var checks = 0
private var cases = 0
private fun expect(value: Boolean) { checks++; check(value) { "assertion $checks" } }
private fun test(name: String, body: () -> Unit) {
    val before = checks
    body(); cases++
    println("PASS $name assertions=${checks-before}")
}
private val a = HostKey(1, 11, 1)
private val b = HostKey(1, 12, 2)
private val c = HostKey(2, 12, 3)
private fun sample(key: HostKey = a, seq: Long = 1) =
    Sample(key, seq, Phase.READY, 250L, 1000L, true, 1000, true)
private fun active(): PlayerProjection = PlayerProjection().also {
    expect(it.install(a, 101)); expect(it.lifecycle(a, 1, true))
}
private fun legacy(p: PlayerProjection, key: HostKey = a, id: Long = 101) =
    expect(p.surface() == Surface.Legacy(key, id))
private fun overlay(p: PlayerProjection) = p.surface() as Surface.Overlay

fun main() {
    test("initial_and_explicit_open") {
        val p = PlayerProjection()
        expect(p.surface() === Surface.NoHost); expect(p.open(a) == null)
        expect(!p.install(a.copy(epoch=0), 101)); expect(!p.install(a, 0))
        expect(p.install(a, 101)); legacy(p); expect(p.open(a) == null)
        expect(p.lifecycle(a, 1, true)); legacy(p)
        expect(p.open(b) == null); val t = p.open(a)!!
        expect(p.open(a) == null); legacy(p); expect(p.close(t)); legacy(p)
        expect(!p.close(t)); expect(!p.ready(t))
    }
    test("sample_then_ready") {
        val p = active(); val t = p.open(a)!!
        expect(p.publish(t, sample())); legacy(p)
        expect(p.ready(t)); val frame = overlay(p)
        expect(frame.legacy == Surface.Legacy(a, 101)); expect(frame.display.progressPermille == 250)
        expect(frame.display.playing); expect(frame.display.captionsAvailable)
        expect(!p.ready(t)); expect(p.surface() == frame)
        expect(p.publish(t, sample(seq=2).copy(positionMs=1000L, phase=Phase.ENDED, playing=false)))
        expect(overlay(p).display.progressPermille == 1000); expect(!overlay(p).display.playing)
    }
    test("ready_then_sample_and_unknown") {
        val p = active(); val t = p.open(a)!!
        expect(p.ready(t)); legacy(p)
        expect(p.publish(t, sample().copy(positionMs=null, durationMs=null, speedMilli=null)))
        val d = overlay(p).display
        expect(d.positionMs == null && d.durationMs == null && d.progressPermille == null && d.speedMilli == null)
        expect(p.publish(t, sample(seq=2).copy(positionMs=1000L, durationMs=null)))
        expect(overlay(p).display.progressPermille == null)
    }
    test("wrong_identity_and_sequence") {
        val p = active(); val t = p.open(a)!!
        expect(!p.publish(PlayerProjection.Lease(a), sample()))
        expect(!p.ready(PlayerProjection.Lease(a))); expect(!p.close(PlayerProjection.Lease(a)))
        expect(!p.publish(t, sample(b, 100))); expect(!p.publish(t, sample(seq=0)))
        expect(p.ready(t)); expect(p.publish(t, sample(seq=2)))
        val frame = p.surface()
        expect(!p.publish(t, sample(seq=1))); expect(!p.publish(t, sample(seq=2)))
        expect(!p.publish(t, sample(c, 100))); expect(p.surface() == frame)
        expect(p.publish(t, sample(seq=3))); expect(overlay(p).display.sequence == 3L)
    }
    test("invalid_current_sample_rolls_back") {
        val bad = listOf(sample().copy(positionMs=-1), sample().copy(durationMs=0),
            sample().copy(durationMs=Long.MAX_VALUE), sample().copy(positionMs=1001),
            sample().copy(speedMilli=249), sample().copy(speedMilli=4001),
            sample().copy(phase=Phase.BUFFERING))
        for (s in bad) {
            val p = active(); val t = p.open(a)!!
            expect(p.ready(t)); expect(p.publish(t, sample()))
            expect(!p.publish(t, s.copy(sequence=2))); legacy(p)
            expect(!p.publish(t, sample(seq=3))); expect(!p.ready(t)); expect(!p.close(t))
            val fresh = p.open(a)!!; expect(fresh !== t); legacy(p)
        }
    }
    test("pause_resume_requires_new_lease") {
        val p = active(); val t = p.open(a)!!
        expect(p.ready(t)); expect(p.publish(t, sample(seq=8)))
        expect(p.lifecycle(a, 2, false)); legacy(p)
        expect(!p.publish(t, sample(seq=9))); expect(!p.ready(t)); expect(p.open(a) == null)
        expect(!p.lifecycle(a, 1, true)); expect(!p.lifecycle(a, 2, true))
        expect(p.lifecycle(a, 3, true)); legacy(p)
        val fresh = p.open(a)!!; expect(fresh !== t)
        expect(!p.close(t)); expect(p.publish(fresh, sample())); legacy(p)
        expect(p.ready(fresh)); expect(overlay(p).display.sequence == 1L)
        expect(p.close(fresh)); legacy(p)
    }
    test("episode_owner_and_destroy") {
        val p = active(); val t = p.open(a)!!
        expect(p.ready(t)); expect(p.publish(t, sample()))
        expect(p.install(b, 102)); legacy(p,b,102)
        expect(!p.lifecycle(a, 2, true)); expect(!p.destroy(a, 99)); expect(!p.publish(t, sample(seq=2)))
        expect(!p.install(a,101)); expect(!p.install(b,102)); expect(p.open(b) == null)
        expect(p.lifecycle(b,1,true)); val t2=p.open(b)!!
        expect(p.ready(t2)); expect(p.publish(t2,sample(b))); expect(overlay(p).legacy.identity==102L)
        expect(p.install(c,103)); legacy(p,c,103); expect(!p.close(t2))
        expect(p.lifecycle(c,1,true)); val t3=p.open(c)!!
        expect(p.ready(t3)); expect(p.publish(t3,sample(c)))
        expect(!p.destroy(c,1)); expect(p.destroy(c,2)); expect(p.surface()===Surface.NoHost)
        expect(!p.publish(t3,sample(c,2))); expect(!p.ready(t3)); expect(!p.close(t3))
        expect(!p.lifecycle(c,3,true)); expect(!p.install(c,103)); expect(p.open(c)==null)
    }
    test("bounded_arithmetic_and_stale_invalid_no_effect") {
        val p=active(); val t=p.open(a)!!; expect(p.ready(t))
        val max=Long.MAX_VALUE/1000
        expect(p.publish(t,sample(seq=Long.MAX_VALUE).copy(positionMs=max,durationMs=max)))
        expect(overlay(p).display.progressPermille==1000)
        val frame=p.surface(); expect(!p.publish(t,sample(seq=1).copy(positionMs=-1)))
        expect(p.surface()==frame); expect(p.close(t)); legacy(p)
    }
    test("owner_thread_confinement") {
        val p=active(); val t=p.open(a)!!
        val errors=java.util.concurrent.atomic.AtomicInteger()
        val worker=Thread {
            for (op in listOf<()->Any?>({p.surface()},{p.ready(t)},{p.publish(t,sample())},
                {p.close(t)},{p.lifecycle(a,2,false)},{p.destroy(a,2)},{p.install(b,102)},{p.open(a)})) {
                try { op() } catch(e:IllegalStateException) { errors.incrementAndGet() }
            }
        }
        worker.start();worker.join();expect(errors.get()==8);legacy(p)
        expect(p.ready(t));expect(p.publish(t,sample()));expect(overlay(p).display.sequence==1L)
    }
    println("CP_PLAYER_PROJECTION_PASS cases=$cases assertions=$checks source=synthetic runtime=JVM actions=none")
}
