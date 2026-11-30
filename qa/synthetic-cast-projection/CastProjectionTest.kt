package cp.qa.castdisplay

private var assertions = 0
private var cases = 0
private fun ok(value: Boolean) { assertions++; check(value) { "assertion $assertions" } }
private fun case(name: String, body: () -> Unit) { val before = assertions; body(); cases++; println("PASS $name assertions=${assertions-before}") }
private val h = Host(1, 1)
private val c = Scope(Route.CAST, 1, 10)
private val d = Scope(Route.DLNA, 2, 20)
private val empty = Scope(Route.CAST, 1, null)
private class Rig(val key: Scope = c) {
    val p = CastProjection()
    val original: Surface.Legacy
    val t: CastProjection.Lease
    init {
        ok(p.surface() === Surface.NoHost); ok(p.install(h, 91))
        original = p.surface() as Surface.Legacy
        ok(p.open(h, key) == null); ok(p.lifecycle(h, 1, true)); ok(p.bind(h, key))
        t = checkNotNull(p.open(h, key)); ok(p.open(h, key) == null)
    }
    fun emit(n: Long, phase: Phase, token: CastProjection.Lease = t, scope: Scope = key, host: Host = h) =
        p.publish(token, Sample(host, scope, n, phase))
    fun original() = ok(p.surface() === original)
    fun overlay(n: Long, phase: Phase, scope: Scope = key) {
        val v = p.surface() as Surface.Overlay
        ok(v.legacy === original); ok(v.frame == Frame(scope, n, phase))
    }
}
fun main() {
    case("stage_and_exact_legacy") {
        val r = Rig(); r.original(); ok(r.emit(1, Phase.CONNECTING)); r.original()
        ok(r.p.ready(r.t)); r.overlay(1, Phase.CONNECTING); ok(!r.p.ready(r.t))
        ok(r.emit(2, Phase.CONNECTED)); r.overlay(2, Phase.CONNECTED)
        ok(r.p.close(r.t)); r.original(); ok(!r.p.close(r.t))
    }
    case("unknown_unavailable_not_connected") {
        val r = Rig(empty); ok(r.p.ready(r.t)); r.original()
        ok(r.emit(1, Phase.UNKNOWN)); r.overlay(1, Phase.UNKNOWN)
        ok(r.emit(2, Phase.UNAVAILABLE)); r.overlay(2, Phase.UNAVAILABLE)
        ok(!r.emit(3, Phase.CONNECTED)); r.original()
        val t = checkNotNull(r.p.open(h, empty)); ok(r.p.ready(t)); ok(!r.emit(3, Phase.UNKNOWN, t)); r.original()
        ok(r.emit(4, Phase.UNKNOWN, t)); r.overlay(4, Phase.UNKNOWN)
    }
    case("identity_and_sequence") {
        val r = Rig(); ok(r.p.ready(r.t)); ok(r.emit(2, Phase.CONNECTED)); r.overlay(2, Phase.CONNECTED)
        for (n in listOf(Long.MIN_VALUE, -1L, 0L, 1L, 2L)) ok(!r.emit(n, Phase.DISCONNECTED))
        ok(!r.emit(3, Phase.DISCONNECTED, scope = d)); ok(!r.emit(3, Phase.DISCONNECTED, scope = c.copy(session=11)))
        ok(!r.emit(3, Phase.DISCONNECTED, host=Host(2,1))); val fake = CastProjection.Lease(h,c)
        ok(!r.emit(3, Phase.DISCONNECTED, fake)); ok(!r.p.close(fake)); ok(!r.p.ready(fake)); r.overlay(2, Phase.CONNECTED)
        ok(r.emit(3, Phase.UNKNOWN)); r.overlay(3, Phase.UNKNOWN)
        ok(!r.emit(4, Phase.CONNECTING)); r.original()
    }
    case("route_and_session_replacement") {
        val r = Rig(); ok(r.p.ready(r.t)); ok(r.emit(9, Phase.CONNECTED)); r.overlay(9, Phase.CONNECTED)
        ok(!r.p.bind(h,c.copy(route=Route.DLNA))); ok(!r.p.bind(h,d.copy(session=0))); r.overlay(9, Phase.CONNECTED)
        ok(r.p.bind(h,d)); r.original(); ok(!r.emit(10, Phase.DISCONNECTED)); ok(!r.p.ready(r.t)); ok(r.p.open(h,c)==null)
        val t = checkNotNull(r.p.open(h,d)); ok(r.p.ready(t)); ok(!r.emit(1, Phase.CONNECTED,t,c)); r.original()
        ok(r.emit(1, Phase.CONNECTING,t,d)); r.overlay(1, Phase.CONNECTING,d)
        val next = d.copy(generation=3, session=20); ok(r.p.bind(h,next)); r.original(); ok(!r.emit(2, Phase.CONNECTED,t,d))
        val fresh = checkNotNull(r.p.open(h,next)); ok(r.p.ready(fresh)); ok(r.emit(1,Phase.CONNECTED,fresh,next)); r.overlay(1,Phase.CONNECTED,next)
    }
    case("terminal_survives_close_and_pause") {
        val r = Rig(); ok(r.p.ready(r.t)); ok(r.emit(1,Phase.CONNECTED)); ok(r.emit(2,Phase.DISCONNECTED)); r.overlay(2,Phase.DISCONNECTED)
        ok(r.p.close(r.t)); r.original(); val t=checkNotNull(r.p.open(h,c)); ok(r.p.ready(t))
        ok(!r.emit(2,Phase.DISCONNECTED,t)); ok(!r.emit(3,Phase.CONNECTED,t)); r.original()
        val t2=checkNotNull(r.p.open(h,c)); ok(r.p.ready(t2)); ok(r.emit(4,Phase.DISCONNECTED,t2)); r.overlay(4,Phase.DISCONNECTED)
        ok(r.p.lifecycle(h,2,false)); r.original(); ok(r.p.lifecycle(h,3,true)); val t3=checkNotNull(r.p.open(h,c)); ok(r.p.ready(t3))
        ok(!r.emit(5,Phase.UNKNOWN,t3)); r.original(); val next=c.copy(generation=2); ok(r.p.bind(h,next))
        val t4=checkNotNull(r.p.open(h,next)); ok(r.p.ready(t4)); ok(r.emit(1,Phase.CONNECTED,t4,next)); r.overlay(1,Phase.CONNECTED,next)
    }
    case("pause_resume_freshness") {
        val r=Rig(); ok(r.p.ready(r.t)); ok(r.emit(8,Phase.CONNECTED)); ok(r.p.lifecycle(h,2,false)); r.original()
        ok(!r.emit(9,Phase.DISCONNECTED)); ok(!r.p.lifecycle(h,1,true)); ok(r.p.open(h,c)==null); ok(!r.p.bind(h,d))
        ok(r.p.lifecycle(h,3,true)); val t=checkNotNull(r.p.open(h,c)); ok(r.p.ready(t)); ok(!r.emit(8,Phase.CONNECTED,t)); r.original()
        ok(!r.emit(9,Phase.DISCONNECTED)); ok(r.emit(9,Phase.CONNECTED,t)); r.overlay(9,Phase.CONNECTED)
        ok(!r.p.destroy(h,3)); r.overlay(9,Phase.CONNECTED)
    }
    case("destroy_and_host_epoch") {
        val r=Rig(); ok(r.p.ready(r.t)); ok(r.emit(1,Phase.CONNECTED)); ok(r.p.destroy(h,2)); ok(r.p.surface()===Surface.NoHost)
        ok(!r.emit(2,Phase.DISCONNECTED)); ok(!r.p.install(h,92)); ok(!r.p.install(Host(2,1),92)); val host=Host(2,2)
        ok(r.p.install(host,92)); val legacy=r.p.surface() as Surface.Legacy; ok(legacy!==r.original); ok(legacy.host==host)
        ok(!r.p.lifecycle(h,99,true)); ok(r.p.lifecycle(host,1,true)); ok(r.p.bind(host,c)); val t=checkNotNull(r.p.open(host,c)); ok(r.p.ready(t))
        ok(!r.emit(1,Phase.CONNECTED,t)); ok(r.emit(1,Phase.CONNECTING,t,c,host)); ok((r.p.surface() as Surface.Overlay).legacy===legacy)
        ok(r.p.close(t)); ok(r.p.surface()===legacy)
    }
    case("malformed_staged_and_active") {
        val r=Rig(); ok(!r.emit(1,Phase.UNAVAILABLE)); r.original(); ok(!r.p.ready(r.t)); val t=checkNotNull(r.p.open(h,c))
        ok(!r.emit(1,Phase.CONNECTING,t)); ok(r.emit(2,Phase.CONNECTING,t)); r.original(); ok(r.p.ready(t)); r.overlay(2,Phase.CONNECTING)
        ok(!r.emit(3,Phase.UNAVAILABLE,t)); r.original(); ok(!r.p.close(t))
    }
    case("phase_matrix_both_routes") {
        for(route in Route.entries) for(session in listOf(null,1L)) for(first in Phase.entries) for(second in Phase.entries) {
            val scope=Scope(route,1,session); val r=Rig(scope); ok(r.p.ready(r.t))
            fun allowed(x:Phase) = if(session==null) x==Phase.UNKNOWN||x==Phase.UNAVAILABLE else x!=Phase.UNAVAILABLE
            val firstOk=allowed(first); ok(r.emit(1,first)==firstOk)
            if(!firstOk){r.original(); continue}
            r.overlay(1,first); val expected=allowed(second)&&!(first==Phase.DISCONNECTED&&second!=Phase.DISCONNECTED)&&!(first==Phase.CONNECTED&&second==Phase.CONNECTING)
            ok(r.emit(2,second)==expected); if(expected)r.overlay(2,second) else r.original()
        }
    }
    case("long_bounds_no_wrap") {
        val r=Rig(); ok(r.p.ready(r.t)); ok(r.emit(Long.MAX_VALUE,Phase.CONNECTED)); r.overlay(Long.MAX_VALUE,Phase.CONNECTED)
        ok(!r.emit(Long.MIN_VALUE,Phase.DISCONNECTED)); ok(!r.emit(Long.MAX_VALUE,Phase.DISCONNECTED)); ok(r.p.close(r.t))
        val t=checkNotNull(r.p.open(h,c)); ok(r.p.ready(t)); ok(!r.emit(1,Phase.CONNECTED,t)); r.original()
        val max=c.copy(generation=Long.MAX_VALUE); ok(r.p.bind(h,max)); ok(!r.p.bind(h,c)); val fresh=checkNotNull(r.p.open(h,max)); ok(r.p.ready(fresh)); ok(r.emit(1,Phase.CONNECTED,fresh,max)); r.overlay(1,Phase.CONNECTED,max)
    }
    case("thread_confinement") {
        val r=Rig(); ok(r.p.ready(r.t)); ok(r.emit(1,Phase.CONNECTED)); val failures=java.util.concurrent.atomic.AtomicInteger()
        val calls=listOf<()->Any?>({r.p.surface()},{r.p.install(Host(2,2),92)},{r.p.lifecycle(h,2,false)},{r.p.destroy(h,2)},{r.p.bind(h,d)},{r.p.open(h,c)},{r.p.ready(r.t)},{r.emit(2,Phase.DISCONNECTED)},{r.p.close(r.t)})
        val worker=Thread { for(call in calls) try { call() } catch(e:IllegalStateException) { if(e.message=="wrong owner thread") failures.incrementAndGet() } }
        worker.start(); worker.join(); ok(failures.get()==calls.size); r.overlay(1,Phase.CONNECTED)
    }
    println("CP_CAST_DISPLAY_JVM_PASS cases=$cases assertions=$assertions source=synthetic actions=none runtime=JVM")
}
