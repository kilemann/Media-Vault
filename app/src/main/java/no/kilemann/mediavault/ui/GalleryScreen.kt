package no.kilemann.mediavault.ui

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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import no.kilemann.mediavault.data.GridEntry
import no.kilemann.mediavault.data.MediaViewModel
import no.kilemann.mediavault.data.TypeFilter

@Composable
fun GalleryScreen(
    vm: MediaViewModel,
    searchOpen: Boolean,
    columns: Int,
    partialAccess: Boolean,
    onRequestFull: () -> Unit,
    onOpen: (Int) -> Unit,
) {
    val gallery by vm.gallery.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val loading by vm.loading.collectAsStateWithLifecycle()
    val scanning by vm.hiddenScanning.collectAsStateWithLifecycle()
    val gridState = rememberLazyGridState()

    Column(Modifier.fillMaxSize()) {
        if (partialAccess) {
            Row(
                Modifier.fillMaxWidth().background(Color(0xFF3A2E10)).padding(horizontal = 12.dp, vertical = 6.dp),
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
                    columns = GridCells.Fixed(columns),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(
                        items = gallery.entries,
                        key = { it.key },
                        span = { if (it is GridEntry.Header) GridItemSpan(maxLineSpan) else GridItemSpan(1) },
                        contentType = { if (it is GridEntry.Header) 0 else 1 },
                    ) { e ->
                        when (e) {
                            is GridEntry.Header -> Text(
                                e.label,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(start = 10.dp, top = 14.dp, bottom = 6.dp),
                            )
                            is GridEntry.Cell -> MediaThumb(
                                e.item,
                                Modifier.clickable { onOpen(e.index) },
                            )
                        }
                    }
                }
            }
        }
    }
}
