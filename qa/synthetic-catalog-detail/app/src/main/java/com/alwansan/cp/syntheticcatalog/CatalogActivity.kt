package com.alwansan.cp.syntheticcatalog

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

// Completely synthetic catalogue; no production sources, clients, files, account or engine.
data class Episode(val id: String, val number: Int)
data class Season(val id: String, val number: Int, val episodes: List<Episode>)
data class Work(val id: String, val title: String, val seasons: List<Season>)
internal object Fixture {
    val works = (1..12).map { w ->
        val id = "work-$w"
        Work(id, "عمل تجريبي $w", (1..3).map { s ->
            val sid = "$id-s$s"
            Season(sid, s, (1..4).map { e -> Episode("$sid-e$e", e) })
        })
    }
    fun work(id: String) = works.singleOrNull { it.id == id }
}

class CatalogActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    Surface(Modifier.fillMaxSize()) { Catalog() }
                }
            }
        }
    }
}

@Composable
private fun Catalog() {
    // Only stable scalar IDs are saveable. Derived objects always resolved from local fixture.
    var workId by rememberSaveable { mutableStateOf("") }
    var seasonId by rememberSaveable { mutableStateOf("") }
    var episodeId by rememberSaveable { mutableStateOf("") }
    val work = Fixture.work(workId)
    val season = work?.seasons?.singleOrNull { it.id == seasonId }
    val episode = season?.episodes?.singleOrNull { it.id == episodeId }
    // Keep catalogue scroll state outside its route so Back restores list position.
    val listState = rememberLazyListState()
    fun back() {
        if (episode != null) episodeId = ""
        else { workId = ""; seasonId = ""; episodeId = "" }
    }
    BackHandler(work != null) { back() }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("مختبر بيانات صناعية فقط", Modifier.testTag("fixture-banner"), style = MaterialTheme.typography.labelMedium)
        if (work == null) {
            Text("الأعمال", Modifier.testTag("catalog-title"), style = MaterialTheme.typography.headlineSmall)
            LazyColumn(state = listState, modifier = Modifier.weight(1f).testTag("catalog-list"),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(Fixture.works, key = { it.id }) { item ->
                    OutlinedButton(onClick = {
                        workId = item.id
                        seasonId = item.seasons.first().id
                        episodeId = ""
                    }, modifier = Modifier.fillMaxWidth().testTag(item.id)) { Text(item.title) }
                }
            }
        } else if (season == null || (episodeId.isNotEmpty() && episode == null)) {
            // Invalid restored IDs cannot become a different work/episode silently.
            Text("حالة عرض غير صالحة", Modifier.testTag("invalid-state"))
            Button(onClick = { workId = ""; seasonId = ""; episodeId = "" }) { Text("العودة") }
        } else {
            Text(work.title, Modifier.testTag("detail-${work.id}"), style = MaterialTheme.typography.headlineSmall)
            OutlinedButton(onClick = { back() }, modifier = Modifier.testTag("route-back")) { Text("رجوع") }
            if (episode == null) {
                Text("المواسم", style = MaterialTheme.typography.titleMedium)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    work.seasons.forEach { item ->
                        FilterChip(selected = item.id == season.id,
                            onClick = { seasonId = item.id; episodeId = "" },
                            label = { Text("موسم ${item.number}") },
                            modifier = Modifier.weight(1f).testTag(item.id))
                    }
                }
                Text("الحلقات · الموسم ${season.number}", Modifier.testTag("episodes-${season.id}"))
                LazyColumn(Modifier.weight(1f).testTag("episodes-list"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(season.episodes, key = { it.id }) { item ->
                        OutlinedButton(onClick = { episodeId = item.id },
                            modifier = Modifier.fillMaxWidth().testTag(item.id)) {
                            Text("الحلقة ${item.number}")
                        }
                    }
                }
            } else {
                Text("الموسم ${season.number} · الحلقة ${episode.number}",
                    Modifier.testTag("selected-${episode.id}"), style = MaterialTheme.typography.titleLarge)
                Text("اختيار صناعي للعرض فقط · لا تشغيل أو تنزيل", Modifier.testTag("no-engine"))
            }
        }
    }
}
