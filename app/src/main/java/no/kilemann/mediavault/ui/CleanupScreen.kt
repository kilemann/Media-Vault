@file:OptIn(ExperimentalFoundationApi::class)

package no.kilemann.mediavault.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.itemsIndexed as gridItemsIndexed
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import no.kilemann.mediavault.data.DupState
import no.kilemann.mediavault.data.MediaItem
import no.kilemann.mediavault.data.toFileItem
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import no.kilemann.mediavault.data.MediaViewModel
import no.kilemann.mediavault.data.Source

private enum class CleanTab(val label: String) { DUPLICATES("Duplikater"), LARGEST("Største"), SCREENSHOTS("Skjermbilder"), TRASH("Papirkurv") }

@Composable
fun CleanupScreen(vm: MediaViewModel, onDelete: (List<MediaItem>) -> Unit) {
    val context = LocalContext.current
    val all by vm.allItems.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(CleanTab.DUPLICATES) }
    val selected = remember { mutableStateMapOf<String, MediaItem>() }

    // Fjern valg som ikke lenger finnes (etter sletting).
    LaunchedEffect(all) {
        val keys = all.mapTo(HashSet()) { it.key }
        selected.keys.filter { it !in keys }.forEach { selected.remove(it) }
    }

    // Tilbake fjerner valgene først; uten valg går tilbake til Galleri (håndteres i AppRoot).
    BackHandler(enabled = selected.isNotEmpty()) { selected.clear() }

    // Fullskjerm: se bildet før du bestemmer deg; «Merk» i toppmenyen merker for sletting
    var viewer by remember { mutableStateOf<Pair<List<MediaItem>, Int>?>(null) }
    var infoFor by remember { mutableStateOf<List<no.kilemann.mediavault.data.FileItem>?>(null) }
    infoFor?.let { FileInfoDialog(it) { infoFor = null } }
    val open: (List<MediaItem>, Int) -> Unit = { list, i -> viewer = list to i }
    viewer?.let { (list, start) ->
        Dialog(
            onDismissRequest = { viewer = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            ViewerScreen(
                items = list,
                startIndex = start,
                onClose = { viewer = null },
                onDelete = {},
                isMarked = { selected.containsKey(it.key) },
                onToggleMark = { m -> if (selected.remove(m.key) == null) selected[m.key] = m },
            )
        }
    }

    fun toggle(m: MediaItem) {
        if (selected.containsKey(m.key)) selected.remove(m.key) else selected[m.key] = m
    }

    Column(Modifier.fillMaxSize()) {
        ScrollableTabRow(selectedTabIndex = tab.ordinal, edgePadding = 8.dp) {
            CleanTab.entries.forEach { t ->
                Tab(selected = tab == t, onClick = { tab = t; selected.clear() }, text = { Text(t.label) })
            }
        }
        Box(Modifier.weight(1f)) {
            when (tab) {
                CleanTab.DUPLICATES -> DuplicatesTab(vm, all, selected, ::toggle, open)
                CleanTab.LARGEST -> LargestTab(all, selected, ::toggle, open)
                CleanTab.SCREENSHOTS -> ScreenshotsTab(all, selected, ::toggle, open)
                CleanTab.TRASH -> TrashTab(vm)
            }
        }
        if (selected.isNotEmpty()) {
            Surface(tonalElevation = 3.dp) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${selected.size} valgt · ${formatSize(selected.values.sumOf { it.size })}",
                        Modifier.weight(1f),
                    )
                    IconButton(onClick = { infoFor = selected.values.map { it.toFileItem(it.path ?: it.file?.path ?: "") } }) {
                        Icon(Icons.Filled.Info, "Filinfo")
                    }
                    OutlinedButton(onClick = { selected.clear() }) { Text("Fjern") }
                    Spacer(Modifier.width(6.dp))
                    OutlinedButton(onClick = { shareItems(context, selected.values.toList()) }) { Text("Del") }
                    Spacer(Modifier.width(6.dp))
                    Button(onClick = { onDelete(selected.values.toList()) }) { Text("Slett") }
                }
            }
        }
    }
}

@Composable
private fun DuplicatesTab(
    vm: MediaViewModel,
    all: List<MediaItem>,
    selected: MutableMap<String, MediaItem>,
    toggle: (MediaItem) -> Unit,
    open: (List<MediaItem>, Int) -> Unit,
) {
    val state by vm.dupState.collectAsStateWithLifecycle()
    when (val s = state) {
        is DupState.Idle -> Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Finn identiske bilder og videoer (f.eks. samme bilde lagret fra flere apper).")
            Spacer(Modifier.height(8.dp))
            Text(
                "Sammenligner først størrelse, så innhold. Kjøres bare når du trykker.",
                fontSize = 12.sp, color = Color.Gray,
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = vm::startDuplicateScan) { Text("Søk etter duplikater") }
        }

        is DupState.Running -> Column(
            Modifier.fillMaxSize().padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (s.total > 0) {
                LinearProgressIndicator(progress = { s.done / s.total.toFloat() }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Text("Sjekker ${s.done} av ${s.total} kandidater")
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(16.dp))
            OutlinedButton(onClick = vm::cancelDuplicateScan) { Text("Avbryt") }
        }

        is DupState.Done -> {
            val existing = remember(all) { all.mapTo(HashSet()) { it.key } }
            val groups = remember(s, existing) {
                s.groups.map { g -> g.filter { it.key in existing } }.filter { it.size > 1 }
            }
            val wasted = groups.sumOf { g -> g.drop(1).sumOf { it.size } }
            LazyColumn(Modifier.fillMaxSize()) {
                item {
                    Column(Modifier.padding(12.dp)) {
                        Text(
                            if (groups.isEmpty()) "Ingen duplikater funnet 🎉"
                            else "${groups.size} grupper · kan frigjøre ${formatSize(wasted)}",
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (groups.isNotEmpty()) Button(onClick = {
                                groups.forEach { g -> g.drop(1).forEach { selected[it.key] = it } }
                            }) { Text("Velg alle kopier") }
                            OutlinedButton(onClick = vm::startDuplicateScan) { Text("Søk på nytt") }
                        }
                        Text(
                            "Den første i hver gruppe foreslås beholdt (kamera og eldste først). Trykk for fullskjerm, sirkelen merker.",
                            fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
                items(groups, key = { it.first().key }) { g ->
                    Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                        Text(
                            "${g.size} like · ${formatSize(g.first().size)} hver",
                            fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
                        )
                        Row(Modifier.horizontalScroll(rememberScrollState())) {
                            g.forEachIndexed { i, m ->
                                Column(Modifier.width(110.dp)) {
                                    MediaThumb(
                                        m,
                                        Modifier.size(110.dp).combinedClickable(
                                            onClick = { open(g, i) },
                                            onLongClick = { toggle(m) },
                                        ),
                                        selected = selected.containsKey(m.key),
                                        onToggle = { toggle(m) },
                                    )
                                    Text(
                                        (if (i == 0) "Behold · " else "") + m.source.label,
                                        fontSize = 11.sp,
                                        color = if (i == 0) Gold else Color.Gray,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 2.dp),
                                    )
                                    Text(
                                        m.dir, fontSize = 10.sp, color = Color.Gray, maxLines = 1,
                                        overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LargestTab(
    all: List<MediaItem>,
    selected: Map<String, MediaItem>,
    toggle: (MediaItem) -> Unit,
    open: (List<MediaItem>, Int) -> Unit,
) {
    val largest = remember(all) { all.sortedByDescending { it.size }.take(300) }
    LazyColumn(Modifier.fillMaxSize()) {
        item { CleanupHint() }
        itemsIndexed(largest, key = { _, m -> m.key }) { i, m ->
            Row(
                Modifier.fillMaxWidth()
                    .combinedClickable(onClick = { open(largest, i) }, onLongClick = { toggle(m) })
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MediaThumb(m, Modifier.size(56.dp).clip(RoundedCornerShape(6.dp)))
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(m.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${formatSize(m.size)} · ${m.source.label} · ${formatDate(m.dateMs)}",
                        fontSize = 12.sp, color = Color.Gray, maxLines = 1,
                    )
                }
                Checkbox(checked = selected.containsKey(m.key), onCheckedChange = { toggle(m) })
            }
        }
    }
}

@Composable
private fun ScreenshotsTab(
    all: List<MediaItem>,
    selected: MutableMap<String, MediaItem>,
    toggle: (MediaItem) -> Unit,
    open: (List<MediaItem>, Int) -> Unit,
) {
    val shots = remember(all) {
        all.filter { it.source == Source.SCREENSHOTS || it.source == Source.SCREEN_RECORDINGS }.sortedBy { it.dateMs }
    }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(onClick = {
                val limit = System.currentTimeMillis() - 30L * 24 * 3600 * 1000
                shots.filter { it.dateMs < limit }.forEach { selected[it.key] = it }
            }) { Text("Eldre enn 30 d") }
            OutlinedButton(onClick = { shots.forEach { selected[it.key] = it } }) { Text("Velg alle") }
            Text("${shots.size} stk", fontSize = 12.sp, color = Color.Gray)
        }
        Text(
            "Eldste først · trykk for fullskjerm, trykk på sirkelen for å merke",
            fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(start = 10.dp, bottom = 4.dp),
        )
        LazyVerticalGrid(columns = GridCells.Adaptive(96.dp), modifier = Modifier.fillMaxSize()) {
            gridItemsIndexed(shots, key = { _, m -> m.key }) { i, m ->
                MediaThumb(
                    m,
                    Modifier.combinedClickable(onClick = { open(shots, i) }, onLongClick = { toggle(m) }),
                    selected = selected.containsKey(m.key),
                    onToggle = { toggle(m) },
                )
            }
        }
    }
}

@Composable
private fun CleanupHint() {
    Text(
        "Trykk for å se i fullskjerm, hold inne eller bruk avkrysningen for å merke",
        fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
    )
}
