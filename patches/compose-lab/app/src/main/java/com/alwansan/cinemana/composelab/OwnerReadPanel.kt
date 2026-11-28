package com.alwansan.cinemana.composelab

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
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

// Rows are a bounded projection, not a second source of truth. A transport
// response serial or busy flag alone does not invalidate the diagnostic list.
// The presentation list must still invalidate when its freshness changes.
// OwnerRow and published lists are immutable values. This projection is
// stable across metadata-only snapshots; never mutate the list in place.
@Immutable
internal data class OwnerListSlice(val page:Int,val rows:List<OwnerRow>,val fresh:Boolean)
internal fun ownerListSlice(state:OwnerScreen,presentation:Boolean)=
    OwnerListSlice(state.page,state.rows,presentation && state.state=="observed")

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
        val connection=if(foreground) LabOwnerClient(context,autoRefresh=realOwner && presentation && !groups,groupMode=groups) else null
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
    OwnerReadContent(state,current,realOwner,presentation,groups,switchGroups,{reconnect++},close,onDrawState)
}

/** Actual route content, also exercised with synthetic snapshots by the
 * standalone Compose regression. No independent live state reads below it. */
@Composable
internal fun OwnerReadContent(state:OwnerScreen,current:LabOwnerClient?,realOwner:Boolean,presentation:Boolean,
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
    BackHandler(enabled=groups&&memberTransition) { current?.leaveMembers() }
    Column(Modifier.fillMaxSize().then(drawObserver),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        if(realOwner&&presentation&&!memberRoute) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            FilterChip(selected=!groups,onClick={switchGroups(false)},enabled=!memberTransition,label={Text("العناصر")})
            FilterChip(selected=groups,onClick={switchGroups(true)},enabled=!memberTransition,label={Text("المجموعات")})
        }
        OwnerReadHeader(state,current,realOwner,presentation,groups,reconnect,close)
        if(groups&&!memberRoute) OwnerGroupRows(state,Modifier.weight(1f),groupScroll){current?.openMembers(it)}
        else {
            val fresh=presentation&&state.state=="observed"
            val visible=remember(state.page,state.rows,fresh){OwnerListSlice(state.page,state.rows,fresh)}
            OwnerReadSlice(visible,realOwner,presentation,Modifier.weight(1f),onRowsComposed)
        }
    }
}

@Composable
private fun OwnerReadHeader(state:OwnerScreen,current:LabOwnerClient?,realOwner:Boolean,presentation:Boolean,groups:Boolean,reconnect:()->Unit,close:()->Unit) {
    val groupRoot=groups&&!state.memberRoute
    val memberTransition=state.memberOpening||state.memberReturning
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
        if (!state.busy && state.pid==0 && state.createStatus!="UNKNOWN") TextButton(onClick={reconnect()},modifier=Modifier.testTag("owner-reconnect")) {Text("إعادة الاتصال")}
        Text(if(groupRoot) "صفحة ${state.page} · ${state.groupRows.size} مجموعة" else "صفحة ${state.page} · ${state.rows.size} عنصر",Modifier.testTag("owner-count"))
        Row {
            if(!state.memberRoute)TextButton(onClick={current?.request(1)},enabled=!state.busy && state.pid>0,modifier=Modifier.testTag("owner-first")){Text("الأولى")}
            TextButton(onClick={current?.request(2)},enabled=!state.busy&&state.more,modifier=Modifier.testTag("owner-next")){Text("التالي")}
            TextButton(onClick={current?.request(3)},enabled=!state.busy&&state.page>0,modifier=Modifier.testTag("owner-refresh")){Text("تحديث")}
            if(state.memberRoute||state.memberOpening||state.memberReturning)
                TextButton(onClick={current?.leaveMembers()},enabled=!state.memberReturning,modifier=Modifier.testTag("member-back")){Text("رجوع")}
            else TextButton(onClick=close,modifier=Modifier.testTag("owner-close")){Text("إغلاق")}
        }
        if(realOwner && presentation && groupRoot && !memberTransition && current!=null) GroupCreateControls(current,state)
        if(groupRoot&&state.memberNotice=="unavailable"&&!state.busy)Text("تعذر قراءة أعضاء المجموعة، اخترها من جديد")
        if(presentation && state.state=="observed") {
            if(groupRoot && state.groupRows.isEmpty()) Text("لا توجد مجموعات")
            if(!groupRoot && state.rows.isEmpty()) Text(if(groups)"لا توجد عناصر في هذه الصفحة" else "لا توجد تنزيلات")
        }
    }
}

@Composable
private fun GroupCreateControls(current:LabOwnerClient,state:OwnerScreen) {
    var dialog by remember(current) { mutableStateOf(false) }
    var name by remember(current) { mutableStateOf("") }
    val canCreate=!state.busy && state.pid>0 && state.page>0 && state.state=="observed" && state.createStatus!="UNKNOWN"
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

/** Only a successful group reply renders names. No progress, playback or action
 * semantics are inferred. A stale/failed reply hides the previous group list.
 */
@Composable
private fun OwnerGroupRows(state:OwnerScreen,modifier:Modifier,scroll:LazyListState,open:(OwnerGroupRow)->Unit) {
    val rows=if(state.state=="observed"||state.memberOpening||state.memberReturning)state.groupRows else emptyList()
    LazyColumn(modifier,state=scroll,verticalArrangement=Arrangement.spacedBy(6.dp)) {
        items(rows,key={it.displayKey},contentType={"group"}) { row ->
            val enabled=!state.busy&&state.state=="observed"&&row.selectionHandle.isNotEmpty()
            Card(onClick={open(row)},enabled=enabled,modifier=Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(row.title.ifEmpty { "مجموعة دون اسم" },style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
                    if(row.selectionHandle.isEmpty()&&!state.busy)Text("الاسم طويل، افتح المجموعة من الواجهة القديمة",style=MaterialTheme.typography.bodySmall)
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
private fun OwnerReadSlice(visible:OwnerListSlice,realOwner:Boolean,presentation:Boolean,modifier:Modifier,onComposed:(()->Unit)?=null) {
    if(onComposed!=null) SideEffect { onComposed() }
    LazyColumn(modifier,verticalArrangement=Arrangement.spacedBy(6.dp)) {
        // Real owner keys are opaque, reader-local, and stable across shifts.
        // The standalone fixture protocol keeps page-local fallback keys.
        items(visible.rows,key={it.displayKey.ifEmpty { "${visible.page}:${it.index}" }},contentType={"ipc"}) { row ->
            if(presentation) DownloadObservationCard(row,visible.fresh) else Text("عنصر ${row.index+1} · ${row.progress}/${row.total} · ${row.transport}" +
                if(realOwner) " · ${row.observation}" else "",Modifier.fillMaxWidth().padding(8.dp))
        }
    }
}

/** Read-only view. Transport completion is never MKV readiness. */
@Composable
private fun DownloadObservationCard(row:OwnerRow,fresh:Boolean) {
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
        }
    }
}
