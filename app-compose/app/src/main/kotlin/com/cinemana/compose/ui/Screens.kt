package com.cinemana.compose.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cinemana.compose.core.LoadState
import com.cinemana.compose.core.MediaCard
import com.cinemana.compose.core.ScreenState
import com.cinemana.compose.ui.theme.Coral
import com.cinemana.compose.ui.theme.Ivory
import com.cinemana.compose.ui.theme.Muted
import com.cinemana.compose.ui.theme.Obsidian
import com.cinemana.compose.ui.theme.Panel

// ---------- شاشات التبويبات ----------

@Composable
fun HomeScreen(state: ScreenState, onRefresh: () -> Unit, onLoadMore: () -> Unit) {
    LightScaffold(title = "الرئيسية") {
        MediaList(
            rows = state.rows,
            load = state.load,
            stale = state.stale,
            canLoadMore = state.canLoadMore,
            onRefresh = onRefresh,
            onLoadMore = onLoadMore,
            emptyAr = "لا محتوى بعد",
        )
    }
}

@Composable
fun CategoriesScreen(state: ScreenState, onRefresh: () -> Unit) {
    LightScaffold(title = "الأقسام") {
        MediaList(rows = state.rows, load = state.load, stale = state.stale, canLoadMore = false, onRefresh = onRefresh, onLoadMore = {}, emptyAr = "لا أقسام")
    }
}

@Composable
fun SearchScreen(state: ScreenState, onQueryChange: (String) -> Unit, onRefresh: () -> Unit) {
    LightScaffold(title = "البحث") {
        Column(Modifier.fillMaxSize()) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = onQueryChange, // لا بحث ثقيل على خيط الواجهة؛ الطلب يذهب للمالك
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                placeholder = { Text("ابحث…") },
                singleLine = true,
            )
            MediaList(rows = state.rows, load = state.load, stale = state.stale, canLoadMore = false, onRefresh = onRefresh, onLoadMore = {}, emptyAr = "لا نتائج")
        }
    }
}

@Composable
fun DownloadsScreen(
    state: ScreenState,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    onToggleSelection: (String) -> Unit,
    onScrollAnchor: (String?) -> Unit,
) {
    val listState = rememberLazyListState()
    LightScaffold(title = "التنزيلات") {
        Column(Modifier.fillMaxSize()) {
            StatusBar(state)
            if (state.rows.isEmpty() && state.load !is LoadState.Loading) {
                EmptyState("لا تنزيلات", onRefresh)
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    // مفاتيح ثابتة opaque؛ لا معرفات خام؛ العنصر يراقب قيمته فقط.
                    items(items = state.rows, key = { it.displayKey }, contentType = { "download" }) { card ->
                        DownloadRow(card = card, selected = card.displayKey in state.selectedKeys)
                    }
                    if (state.canLoadMore) {
                        item(key = "__load_more__", contentType = { "footer" }) {
                            LaunchedEffect(state.page) { onLoadMore() }
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Coral) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AccountScreen(onOpenSettings: () -> Unit) {
    LightScaffold(title = "الحساب") {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("حساب محلي", color = Ivory, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("لا عمليات ثقيلة هنا؛ الواجهة فقط.", color = Muted)
            Button(onClick = onOpenSettings, colors = ButtonDefaults.buttonColors(containerColor = Coral, contentColor = Obsidian)) { Text("الإعدادات") }
        }
    }
}

// ---------- المسارات المتداخلة ----------

@Composable
fun DetailScreen(onBack: () -> Unit, onOpenMultiDownload: (String) -> Unit, onOpenPlayer: (String) -> Unit) {
    LightScaffold(title = "التفاصيل", onBack = onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("العمل / المواسم / الحلقات / اختيار الجودة", color = Ivory, fontWeight = FontWeight.Bold)
            Text("تُحمّل التفاصيل عبر IPC محدود من المالك؛ الواجهة لا تقرأ DB.", color = Muted)
            Button(onClick = { onOpenMultiDownload("detail") }, colors = ButtonDefaults.buttonColors(containerColor = Coral, contentColor = Obsidian)) { Text("التنزيل المتعدد") }
            Button(onClick = { onOpenPlayer("detail") }, colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = Ivory)) { Text("المشغل") }
        }
    }
}

@Composable
fun MultiDownloadScreen(onBack: () -> Unit) {
    LightScaffold(title = "التنزيل المتعدد", onBack = onBack) {
        Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("اختيار الحلقات / المجلد / الجودة", color = Ivory, fontWeight = FontWeight.Bold)
            Text("التنفيذ يُفوَّض للمحرك الأصلي بأمر واحد مع إقرار دائم؛ لا تكرار طلبات ولا طابور موازٍ.", color = Muted)
        }
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    LightScaffold(title = "الإعدادات", onBack = onBack) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("المظهر (Eco افتراضي)", "الحركة", "التخزين", "الترجمة والسرعة", "عدد التنزيلات", "الحساب المحلي", "النسخ الاحتياطي", "الإشعارات").forEach { label ->
                Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                    Text(label, color = Ivory, modifier = Modifier.padding(14.dp))
                }
            }
        }
    }
}

@Composable
fun PlayerScreen(onBack: () -> Unit) {
    LightScaffold(title = "المشغل", onBack = onBack) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("مشغل منفصل؛ لا عمل محرك على خيط الواجهة.", color = Muted)
        }
    }
}

// ---------- عناصر مشتركة خفيفة ----------

@Composable
private fun LightScaffold(title: String, onBack: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Surface(color = Obsidian, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row2(title = title, onBack = onBack)
            Box(Modifier.weight(1f)) { content() }
        }
    }
}

@Composable
private fun Row2(title: String, onBack: (() -> Unit)?) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            Button(onClick = onBack, colors = ButtonDefaults.buttonColors(containerColor = Panel, contentColor = Ivory)) { Text("رجوع") }
            Spacer(Modifier.height(8.dp))
        }
        Text(title, color = Ivory, fontWeight = FontWeight.Bold, fontSize = 18.sp, modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun StatusBar(state: ScreenState) {
    val text = when {
        state.load is LoadState.Loading -> "تحميل…"
        state.stale -> "بيانات قديمة (stale)"
        state.load is LoadState.Error -> "خطأ"
        else -> "جاهز"
    }
    Text(text, color = Muted, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp), fontSize = 12.sp)
}

@Composable
private fun EmptyState(text: String, onRefresh: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(text, color = Muted)
            Button(onClick = onRefresh, colors = ButtonDefaults.buttonColors(containerColor = Coral, contentColor = Obsidian)) { Text("تحديث") }
        }
    }
}

@Composable
private fun MediaList(
    rows: List<MediaCard>,
    load: LoadState,
    stale: Boolean,
    canLoadMore: Boolean,
    onRefresh: () -> Unit,
    onLoadMore: () -> Unit,
    emptyAr: String,
) {
    if (rows.isEmpty() && load !is LoadState.Loading) {
        EmptyState(emptyAr, onRefresh)
        return
    }
    LazyColumn(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
        items(items = rows, key = { it.displayKey }, contentType = { "card" }) { card ->
            Card(colors = CardDefaults.cardColors(containerColor = Panel), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(card.title, color = Ivory, fontWeight = FontWeight.Bold, maxLines = 2)
                    card.subtitle?.let { Text(it, color = Muted, maxLines = 1) }
                    card.badgeAr?.let { Text(it, color = Coral, fontSize = 12.sp) }
                    observationSuffix(card.observation)?.let { Text(it, color = Muted, fontSize = 12.sp) }
                }
            }
        }
        if (load is LoadState.Loading) item(key = "__loading__") { Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Coral) } }
        if (canLoadMore) item(key = "__more__") { LaunchedEffect(Unit) { onLoadMore() } }
    }
}

@Composable
private fun DownloadRow(card: MediaCard, selected: Boolean) {
    Card(colors = CardDefaults.cardColors(containerColor = if (selected) Panel else Obsidian), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(card.title, color = Ivory, fontWeight = FontWeight.Bold, maxLines = 2)
            card.subtitle?.let { Text(it, color = Muted, fontSize = 12.sp) }
            card.badgeAr?.let { Text(it, color = Coral, fontSize = 12.sp) }
            observationSuffix(card.observation)?.let { Text(it, color = Muted, fontSize = 12.sp) }
        }
    }
}

private fun observationSuffix(o: com.cinemana.compose.core.Observation): String? = when (o) {
    com.cinemana.compose.core.Observation.OBSERVED -> null
    com.cinemana.compose.core.Observation.NO_TRANSPORT_ROW -> "لا سجل نقل"
    com.cinemana.compose.core.Observation.CONFLICT -> "تعارض"
    com.cinemana.compose.core.Observation.STALE -> "قديم"
    com.cinemana.compose.core.Observation.UNAVAILABLE -> "غير متاح"
    com.cinemana.compose.core.Observation.UNKNOWN -> "مجهول"
}
