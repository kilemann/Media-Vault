@file:OptIn(ExperimentalFoundationApi::class)

package no.kilemann.mediavault.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import no.kilemann.mediavault.data.GridEntry
import no.kilemann.mediavault.data.MediaItem
import no.kilemann.mediavault.data.MediaViewModel
import no.kilemann.mediavault.data.TypeFilter

@Composable
fun GalleryScreen(
    vm: MediaViewModel,
    searchOpen: Boolean,
    cellSize: Dp,
    partialAccess: Boolean,
    onRequestFull: () -> Unit,
    onOpen: (Int) -> Unit,
    selection: Map<String, MediaItem>,
    onToggle: (MediaItem) -> Unit,
    onToggleGroup: (List<MediaItem>) -> Unit,
    /** Sett ett element merket/umerket (brukes når du drar over flere). */
    onSet: (MediaItem, Boolean) -> Unit,
) {
    val selecting = selection.isNotEmpty()
    val gallery by vm.gallery.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val scanning by vm.hiddenScanning.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()

    // ---- Merk flere ved å dra: hold inne på et bilde og dra over de andre ----
    val haptics = LocalHapticFeedback.current
    val entriesNow by rememberUpdatedState(gallery.entries)
    val selectionNow by rememberUpdatedState(selection)
    var dragStart by remember { mutableIntStateOf(-1) }
    var dragLast by remember { mutableIntStateOf(-1) }
    var dragSelect by remember { mutableStateOf(true) }
    var baseline by remember { mutableStateOf<Set<String>>(emptySet()) }
    var autoScroll by remember { mutableFloatStateOf(0f) }
    var lastPos by remember { mutableStateOf(Offset.Zero) }

    fun indexAt(pos: Offset): Int? = gridState.layoutInfo.visibleItemsInfo.firstOrNull {
        pos.x >= it.offset.x && pos.x < it.offset.x + it.size.width &&
            pos.y >= it.offset.y && pos.y < it.offset.y + it.size.height
    }?.index

    fun cells(from: Int, to: Int): List<MediaItem> {
        if (from < 0 || to < 0) return emptyList()
        return (minOf(from, to)..maxOf(from, to)).mapNotNull { (entriesNow.getOrNull(it) as? GridEntry.Cell)?.item }
    }

    /** Merk alt fra startpunktet til [to]; det som faller utenfor igjen, får tilbake sin gamle tilstand. */
    fun dragTo(to: Int) {
        if (dragStart < 0 || to == dragLast) return
        val now = cells(dragStart, to)
        val nowKeys = now.mapTo(HashSet()) { it.key }
        cells(dragStart, dragLast).filter { it.key !in nowKeys }.forEach { onSet(it, it.key in baseline) }
        now.forEach { onSet(it, dragSelect) }
        dragLast = to
    }

    LaunchedEffect(autoScroll) {
        // Ruller automatisk når du drar mot topp eller bunn
        while (autoScroll != 0f && isActive) {
            gridState.scrollBy(autoScroll)
            indexAt(lastPos)?.let { dragTo(it) }
            delay(16)
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (partialAccess) {
            Row(
                Modifier.fillMaxWidth().background(Gold.copy(alpha = 0.2f)).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Du har bare gitt tilgang til utvalgte bilder.", Modifier.weight(1f), fontSize = 13.sp)
                TextButton(onClick = onRequestFull) { Text("Gi full tilgang") }
            }
        }
        if (searchOpen) {
            OutlinedTextField(
                value = filter.query,
                onValueChange = vm::setQuery,
                placeholder = { Text("Søk i navn, mappe eller kilde") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TypeFilter.entries.forEach { t ->
                FilterChip(selected = filter.type == t, onClick = { vm.setType(t) }, label = { Text(t.label) })
            }
            filter.source?.let { s ->
                InputChip(
                    selected = true, onClick = { vm.showSource(null) }, label = { Text(s.label) },
                    trailingIcon = { Icon(Icons.Filled.Close, "Fjern", Modifier.size(16.dp)) },
                )
            }
            filter.dir?.let { d ->
                InputChip(
                    selected = true, onClick = { vm.showDir(null) },
                    label = { Text(d.trimEnd('/').substringAfterLast('/').ifEmpty { d }) },
                    trailingIcon = { Icon(Icons.Filled.Close, "Fjern", Modifier.size(16.dp)) },
                )
            }
            Text(
                "${gallery.items.size} stk" + if (scanning) " · skanner skjulte …" else "",
                fontSize = 12.sp, color = Color.Gray,
            )
        }

        Box(Modifier.fillMaxSize()) {
            if (gallery.items.isEmpty()) {
                if (loading) CircularProgressIndicator(Modifier.align(Alignment.Center))
                else Text("Ingen bilder her", Modifier.align(Alignment.Center), color = Color.Gray)
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(cellSize),
                    state = gridState,
                    modifier = Modifier.fillMaxSize().pointerInput(Unit) {
                        val edge = 72.dp.toPx()
                        detectDragGesturesAfterLongPress(
                            onDragStart = { pos ->
                                val idx = indexAt(pos) ?: return@detectDragGesturesAfterLongPress
                                val cell = entriesNow.getOrNull(idx) as? GridEntry.Cell ?: return@detectDragGesturesAfterLongPress
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                baseline = selectionNow.keys.toSet()
                                dragSelect = cell.item.key !in baseline
                                dragStart = idx
                                dragLast = -1
                                lastPos = pos
                                dragTo(idx)
                            },
                            onDrag = { change, _ ->
                                if (dragStart < 0) return@detectDragGesturesAfterLongPress
                                change.consume()
                                lastPos = change.position
                                indexAt(change.position)?.let { dragTo(it) }
                                val y = change.position.y
                                val h = size.height
                                autoScroll = when {
                                    y < edge -> -(edge - y) / edge * 30f
                                    y > h - edge -> (y - (h - edge)) / edge * 30f
                                    else -> 0f
                                }
                            },
                            onDragEnd = { dragStart = -1; autoScroll = 0f },
                            onDragCancel = { dragStart = -1; autoScroll = 0f },
                        )
                    },
                ) {
                    items(
                        items = gallery.entries,
                        key = { it.key },
                        span = { if (it is GridEntry.Header) GridItemSpan(maxLineSpan) else GridItemSpan(1) },
                        contentType = { if (it is GridEntry.Header) 0 else 1 },
                    ) { e ->
                        when (e) {
                            is GridEntry.Header -> Row(
                                Modifier.fillMaxWidth()
                                    .clickable(enabled = selecting) {
                                        onToggleGroup(monthItems(gallery.entries, e))
                                    }
                                    .padding(start = 10.dp, end = 10.dp, top = 14.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    e.label, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
                                    color = rainbowOr(e.label.hashCode(), androidx.compose.ui.graphics.Color.Unspecified),
                                )
                                if (selecting) Text("Velg måned", fontSize = 12.sp, color = Gold)
                            }
                            is GridEntry.Cell -> MediaThumb(
                                e.item,
                                // Langt trykk og dra håndteres av rutenettet over
                                Modifier.clickable { if (selecting) onToggle(e.item) else onOpen(e.index) },
                                selected = if (selecting) selection.containsKey(e.item.key) else null,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Alle elementer under en månedsoverskrift (fram til neste overskrift). */
private fun monthItems(entries: List<GridEntry>, header: GridEntry.Header): List<MediaItem> {
    val start = entries.indexOf(header)
    if (start < 0) return emptyList()
    val out = ArrayList<MediaItem>()
    for (i in start + 1 until entries.size) {
        val e = entries[i]
        if (e is GridEntry.Header) break
        if (e is GridEntry.Cell) out += e.item
    }
    return out
}
