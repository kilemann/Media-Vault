@file:OptIn(ExperimentalFoundationApi::class)

package no.kilemann.mediavault.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import no.kilemann.mediavault.data.DownloadState
import no.kilemann.mediavault.data.FileTypes
import no.kilemann.mediavault.data.MediaViewModel
import no.kilemann.mediavault.data.NetPreviewState
import no.kilemann.mediavault.data.RemoteEntry
import no.kilemann.mediavault.data.RemoteNames
import no.kilemann.mediavault.data.SmbClientHelper
import no.kilemann.mediavault.data.SmbDownload

/**
 * Bla i nettverksmapper (PC/Linux) og kopier filer og mapper til telefonen.
 * Maskinen bare leses; på telefonen lages nye filer i Download/Media Vault.
 */
@Composable
fun NetworkBrowser(vm: MediaViewModel) {
    val shares by vm.shares.collectAsStateWithLifecycle()
    var shareId by rememberSaveable { mutableStateOf<String?>(null) }
    var dir by rememberSaveable { mutableStateOf("") }
    var refresh by remember { mutableIntStateOf(0) }
    var manage by remember { mutableStateOf(false) }
    val selected = remember { mutableStateMapOf<String, RemoteEntry>() }

    if (manage) ManageSharesDialog(vm) { manage = false }
    var infoFor by remember { mutableStateOf<List<RemoteEntry>?>(null) }
    DownloadDialogs(vm)

    val share = shares.firstOrNull { it.id == shareId } ?: shares.firstOrNull()
    LaunchedEffect(share?.id) { if (share != null && share.id != shareId) { shareId = share.id; dir = "" } }
    LaunchedEffect(share?.id, dir) { selected.clear() }

    BackHandler(enabled = selected.isNotEmpty() || dir.isNotEmpty()) {
        if (selected.isNotEmpty()) selected.clear() else dir = RemoteNames.parent(dir)
    }

    if (share == null) {
        Column(
            Modifier.fillMaxSize().padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Filled.Computer, null, Modifier.size(48.dp), tint = Gold)
            Spacer(Modifier.height(12.dp))
            Text("Legg til en nettverksmappe på PC eller Linux for å kopiere filer derfra til telefonen.")
            Spacer(Modifier.height(16.dp))
            Button(onClick = { manage = true }) { Text("Legg til nettverksmappe") }
        }
        return
    }

    val listing by produceState<Result<List<RemoteEntry>>?>(null, share.id, dir, refresh) {
        value = null
        value = withContext(Dispatchers.IO) {
            runCatching { SmbDownload.listEntries(share, vm.shareStore.password(share.id), dir) }
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (shares.size > 1) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                shares.forEach { s ->
                    FilterChip(
                        selected = s.id == share.id,
                        onClick = { shareId = s.id; dir = "" },
                        label = { Text(s.name.ifBlank { s.host }) },
                    )
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(CardColor).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { dir = RemoteNames.parent(dir) }, enabled = dir.isNotEmpty()) {
                Icon(Icons.Filled.ArrowUpward, "Opp ett nivå")
            }
            Text(
                share.label + if (dir.isEmpty()) "" else "\\" + dir,
                Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Medium, color = Gold,
            )
            IconButton(onClick = { refresh++ }) { Icon(Icons.Filled.Refresh, "Oppdater") }
        }

        Box(Modifier.weight(1f)) {
            val l = listing
            when {
                l == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                l.isFailure -> Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
                    Text("Feil: ${SmbClientHelper.friendlyError(l.exceptionOrNull()!!)}", color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(12.dp))
                    Row {
                        OutlinedButton(onClick = { refresh++ }) { Text("Prøv igjen") }
                        Spacer(Modifier.size(8.dp))
                        OutlinedButton(onClick = { manage = true }) { Text("Endre innlogging") }
                    }
                }
                else -> {
                    val entries = l.getOrDefault(emptyList())
                    if (entries.isEmpty()) Text("Tom mappe", Modifier.align(Alignment.Center), color = Color.Gray)
                    else LazyColumn(Modifier.fillMaxSize()) {
                        item {
                            Text(
                                "Trykk for å åpne mapper og filer. Hold inne for å merke, så kan du kopiere til telefonen eller se filinfo.",
                                fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                        items(entries, key = { it.path }) { e ->
                            val isSel = selected.containsKey(e.path)
                            fun toggle() { if (selected.remove(e.path) == null) selected[e.path] = e }
                            Row(
                                Modifier.fillMaxWidth()
                                    .combinedClickable(
                                        onClick = {
                                            when {
                                                selected.isNotEmpty() -> toggle()
                                                e.isDir -> dir = e.path
                                                else -> vm.openFromNetwork(share, e) // åpne rett fra nettverket
                                            }
                                        },
                                        onLongClick = { toggle() },
                                    )
                                    .background(if (isSel) Gold.copy(alpha = 0.2f) else Color.Transparent)
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(40.dp).background(CardColor, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                                    Icon(
                                        if (e.isDir) Icons.Filled.Folder else fileIcon(FileTypes.kind(e.name, "")),
                                        null, tint = if (e.isDir) Gold else Sky,
                                    )
                                }
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                    Text(e.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (e.isDir) FontWeight.Medium else FontWeight.Normal)
                                    Text(
                                        (if (e.isDir) "Mappe" else formatSize(e.size)) + " · " + formatDate(e.modifiedMs),
                                        fontSize = 12.sp, color = Color.Gray, maxLines = 1,
                                    )
                                }
                                if (selected.isNotEmpty()) Checkbox(checked = isSel, onCheckedChange = { toggle() })
                            }
                        }
                    }
                }
            }
        }

        if (selected.isNotEmpty()) {
            Surface(tonalElevation = 3.dp) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { selected.clear() }) { Icon(Icons.Filled.Close, "Fjern valg") }
                    infoFor?.let { list -> RemoteInfoDialog(vm, share, list) { infoFor = null } }
                    val dirs = selected.values.count { it.isDir }
                    val files = selected.size - dirs
                    Column(Modifier.weight(1f)) {
                        Text(
                            listOfNotNull(
                                dirs.takeIf { it > 0 }?.let { "$it ${if (it == 1) "mappe" else "mapper"}" },
                                files.takeIf { it > 0 }?.let { "$it ${if (it == 1) "fil" else "filer"}" },
                            ).joinToString(" + "),
                            fontWeight = FontWeight.Medium, maxLines = 1,
                        )
                        Text(
                            formatSize(selected.values.filter { !it.isDir }.sumOf { it.size }) + if (dirs > 0) " + mapper" else "",
                            fontSize = 12.sp, color = Color.Gray, maxLines = 1,
                        )
                    }
                    IconButton(onClick = { infoFor = selected.values.toList() }) { Icon(Icons.Filled.Info, "Filinfo") }
                    Button(onClick = {
                        vm.startDownload(share, selected.values.toList())
                        selected.clear()
                    }) {
                        Icon(Icons.Filled.Download, null, Modifier.size(18.dp))
                        Text(" Kopier til telefon")
                    }
                }
            }
        }
    }
}

/** Fremdrift og resultat for kopiering fra nettverksmappe. */
@Composable
private fun DownloadDialogs(vm: MediaViewModel) {
    val state by vm.download.collectAsStateWithLifecycle()
    when (val st = state) {
        is DownloadState.Running -> AlertDialog(
            onDismissRequest = {},
            title = { Text("Kopierer til telefonen") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (st.count == 0) st.name else "Fil ${st.index + 1} av ${st.count}: ${st.name}",
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    if (st.total > 0) LinearProgressIndicator(progress = { st.done / st.total.toFloat() }, modifier = Modifier.fillMaxWidth())
                    else LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (st.total > 0) Text("${formatSize(st.done)} av ${formatSize(st.total)}", fontSize = 12.sp, color = Color.Gray)
                    Text("Hold Media Vault åpen til kopieringen er ferdig.", fontSize = 12.sp, color = Color.Gray)
                }
            },
            confirmButton = { TextButton(onClick = { vm.cancelDownload() }) { Text("Avbryt") } },
        )
        is DownloadState.Done -> {
            val r = st.result
            AlertDialog(
                onDismissRequest = { vm.clearDownload() },
                title = { Text(if (r.failed.isEmpty() && !r.cancelled) "Ferdig" else "Kopiering avsluttet") },
                text = {
                    Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${r.copied} ${if (r.copied == 1) "fil" else "filer"} kopiert til Download/Media Vault")
                        if (r.cancelled) Text("Avbrutt. Den uferdige kopien ble fjernet.", fontSize = 13.sp, color = Color.Gray)
                        if (r.renamed.isNotEmpty()) {
                            Text("Fikk nytt navn fordi navnet fantes fra før (ingenting ble overskrevet):", fontSize = 13.sp)
                            r.renamed.forEach { (a, b) -> Text("• $a → $b", fontSize = 12.sp, color = Color.Gray) }
                        }
                        if (r.failed.isNotEmpty()) {
                            Text("Feilet:", fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                            r.failed.forEach { (n, e) -> Text("• $n: $e", fontSize = 12.sp, color = Color.Gray) }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { vm.clearDownload() }) { Text("Lukk") } },
            )
        }
        is DownloadState.Failed -> AlertDialog(
            onDismissRequest = { vm.clearDownload() },
            title = { Text("Kunne ikke kopiere") },
            text = { Text(st.message) },
            confirmButton = { TextButton(onClick = { vm.clearDownload() }) { Text("Lukk") } },
        )
        DownloadState.Idle -> Unit
    }
}

/**
 * Fil åpnet rett fra nettverksmappe: fremdrift mens den hentes, deretter vises den i fullskjerm.
 * Bare lesing – den midlertidige kopien ligger i appens private cache.
 */
@Composable
fun NetPreviewOverlay(vm: MediaViewModel) {
    val state by vm.netPreview.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    when (val st = state) {
        is NetPreviewState.Loading -> AlertDialog(
            onDismissRequest = {},
            title = { Text("Henter fra nettverket") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(st.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (st.total > 0) LinearProgressIndicator(progress = { st.done / st.total.toFloat() }, modifier = Modifier.fillMaxWidth())
                    else LinearProgressIndicator(Modifier.fillMaxWidth())
                    if (st.total > 0) Text("${formatSize(st.done)} av ${formatSize(st.total)}", fontSize = 12.sp, color = Color.Gray)
                }
            },
            confirmButton = { TextButton(onClick = { vm.closeNetPreview() }) { Text("Avbryt") } },
        )
        is NetPreviewState.Failed -> AlertDialog(
            onDismissRequest = { vm.closeNetPreview() },
            title = { Text("Kunne ikke åpne") },
            text = { Text(st.message) },
            confirmButton = { TextButton(onClick = { vm.closeNetPreview() }) { Text("Lukk") } },
        )
        is NetPreviewState.Ready -> androidx.compose.ui.window.Dialog(
            onDismissRequest = { vm.closeNetPreview() },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            FileViewer(
                item = st.item,
                onClose = { vm.closeNetPreview() },
                onDelete = null,
                onChanged = {},
                external = true,
                isFavorite = favorites.any { it.key == st.entry.key },
                onToggleFavorite = { vm.toggleFavorite(st.entry) },
            )
        }
        NetPreviewState.Idle -> Unit
    }
}
