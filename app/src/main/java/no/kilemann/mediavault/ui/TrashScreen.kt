@file:OptIn(ExperimentalFoundationApi::class)

package no.kilemann.mediavault.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Attachment
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import no.kilemann.mediavault.data.MediaViewModel
import no.kilemann.mediavault.data.Thumb
import no.kilemann.mediavault.data.TrashRepo
import no.kilemann.mediavault.data.TrashedItem

/**
 * Androids papirkurv: det du (eller andre apper) har slettet de siste 30 dagene.
 * Gjenoppretting og sletting for godt går alltid via Androids egen bekreftelsesdialog.
 */
@Composable
fun TrashTab(vm: MediaViewModel) {
    val context = LocalContext.current
    var items by remember { mutableStateOf<List<TrashedItem>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadTick by remember { mutableStateOf(0) }
    val selected = remember { mutableStateMapOf<String, TrashedItem>() }

    LaunchedEffect(reloadTick) {
        val r = withContext(Dispatchers.IO) { runCatching { TrashRepo.query(context) } }
        items = r.getOrNull() ?: emptyList()
        error = r.exceptionOrNull()?.let { "Kunne ikke lese papirkurven: ${it.message}" }
        val keys = items.orEmpty().mapTo(HashSet()) { it.key }
        selected.keys.filter { it !in keys }.forEach { selected.remove(it) }
    }

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        selected.clear()
        reloadTick++
        vm.reload()
    }
    var confirmForever by remember { mutableStateOf(false) }

    BackHandler(enabled = selected.isNotEmpty()) { selected.clear() }

    fun toggle(t: TrashedItem) { if (selected.remove(t.key) == null) selected[t.key] = t }

    if (confirmForever) androidx.compose.material3.AlertDialog(
        onDismissRequest = { confirmForever = false },
        title = { Text("Slette for godt?") },
        text = { Text("${selected.size} fil(er) slettes permanent og kan ikke gjenopprettes. Android ber deg bekrefte én gang til.") },
        confirmButton = {
            TextButton(onClick = {
                confirmForever = false
                runCatching { TrashRepo.deleteForeverRequest(context, selected.values.toList()) }
                    .onSuccess { launcher.launch(IntentSenderRequest.Builder(it).build()) }
            }) { Text("Slett for godt") }
        },
        dismissButton = { TextButton(onClick = { confirmForever = false }) { Text("Avbryt") } },
    )

    val list = items
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            when {
                list == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                list.isEmpty() -> Column(
                    Modifier.fillMaxSize().padding(28.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(Icons.Filled.DeleteOutline, null, Modifier.size(48.dp), tint = Gold)
                    Spacer(Modifier.height(12.dp))
                    Text(error ?: "Papirkurven er tom.", color = Color.Gray)
                }
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(110.dp),
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(4.dp),
                ) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${list.size} i papirkurven · ${formatSize(list.sumOf { it.size })}. Slettes automatisk når dagene er ute.",
                                fontSize = 12.sp, color = Color.Gray, modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = {
                                if (selected.size == list.size) selected.clear() else list.forEach { selected[it.key] = it }
                            }) { Text(if (selected.size == list.size) "Fjern valg" else "Velg alle") }
                        }
                    }
                    items(list, key = { it.key }) { t ->
                        TrashCell(t, selected.containsKey(t.key)) { toggle(t) }
                    }
                }
            }
        }
        if (selected.isNotEmpty()) {
            Surface(tonalElevation = 3.dp) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${selected.size} valgt", Modifier.weight(1f))
                    OutlinedButton(onClick = { confirmForever = true }) { Text("Slett for godt") }
                    Spacer(Modifier.width(6.dp))
                    Button(onClick = {
                        runCatching { TrashRepo.restoreRequest(context, selected.values.toList()) }
                            .onSuccess { launcher.launch(IntentSenderRequest.Builder(it).build()) }
                    }) { Text("Gjenopprett") }
                }
            }
        }
    }
}

@Composable
private fun TrashCell(t: TrashedItem, isSel: Boolean, onToggle: () -> Unit) {
    val daysLeft = ((t.expiresMs - System.currentTimeMillis()) / 86_400_000L).coerceAtLeast(0)
    Column(
        Modifier.padding(3.dp).clip(RoundedCornerShape(8.dp))
            .then(if (isSel) Modifier.border(3.dp, Gold, RoundedCornerShape(8.dp)) else Modifier)
            .combinedClickable(onClick = onToggle, onLongClick = onToggle),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).background(CardColor)) {
            val fallback = @Composable {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        when { t.isImage -> Icons.Filled.Image; t.isVideo -> Icons.Filled.Movie; else -> Icons.Filled.Attachment },
                        null, Modifier.size(36.dp), tint = Sky,
                    )
                }
            }
            if (t.isImage || t.isVideo) SubcomposeAsyncImage(
                model = Thumb(t.uri), contentDescription = t.name, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(), loading = { fallback() }, error = { fallback() },
            ) else fallback()
            Text(
                if (daysLeft == 1L) "1 dag" else "$daysLeft dager",
                fontSize = 11.sp, color = Color.White,
                modifier = Modifier.align(Alignment.BottomStart).padding(4.dp)
                    .background(Color(0x99000000), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp, vertical = 1.dp),
            )
            if (isSel) Icon(
                Icons.Filled.CheckCircle, "Valgt",
                Modifier.align(Alignment.TopEnd).padding(4.dp).background(Color.White, CircleShape), tint = Gold,
            )
        }
        Text(t.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp, modifier = Modifier.padding(4.dp))
    }
}
