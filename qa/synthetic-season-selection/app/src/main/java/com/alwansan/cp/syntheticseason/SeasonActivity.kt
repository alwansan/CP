package com.alwansan.cp.syntheticseason

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

// Synthetic local fixture. No remote, account, DB, media or command engine.
internal data class Episode(val id: String, val number: String, val title: String)
internal data class Season(val key: String, val label: String, val rows: List<Episode>)
internal data class Work(val id: String, val seasons: List<Season>)
internal object Fixture {
    private val labels = listOf("0", "1", "01", "3", "special")
    val works = (1..2).map { w ->
        val id = "w$w"
        Work(id, labels.mapIndexed { i, label ->
            val key = "$id-s$i"
            Season(key, label, listOf(
                Episode("$key-01", "01", "بداية"),
                Episode("$key-1", "1", "بداية"),
                Episode("$key-a", "2", "نجمة"),
                Episode("$key-b", "2", "نجمة"),
                Episode("$key-c", "3", "قمر"),
                Episode("$key-d", "4", "نهاية")
            ))
        })
    }
}

class SeasonActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(Modifier.fillMaxSize()) { SeasonScreen() }
                }
            }
        }
    }
}

@Composable
private fun SeasonScreen() {
    var workId by rememberSaveable { mutableStateOf("") }
    var seasonKey by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var selecting by rememberSaveable { mutableStateOf(false) }
    // Save only IDs in a Bundle-compatible list, never mutable model objects.
    var chosen by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    val work = Fixture.works.singleOrNull { it.id == workId }
    val season = work?.seasons?.singleOrNull { it.key == seasonKey }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val rows = season?.rows.orEmpty()
    val valid = chosen.distinct().size == chosen.size &&
        chosen.all { key -> rows.any { it.id == key } } && (selecting || chosen.isEmpty())
    val visible = rows.filter { query.isBlank() ||
        it.number.contains(query.trim(), ignoreCase = true) || it.title.contains(query.trim(), ignoreCase = true) }
    fun hideKeyboard() { focus.clearFocus(); keyboard?.hide() }
    fun clearSelection() { chosen = arrayListOf(); selecting = false }
    fun resetScope() { clearSelection(); query = ""; hideKeyboard() }
    fun back() {
        hideKeyboard()
        when {
            selecting -> clearSelection()
            query.isNotEmpty() -> query = ""
            else -> { resetScope(); workId = ""; seasonKey = "" }
        }
    }
    BackHandler(workId.isNotEmpty()) { back() }
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("مختبر موسم صناعي · لا تشغيل أو تنزيل", Modifier.testTag("fixture-banner"),
            style = MaterialTheme.typography.labelMedium)
        if (workId.isEmpty()) {
            Text("اختر العمل الصناعي", Modifier.testTag("catalog"))
            Fixture.works.forEach { item ->
                OutlinedButton(onClick = {
                    resetScope(); workId = item.id; seasonKey = item.seasons.first().key
                }, modifier = Modifier.fillMaxWidth().testTag("open-"+item.id)) { Text("عمل "+item.id) }
            }
        } else if (work == null || season == null || !valid) {
            Text("حالة غير صالحة", Modifier.testTag("invalid-state"))
            Button(onClick = { resetScope(); workId = ""; seasonKey = "" }) { Text("رجوع") }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { back() }, modifier = Modifier.testTag("route-back")) { Text("رجوع") }
                Spacer(Modifier.width(12.dp))
                Text("عمل "+work.id, Modifier.testTag("work-"+work.id), style = MaterialTheme.typography.titleMedium)
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                work.seasons.forEach { item ->
                    FilterChip(selected = season.key == item.key, onClick = {
                        if (season.key != item.key) { resetScope(); seasonKey = item.key }
                    }, label = { Text(item.label) }, modifier = Modifier.testTag("season-"+item.key))
                }
            }
            Text(season.label, Modifier.testTag("season-label"), style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(value = query, onValueChange = { query = it.take(120) },
                modifier = Modifier.fillMaxWidth().testTag("query"), label = { Text("بحث داخل الموسم") },
                singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { hideKeyboard() }))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = { query = ""; hideKeyboard() }, enabled = query.isNotEmpty(),
                    modifier = Modifier.weight(1f).testTag("clear-query")) { Text("مسح البحث") }
                OutlinedButton(onClick = { hideKeyboard(); if (selecting) clearSelection() else selecting = true },
                    modifier = Modifier.weight(1f).testTag("toggle-selection")) { Text(if (selecting) "إنهاء التحديد" else "تحديد متعدد") }
            }
            if (selecting) {
                Row(Modifier.fillMaxWidth().testTag("selection-toolbar"), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("المحدد:")
                    Text(chosen.size.toString(), Modifier.testTag("selection-count"))
                    Text("مخفي:")
                    Text(chosen.count { id -> visible.none { it.id == id } }.toString(), Modifier.testTag("hidden-count"))
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = { chosen = arrayListOf() }, enabled = chosen.isNotEmpty(),
                        modifier = Modifier.testTag("clear-selection")) { Text("مسح") }
                }
            }
            Text(visible.size.toString(), Modifier.testTag("visible-count"))
            if (visible.isEmpty()) Text("لا توجد نتائج", Modifier.testTag("no-results"))
            key(season.key) {
                LazyColumn(Modifier.weight(1f).testTag("episode-list"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(visible, key = { it.id }) { episode ->
                        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("row-"+episode.id),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (selecting) Checkbox(checked = episode.id in chosen, onCheckedChange = { check ->
                                chosen = ArrayList(if (check) (chosen + episode.id).distinct() else chosen.filterNot { it == episode.id })
                            }, modifier = Modifier.testTag("check-"+episode.id))
                            Text(episode.number)
                            Text(episode.title, Modifier.weight(1f))
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}
