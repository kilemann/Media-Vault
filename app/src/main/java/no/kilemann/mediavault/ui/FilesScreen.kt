@file:OptIn(ExperimentalFoundationApi::class)

package no.kilemann.mediavault.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Attachment
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import no.kilemann.mediavault.data.Thumb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import no.kilemann.mediavault.data.FileCategory
import no.kilemann.mediavault.data.FileItem
import no.kilemann.mediavault.data.FileKind
import no.kilemann.mediavault.data.FileSort
import no.kilemann.mediavault.data.MediaViewModel
import no.kilemann.mediavault.data.UploadSource

fun fileIcon(kind: FileKind): ImageVector = when (kind) {
    FileKind.IMAGE -> Icons.Filled.Image
    FileKind.VIDEO -> Icons.Filled.Movie
    FileKind.GOOGLE -> Icons.Filled.Description
    FileKind.PDF -> Icons.Filled.PictureAsPdf
    FileKind.AUDIO -> Icons.Filled.AudioFile
    FileKind.TEXT -> Icons.Filled.Code
    FileKind.DOCX, FileKind.ODF -> Icons.Filled.Description
    FileKind.XLSX -> Icons.Filled.TableChart
    FileKind.PPTX -> Icons.Filled.Slideshow
    FileKind.ZIP, FileKind.TAR, FileKind.TGZ, FileKind.SEVENZ, FileKind.RAR -> Icons.Filled.FolderZip
    FileKind.APK -> Icons.Filled.Android
    FileKind.OTHER -> Icons.Filled.Attachment
}

@Composable
fun FilesScreen(
    vm: MediaViewModel,
    onOpen: (FileItem) -> Unit,
    onDelete: (List<FileItem>) -> Unit,
) {
    val context = LocalContext.current
    val access by vm.access.collectAsStateWithLifecycle()
    val data by vm.files.collectAsStateWithLifecycle()
    val filter by vm.fileFilter.collectAsStateWithLifecycle()
    val loading by vm.filesLoading.collectAsStateWithLifecycle()
    val selected = remember { mutableStateMapOf<String, FileItem>() }
    var sortMenu by remember { mutableStateOf(false) }
    var infoFor by remember { mutableStateOf<List<FileItem>?>(null) }
    infoFor?.let { FileInfoDialog(it) { infoFor = null } }
    var sendTo by remember { mutableStateOf<List<UploadSource>?>(null) }
    sendTo?.let { SendToNetworkDialog(vm, it) { sendTo = null } }

    LaunchedEffect(access.allFiles) { if (access.allFiles) vm.loadFilesIfNeeded() }
    LaunchedEffect(data.items) {
        val keys = data.items.mapTo(HashSet()) { it.key }
        selected.keys.filter { it !in keys }.forEach { selected.remove(it) }
    }
    // Tilbake: først valg, så ut av Nedlastinger. Deretter tar AppRoot over (til Galleri).
    var mode by rememberSaveable { mutableIntStateOf(1) } // 0 = Oversikt, 1 = Mapper (åpnes først), 2 = Nettverk, 3 = Nylig
    BackHandler(enabled = mode == 0 && (selected.isNotEmpty() || filter.downloads)) {
        if (selected.isNotEmpty()) selected.clear() else vm.setDownloads(false)
    }

    if (!access.allFiles) {
        Column(
            Modifier.fillMaxSize().padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("For å vise dokumenter, lyd, arkiver og APK-filer trenger appen «Tilgang til alle filer».")
            Spacer(Modifier.height(16.dp))
            Button(onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}"))
                )
            }) { Text("Gi tilgang") }
        }
        return
    }

    fun toggle(f: FileItem) { if (selected.remove(f.key) == null) selected[f.key] = f }

    Column(Modifier.fillMaxSize()) {
        // Mapper først, så Oversikt (alle filer i én liste)
        TabRow(selectedTabIndex = when (mode) { 3 -> 0; 1 -> 1; 0 -> 2; else -> 3 }) {
            Tab(selected = mode == 3, onClick = { mode = 3; selected.clear() }, text = { Text("Nylig") })
            Tab(selected = mode == 1, onClick = { mode = 1; selected.clear() }, text = { Text("Mapper") })
            Tab(selected = mode == 0, onClick = { mode = 0 }, text = { Text("Oversikt") })
            Tab(selected = mode == 2, onClick = { mode = 2; selected.clear() }, text = { Text("Nettverk") })
        }
        if (mode == 1) {
            Box(Modifier.weight(1f)) { FolderBrowser(vm, onOpen, onDelete) }
            return@Column
        }
        if (mode == 2) {
            Box(Modifier.weight(1f)) { NetworkBrowser(vm) }
            return@Column
        }
        if (mode == 3) {
            Box(Modifier.weight(1f)) { RecentScreen(vm, onOpen) }
            return@Column
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = filter.query,
                onValueChange = vm::setFileQuery,
                placeholder = { Text("Søk i filnavn og mapper") },
                singleLine = true,
                modifier = Modifier.weight(1f).padding(vertical = 4.dp),
            )
            Box {
                IconButton(onClick = { sortMenu = true }) { Icon(Icons.AutoMirrored.Filled.Sort, "Sortering") }
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    FileSort.entries.forEach { s ->
                        DropdownMenuItem(
                            text = { Text((if (filter.sort == s) "✓ " else "    ") + s.label) },
                            onClick = { vm.setFileSort(s); sortMenu = false },
                        )
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterChip(
                selected = filter.downloads,
                onClick = { vm.setDownloads(!filter.downloads) },
                label = { Text("Nedlastinger") },
                leadingIcon = { Icon(Icons.Filled.Download, null, Modifier.size(18.dp)) },
            )
            FilterChip(selected = filter.category == null, onClick = { vm.setFileCategory(null) },
                label = { Text("Alle (${data.total})") })
            FileCategory.entries.forEach { c ->
                val n = data.counts[c] ?: 0
                if (n > 0 || filter.category == c) FilterChip(
                    selected = filter.category == c,
                    onClick = { vm.setFileCategory(if (filter.category == c) null else c) },
                    label = { Text("${c.label} ($n)") },
                )
            }
        }

        Box(Modifier.weight(1f)) {
            if (data.items.isEmpty()) {
                if (loading) CircularProgressIndicator(Modifier.align(Alignment.Center))
                else Text(if (filter.downloads) "Ingen filer i Nedlastinger" else "Ingen filer her", Modifier.align(Alignment.Center), color = Color.Gray)
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(data.items, key = { it.key }) { f ->
                        val isSel = selected.containsKey(f.key)
                        Row(
                            Modifier.fillMaxWidth()
                                .combinedClickable(
                                    onClick = { if (selected.isNotEmpty()) toggle(f) else onOpen(f) },
                                    onLongClick = { toggle(f) },
                                )
                                .background(if (isSel) Gold.copy(alpha = 0.2f) else Color.Transparent)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(40.dp).background(CardColor, RoundedCornerShape(8.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (f.kind == FileKind.IMAGE || f.kind == FileKind.VIDEO) AsyncImage(
                                    model = Thumb(f.uri), contentDescription = null, contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
                                ) else Icon(fileIcon(f.kind), null, tint = rainbowOr(f.kind.ordinal, Gold))
                            }
                            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                Text(f.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${formatSize(f.size)} · ${formatDate(f.dateMs)} · ${f.dir.ifEmpty { "/" }}",
                                    fontSize = 12.sp, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (selected.isNotEmpty()) Checkbox(checked = isSel, onCheckedChange = { toggle(f) })
                            else IconButton(onClick = { shareFiles(context, listOf(f)) }) {
                                Icon(Icons.Filled.Share, "Del", tint = Color.Gray)
                            }
                        }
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
                    IconButton(onClick = { selected.clear() }) { Icon(Icons.Filled.Close, "Fjern valg") }
                    Column(Modifier.weight(1f)) {
                        Text("${selected.size} valgt", fontWeight = FontWeight.Medium, maxLines = 1)
                        Text(formatSize(selected.values.sumOf { it.size }), fontSize = 12.sp, color = Color.Gray, maxLines = 1)
                    }
                    IconButton(onClick = { infoFor = selected.values.toList() }) { Icon(Icons.Filled.Info, "Filinfo") }
                    IconButton(onClick = { data.items.forEach { selected[it.key] = it } }) { Icon(Icons.Filled.SelectAll, "Velg alle") }
                    IconButton(onClick = { shareFiles(context, selected.values.toList()) }) { Icon(Icons.Filled.Share, "Del") }
                    IconButton(onClick = { sendTo = selected.values.map { it.toUpload(context) } }) {
                        Icon(Icons.Filled.CloudUpload, "Send til nettverksmappe")
                    }
                    Button(onClick = { onDelete(selected.values.toList()) }) { Text("Slett") }
                }
            }
        }
    }
}
