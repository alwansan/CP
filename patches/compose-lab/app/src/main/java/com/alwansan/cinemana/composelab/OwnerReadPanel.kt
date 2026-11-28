package com.alwansan.cinemana.composelab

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
internal data class OwnerListSlice(val page:Int,val rows:List<OwnerRow>,val fresh:Boolean)
internal fun ownerListSlice(state:OwnerScreen,presentation:Boolean)=
    OwnerListSlice(state.page,state.rows,presentation && state.state=="observed")

@Composable
internal fun OwnerReadPanel(foreground: Boolean, onDrawState: ((OwnerScreen,Int,Int)->Unit)?=null, presentation: Boolean=false, close: () -> Unit) {
    val context = LocalContext.current
    val realOwner = context.packageName == "com.cinemana.pro"
    var groups by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        if(realOwner && presentation) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            FilterChip(selected=!groups,onClick={groups=false},label={Text("العناصر")})
            FilterChip(selected=groups,onClick={groups=true},label={Text("المجموعات")})
        }
        // Each route has a fresh inbox/lease; disposal rejects all old replies.
        // The owner still admits only one read, even if a retired lease is running.
        Box(Modifier.weight(1f)) {
            key(groups) { OwnerReadSession(foreground,onDrawState,presentation,groups,close) }
        }
    }
}

@Composable
private fun OwnerReadSession(foreground:Boolean,onDrawState:((OwnerScreen,Int,Int)->Unit)?,presentation:Boolean,groups:Boolean,close:()->Unit) {
    val context=LocalContext.current
    val realOwner=context.packageName=="com.cinemana.pro"
    var client by remember { mutableStateOf<LabOwnerClient?>(null) }
    var reconnect by remember { mutableIntStateOf(0) }
    DisposableEffect(foreground, context, reconnect, presentation, groups) {
        val connection=if(foreground) LabOwnerClient(context,autoRefresh=realOwner && presentation && !groups,groupMode=groups) else null
        client=connection
        onDispose { connection?.close() }
    }
    val current=client
    val drawObserver=if(onDrawState==null)Modifier else Modifier.drawWithContent {
        drawContent()
        // The optional diagnostic observer reads only in the draw phase.
        onDrawState.invoke(current?.screen ?: OwnerScreen(),size.width.toInt(),size.height.toInt())
    }
    Column(Modifier.fillMaxSize().then(drawObserver),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        OwnerReadHeader(current,realOwner,presentation,groups,{reconnect++},close)
        val readSnapshot=remember(current) { { current?.screen ?: OwnerScreen() } }
        if(groups) OwnerGroupRows(readSnapshot,Modifier.weight(1f))
        else OwnerReadRows(readSnapshot,realOwner,presentation,Modifier.weight(1f))
    }
}

@Composable
private fun OwnerReadHeader(current:LabOwnerClient?,realOwner:Boolean,presentation:Boolean,groups:Boolean,reconnect:()->Unit,close:()->Unit) {
    val state=current?.screen ?: OwnerScreen()
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
        if(presentation) {
            Text(if(groups) "مجموعات التنزيلات" else "التنزيلات",style=MaterialTheme.typography.headlineMedium)
            Text(when(state.state) {
                "observed" -> if(groups) "مجموعات التنزيلات الأصلية" else "تحديث تلقائي · آخر قراءة من محرك التنزيل"
                "creating" -> "جارٍ إنشاء المجموعة"
                "connecting","reading" -> "جارٍ تحديث البيانات"
                "changed" -> "تغيرت القائمة، حدّث البيانات"
                else -> "تعذر تحديث البيانات"
            },Modifier.testTag("owner-status"))
        } else {
            Text(if(realOwner) "تنزيلات Cinemana · قراءة فقط" else "قراءة IPC مستقلة · بيانات اختبار فقط")
            Text("حالة: ${state.state}",Modifier.testTag("owner-status"))
            if(realOwner && state.state=="observed") Text("CP_REAL_OWNER_UI_OBSERVED")
            Text("PID: ${state.pid}",Modifier.testTag("owner-pid"))
            Text("Reply: ${state.responseSerial}",Modifier.testTag("owner-serial"))
        }
        if (!state.busy && state.pid==0 && state.createStatus!="UNKNOWN") TextButton(onClick={reconnect()},modifier=Modifier.testTag("owner-reconnect")) {Text("إعادة الاتصال")}
        Text(if(groups) "صفحة ${state.page} · ${state.groupRows.size} مجموعة" else "صفحة ${state.page} · ${state.rows.size} عنصر",Modifier.testTag("owner-count"))
        Row {
            TextButton(onClick={current?.request(1)},enabled=!state.busy && state.pid>0,modifier=Modifier.testTag("owner-first")){Text("الأولى")}
            TextButton(onClick={current?.request(2)},enabled=!state.busy&&state.more,modifier=Modifier.testTag("owner-next")){Text("التالي")}
            TextButton(onClick={current?.request(3)},enabled=!state.busy&&state.page>0,modifier=Modifier.testTag("owner-refresh")){Text("تحديث")}
            TextButton(onClick=close,modifier=Modifier.testTag("owner-close")){Text("إغلاق")}
        }
        if(realOwner && presentation && groups && current!=null) GroupCreateControls(current,state)
        if(presentation && state.state=="observed") {
            if(groups && state.groupRows.isEmpty()) Text("لا توجد مجموعات")
            if(!groups && state.rows.isEmpty()) Text("لا توجد تنزيلات")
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
private fun OwnerGroupRows(readSnapshot:()->OwnerScreen,modifier:Modifier) {
    val rows by remember(readSnapshot) {
        derivedStateOf(structuralEqualityPolicy()) {
            val s=readSnapshot()
            if(s.state=="observed") s.groupRows else emptyList()
        }
    }
    LazyColumn(modifier,verticalArrangement=Arrangement.spacedBy(6.dp)) {
        items(rows,key={it.displayKey},contentType={"group"}) { row ->
            Card(Modifier.fillMaxWidth()) {
                Text(row.title.ifEmpty { "مجموعة دون اسم" },Modifier.fillMaxWidth().padding(16.dp),
                    style=MaterialTheme.typography.titleMedium,maxLines=2,overflow=TextOverflow.Ellipsis)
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
    // Optional test observer only; regular application callers supply null.
    // Observe after a successful composition, not during drawing or IPC.
    val visible=slice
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
