package com.alwansan.cinemana.composelab

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import com.shabakaty.cinemana.htmlbridge.model.OwnerGroupCreate
import com.shabakaty.cinemana.htmlbridge.model.OwnerGroupMutation

// Rows are a bounded projection, not a second source of truth. A transport
// response serial or busy flag alone does not invalidate the diagnostic list.
// The presentation list must still invalidate when its freshness changes.
// OwnerRow and published lists are immutable values. This projection is
// stable across metadata-only snapshots; never mutate the list in place.
@Immutable
internal data class OwnerListSlice(val page:Int,val rows:List<OwnerRow>,val fresh:Boolean)
internal fun ownerListSlice(state:OwnerScreen,presentation:Boolean)=
    OwnerListSlice(state.page,state.rows,presentation && state.state=="observed")

// Capability maps are published immutable snapshots, never mutated in place.
// Header-only busy/serial changes are irrelevant to an actionless list.
// Only a displayed eligible action needs its enabled state invalidated.
@Immutable
internal data class OwnerItemActions(val handles:Map<String,String>,val enabled:Boolean)
private val noItemActions=OwnerItemActions(emptyMap(),false)
internal fun ownerItemActions(state:OwnerScreen,interactive:Boolean):OwnerItemActions {
    if(!interactive||state.state!="observed"||groupMutationLocked(state)||itemLocked(state)||
        state.itemCapabilities.isEmpty())return noItemActions
    return OwnerItemActions(state.itemCapabilities,!state.busy)
}

@Composable
internal fun OwnerReadPanel(foreground: Boolean, onDrawState: ((OwnerScreen,Int,Int)->Unit)?=null, presentation: Boolean=false, close: () -> Unit) {
    var groups by remember { mutableStateOf(false) }
    // The same group binding survives member navigation; changing root tabs
    // disposes the old binding and can never resurrect its capabilities.
    key(groups) {
        OwnerReadSession(foreground,onDrawState,presentation,groups,{groups=it},close)
    }
}

@Composable
private fun OwnerReadSession(foreground:Boolean,onDrawState:((OwnerScreen,Int,Int)->Unit)?,presentation:Boolean,groups:Boolean,switchGroups:(Boolean)->Unit,close:()->Unit) {
    val context=LocalContext.current
    val realOwner=context.packageName=="com.cinemana.pro"
    var client by remember { mutableStateOf<LabOwnerClient?>(null) }
    var reconnect by remember { mutableIntStateOf(0) }
    DisposableEffect(foreground, context, reconnect, presentation, groups) {
        val connection=if(foreground) LabOwnerClient(context,autoRefresh=realOwner && presentation && !groups,groupMode=groups,itemMode=realOwner&&presentation) else null
        client=connection
        onDispose { connection?.close() }
    }
    // Observe the screen exactly once at the route boundary. Header and
    // rows must never independently subscribe to different recomposition
    // scopes of a live IPC snapshot (the actual diagnostic tree showed
    // Reply:2 / 0 rows alongside four fresh rows). Pass the immutable value
    // explicitly; a metadata-only change still skips the equal list slice.
    val current=client
    val state=current?.screen ?: OwnerScreen()
    val actions=remember(current){current?.let(::LiveOwnerReadActions)}
    OwnerReadContent(state,actions,realOwner,presentation,groups,switchGroups,{reconnect++},close,onDrawState)
}

/**
 * UI event boundary only. Production supplies the existing live client adapter;
 * Android tests supply synthetic snapshots/events without starting or binding an owner.
 * No capability validation, permission, command handling or persistence moves here.
 */
internal interface OwnerReadActions {
    fun request(nav:Int)
    fun leaveMembers()
    fun openMembers(row:OwnerGroupRow)
    fun openItemDestinations(row:OwnerRow,handle:String)
    fun leaveItemDestinations()
    fun itemDestinationPage(next:Boolean)
    fun prepareItem(destination:OwnerDestination)
    fun cancelItem(prompt:OwnerItemPrompt)
    fun confirmItem(prompt:OwnerItemPrompt)
    fun createGroup(name:String)
    fun prepareGroupMutation(row:OwnerGroupRow,action:OwnerGroupMutation.Action,name:String?=null)
    fun cancelGroupMutation(prompt:OwnerMutationPrompt)
    fun confirmGroupMutation(prompt:OwnerMutationPrompt)
}
private class LiveOwnerReadActions(private val client:LabOwnerClient):OwnerReadActions {
    override fun request(nav:Int)=client.request(nav)
    override fun leaveMembers()=client.leaveMembers()
    override fun openMembers(row:OwnerGroupRow)=client.openMembers(row)
    override fun openItemDestinations(row:OwnerRow,handle:String)=client.openItemDestinations(row,handle)
    override fun leaveItemDestinations()=client.leaveItemDestinations()
    override fun itemDestinationPage(next:Boolean)=client.itemDestinationPage(next)
    override fun prepareItem(destination:OwnerDestination)=client.prepareItem(destination)
    override fun cancelItem(prompt:OwnerItemPrompt)=client.cancelItem(prompt)
    override fun confirmItem(prompt:OwnerItemPrompt)=client.confirmItem(prompt)
    override fun createGroup(name:String)=client.createGroup(name)
    override fun prepareGroupMutation(row:OwnerGroupRow,action:OwnerGroupMutation.Action,name:String?)=
        client.prepareGroupMutation(row,action,name)
    override fun cancelGroupMutation(prompt:OwnerMutationPrompt)=client.cancelGroupMutation(prompt)
    override fun confirmGroupMutation(prompt:OwnerMutationPrompt)=client.confirmGroupMutation(prompt)
}

/** Actual route content, also exercised with synthetic snapshots by the
 * standalone Compose regression. No independent live state reads below it. */
@Composable
internal fun OwnerReadContent(state:OwnerScreen,current:OwnerReadActions?,realOwner:Boolean,presentation:Boolean,
    groups:Boolean,switchGroups:(Boolean)->Unit,reconnect:()->Unit,close:()->Unit,
    onDrawState:((OwnerScreen,Int,Int)->Unit)?=null,onRowsComposed:(()->Unit)?=null) {
    val drawObserver=if(onDrawState==null)Modifier else Modifier.drawWithContent {
        drawContent()
        // Report the same composition snapshot supplied to the visible
        // header/list, not a newly read client value in the draw phase.
        onDrawState.invoke(state,size.width.toInt(),size.height.toInt())
    }
    val memberRoute=state.memberRoute
    val memberTransition=state.memberRoute||state.memberOpening||state.memberReturning
    val groupScroll=rememberLazyListState()
    val itemActive=state.state.startsWith("item-")
    val mutationLocked=groupMutationLocked(state)||itemLocked(state)
    var selected by remember(current,state.responseSerial){mutableStateOf<OwnerGroupRow?>(null)}
    BackHandler(enabled=groups&&groupMutationLocked(state)&&state.mutationStatus!="UNKNOWN") { /* wait for explicit decision/result */ }
    BackHandler(enabled=groups&&memberTransition&&!itemActive) { current?.leaveMembers() }
    BackHandler(enabled=itemActive&&state.itemPrompt==null) {
        if(state.state.startsWith("item-picker"))current?.leaveItemDestinations()
        // While prepare/decision is pending, Back cannot silently replay or
        // override the admitted command. The explicit dialog owns its Back.
    }
    if(realOwner&&presentation&&itemActive&&current!=null) {
        ItemMembershipPanel(state,current,Modifier.fillMaxSize().then(drawObserver))
        return
    }
    Column(Modifier.fillMaxSize().then(drawObserver),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        if(realOwner&&presentation&&!memberRoute) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            FilterChip(selected=!groups,onClick={switchGroups(false)},enabled=!memberTransition&&!mutationLocked,label={Text("العناصر")})
            FilterChip(selected=groups,onClick={switchGroups(true)},enabled=!memberTransition&&!mutationLocked,label={Text("المجموعات")})
        }
        OwnerReadHeader(state,current,realOwner,presentation,groups,reconnect,close)
        if(groups&&!memberRoute) {
            val manage:((OwnerGroupRow)->Unit)?=if(realOwner&&presentation&&current!=null) ({row -> selected=row}) else null
            OwnerGroupRows(state,Modifier.weight(1f),groupScroll,manage){current?.openMembers(it)}
        }
        else {
            val fresh=presentation&&state.state=="observed"
            val visible=remember(state.page,state.rows,fresh){OwnerListSlice(state.page,state.rows,fresh)}
            val interactive=realOwner&&presentation&&current!=null
            val actions=ownerItemActions(state,interactive)
            val onItem:((OwnerRow,String)->Unit)?=remember(current,interactive){
                if(interactive&&current!=null) current::openItemDestinations else null
            }
            OwnerReadSlice(visible,realOwner,presentation,Modifier.weight(1f),onRowsComposed,actions,onItem)
        }
    }
    if(realOwner&&presentation&&groups&&!memberTransition&&current!=null) {
        GroupMutationDialogs(state,current,selected,{selected=null})
    }
}

private fun groupMutationLocked(state:OwnerScreen)=state.mutationPrompt!=null||state.state.startsWith("mutation-")||state.mutationStatus=="UNKNOWN"
private fun itemLocked(state:OwnerScreen)=state.state.startsWith("item-")||state.itemPrompt!=null||state.itemStatus=="UNKNOWN"

/** Keep every owner-published confirmation detail reachable at compact heights
 * or large font scales; a new prompt starts at the top. The caller retains
 * decision/cancellation ownership and the dialog's separate action buttons. */
@Composable
internal fun OwnerReviewBody(prompt:Any,tag:String,content:@Composable ColumnScope.()->Unit) {
    key(prompt) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).testTag(tag),
            verticalArrangement=Arrangement.spacedBy(8.dp),content=content)
    }
}

@Composable
private fun ItemMembershipPanel(state:OwnerScreen,current:OwnerReadActions,modifier:Modifier) {
    val picker=state.state.startsWith("item-picker")
    val prompt=state.itemPrompt
    Column(modifier,verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Text("عضوية المجموعة",style=MaterialTheme.typography.headlineMedium,modifier=Modifier.testTag("item-membership-title"))
        Text(state.itemTitle,maxLines=2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.titleMedium)
        Text(when(state.state){
            "item-picker"->"اختر المجموعة الوجهة"
            "item-picker-reading"->"جارٍ قراءة المجموعات"
            "item-preparing"->"جارٍ التحقق من العضوية"
            "item-confirmation"->"بانتظار قرارك"
            "item-committing"->"جارٍ تنفيذ نقل العنصر"
            "item-canceling"->"جارٍ إلغاء النقل"
            else->"جارٍ الرجوع إلى القائمة"
        },Modifier.testTag("item-membership-status"))
        if(picker){
            Text("صفحة ${state.destinationPage} · الوجهات",Modifier.testTag("item-destination-page"))
            OwnerActionFlow {
                TextButton(onClick={current.leaveItemDestinations()},modifier=Modifier.testTag("item-picker-back")){Text("رجوع")}
                TextButton(onClick={current.itemDestinationPage(false)},enabled=!state.busy&&state.destinationPage>0,
                    modifier=Modifier.testTag("item-picker-refresh")){Text("تحديث")}
                TextButton(onClick={current.itemDestinationPage(true)},enabled=!state.busy&&state.destinationMore,
                    modifier=Modifier.testTag("item-picker-next")){Text("التالي")}
            }
            if(!state.busy&&state.destinations.isEmpty())Text("لا توجد وجهات متاحة")
            LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)){
                items(state.destinations,key={it.displayKey},contentType={"destination"}){destination->
                    Card(onClick={current.prepareItem(destination)},enabled=!state.busy&&destination.handle.isNotEmpty(),
                        modifier=Modifier.fillMaxWidth().testTag(if(destination.root)"item-destination-root" else "item-destination-card")){
                        Column(Modifier.padding(12.dp)){
                            Text(if(destination.root)"إزالة من المجموعة (دون مجموعة)" else destination.title,
                                maxLines=2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.titleMedium)
                            if(destination.handle.isEmpty())Text("هذه الوجهة غير متاحة للتعديل هنا",style=MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }else if(state.busy)LinearProgressIndicator(modifier=Modifier.fillMaxWidth())
    }
    if(prompt!=null&&state.state=="item-confirmation"&&!state.busy){
        var decided by remember(current,prompt){mutableStateOf(false)}
        val cancel={if(!decided){decided=true;current.cancelItem(prompt)}}
        val confirm={if(!decided){decided=true;current.confirmItem(prompt)}}
        AlertDialog(onDismissRequest=cancel,title={Text("مراجعة نقل العنصر")},
            text={OwnerReviewBody(prompt,"item-review-scroll"){
                Text(prompt.title)
                Text("من: "+(if(prompt.sourceRoot)"دون مجموعة" else prompt.sourceTitle.orEmpty()))
                Text("إلى: "+(if(prompt.destinationRoot)"دون مجموعة" else prompt.destinationTitle.orEmpty()))
                Text("تتغير عضوية المجموعة فقط، دون حذف ملف التنزيل أو تغيير حالته.")
                Text("إذا انقطع الاتصال، راجع العضوية قبل أي محاولة جديدة.",style=MaterialTheme.typography.bodySmall)
            }},
            confirmButton={TextButton(onClick=confirm,enabled=!decided,modifier=Modifier.testTag("item-confirm")){Text("تأكيد نقل العنصر")}},
            dismissButton={TextButton(onClick=cancel,enabled=!decided,modifier=Modifier.testTag("item-cancel")){Text("إلغاء")}})
    }
}

@Composable
private fun ItemMembershipResult(state:OwnerScreen){
    val message=when(state.itemStatus){
        "COMMITTED"->"تم تغيير عضوية العنصر"
        "CANCELED"->"تم إلغاء نقل العنصر"
        "STALE","CHANGED"->"تغيرت العضوية أو الوجهة، لم يُنفذ النقل"
        "INVALID","REJECTED"->"الوجهة أو العنصر غير صالح للنقل"
        "UNSUPPORTED"->"لا يدعم المالك نقل هذا العنصر هنا"
        "ROLLED_BACK"->"لم تُحفظ عضوية العنصر"
        "UNAVAILABLE"->"تعذر التحقق من العضوية، راجع القائمة"
        "UNKNOWN"->"نتيجة نقل العنصر غير مؤكدة. أغلق القائمة وراجع العضوية قبل أي محاولة جديدة."
        else->""
    }
    if(message.isNotEmpty())Text(message,Modifier.testTag("item-membership-result"),style=MaterialTheme.typography.bodySmall)
}

/** Wrap only the existing route actions when available width is small.
 * Keep logical order, host layout direction and callback ownership; no action
 * becomes hidden merely because the row cannot fit in one line. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OwnerActionFlow(content:@Composable ()->Unit) {
    FlowRow(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) { content() }
}

@Composable
private fun OwnerReadHeader(state:OwnerScreen,current:OwnerReadActions?,realOwner:Boolean,presentation:Boolean,groups:Boolean,reconnect:()->Unit,close:()->Unit) {
    val groupRoot=groups&&!state.memberRoute
    val memberTransition=state.memberOpening||state.memberReturning
    val mutationLocked=groupMutationLocked(state)||itemLocked(state)
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
        if(presentation) {
            Text(if(state.memberRoute) state.memberTitle.ifBlank{"مجموعة دون اسم"} else if(groups) "مجموعات التنزيلات" else "التنزيلات",
                style=MaterialTheme.typography.headlineMedium,modifier=Modifier.testTag(if(state.memberRoute)"member-title" else "owner-title"),
                maxLines=2,overflow=TextOverflow.Ellipsis)
            Text(when {
                state.memberOpening -> "جارٍ قراءة أعضاء المجموعة"
                state.memberReturning -> "جارٍ الرجوع إلى المجموعات"
                state.state=="observed"&&state.memberRoute -> "أعضاء المجموعة · قراءة محدودة"
                else -> when(state.state) {
                "observed" -> if(groups) "مجموعات التنزيلات الأصلية" else "تحديث تلقائي · آخر قراءة من محرك التنزيل"
                "creating" -> "جارٍ إنشاء المجموعة"
                "mutation-preparing" -> "جارٍ التحقق من المجموعة"
                "mutation-confirmation" -> "بانتظار قرارك"
                "mutation-committing" -> "جارٍ تنفيذ القرار"
                "mutation-canceling" -> "جارٍ إلغاء العملية"
                "connecting","reading" -> "جارٍ تحديث البيانات"
                "changed" -> "تغيرت القائمة، حدّث البيانات"
                else -> "تعذر تحديث البيانات"
                }
            },Modifier.testTag("owner-status"))
        } else {
            Text(if(realOwner) "تنزيلات Cinemana · قراءة فقط" else "قراءة IPC مستقلة · بيانات اختبار فقط")
            Text("حالة: ${state.state}",Modifier.testTag("owner-status"))
            if(realOwner && state.state=="observed") Text("CP_REAL_OWNER_UI_OBSERVED")
            Text("PID: ${state.pid}",Modifier.testTag("owner-pid"))
            Text("Reply: ${state.responseSerial}",Modifier.testTag("owner-serial"))
        }
        if (!state.busy && state.pid==0 && state.createStatus!="UNKNOWN" && state.mutationStatus!="UNKNOWN"&&state.itemStatus!="UNKNOWN") TextButton(onClick={reconnect()},modifier=Modifier.testTag("owner-reconnect")) {Text("إعادة الاتصال")}
        Text(if(groupRoot) "صفحة ${state.page} · ${state.groupRows.size} مجموعة" else "صفحة ${state.page} · ${state.rows.size} عنصر",Modifier.testTag("owner-count"))
        OwnerActionFlow {
            if(!state.memberRoute)TextButton(onClick={current?.request(1)},enabled=!state.busy && !mutationLocked && state.pid>0,modifier=Modifier.testTag("owner-first")){Text("الأولى")}
            TextButton(onClick={current?.request(2)},enabled=!state.busy&&!mutationLocked&&state.more,modifier=Modifier.testTag("owner-next")){Text("التالي")}
            TextButton(onClick={current?.request(3)},enabled=!state.busy&&!mutationLocked&&state.page>0,modifier=Modifier.testTag("owner-refresh")){Text("تحديث")}
            if(state.memberRoute||state.memberOpening||state.memberReturning)
                TextButton(onClick={current?.leaveMembers()},enabled=!state.memberReturning,modifier=Modifier.testTag("member-back")){Text("رجوع")}
            else TextButton(onClick=close,enabled=!mutationLocked||state.mutationStatus=="UNKNOWN"||state.itemStatus=="UNKNOWN",modifier=Modifier.testTag("owner-close")){Text("إغلاق")}
        }
        if(realOwner&&presentation)ItemMembershipResult(state)
        if(realOwner && presentation && groupRoot && !memberTransition && current!=null) {
            GroupCreateControls(current,state)
            GroupMutationResult(state)
        }
        if(groupRoot&&state.memberNotice=="unavailable"&&!state.busy)Text("تعذر قراءة أعضاء المجموعة، اخترها من جديد")
        if(presentation && state.state=="observed") {
            if(groupRoot && state.groupRows.isEmpty()) Text("لا توجد مجموعات")
            if(!groupRoot && state.rows.isEmpty()) Text(if(groups)"لا توجد عناصر في هذه الصفحة" else "لا توجد تنزيلات")
        }
    }
}

@Composable
private fun GroupCreateControls(current:OwnerReadActions,state:OwnerScreen) {
    var dialog by remember(current) { mutableStateOf(false) }
    var name by remember(current) { mutableStateOf("") }
    val canCreate=!state.busy && !groupMutationLocked(state) && !itemLocked(state) && state.pid>0 && state.page>0 && state.state=="observed" && state.createStatus!="UNKNOWN"
    val message=when(state.createStatus){
        "COMMITTED" -> "تم إنشاء المجموعة"
        "ROLLED_BACK" -> "لم تُحفظ المجموعة"
        "INVALID" -> "اسم المجموعة غير صالح"
        "UNAVAILABLE","REJECTED" -> "تعذر إنشاء المجموعة · حدّث القائمة قبل المحاولة"
        "UNKNOWN" -> "تعذر تأكيد الإنشاء. أغلق التطبيق وافتحه وراجع المجموعات قبل أي محاولة جديدة."
        else -> ""
    }
    if(message.isNotEmpty())Text(message,Modifier.testTag("group-create-result"),style=MaterialTheme.typography.bodySmall)
    TextButton(onClick={name="";dialog=true},enabled=canCreate,modifier=Modifier.testTag("group-create-open")){Text("مجموعة جديدة")}
    if(dialog){
        val valid=OwnerGroupCreate.validName(name)
        AlertDialog(
            onDismissRequest={dialog=false},
            title={Text("إنشاء مجموعة")},
            text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                OutlinedTextField(value=name,onValueChange={name=it},label={Text("اسم المجموعة")},singleLine=true,
                    isError=name.isNotEmpty()&&!valid,modifier=Modifier.fillMaxWidth().testTag("group-create-name"),
                    supportingText={Text(if(name.isNotEmpty()&&!valid)"اسم غير صالح (حتى 160 حرفًا، دون محارف تحكم أو مسافات طرفية)" else "حتى 160 حرفًا")})
                Text("إذا غادرت قبل ظهور النتيجة، راجع القائمة قبل إعادة الإنشاء.",style=MaterialTheme.typography.bodySmall)
            }},
            confirmButton={TextButton(onClick={dialog=false;current.createGroup(name)},enabled=valid&&canCreate,modifier=Modifier.testTag("group-create-confirm")){Text("إنشاء")}},
            dismissButton={TextButton(onClick={dialog=false}){Text("إلغاء")}}
        )
    }
}

/** Only the current owner-published prompt authorizes a decision. Local
 * menu/name input is not a capability and cannot commit a mutation. */
@Composable
private fun GroupMutationDialogs(state:OwnerScreen,current:OwnerReadActions,selected:OwnerGroupRow?,clear:()->Unit) {
    val prompt=state.mutationPrompt
    if(prompt!=null && state.state=="mutation-confirmation" && !state.busy) {
        var decided by remember(current,prompt){mutableStateOf(false)}
        val cancel={if(!decided){decided=true;current.cancelGroupMutation(prompt)}}
        val confirm={if(!decided){decided=true;current.confirmGroupMutation(prompt)}}
        val rename=prompt.action==OwnerGroupMutation.Action.RENAME
        AlertDialog(
            onDismissRequest=cancel,
            title={Text(if(rename)"مراجعة إعادة التسمية" else "مراجعة حذف المجموعة")},
            text={OwnerReviewBody(prompt,"group-review-scroll"){
                Text(prompt.title)
                Text("عدد العناصر: ${prompt.memberCount}")
                if(rename)Text("الاسم الجديد: ${prompt.name.orEmpty()}")
                else Text("تُزال المجموعة فقط، وتبقى ملفات التنزيل والعناصر دون حذف.")
                Text("إذا انقطع الاتصال قبل ظهور النتيجة، راجع القائمة قبل أي محاولة جديدة.",style=MaterialTheme.typography.bodySmall)
            }},
            confirmButton={TextButton(onClick=confirm,enabled=!decided,modifier=Modifier.testTag("group-mutation-confirm")){
                Text(if(rename)"تأكيد إعادة التسمية" else "تأكيد حذف المجموعة")
            }},
            dismissButton={TextButton(onClick=cancel,enabled=!decided,modifier=Modifier.testTag("group-mutation-cancel")){Text("إلغاء")}}
        )
    } else if(selected!=null && !state.busy && !groupMutationLocked(state) && state.state=="observed" &&
        state.groupRows.contains(selected) && selected.selectionHandle.isNotEmpty()) {
        var rename by remember(current,selected){mutableStateOf(false)}
        var name by remember(current,selected){mutableStateOf(selected.title)}
        if(rename) {
            val valid=OwnerGroupCreate.validName(name)
            AlertDialog(onDismissRequest=clear,title={Text("إعادة تسمية المجموعة")},
                text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                    Text(selected.title)
                    OutlinedTextField(value=name,onValueChange={name=it},label={Text("الاسم الجديد")},singleLine=true,
                        isError=name.isNotEmpty()&&!valid,modifier=Modifier.fillMaxWidth().testTag("group-rename-name"))
                }},
                confirmButton={TextButton(onClick={clear();current.prepareGroupMutation(selected,OwnerGroupMutation.Action.RENAME,name)},
                    enabled=valid,modifier=Modifier.testTag("group-rename-prepare")){Text("متابعة")}},
                dismissButton={TextButton(onClick=clear){Text("إلغاء")}})
        } else AlertDialog(onDismissRequest=clear,title={Text("إدارة المجموعة")},
            text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                Text(selected.title)
                Text("يُراجع المالك المجموعة الحالية قبل عرض أي تأكيد.")
                TextButton(onClick={rename=true},modifier=Modifier.testTag("group-rename-open")){Text("إعادة التسمية")}
                TextButton(onClick={clear();current.prepareGroupMutation(selected,OwnerGroupMutation.Action.DELETE)},
                    modifier=Modifier.testTag("group-delete-prepare")){Text("حذف المجموعة")}
            }},
            confirmButton={TextButton(onClick=clear){Text("إلغاء")}})
    }
}

@Composable
private fun GroupMutationResult(state:OwnerScreen) {
    val message=when(state.mutationStatus){
        "COMMITTED" -> "تم تعديل المجموعة"
        "CANCELED" -> "تم إلغاء العملية"
        "STALE" -> "تغيرت المجموعة، لم يُنفذ القرار"
        "UNSUPPORTED" -> "لا تدعم هذه المجموعة التعديل هنا. يمكنك مراجعتها يدويًا في الواجهة القديمة."
        "INVALID" -> "طلب تعديل غير صالح"
        "ROLLED_BACK" -> "لم يُحفظ التعديل"
        "UNAVAILABLE","REJECTED" -> "تعذر تعديل المجموعة، راجع القائمة"
        "UNKNOWN" -> "نتيجة التعديل غير مؤكدة. أغلق القائمة وراجع المجموعات قبل أي محاولة جديدة."
        else -> ""
    }
    if(message.isNotEmpty())Text(message,Modifier.testTag("group-mutation-result"),style=MaterialTheme.typography.bodySmall)
}

/** Only a successful group reply renders names. A stale/failed reply
 * hides old group rows. Display order labels are not authority. */
@Composable
private fun OwnerGroupRows(state:OwnerScreen,modifier:Modifier,scroll:LazyListState,manage:((OwnerGroupRow)->Unit)?,open:(OwnerGroupRow)->Unit) {
    val rows=if(state.state=="observed"||state.memberOpening||state.memberReturning)state.groupRows else emptyList()
    LazyColumn(modifier,state=scroll,verticalArrangement=Arrangement.spacedBy(6.dp)) {
        itemsIndexed(rows,key={_,row->row.displayKey},contentType={_,_->"group"}) { index,row ->
            val enabled=!state.busy&&!groupMutationLocked(state)&&!itemLocked(state)&&state.state=="observed"&&row.selectionHandle.isNotEmpty()
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                Card(onClick={open(row)},enabled=enabled,modifier=Modifier.weight(1f)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(row.title.ifEmpty { "مجموعة دون اسم" },style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                        if(row.selectionHandle.isEmpty()&&!state.busy)Text("الاسم طويل، افتح المجموعة من الواجهة القديمة",style=MaterialTheme.typography.bodySmall)
                    }
                }
                if(manage!=null)TextButton(onClick={manage(row)},enabled=enabled,modifier=Modifier.testTag("group-manage-${index+1}")){
                    Text("إدارة ${index+1}")
                }
            }
        }
    }
}

@Composable
internal fun OwnerReadRows(readSnapshot:()->OwnerScreen,realOwner:Boolean,presentation:Boolean,modifier:Modifier,onComposed:(()->Unit)?=null) {
    val slice by remember(readSnapshot,presentation) {
        derivedStateOf(structuralEqualityPolicy()) {
            ownerListSlice(readSnapshot(),presentation)
        }
    }
    OwnerReadSlice(slice,realOwner,presentation,modifier,onComposed)
}

/** Shared list renderer. Explicit stable slice, not a second live read.
 * Equal page/rows/freshness skip metadata-only recomposition. */
@Composable
internal fun OwnerReadSlice(visible:OwnerListSlice,realOwner:Boolean,presentation:Boolean,modifier:Modifier,onComposed:(()->Unit)?=null,
    itemActions:OwnerItemActions = noItemActions,onItem:((OwnerRow,String)->Unit)?=null) {
    if(onComposed!=null) SideEffect { onComposed() }
    LazyColumn(modifier.testTag("owner-download-list"),verticalArrangement=Arrangement.spacedBy(6.dp)) {
        // Real owner keys are opaque, reader-local, and stable across shifts.
        // The standalone fixture protocol keeps page-local fallback keys.
        items(visible.rows,key={it.displayKey.ifEmpty { "${visible.page}:${it.index}" }},contentType={"ipc"}) { row ->
            if(presentation) {
                val handle=itemActions.handles[row.displayKey]
                val action:(()->Unit)?=if(handle!=null&&onItem!=null) ({onItem(row,handle)}) else null
                DownloadObservationCard(row,visible.fresh,action,itemActions.enabled)
            } else Text("عنصر ${row.index+1} · ${row.progress}/${row.total} · ${row.transport}" +
                if(realOwner) " · ${row.observation}" else "",Modifier.fillMaxWidth().padding(8.dp))
        }
    }
}

/** Read-only view. Transport completion is never MKV readiness. */
@Composable
private fun DownloadObservationCard(row:OwnerRow,fresh:Boolean,itemAction:(()->Unit)?=null,itemEnabled:Boolean=true) {
    val observed=fresh && row.observation=="OBSERVED"
    val label=when {
        !fresh -> "بيانات سابقة"
        row.observation=="CONFLICT" -> "تعارض بيانات النقل"
        row.observation=="NO_TRANSPORT_ROW" -> "حالة النقل غير متاحة"
        !observed -> "تعذر قراءة حالة النقل"
        else -> when(row.transport) {
            "PENDING" -> "في الطابور"
            "STARTED","PROGRESS" -> "جارٍ التنزيل"
            "PAUSED" -> "متوقف مؤقتاً"
            "RETRY" -> "إعادة المحاولة"
            "ERROR" -> "تعذر التنزيل"
            "COMPLETED" -> "اكتمل النقل · لم تثبت جاهزية الملف"
            else -> "حالة النقل غير مؤكدة"
        }
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
            Text(row.title.ifBlank { "عنصر ${row.index+1}" },maxLines=2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.titleMedium)
            Text(label,style=MaterialTheme.typography.bodyMedium)
            if(observed && row.total>0) {
                val ratio=(row.progress.toDouble()/row.total.toDouble()).coerceIn(0.0,1.0)
                LinearProgressIndicator(progress={ratio.toFloat()},modifier=Modifier.fillMaxWidth())
                Text("${(ratio*100).toInt()}%")
            } else if(observed && row.progress>=0) {
                Text("${row.progress} بايت · الحجم غير معروف")
            }
            if(itemAction!=null&&observed&&row.transport=="COMPLETED"){
                TextButton(onClick=itemAction,enabled=itemEnabled,modifier=Modifier.testTag("item-membership-open")){Text("نقل العنصر بين المجموعات")}
            }
        }
    }
}
