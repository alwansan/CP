package com.alwansan.cinemana.composelab

import android.content.*
import android.os.*
import androidx.compose.runtime.*
import com.shabakaty.cinemana.htmlbridge.model.BoundedDownloadRead
import com.shabakaty.cinemana.htmlbridge.model.DownloadModel
import com.shabakaty.cinemana.htmlbridge.model.OwnerClientEpoch
import com.shabakaty.cinemana.htmlbridge.model.OwnerPageRead
import com.shabakaty.cinemana.htmlbridge.model.OwnerGroupCreate
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import android.widget.Toast

/** One inbox per binding. Timeout/disconnect/invalid reply poisons the session;
 * no automatic cursor replay. A new screen client must explicitly bind anew.
 * All IPC and validations on worker; Compose receives one bounded snapshot.
 */
@Immutable
internal data class OwnerRow(val index: Int, val progress: Long, val total: Long, val transport: String, val observation: String, val title: String = "", val displayKey: String = "")
@Immutable
internal data class OwnerGroupRow(val title: String,val displayKey: String,val selectionHandle: String = "")
private const val READ_GROUPS=7
private const val GROUP_PAGE=8
private const val CREATE_GROUP=9
private const val CREATE_RESULT=10
private const val OPEN_MEMBERS=11
private const val READ_MEMBERS=12
private const val MEMBER_PAGE=13
private const val LEAVE_MEMBERS=14
private const val MEMBERS_LEFT=15
internal data class OwnerScreen(val state: String = "connecting", val pid: Int = 0, val page: Int = 0,
    val rows: List<OwnerRow> = emptyList(), val more: Boolean = false, val busy: Boolean = true,
    val responseSerial: Int = 0, val groupRows: List<OwnerGroupRow> = emptyList(), val createStatus: String = "",
    val memberRoute: Boolean = false, val memberOpening: Boolean = false, val memberReturning: Boolean = false,
    val memberTitle: String = "", val memberNotice: String = "")
internal class LabOwnerClient(context: Context, private val timeoutMs: Long = 12000L, private val autoRefresh: Boolean = false, private val groupMode: Boolean = false) {
    private val app = context.applicationContext
    private val realOwner = app.packageName == "com.cinemana.pro"
    init { check(!groupMode || (realOwner && !autoRefresh)) { "groups are manual real-owner reads only" } }
    private val component = if(realOwner) ComponentName("com.cinemana.pro","cp.realowner.RealOwnerService")
        else ComponentName(app,LabOwnerService::class.java)
    private val ui = Handler(Looper.getMainLooper())
    private val thread = HandlerThread("cp-ui-ipc", android.os.Process.THREAD_PRIORITY_BACKGROUND).apply { start() }
    private val worker = Handler(thread.looper)
    private val gate = OwnerClientEpoch(android.os.Process.myPid(),timeoutMs)
    // Each instance has its own Messenger/Binder; epoch never reused within the inbox.
    private val epoch=1L
    private var remote: Messenger? = null
    private var transportGeneration = 0L
    private var pending: OwnerClientEpoch.Request? = null
    private var snapshot = OwnerScreen()
    private val queued = AtomicBoolean()
    // The UI Back invalidates already queued render callbacks immediately;
    // the owner still retains its running ticket until the worker returns.
    private val renderRevision = AtomicLong()
    private val backRequested = AtomicBoolean()
    private var groupPageBefore=0
    @Volatile private var closed = false
    private var bound = false
    var screen by mutableStateOf(OwnerScreen())
        private set
    private val inbox = Messenger(Handler(thread.looper) { m -> receive(m); true })
    private val deadline = Runnable {
        if (!closed && gate.expire(SystemClock.elapsedRealtime())) terminal("timeout")
    }
    // One delayed callback owned by the existing serialized IPC worker.
    // No additional thread, coroutine loop, polling while detached, or queued catch-up.
    private val autoTag = Integer.toHexString(System.identityHashCode(this))
    private val autoTick = Runnable {
        if (!closed && realOwner && autoRefresh && !queued.get() &&
            gate.phase()==OwnerClientEpoch.Phase.READY && gate.page()>0) {
            startRead(3,automatic=true)
        }
    }
    private fun scheduleAuto() {
        worker.removeCallbacks(autoTick)
        if (closed || !realOwner || !autoRefresh || gate.phase()!=OwnerClientEpoch.Phase.READY || gate.page()==0) return
        val active=snapshot.state=="observed" && snapshot.rows.any {
            it.observation=="OBSERVED" && it.transport in setOf("PENDING","STARTED","PROGRESS","RETRY")
        }
        worker.postDelayed(autoTick,if(active) 2000L else 10000L)
    }
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) {
            worker.post {
                if (!closed && gate.phase()==OwnerClientEpoch.Phase.CONNECTING && remote==null) {
                    remote=Messenger(binder)
                    if (!send(LabOwnerService.ATTACH,0,0)) terminal("unavailable")
                }
            }
        }
        override fun onServiceDisconnected(name: ComponentName) { worker.post { if (!closed) terminal("disconnected") } }
        override fun onBindingDied(name: ComponentName) { onServiceDisconnected(name) }
        override fun onNullBinding(name: ComponentName) { onServiceDisconnected(name) }
    }
    init {
        check(!realOwner || (Build.VERSION.SDK_INT>=28 &&
            android.app.Application.getProcessName()=="com.cinemana.pro:nativeui" &&
            app.javaClass.name=="cp.nativegate.NativeGateApplication")) { "real owner client outside independent UI" }
        worker.post {
            if (!closed) {
                gate.open(epoch,SystemClock.elapsedRealtime())
                armDeadline()
                try {
                    bound=app.bindService(Intent().setComponent(component),connection,Context.BIND_AUTO_CREATE)
                    if (!bound) terminal("unavailable")
                } catch (_: Exception) { terminal("unavailable") }
            }
        }
    }
    private fun armDeadline() { worker.removeCallbacks(deadline); worker.postDelayed(deadline,timeoutMs) }
    private fun publish(next: OwnerScreen) {
        snapshot=next
        val revision=renderRevision.get()
        if(!backRequested.get()||(!next.memberRoute&&!next.memberOpening))
            ui.post { if (!closed&&renderRevision.get()==revision&&(!backRequested.get()||(!next.memberRoute&&!next.memberOpening))) screen=next }
        scheduleAuto()
    }
    private fun send(what: Int,s: Int,nav: Int,fixtureDelayMs: Int=0,createName: String?=null,selectionHandle: String?=null): Boolean {
        val target=remote ?: return false
        val m=Message.obtain(null,what,s,nav)
        m.replyTo=inbox
        if(realOwner && fixtureDelayMs!=0) return false
        if(what==CREATE_GROUP && (!realOwner||!groupMode||!OwnerGroupCreate.validName(createName))) return false
        if(what!=CREATE_GROUP && createName!=null) return false
        if(what==OPEN_MEMBERS && (!realOwner||!groupMode||selectionHandle==null||!Regex("m:[0-9a-f]{64}").matches(selectionHandle))) return false
        if(what!=OPEN_MEMBERS && selectionHandle!=null) return false
        if(what in READ_MEMBERS..MEMBERS_LEFT && (!realOwner||!groupMode)) return false
        if(!realOwner || what!=LabOwnerService.ATTACH) {
            m.data=Bundle().apply { putLong("generation",transportGeneration); if(fixtureDelayMs!=0)putInt("fixtureDelayMs",fixtureDelayMs); if(createName!=null)putString("name",createName); if(selectionHandle!=null)putString("selectionHandle",selectionHandle) }
        }
        return try { target.send(m); true } catch (_: Exception) { false }
    }
    private fun releaseTransport() {
        worker.removeCallbacks(deadline)
        worker.removeCallbacks(autoTick)
        if (transportGeneration>0) send(LabOwnerService.DETACH,0,0)
        transportGeneration=0L; pending=null; remote=null
        if (bound) { try { app.unbindService(connection) } catch (_: IllegalArgumentException) {} }
        bound=false
    }
    private fun terminal(reason: String) {
        if (gate.phase()==OwnerClientEpoch.Phase.CLOSED) return
        // Preserve original terminal cause against stale ServiceConnection callbacks.
        if (snapshot.state in setOf("timeout","invalid","disconnected","unavailable-terminal")) return
        val outcome=if(pending?.create==true) "UNKNOWN" else snapshot.createStatus
        gate.disconnect(epoch); releaseTransport()
        renderRevision.incrementAndGet();backRequested.set(false)
        publish(OwnerScreen(if(reason=="unavailable") "unavailable-terminal" else reason,busy=false,createStatus=outcome))
    }
    fun request(nav: Int, fixtureDelayMs: Int=0) {
        if (closed || !queued.compareAndSet(false,true)) return
        if (!worker.post { queued.set(false); startRead(nav,fixtureDelayMs) }) queued.set(false)
    }
    fun openMembers(row: OwnerGroupRow) {
        if(closed||!realOwner||!groupMode||row.selectionHandle.isEmpty()||backRequested.get()||!queued.compareAndSet(false,true))return
        if(!worker.post {
            queued.set(false)
            if(closed||snapshot.busy||snapshot.state!="observed"||gate.memberMode()||backRequested.get()||
                snapshot.createStatus=="UNKNOWN"||!snapshot.groupRows.contains(row))return@post
            val q=gate.beginMemberOpen(SystemClock.elapsedRealtime()) ?: return@post
            groupPageBefore=snapshot.page
            pending=q
            publish(snapshot.copy(busy=true,groupRows=snapshot.groupRows.map{it.copy(selectionHandle="")},
                memberOpening=true,memberTitle=row.title,memberNotice="",createStatus=""))
            android.util.Log.i("CPOwnerAuto","CP_OWNER_MEMBER_BEGIN session="+autoTag+" serial="+q.serial+" move=OPEN")
            armDeadline()
            if(!send(OPEN_MEMBERS,q.serial,0,selectionHandle=row.selectionHandle)){gate.sendFailed(q);terminal("unavailable")}
        })queued.set(false)
    }
    // Main-thread route transition, not an owner cancellation. A retired
    // member reply cannot reopen the screen even if it was already posted.
    fun leaveMembers() {
        if(closed||!groupMode||(!screen.memberOpening&&!screen.memberRoute)||!backRequested.compareAndSet(false,true))return
        renderRevision.incrementAndGet()
        screen=screen.copy(state="returning",busy=true,rows=emptyList(),more=false,memberRoute=false,memberOpening=false,memberReturning=true)
        if(!worker.post { startMemberBack() })close()
    }
    private fun startMemberBack(notice:String="") {
        if(closed)return
        if(gate.phase()==OwnerClientEpoch.Phase.LEAVING_MEMBERS)return
        val manuallyRetired=backRequested.getAndSet(true);renderRevision.incrementAndGet()
        val q=gate.beginMemberBack(SystemClock.elapsedRealtime())
        if(q==null){terminal("unavailable");return}
        pending=q
        publish(snapshot.copy(state="returning",page=groupPageBefore,busy=true,rows=emptyList(),more=false,
            memberRoute=false,memberOpening=false,memberReturning=true,memberNotice=if(manuallyRetired)"" else notice))
        android.util.Log.i("CPOwnerAuto","CP_OWNER_MEMBER_BACK_BEGIN session="+autoTag+" serial="+q.serial)
        armDeadline()
        if(!send(LEAVE_MEMBERS,q.serial,0)){gate.sendFailed(q);terminal("unavailable")}
    }
    // One explicit confirmation only. Never queue a second write, retry a
    // timeout, or use a display key/name as the identity of a prior request.
    fun createGroup(name: String) {
        if(closed||!realOwner||!groupMode||!OwnerGroupCreate.validName(name)||!queued.compareAndSet(false,true))return
        if(!worker.post {
            queued.set(false)
            if(closed||snapshot.state!="observed"||snapshot.busy||gate.memberMode()||backRequested.get()||snapshot.createStatus=="UNKNOWN")return@post
            val q=gate.beginCreate(SystemClock.elapsedRealtime()) ?: return@post
            pending=q
            publish(snapshot.copy(state="creating",busy=true,createStatus=""))
            android.util.Log.i("CPOwnerAuto","CP_OWNER_GROUP_CREATE_BEGIN session="+autoTag+" serial="+q.serial)
            armDeadline()
            if(!send(CREATE_GROUP,q.serial,0,createName=name)){
                gate.sendFailed(q);terminal("unavailable")
            }
        })queued.set(false)
    }
    private fun startRead(nav: Int, fixtureDelayMs: Int=0, automatic: Boolean=false) {
        if (closed||backRequested.get()) return
        val move=when(nav){1->OwnerClientEpoch.Move.FIRST;2->OwnerClientEpoch.Move.NEXT;3->OwnerClientEpoch.Move.REFRESH;else->return}
        val members=gate.memberMode()
        if(members&&(automatic||fixtureDelayMs!=0||!snapshot.memberRoute))return
        val q=if(members)gate.beginMemberPage(move,SystemClock.elapsedRealtime()) else gate.begin(move,SystemClock.elapsedRealtime())
        if(q==null){scheduleAuto();return}
        worker.removeCallbacks(autoTick)
        pending=q
        // Keep the last successful snapshot visible during automatic reads;
        // a failed reply still marks it stale and hides progress.
        publish(snapshot.copy(state=if(automatic && snapshot.state=="observed") "observed" else "reading",busy=true))
        if(automatic) android.util.Log.i("CPOwnerAuto","CP_OWNER_AUTO_BEGIN session="+autoTag+" serial="+q.serial)
        armDeadline()
        if(members)android.util.Log.i("CPOwnerAuto","CP_OWNER_MEMBER_BEGIN session="+autoTag+" serial="+q.serial+" move="+move.name)
        else if(groupMode) android.util.Log.i("CPOwnerAuto","CP_OWNER_GROUP_READ_BEGIN session="+autoTag+" serial="+q.serial)
        if (!send(if(members) READ_MEMBERS else if(groupMode) READ_GROUPS else LabOwnerService.READ,q.serial,nav,fixtureDelayMs)) {
            gate.sendFailed(q); terminal("unavailable")
        }
    }
    private fun receive(m: Message) {
        if (closed || m.sendingUid!=android.os.Process.myUid()) return
        try { receiveChecked(m) } catch (_: RuntimeException) { terminal("invalid") }
    }
    private fun receiveChecked(m: Message) {
        val b=m.data
        if(realOwner) {
            val expected=when(m.what) {
                LabOwnerService.ATTACHED,LabOwnerService.REJECTED->setOf("generation","ownerPid")
                MEMBERS_LEFT->if(groupMode)setOf("generation","ownerPid")else emptySet()
                MEMBER_PAGE->if(groupMode)setOf("generation","ownerPid","status","more","indices","progress","total","states","observations","titles","displayKeys")else emptySet()
                LabOwnerService.PAGE->if(groupMode) emptySet() else setOf("generation","ownerPid","status","more","indices","progress","total","states","observations","titles","displayKeys")
                GROUP_PAGE->if(groupMode) setOf("generation","ownerPid","status","more","titles","displayKeys","selectionHandles") else emptySet()
                CREATE_RESULT->if(groupMode) setOf("generation","ownerPid","status") else emptySet()
                else->emptySet()
            }
            if(expected.isEmpty()||b.keySet()!=expected||b.get("generation") !is Long||b.get("ownerPid") !is Int||m.arg2!=0){
                terminal("invalid");return
            }
        }
        val g=b.getLong("generation",-1)
        val pid=b.getInt("ownerPid",0)
        if (m.what==LabOwnerService.ATTACHED && m.arg1==0 && remote!=null && gate.phase()==OwnerClientEpoch.Phase.CONNECTING) {
            if (gate.attach(epoch,g,pid,SystemClock.elapsedRealtime())) {
                worker.removeCallbacks(deadline)
                transportGeneration=g
                publish(OwnerScreen(pid=pid,busy=false)); startRead(1)
            } else if (gate.phase()==OwnerClientEpoch.Phase.LOST) terminal("timeout")
            return
        }
        val q=pending ?: return
        if (g!=q.generation || pid!=q.pid || m.arg1!=q.serial) return
        if(q.leaving){
            if(!gate.finishMemberBack(epoch,g,pid,q.serial,m.what==MEMBERS_LEFT,SystemClock.elapsedRealtime())){
                if(gate.phase()==OwnerClientEpoch.Phase.LOST)terminal("unavailable")
                return
            }
            pending=null;worker.removeCallbacks(deadline)
            android.util.Log.i("CPOwnerAuto","CP_OWNER_MEMBER_BACK_ACK session="+autoTag+" serial="+q.serial)
            val notice=snapshot.memberNotice
            renderRevision.incrementAndGet();backRequested.set(false)
            publish(snapshot.copy(state="reading",page=gate.page(),busy=true,responseSerial=q.serial,memberTitle="",memberReturning=true))
            if(notice=="empty")ui.post {
                if(!closed)Toast.makeText(app,"المجموعة فارغة!",Toast.LENGTH_SHORT).show()
            }
            // Exactly one group refresh, at the ACK boundary. No retries.
            startRead(3);return
        }
        // A click on Back retires the old presentation before its worker
        // message arrives. Never reopen a route or generate an empty toast.
        if(q.members&&backRequested.get())return
        if(q.create){
            val outcome=when(m.what){
                LabOwnerService.REJECTED->OwnerClientEpoch.CreateOutcome.REJECTED
                CREATE_RESULT->when(b.getString("status")){
                    "COMMITTED"->OwnerClientEpoch.CreateOutcome.COMMITTED
                    "INVALID"->OwnerClientEpoch.CreateOutcome.INVALID
                    "UNAVAILABLE"->OwnerClientEpoch.CreateOutcome.UNAVAILABLE
                    "ROLLED_BACK"->OwnerClientEpoch.CreateOutcome.ROLLED_BACK
                    "UNKNOWN"->OwnerClientEpoch.CreateOutcome.UNKNOWN
                    else->OwnerClientEpoch.CreateOutcome.MALFORMED
                }
                else->OwnerClientEpoch.CreateOutcome.MALFORMED
            }
            if(!gate.finishCreate(epoch,g,pid,q.serial,outcome,SystemClock.elapsedRealtime())){
                if(gate.phase()==OwnerClientEpoch.Phase.LOST)terminal("invalid")
                return
            }
            pending=null;worker.removeCallbacks(deadline)
            android.util.Log.i("CPOwnerAuto","CP_OWNER_GROUP_CREATE_RESULT session="+autoTag+" serial="+q.serial+" status="+outcome.name)
            if(outcome==OwnerClientEpoch.CreateOutcome.UNKNOWN){
                releaseTransport()
                publish(OwnerScreen("unavailable-terminal",busy=false,createStatus="UNKNOWN"));return
            }
            if(outcome==OwnerClientEpoch.CreateOutcome.REJECTED){
                publish(snapshot.copy(state="busy",busy=false,responseSerial=q.serial,createStatus="REJECTED"));return
            }
            // Explicit result, then exactly one FIRST read. No write retry.
            publish(OwnerScreen("reading",pid,busy=false,responseSerial=q.serial,createStatus=outcome.name))
            startRead(1);return
        }
        fun finish(outcome: OwnerClientEpoch.Outcome,more: Boolean): Boolean {
            val accepted=gate.finish(epoch,g,pid,q.serial,outcome,more,SystemClock.elapsedRealtime())
            if (!accepted) {
                if(gate.phase()==OwnerClientEpoch.Phase.LOST) terminal(if(outcome==OwnerClientEpoch.Outcome.INVALID) "invalid" else if(outcome==OwnerClientEpoch.Outcome.REJECTED) "unavailable" else "timeout")
                return false
            }
            pending=null; worker.removeCallbacks(deadline); return true
        }
        if (m.what==LabOwnerService.REJECTED) {
            if(finish(OwnerClientEpoch.Outcome.REJECTED,false)) publish(snapshot.copy(state="busy",busy=false,responseSerial=q.serial,memberReturning=false,
                groupRows=if(groupMode)emptyList()else snapshot.groupRows,more=false))
            return
        }
        if(m.what!=(if(q.members) MEMBER_PAGE else if(groupMode) GROUP_PAGE else LabOwnerService.PAGE)) { finish(OwnerClientEpoch.Outcome.INVALID,false); return }
        val status=b.getString("status")
        if(realOwner&&(b.get("status") !is String||b.get("more") !is Boolean)){finish(OwnerClientEpoch.Outcome.INVALID,false);return}
        if(groupMode&&!q.members){
            val titles=b.getStringArray("titles");val keys=b.getStringArray("displayKeys")
            val handles=b.getStringArray("selectionHandles")
            val n=titles?.size ?: -1;val more=b.getBoolean("more")
            if(n !in 0..24||keys?.size!=n||handles?.size!=n||(more&&n!=24)){
                finish(OwnerClientEpoch.Outcome.INVALID,false);return
            }
            if(status=="CHANGED"||status=="UNAVAILABLE"){
                if(n!=0||more){finish(OwnerClientEpoch.Outcome.INVALID,false);return}
                val outcome=if(status=="CHANGED") OwnerClientEpoch.Outcome.CHANGED else OwnerClientEpoch.Outcome.UNAVAILABLE
                if(finish(outcome,false)) publish(snapshot.copy(state=status.lowercase(),busy=false,responseSerial=q.serial,groupRows=emptyList(),more=false,memberReturning=false))
                return
            }
            if(status!="OBSERVED"){finish(OwnerClientEpoch.Outcome.INVALID,false);return}
            val rows=ArrayList<OwnerGroupRow>(n);val seen=HashSet<String>(n);val seenHandles=HashSet<String>(n)
            val pattern=Regex("[0-9a-f]{64}");val capability=Regex("m:[0-9a-f]{64}")
            for(i in 0 until n){
                val title=titles!![i];val key=keys!![i];val handle=handles!![i]
                if(title==null||title!=OwnerPageRead.safeTitle(title)||key==null||!pattern.matches(key)||!seen.add(key)||
                    handle==null||(handle.isNotEmpty()&&(!capability.matches(handle)||!seenHandles.add(handle)))){
                    finish(OwnerClientEpoch.Outcome.INVALID,false);return
                }
                rows.add(OwnerGroupRow(title,key,handle))
            }
            if(finish(OwnerClientEpoch.Outcome.OBSERVED,more)){
                val page=gate.page()
                val stable=if(snapshot.page==page&&snapshot.groupRows==rows)snapshot.groupRows else rows.toList()
                publish(OwnerScreen("observed",pid,page,emptyList(),gate.more(),false,q.serial,stable,snapshot.createStatus,memberNotice=snapshot.memberNotice))
            }
            return
        }
        val indices=b.getIntArray("indices");val progress=b.getLongArray("progress");val total=b.getLongArray("total")
        val states=b.getStringArray("states");val observations=b.getStringArray("observations");val titles=if(realOwner)b.getStringArray("titles") else null
        val keys=if(realOwner)b.getStringArray("displayKeys") else null
        val n=indices?.size ?: -1;val more=b.getBoolean("more")
        if(n !in 0..24||progress?.size!=n||total?.size!=n||states?.size!=n||observations?.size!=n||(realOwner&&(titles?.size!=n||keys?.size!=n))||(more&&n!=24)){
            finish(OwnerClientEpoch.Outcome.INVALID,false);return
        }
        if(status=="CHANGED"||status=="UNAVAILABLE"){
            if(n!=0||more){finish(OwnerClientEpoch.Outcome.INVALID,false);return}
            val outcome=if(status=="CHANGED") OwnerClientEpoch.Outcome.CHANGED else OwnerClientEpoch.Outcome.UNAVAILABLE
            if(finish(outcome,false)){
                if(q.members)startMemberBack("unavailable")
                else publish(snapshot.copy(state=status.lowercase(),busy=false,responseSerial=q.serial))
            }
            return
        }
        if(status!="OBSERVED"){finish(OwnerClientEpoch.Outcome.INVALID,false);return}
        val rows=ArrayList<OwnerRow>(n)
        val seenKeys=HashSet<String>(n)
        val keyPattern=Regex("[0-9a-f]{64}")
        for(i in 0 until n){
            val pr=progress!![i];val all=total!![i];val state=states!![i];val obs=observations!![i]
            val title=if(realOwner)titles!![i] else ""
            val key=if(realOwner)keys!![i] else ""
            if(key==null||(realOwner&&(!keyPattern.matches(key)||!seenKeys.add(key)))||title==null||title!=OwnerPageRead.safeTitle(title)||indices!![i]!=i||!DownloadModel.Transport.values().any{it.name==state}||
                !BoundedDownloadRead.Result.values().any{it.name==obs}||
                (obs=="OBSERVED"&&(pr<0||all==0L||all< -1||all>0&&pr>all))||
                (obs!="OBSERVED"&&(pr!= -1L||all!= -1L||state!="UNKNOWN"))){
                finish(OwnerClientEpoch.Outcome.INVALID,false);return
            }
            rows.add(OwnerRow(i,pr,all,state,obs,title,key))
        }
        if(finish(OwnerClientEpoch.Outcome.OBSERVED,more)) {
            // Reuse only an equal, already validated page. Never suppress
            // response serial, page, or freshness updates.
            val page=gate.page()
            val nextRows=if(snapshot.page==page && snapshot.rows==rows) snapshot.rows else rows.toList()
            if(q.members){
                android.util.Log.i("CPOwnerAuto","CP_OWNER_MEMBER_OBSERVED session="+autoTag+" serial="+q.serial+" rows="+n+" page="+page)
                if(q.move==OwnerClientEpoch.Move.FIRST&&n==0){startMemberBack("empty");return}
                publish(snapshot.copy(state="observed",pid=pid,page=page,rows=nextRows,more=gate.more(),busy=false,
                    responseSerial=q.serial,memberRoute=true,memberOpening=false,memberReturning=false,memberNotice=""))
            }else publish(OwnerScreen("observed",pid,page,nextRows,gate.more(),false,q.serial))
        }
    }
    fun close() {
        if(closed)return
        closed=true
        worker.post {
            gate.close();releaseTransport()
            if(realOwner && autoRefresh) android.util.Log.i("CPOwnerAuto","CP_OWNER_AUTO_CLOSED session="+autoTag)
            if(groupMode) android.util.Log.i("CPOwnerAuto","CP_OWNER_GROUP_CLOSED session="+autoTag)
            thread.quitSafely()
        }
    }
}
