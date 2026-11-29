package com.alwansan.cinemana.composelab

import android.content.*
import android.os.*
import androidx.compose.runtime.*
import com.shabakaty.cinemana.htmlbridge.model.BoundedDownloadRead
import com.shabakaty.cinemana.htmlbridge.model.DownloadModel
import com.shabakaty.cinemana.htmlbridge.model.OwnerClientEpoch
import com.shabakaty.cinemana.htmlbridge.model.OwnerPageRead
import com.shabakaty.cinemana.htmlbridge.model.OwnerGroupCreate
import com.shabakaty.cinemana.htmlbridge.model.OwnerGroupMutation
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
private const val PREPARE_MUTATION=16
private const val MUTATION_PREPARED=17
private const val CONFIRM_MUTATION=18
private const val MUTATION_RESULT=19
private const val CANCEL_MUTATION=20
private const val MUTATION_CANCELED=21
private const val ATTACH_ITEMS=22
private const val OPEN_DESTINATIONS=23
private const val READ_DESTINATIONS=24
private const val DESTINATION_PAGE=25
private const val LEAVE_DESTINATIONS=26
private const val DESTINATIONS_LEFT=27
private const val PREPARE_ITEM=28
private const val ITEM_PREPARED=29
private const val CONFIRM_ITEM=30
private const val ITEM_RESULT=31
private const val CANCEL_ITEM=32
private const val ITEM_CANCELED=33
private const val ITEMS_ATTACHED=34
private val itemHandlePattern=Regex("u:[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
private val rootHandlePattern=Regex("r:[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
@Immutable
internal data class OwnerDestination(val title:String,val displayKey:String,val handle:String,val root:Boolean=false)
@Immutable
internal data class OwnerItemPrompt(val token:String,val title:String,val sourceTitle:String?,val destinationTitle:String?,
    val sourceRoot:Boolean,val destinationRoot:Boolean)
private data class ItemExpectation(val title:String,val memberTitle:String?,val destination:OwnerDestination)
@Immutable
internal data class OwnerMutationPrompt(val token:String,val action:OwnerGroupMutation.Action,val title:String,
    val name:String?,val memberCount:Int)
private data class MutationExpectation(val action:OwnerGroupMutation.Action,val title:String,val name:String?)
internal data class OwnerScreen(val state: String = "connecting", val pid: Int = 0, val page: Int = 0,
    val rows: List<OwnerRow> = emptyList(), val more: Boolean = false, val busy: Boolean = true,
    val responseSerial: Int = 0, val groupRows: List<OwnerGroupRow> = emptyList(), val createStatus: String = "",
    val memberRoute: Boolean = false, val memberOpening: Boolean = false, val memberReturning: Boolean = false,
    val memberTitle: String = "", val memberNotice: String = "",
    val mutationPrompt: OwnerMutationPrompt? = null, val mutationStatus: String = "",
    val itemCapabilities: Map<String,String> = emptyMap(), val itemTitle:String = "", val destinations:List<OwnerDestination> = emptyList(),
    val destinationPage:Int = 0, val destinationMore:Boolean = false, val itemPrompt:OwnerItemPrompt? = null, val itemStatus:String = "")
internal class LabOwnerClient(context: Context, private val timeoutMs: Long = 12000L, private val autoRefresh: Boolean = false, private val groupMode: Boolean = false, private val itemMode:Boolean=false) {
    private val app = context.applicationContext
    private val realOwner = app.packageName == "com.cinemana.pro"
    init { check(!groupMode || (realOwner && !autoRefresh)) { "groups are manual real-owner reads only" };check(!itemMode||realOwner) { "items require real owner" } }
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
    private var mutationExpectation: MutationExpectation? = null
    private var itemExpectation:ItemExpectation?=null
    private var itemMemberTitle:String?=null
    private val itemBackRequested=AtomicBoolean()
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
                    if (!send(if(itemMode) ATTACH_ITEMS else LabOwnerService.ATTACH,0,0)) terminal("unavailable")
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
        if((!backRequested.get()||(!next.memberRoute&&!next.memberOpening))&&(!itemBackRequested.get()||!next.state.startsWith("item-picker")))
            ui.post { if (!closed&&renderRevision.get()==revision&&(!backRequested.get()||(!next.memberRoute&&!next.memberOpening))&&(!itemBackRequested.get()||!next.state.startsWith("item-picker"))) screen=next }
        scheduleAuto()
    }
    private fun send(what: Int,s: Int,nav: Int,fixtureDelayMs: Int=0,createName: String?=null,
        selectionHandle: String?=null,mutationAction:OwnerGroupMutation.Action?=null,confirmationToken:String?=null): Boolean {
        val target=remote ?: return false
        val m=Message.obtain(null,what,s,nav)
        m.replyTo=inbox
        if(realOwner && fixtureDelayMs!=0) return false
        if(what in PREPARE_MUTATION..MUTATION_CANCELED && (!realOwner||!groupMode||nav!=0))return false
        if(what==PREPARE_MUTATION){
            if(mutationAction==null||confirmationToken!=null||selectionHandle==null||
                !Regex("m:[0-9a-f]{64}").matches(selectionHandle)||
                (if(mutationAction==OwnerGroupMutation.Action.RENAME)!OwnerGroupCreate.validName(createName) else createName!=null))return false
        }else{
            if(mutationAction!=null)return false
            if(what==CONFIRM_MUTATION||what==CANCEL_MUTATION){
                if(!OwnerGroupMutation.tokenShape(confirmationToken))return false
            }else if(confirmationToken!=null)return false
            if(what==CREATE_GROUP && (!realOwner||!groupMode||!OwnerGroupCreate.validName(createName))) return false
            if(what!=CREATE_GROUP && createName!=null) return false
            if(what==OPEN_MEMBERS && (!realOwner||!groupMode||selectionHandle==null||!Regex("m:[0-9a-f]{64}").matches(selectionHandle))) return false
            if(what!=OPEN_MEMBERS && selectionHandle!=null) return false
        }
        if(what in READ_MEMBERS..MEMBERS_LEFT && (!realOwner||!groupMode)) return false
        if(!realOwner || (what!=LabOwnerService.ATTACH&&what!=ATTACH_ITEMS)) {
            m.data=Bundle().apply {
                putLong("generation",transportGeneration)
                if(fixtureDelayMs!=0)putInt("fixtureDelayMs",fixtureDelayMs)
                if(createName!=null)putString("name",createName)
                if(selectionHandle!=null)putString("selectionHandle",selectionHandle)
                if(mutationAction!=null)putString("action",mutationAction.name)
                if(confirmationToken!=null)putString("token",confirmationToken)
            }
        }
        return try { target.send(m); true } catch (_: Exception) { false }
    }
    private fun releaseTransport() {
        worker.removeCallbacks(deadline)
        worker.removeCallbacks(autoTick)
        if (transportGeneration>0) send(LabOwnerService.DETACH,0,0)
        transportGeneration=0L; pending=null; mutationExpectation=null; itemExpectation=null;itemMemberTitle=null;remote=null
        if (bound) { try { app.unbindService(connection) } catch (_: IllegalArgumentException) {} }
        bound=false
    }
    private fun terminal(reason: String) {
        if (gate.phase()==OwnerClientEpoch.Phase.CLOSED) return
        // Preserve original terminal cause against stale ServiceConnection callbacks.
        if (snapshot.state in setOf("timeout","invalid","disconnected","unavailable-terminal")) return
        val outcome=if(pending?.create==true) "UNKNOWN" else snapshot.createStatus
        val mutationOutcome=when(pending?.mutation){
            OwnerClientEpoch.MutationStep.CONFIRM->"UNKNOWN"
            OwnerClientEpoch.MutationStep.PREPARE,OwnerClientEpoch.MutationStep.CANCEL->"UNAVAILABLE"
            else->if(snapshot.mutationPrompt!=null) "UNAVAILABLE" else snapshot.mutationStatus
        }
        val itemOutcome=when(pending?.item){
            OwnerClientEpoch.ItemStep.CONFIRM->"UNKNOWN"
            null->if(snapshot.itemPrompt!=null) "UNAVAILABLE" else snapshot.itemStatus
            else->"UNAVAILABLE"
        }
        gate.disconnect(epoch); releaseTransport()
        renderRevision.incrementAndGet();backRequested.set(false);itemBackRequested.set(false)
        publish(OwnerScreen(if(reason=="unavailable") "unavailable-terminal" else reason,busy=false,createStatus=outcome,mutationStatus=mutationOutcome,itemStatus=itemOutcome))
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
            memberRoute=false,memberOpening=false,memberReturning=true,memberNotice=if(manuallyRetired)"" else notice,itemCapabilities=emptyMap()))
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
    // Presentation-facing methods. No automatic confirmation, raw ID,
    // write retry, or action without an explicit current UI decision.
    fun prepareGroupMutation(row:OwnerGroupRow,action:OwnerGroupMutation.Action,name:String?=null){
        if(closed||!realOwner||!groupMode||row.selectionHandle.isEmpty()||
            (if(action==OwnerGroupMutation.Action.RENAME)!OwnerGroupCreate.validName(name) else name!=null)||
            !queued.compareAndSet(false,true))return
        if(!worker.post {
            queued.set(false)
            if(closed||snapshot.busy||snapshot.state!="observed"||gate.memberMode()||backRequested.get()||
                snapshot.mutationStatus=="UNKNOWN"||!snapshot.groupRows.contains(row))return@post
            val q=gate.beginMutationPrepare(SystemClock.elapsedRealtime()) ?: return@post
            mutationExpectation=MutationExpectation(action,row.title,name)
            pending=q
            publish(snapshot.copy(state="mutation-preparing",busy=true,more=false,mutationPrompt=null,mutationStatus="",
                groupRows=snapshot.groupRows.map{it.copy(selectionHandle="")}))
            armDeadline()
            android.util.Log.i("CPOwnerAuto","CP_OWNER_GROUP_MUTATION_BEGIN session="+autoTag+" serial="+q.serial+" step=PREPARE")
            if(!send(PREPARE_MUTATION,q.serial,0,createName=name,selectionHandle=row.selectionHandle,mutationAction=action)){
                gate.sendFailed(q);terminal("unavailable")
            }
        })queued.set(false)
    }
    fun confirmGroupMutation(prompt:OwnerMutationPrompt)=decideGroupMutation(prompt,true)
    fun cancelGroupMutation(prompt:OwnerMutationPrompt)=decideGroupMutation(prompt,false)
    private fun decideGroupMutation(prompt:OwnerMutationPrompt,confirm:Boolean){
        if(closed||!realOwner||!groupMode||!queued.compareAndSet(false,true))return
        if(!worker.post {
            queued.set(false)
            if(closed||snapshot.busy||snapshot.mutationPrompt!=prompt||snapshot.state!="mutation-confirmation")return@post
            val q=gate.beginMutationDecision(prompt.token,confirm,SystemClock.elapsedRealtime()) ?: return@post
            pending=q;mutationExpectation=null
            renderRevision.incrementAndGet()
            publish(snapshot.copy(state=if(confirm)"mutation-committing" else "mutation-canceling",busy=true,mutationPrompt=null))
            armDeadline()
            android.util.Log.i("CPOwnerAuto","CP_OWNER_GROUP_MUTATION_BEGIN session="+autoTag+" serial="+q.serial+" step="+(if(confirm)"CONFIRM" else "CANCEL"))
            if(!send(if(confirm)CONFIRM_MUTATION else CANCEL_MUTATION,q.serial,0,confirmationToken=prompt.token)){
                gate.sendFailed(q);terminal("unavailable")
            }
        })queued.set(false)
    }
    private fun sendItem(q:OwnerClientEpoch.Request,handle:String?=null):Boolean {
        if(!itemMode||!realOwner)return false
        val step=q.item?:return false
        val target=remote?:return false
        val what=when(step){
            OwnerClientEpoch.ItemStep.OPEN->OPEN_DESTINATIONS
            OwnerClientEpoch.ItemStep.NEXT,OwnerClientEpoch.ItemStep.REFRESH->READ_DESTINATIONS
            OwnerClientEpoch.ItemStep.BACK->LEAVE_DESTINATIONS
            OwnerClientEpoch.ItemStep.PREPARE->PREPARE_ITEM
            OwnerClientEpoch.ItemStep.CONFIRM->CONFIRM_ITEM
            OwnerClientEpoch.ItemStep.CANCEL->CANCEL_ITEM
        }
        val field=when(step){
            OwnerClientEpoch.ItemStep.OPEN->"itemHandle"
            OwnerClientEpoch.ItemStep.PREPARE->"destinationHandle"
            OwnerClientEpoch.ItemStep.CONFIRM,OwnerClientEpoch.ItemStep.CANCEL->"token"
            else->null
        }
        val valid=when(step){
            OwnerClientEpoch.ItemStep.OPEN->handle!=null&&itemHandlePattern.matches(handle)
            OwnerClientEpoch.ItemStep.PREPARE->handle!=null&&(rootHandlePattern.matches(handle)||Regex("m:[0-9a-f]{64}").matches(handle))
            OwnerClientEpoch.ItemStep.CONFIRM,OwnerClientEpoch.ItemStep.CANCEL->OwnerClientEpoch.itemTokenShape(handle)
            else->handle==null
        }
        if(!valid||q.generation!=transportGeneration)return false
        val nav=when(step){OwnerClientEpoch.ItemStep.NEXT->2;OwnerClientEpoch.ItemStep.REFRESH->3;else->0}
        val m=Message.obtain(null,what,q.serial,nav);m.replyTo=inbox
        m.data=Bundle().apply{putLong("generation",transportGeneration);if(field!=null)putString(field,handle)}
        return try{target.send(m);true}catch(_:Exception){false}
    }
    private fun dispatchItem(q:OwnerClientEpoch.Request,handle:String?=null){
        pending=q
        armDeadline()
        android.util.Log.i("CPOwnerAuto","CP_OWNER_ITEM_BEGIN session="+autoTag+" serial="+q.serial+" step="+q.item?.name)
        if(!sendItem(q,handle)){gate.sendFailed(q);terminal("unavailable")}
    }
    fun openItemDestinations(row:OwnerRow,handle:String){
        if(closed||!itemMode||!itemHandlePattern.matches(handle)||!queued.compareAndSet(false,true))return
        if(!worker.post{
            queued.set(false)
            if(closed||snapshot.busy||snapshot.state!="observed"||snapshot.itemStatus=="UNKNOWN"||
                snapshot.itemCapabilities[row.displayKey]!=handle||!snapshot.rows.contains(row)||
                row.observation!="OBSERVED"||row.transport!="COMPLETED")return@post
            val q=gate.beginItemOpen(SystemClock.elapsedRealtime())?:return@post
            worker.removeCallbacks(autoTick)
            itemMemberTitle=if(snapshot.memberRoute)snapshot.memberTitle else null
            publish(snapshot.copy(state="item-picker-reading",busy=true,more=false,itemTitle=row.title,itemCapabilities=emptyMap(),
                destinations=emptyList(),destinationPage=0,destinationMore=false,itemPrompt=null,itemStatus=""))
            dispatchItem(q,handle)
        })queued.set(false)
    }
    fun itemDestinationPage(next:Boolean){
        if(closed||!itemMode||itemBackRequested.get()||!queued.compareAndSet(false,true))return
        if(!worker.post{
            queued.set(false)
            if(closed||snapshot.state!="item-picker"||snapshot.busy||itemBackRequested.get())return@post
            val q=gate.beginItemPage(if(next)OwnerClientEpoch.Move.NEXT else OwnerClientEpoch.Move.REFRESH,SystemClock.elapsedRealtime())?:return@post
            publish(snapshot.copy(state="item-picker-reading",busy=true,destinations=emptyList(),destinationMore=false))
            dispatchItem(q)
        })queued.set(false)
    }
    fun leaveItemDestinations(){
        if(closed||!itemMode||!screen.state.startsWith("item-picker")||!itemBackRequested.compareAndSet(false,true))return
        renderRevision.incrementAndGet()
        screen=screen.copy(state="item-returning",busy=true,destinations=emptyList(),destinationMore=false)
        if(!worker.post{
            if(closed)return@post
            val q=gate.beginItemBack(SystemClock.elapsedRealtime())
            if(q==null){terminal("unavailable");return@post}
            publish(snapshot.copy(state="item-returning",busy=true,destinations=emptyList(),destinationMore=false))
            dispatchItem(q)
        })close()
    }
    fun prepareItem(destination:OwnerDestination){
        if(closed||!itemMode||destination.handle.isEmpty()||itemBackRequested.get()||!queued.compareAndSet(false,true))return
        if(!worker.post{
            queued.set(false)
            if(closed||snapshot.busy||snapshot.state!="item-picker"||itemBackRequested.get()||
                !snapshot.destinations.contains(destination))return@post
            val q=gate.beginItemPrepare(SystemClock.elapsedRealtime())?:return@post
            itemExpectation=ItemExpectation(snapshot.itemTitle,itemMemberTitle,destination)
            publish(snapshot.copy(state="item-preparing",busy=true,destinations=emptyList(),destinationMore=false))
            dispatchItem(q,destination.handle)
        })queued.set(false)
    }
    fun confirmItem(prompt:OwnerItemPrompt)=decideItem(prompt,true)
    fun cancelItem(prompt:OwnerItemPrompt)=decideItem(prompt,false)
    private fun decideItem(prompt:OwnerItemPrompt,confirm:Boolean){
        if(closed||!itemMode||!queued.compareAndSet(false,true))return
        if(!worker.post{
            queued.set(false)
            if(closed||snapshot.busy||snapshot.state!="item-confirmation"||snapshot.itemPrompt!=prompt)return@post
            val q=gate.beginItemDecision(prompt.token,confirm,SystemClock.elapsedRealtime())?:return@post
            itemExpectation=null;renderRevision.incrementAndGet()
            publish(snapshot.copy(state=if(confirm)"item-committing" else "item-canceling",busy=true,itemPrompt=null,itemStatus=""))
            dispatchItem(q,prompt.token)
        })queued.set(false)
    }
    private fun itemSettled(q:OwnerClientEpoch.Request,pid:Int,status:String){
        pending=null;itemExpectation=null;itemMemberTitle=null;worker.removeCallbacks(deadline)
        renderRevision.incrementAndGet();itemBackRequested.set(false)
        android.util.Log.i("CPOwnerAuto","CP_OWNER_ITEM_RESULT session="+autoTag+" serial="+q.serial+" step="+q.item?.name+" status="+status)
        if(status=="UNKNOWN"){
            releaseTransport()
            publish(OwnerScreen("unavailable-terminal",busy=false,itemStatus="UNKNOWN"));return
        }
        // Exactly one new FIRST on the existing root tab, not a write retry.
        publish(OwnerScreen("reading",pid,busy=false,responseSerial=q.serial,itemStatus=status))
        startRead(1)
    }
    private fun receiveItem(m:Message,q:OwnerClientEpoch.Request,g:Long,pid:Int){
        val b=m.data
        val now=SystemClock.elapsedRealtime()
        val step=q.item?:return
        val reject=m.what==LabOwnerService.REJECTED
        if(step==OwnerClientEpoch.ItemStep.BACK){
            if(!gate.finishItemBack(epoch,g,pid,q.serial,m.what==DESTINATIONS_LEFT,now)){terminal("unavailable");return}
            itemSettled(q,pid,"CANCELED");return
        }
        if(step in setOf(OwnerClientEpoch.ItemStep.OPEN,OwnerClientEpoch.ItemStep.NEXT,OwnerClientEpoch.ItemStep.REFRESH)){
            if(itemBackRequested.get())return
            if(reject){
                if(!gate.finishItemPage(epoch,g,pid,q.serial,OwnerClientEpoch.Outcome.REJECTED,false,now)){terminal("invalid");return}
                itemSettled(q,pid,"REJECTED");return
            }
            if(m.what!=DESTINATION_PAGE||b.get("status") !is String||b.get("more") !is Boolean){terminal("invalid");return}
            val titles=b.getStringArray("titles");val keys=b.getStringArray("displayKeys");val handles=b.getStringArray("destinationHandles")
            val root=b.get("rootHandle");val more=b.getBoolean("more");val n=titles?.size?:-1
            if(n !in 0..24||keys?.size!=n||handles?.size!=n||(more&&n!=24)||
                (root!=null&&(root !is String||!rootHandlePattern.matches(root)))){terminal("invalid");return}
            val status=b.getString("status")
            if(status=="CHANGED"||status=="UNAVAILABLE"){
                if(n!=0||more||root!=null){terminal("invalid");return}
                val outcome=if(status=="CHANGED")OwnerClientEpoch.Outcome.CHANGED else OwnerClientEpoch.Outcome.UNAVAILABLE
                if(!gate.finishItemPage(epoch,g,pid,q.serial,outcome,false,now)){terminal("invalid");return}
                itemSettled(q,pid,status);return
            }
            if(status!="OBSERVED"){terminal("invalid");return}
            val destinations=ArrayList<OwnerDestination>(n+1);val seenKeys=HashSet<String>();val seenHandles=HashSet<String>()
            val keyPattern=Regex("[0-9a-f]{64}");val capability=Regex("m:[0-9a-f]{64}")
            for(i in 0 until n){
                val title=titles!![i];val key=keys!![i];val handle=handles!![i]
                if(title==null||title!=OwnerPageRead.safeTitle(title)||key==null||!keyPattern.matches(key)||!seenKeys.add(key)||
                    handle==null||(handle.isNotEmpty()&&(!capability.matches(handle)||!seenHandles.add(handle)))){terminal("invalid");return}
                destinations.add(OwnerDestination(title,key,if(OwnerGroupCreate.validName(title))handle else ""))
            }
            if(root is String)destinations.add(OwnerDestination("","root",root,true))
            if(!gate.finishItemPage(epoch,g,pid,q.serial,OwnerClientEpoch.Outcome.OBSERVED,more,now)){terminal("invalid");return}
            pending=null;worker.removeCallbacks(deadline)
            publish(snapshot.copy(state="item-picker",busy=false,responseSerial=q.serial,destinations=destinations.toList(),
                destinationPage=gate.itemPage(),destinationMore=gate.itemMore()))
            return
        }
        val outcome=when{
            reject->OwnerClientEpoch.MutationOutcome.REJECTED
            m.what==ITEM_CANCELED&&step==OwnerClientEpoch.ItemStep.CANCEL->OwnerClientEpoch.MutationOutcome.CANCELED
            (m.what==ITEM_PREPARED&&step==OwnerClientEpoch.ItemStep.PREPARE)||(m.what==ITEM_RESULT&&step==OwnerClientEpoch.ItemStep.CONFIRM)->
                OwnerClientEpoch.MutationOutcome.values().firstOrNull{it.name==b.get("status")}?:OwnerClientEpoch.MutationOutcome.MALFORMED
            else->OwnerClientEpoch.MutationOutcome.MALFORMED
        }
        if((outcome==OwnerClientEpoch.MutationOutcome.CANCELED&&m.what!=ITEM_CANCELED)||
            (outcome==OwnerClientEpoch.MutationOutcome.REJECTED&&!reject)){terminal("invalid");return}
        var prompt:OwnerItemPrompt?=null
        if(outcome==OwnerClientEpoch.MutationOutcome.PREPARED){
            val expected=itemExpectation
            val token=b.get("token");val title=b.get("title");val source=b.get("sourceTitle");val dest=b.get("destinationTitle")
            val sourceRoot=b.get("sourceRoot");val destRoot=b.get("destinationRoot")
            if(expected==null||token !is String||!OwnerClientEpoch.itemTokenShape(token)||title !is String||
                !OwnerGroupCreate.validName(title)||title!=expected.title||sourceRoot !is Boolean||destRoot !is Boolean||
                (if(sourceRoot)source!=null else source !is String||!OwnerGroupCreate.validName(source))||
                (if(destRoot)dest!=null else dest !is String||!OwnerGroupCreate.validName(dest))||
                (sourceRoot&&destRoot)||destRoot!=expected.destination.root||
                (!destRoot&&dest!=expected.destination.title)||
                (expected.memberTitle!=null&&(sourceRoot||source!=expected.memberTitle))){terminal("invalid");return}
            prompt=OwnerItemPrompt(token,title,source as String?,dest as String?,sourceRoot,destRoot)
        }
        if(!gate.finishItemMutation(epoch,g,pid,q.serial,outcome,prompt?.token,now)){terminal("invalid");return}
        if(prompt!=null){
            pending=null;itemExpectation=null;worker.removeCallbacks(deadline)
            publish(snapshot.copy(state="item-confirmation",busy=false,responseSerial=q.serial,itemPrompt=prompt,itemStatus="PREPARED"))
        }else itemSettled(q,pid,outcome.name)
    }
    private fun startRead(nav: Int, fixtureDelayMs: Int=0, automatic: Boolean=false) {
        if (closed||backRequested.get()||itemBackRequested.get()) return
        val move=when(nav){1->OwnerClientEpoch.Move.FIRST;2->OwnerClientEpoch.Move.NEXT;3->OwnerClientEpoch.Move.REFRESH;else->return}
        val members=gate.memberMode()
        if(members&&(automatic||fixtureDelayMs!=0||!snapshot.memberRoute))return
        val q=if(members)gate.beginMemberPage(move,SystemClock.elapsedRealtime()) else gate.begin(move,SystemClock.elapsedRealtime())
        if(q==null){scheduleAuto();return}
        worker.removeCallbacks(autoTick)
        pending=q
        // Keep the last successful snapshot visible during automatic reads;
        // a failed reply still marks it stale and hides progress.
        publish(snapshot.copy(state=if(automatic && snapshot.state=="observed") "observed" else "reading",busy=true,
            itemCapabilities=if(automatic)snapshot.itemCapabilities else emptyMap()))
        if(automatic) android.util.Log.i("CPOwnerAuto","CP_OWNER_AUTO_BEGIN session="+autoTag+" serial="+q.serial)
        armDeadline()
        if(members)android.util.Log.i("CPOwnerAuto","CP_OWNER_MEMBER_BEGIN session="+autoTag+" serial="+q.serial+" move="+move.name)
        else if(groupMode) android.util.Log.i("CPOwnerAuto","CP_OWNER_GROUP_READ_BEGIN session="+autoTag+" serial="+q.serial)
        if (!send(if(members) READ_MEMBERS else if(groupMode) READ_GROUPS else LabOwnerService.READ,q.serial,nav,fixtureDelayMs)) {
            gate.sendFailed(q); terminal("unavailable")
        }
    }
    private fun receiveMutation(m:Message,q:OwnerClientEpoch.Request,g:Long,pid:Int){
        val b=m.data
        val outcome=when{
            m.what==LabOwnerService.REJECTED->OwnerClientEpoch.MutationOutcome.REJECTED
            m.what==MUTATION_CANCELED&&q.mutation==OwnerClientEpoch.MutationStep.CANCEL->OwnerClientEpoch.MutationOutcome.CANCELED
            (m.what==MUTATION_PREPARED&&q.mutation==OwnerClientEpoch.MutationStep.PREPARE)||
                (m.what==MUTATION_RESULT&&q.mutation==OwnerClientEpoch.MutationStep.CONFIRM)->
                OwnerClientEpoch.MutationOutcome.values().firstOrNull{it.name==b.get("status")} ?: OwnerClientEpoch.MutationOutcome.MALFORMED
            else->OwnerClientEpoch.MutationOutcome.MALFORMED
        }
        var prompt:OwnerMutationPrompt?=null
        if(outcome==OwnerClientEpoch.MutationOutcome.PREPARED){
            val expected=mutationExpectation
            val token=b.get("token");val title=b.get("title");val count=b.get("memberCount")
            if(expected==null||token !is String||!OwnerGroupMutation.tokenShape(token)||
                title !is String||!OwnerGroupCreate.validName(title)||title!=expected.title||
                count !is Int||count !in 0..OwnerGroupMutation.MAX_MEMBERS||b.get("action")!=expected.action.name||
                (if(expected.action==OwnerGroupMutation.Action.RENAME)b.get("name") !is String||b.get("name")!=expected.name else b.containsKey("name"))){
                terminal("invalid");return
            }
            prompt=OwnerMutationPrompt(token,expected.action,title,expected.name,count)
        }
        // Status strings CANCELED/REJECTED are valid only as the corresponding
        // ACK or rejection opcode, not smuggled in a status payload.
        if((outcome==OwnerClientEpoch.MutationOutcome.CANCELED&&m.what!=MUTATION_CANCELED)||
            (outcome==OwnerClientEpoch.MutationOutcome.REJECTED&&m.what!=LabOwnerService.REJECTED)){
            terminal("invalid");return
        }
        if(!gate.finishMutation(epoch,g,pid,q.serial,outcome,prompt?.token,SystemClock.elapsedRealtime())){
            if(gate.phase()==OwnerClientEpoch.Phase.LOST)terminal("invalid")
            return
        }
        pending=null;mutationExpectation=null;worker.removeCallbacks(deadline)
        android.util.Log.i("CPOwnerAuto","CP_OWNER_GROUP_MUTATION_RESULT session="+autoTag+" serial="+q.serial+" step="+q.mutation?.name+" status="+outcome.name)
        if(outcome==OwnerClientEpoch.MutationOutcome.UNKNOWN){
            releaseTransport();renderRevision.incrementAndGet()
            publish(OwnerScreen("unavailable-terminal",busy=false,mutationStatus="UNKNOWN"));return
        }
        if(prompt!=null){
            publish(snapshot.copy(state="mutation-confirmation",busy=false,responseSerial=q.serial,mutationPrompt=prompt,mutationStatus="PREPARED"))
            return
        }
        // Every known result retires the current page, even a rejection that
        // may have consumed the selection. Exactly one FIRST; never re-send.
        publish(OwnerScreen("reading",pid,busy=false,responseSerial=q.serial,mutationStatus=outcome.name))
        startRead(1)
    }
    private fun receive(m: Message) {
        if (closed || m.sendingUid!=android.os.Process.myUid()) return
        try { receiveChecked(m) } catch (_: RuntimeException) { terminal("invalid") }
    }
    private fun receiveChecked(m: Message) {
        val b=m.data
        if(realOwner) {
            val itemReply=m.what in setOf(DESTINATION_PAGE,DESTINATIONS_LEFT,ITEM_PREPARED,ITEM_RESULT,ITEM_CANCELED)
            if(itemReply){
                val q=pending?:return
                if(!itemMode||q.item==null||m.arg1!=q.serial)return
                if(b.get("generation") !is Long||b.get("ownerPid") !is Int||m.arg2!=0){terminal("invalid");return}
                if(b.getLong("generation")!=q.generation||b.getInt("ownerPid")!=q.pid)return
            }
            // A retired mutation response cannot invalidate a newer request
            // or reopen a confirmation. Validate the current identity first.
            if(m.what==MUTATION_PREPARED||m.what==MUTATION_RESULT||m.what==MUTATION_CANCELED){
                val q=pending ?: return
                if(q.mutation==null||m.arg1!=q.serial)return
                if(b.get("generation") !is Long||b.get("ownerPid") !is Int||m.arg2!=0){terminal("invalid");return}
                if(b.getLong("generation")!=q.generation||b.getInt("ownerPid")!=q.pid)return
            }
            val expected=when(m.what) {
                LabOwnerService.ATTACHED->if(!itemMode)setOf("generation","ownerPid")else emptySet()
                ITEMS_ATTACHED->if(itemMode)setOf("generation","ownerPid")else emptySet()
                LabOwnerService.REJECTED->setOf("generation","ownerPid")
                MEMBERS_LEFT->if(groupMode)setOf("generation","ownerPid")else emptySet()
                MEMBER_PAGE->if(groupMode)setOf("generation","ownerPid","status","more","indices","progress","total","states","observations","titles","displayKeys")+(if(itemMode)setOf("itemHandles")else emptySet())else emptySet()
                LabOwnerService.PAGE->if(groupMode) emptySet() else setOf("generation","ownerPid","status","more","indices","progress","total","states","observations","titles","displayKeys")+(if(itemMode)setOf("itemHandles")else emptySet())
                GROUP_PAGE->if(groupMode) setOf("generation","ownerPid","status","more","titles","displayKeys","selectionHandles") else emptySet()
                CREATE_RESULT->if(groupMode) setOf("generation","ownerPid","status") else emptySet()
                MUTATION_PREPARED->if(groupMode){
                    if(b.get("status")=="PREPARED"){
                        val fields=setOf("generation","ownerPid","status","token","action","title","memberCount")
                        if(b.get("action")=="RENAME")fields+"name" else fields
                    }else setOf("generation","ownerPid","status")
                }else emptySet()
                MUTATION_RESULT->if(groupMode)setOf("generation","ownerPid","status")else emptySet()
                MUTATION_CANCELED->if(groupMode)setOf("generation","ownerPid")else emptySet()
                DESTINATION_PAGE->if(itemMode)setOf("generation","ownerPid","status","more","titles","displayKeys","destinationHandles","rootHandle")else emptySet()
                DESTINATIONS_LEFT,ITEM_CANCELED->if(itemMode)setOf("generation","ownerPid")else emptySet()
                ITEM_PREPARED->if(itemMode){
                    if(b.get("status")=="PREPARED")setOf("generation","ownerPid","status","token","title","sourceTitle","destinationTitle","sourceRoot","destinationRoot")
                    else setOf("generation","ownerPid","status")
                }else emptySet()
                ITEM_RESULT->if(itemMode)setOf("generation","ownerPid","status")else emptySet()
                else->emptySet()
            }
            if(expected.isEmpty()||b.keySet()!=expected||b.get("generation") !is Long||b.get("ownerPid") !is Int||m.arg2!=0){
                terminal("invalid");return
            }
        }
        val g=b.getLong("generation",-1)
        val pid=b.getInt("ownerPid",0)
        if (m.what==(if(itemMode)ITEMS_ATTACHED else LabOwnerService.ATTACHED) && m.arg1==0 && remote!=null && gate.phase()==OwnerClientEpoch.Phase.CONNECTING) {
            if (gate.attach(epoch,g,pid,SystemClock.elapsedRealtime())) {
                worker.removeCallbacks(deadline)
                transportGeneration=g
                publish(OwnerScreen(pid=pid,busy=false)); startRead(1)
            } else if (gate.phase()==OwnerClientEpoch.Phase.LOST) terminal("timeout")
            return
        }
        val q=pending ?: return
        if (g!=q.generation || pid!=q.pid || m.arg1!=q.serial) return
        if(q.item!=null){receiveItem(m,q,g,pid);return}
        if(q.mutation!=null){receiveMutation(m,q,g,pid);return}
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
                publish(OwnerScreen("observed",pid,page,emptyList(),gate.more(),false,q.serial,stable,snapshot.createStatus,memberNotice=snapshot.memberNotice,mutationStatus=snapshot.mutationStatus,itemStatus=snapshot.itemStatus))
            }
            return
        }
        val indices=b.getIntArray("indices");val progress=b.getLongArray("progress");val total=b.getLongArray("total")
        val states=b.getStringArray("states");val observations=b.getStringArray("observations");val titles=if(realOwner)b.getStringArray("titles") else null
        val keys=if(realOwner)b.getStringArray("displayKeys") else null
        val itemHandles=if(itemMode)b.getStringArray("itemHandles")else null
        val n=indices?.size ?: -1;val more=b.getBoolean("more")
        if(n !in 0..24||progress?.size!=n||total?.size!=n||states?.size!=n||observations?.size!=n||(realOwner&&(titles?.size!=n||keys?.size!=n))||(itemMode&&itemHandles?.size!=n)||(more&&n!=24)){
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
        val capabilities=LinkedHashMap<String,String>();val seenItemHandles=HashSet<String>()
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
            if(itemMode){
                val h=itemHandles!![i]
                if(h==null||(h.isNotEmpty()&&(!itemHandlePattern.matches(h)||!seenItemHandles.add(h)||
                    state!="COMPLETED"||obs!="OBSERVED"||!OwnerGroupCreate.validName(title)))){
                    finish(OwnerClientEpoch.Outcome.INVALID,false);return
                }
                if(h.isNotEmpty())capabilities[key]=h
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
                    responseSerial=q.serial,memberRoute=true,memberOpening=false,memberReturning=false,memberNotice="",itemCapabilities=capabilities.toMap()))
            }else publish(OwnerScreen("observed",pid,page,nextRows,gate.more(),false,q.serial,itemCapabilities=capabilities.toMap(),itemStatus=snapshot.itemStatus))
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
