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
internal data class OwnerScreen(val state: String = "connecting", val pid: Int = 0, val page: Int = 0,
    val rows: List<OwnerRow> = emptyList(), val more: Boolean = false, val busy: Boolean = true,
    val responseSerial: Int = 0, val groupRows: List<OwnerGroupRow> = emptyList(), val createStatus: String = "")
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
        ui.post { if (!closed) screen=next }
        scheduleAuto()
    }
    private fun send(what: Int,s: Int,nav: Int,fixtureDelayMs: Int=0,createName: String?=null): Boolean {
        val target=remote ?: return false
        val m=Message.obtain(null,what,s,nav)
        m.replyTo=inbox
        if(realOwner && fixtureDelayMs!=0) return false
        if(what==CREATE_GROUP && (!realOwner||!groupMode||!OwnerGroupCreate.validName(createName))) return false
        if(what!=CREATE_GROUP && createName!=null) return false
        if(!realOwner || what!=LabOwnerService.ATTACH) {
            m.data=Bundle().apply { putLong("generation",transportGeneration); if(fixtureDelayMs!=0)putInt("fixtureDelayMs",fixtureDelayMs); if(createName!=null)putString("name",createName) }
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
        publish(OwnerScreen(if(reason=="unavailable") "unavailable-terminal" else reason,busy=false,createStatus=outcome))
    }
    fun request(nav: Int, fixtureDelayMs: Int=0) {
        if (closed || !queued.compareAndSet(false,true)) return
        if (!worker.post { queued.set(false); startRead(nav,fixtureDelayMs) }) queued.set(false)
    }
    // One explicit confirmation only. Never queue a second write, retry a
    // timeout, or use a display key/name as the identity of a prior request.
    fun createGroup(name: String) {
        if(closed||!realOwner||!groupMode||!OwnerGroupCreate.validName(name)||!queued.compareAndSet(false,true))return
        if(!worker.post {
            queued.set(false)
            if(closed||snapshot.state!="observed"||snapshot.busy||snapshot.createStatus=="UNKNOWN")return@post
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
        if (closed) return
        val move=when(nav){1->OwnerClientEpoch.Move.FIRST;2->OwnerClientEpoch.Move.NEXT;3->OwnerClientEpoch.Move.REFRESH;else->return}
        val q=gate.begin(move,SystemClock.elapsedRealtime())
        if(q==null){scheduleAuto();return}
        worker.removeCallbacks(autoTick)
        pending=q
        // Keep the last successful snapshot visible during automatic reads;
        // a failed reply still marks it stale and hides progress.
        publish(snapshot.copy(state=if(automatic && snapshot.state=="observed") "observed" else "reading",busy=true))
        if(automatic) android.util.Log.i("CPOwnerAuto","CP_OWNER_AUTO_BEGIN session="+autoTag+" serial="+q.serial)
        armDeadline()
        if(groupMode) android.util.Log.i("CPOwnerAuto","CP_OWNER_GROUP_READ_BEGIN session="+autoTag+" serial="+q.serial)
        if (!send(if(groupMode) READ_GROUPS else LabOwnerService.READ,q.serial,nav,fixtureDelayMs)) {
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
                LabOwnerService.PAGE->if(groupMode) emptySet() else setOf("generation","ownerPid","status","more","indices","progress","total","states","observations","titles","displayKeys")
                GROUP_PAGE->if(groupMode) setOf("generation","ownerPid","status","more","titles","displayKeys","selectionHandles") else emptySet()
                CREATE_RESULT->if(groupMode) setOf("generation","ownerPid","status") else emptySet()
                else->emptySet()
            }
            if(expected.isEmpty()||b.keySet()!=expected){ terminal("invalid");return }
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
                if(gate.phase()==OwnerClientEpoch.Phase.LOST) terminal(if(outcome==OwnerClientEpoch.Outcome.INVALID) "invalid" else "timeout")
                return false
            }
            pending=null; worker.removeCallbacks(deadline); return true
        }
        if (m.what==LabOwnerService.REJECTED) {
            if(finish(OwnerClientEpoch.Outcome.REJECTED,false)) publish(snapshot.copy(state="busy",busy=false,responseSerial=q.serial))
            return
        }
        if(m.what!=(if(groupMode) GROUP_PAGE else LabOwnerService.PAGE)) { finish(OwnerClientEpoch.Outcome.INVALID,false); return }
        val status=b.getString("status")
        if(groupMode){
            val titles=b.getStringArray("titles");val keys=b.getStringArray("displayKeys")
            val handles=b.getStringArray("selectionHandles")
            val n=titles?.size ?: -1;val more=b.getBoolean("more")
            if(n !in 0..24||keys?.size!=n||handles?.size!=n||(more&&n!=24)){
                finish(OwnerClientEpoch.Outcome.INVALID,false);return
            }
            if(status=="CHANGED"||status=="UNAVAILABLE"){
                if(n!=0||more){finish(OwnerClientEpoch.Outcome.INVALID,false);return}
                val outcome=if(status=="CHANGED") OwnerClientEpoch.Outcome.CHANGED else OwnerClientEpoch.Outcome.UNAVAILABLE
                if(finish(outcome,false)) publish(snapshot.copy(state=status.lowercase(),busy=false,responseSerial=q.serial,groupRows=emptyList(),more=false))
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
                publish(OwnerScreen("observed",pid,page,emptyList(),gate.more(),false,q.serial,stable,snapshot.createStatus))
            }
            return
        }
        if(status=="CHANGED"||status=="UNAVAILABLE"){
            val outcome=if(status=="CHANGED") OwnerClientEpoch.Outcome.CHANGED else OwnerClientEpoch.Outcome.UNAVAILABLE
            if(finish(outcome,false)) publish(snapshot.copy(state=status.lowercase(),busy=false,responseSerial=q.serial))
            return
        }
        if(status!="OBSERVED"){finish(OwnerClientEpoch.Outcome.INVALID,false);return}
        val indices=b.getIntArray("indices");val progress=b.getLongArray("progress");val total=b.getLongArray("total")
        val states=b.getStringArray("states");val observations=b.getStringArray("observations");val titles=if(realOwner)b.getStringArray("titles") else null
        val keys=if(realOwner)b.getStringArray("displayKeys") else null
        val n=indices?.size ?: -1;val more=b.getBoolean("more")
        if(n !in 0..24||progress?.size!=n||total?.size!=n||states?.size!=n||observations?.size!=n||(realOwner&&(titles?.size!=n||keys?.size!=n))||(more&&n!=24)){
            finish(OwnerClientEpoch.Outcome.INVALID,false);return
        }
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
            publish(OwnerScreen("observed",pid,page,nextRows,gate.more(),false,q.serial))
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
