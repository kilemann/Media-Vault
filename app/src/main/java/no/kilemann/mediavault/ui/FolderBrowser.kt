@file:OptIn(ExperimentalFoundationApi::class)

package no.kilemann.mediavault.ui

import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.storage.StorageManager
import android.webkit.MimeTypeMap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import no.kilemann.mediavault.data.FileItem
import no.kilemann.mediavault.data.FileKind
import no.kilemann.mediavault.data.FileSort
import no.kilemann.mediavault.data.FileTypes
import no.kilemann.mediavault.data.MediaViewModel
import no.kilemann.mediavault.data.UploadSource
import no.kilemann.mediavault.data.Thumb
import java.io.File

/** Et lagringsvolum: «Intern lagring», SD-kort, USB … */
private data class StorageRoot(val label: String, val dir: File)

private fun storageRoots(context: Context): List<StorageRoot> {
    val sm = context.getSystemService(StorageManager::class.java)
    val vols = runCatching {
        sm.storageVolumes.mapNotNull { v -> v.directory?.let { StorageRoot(v.getDescription(context), it) } }
    }.getOrDefault(emptyList())
    return vols.ifEmpty { listOf(StorageRoot("Intern lagring", Environment.getExternalStorageDirectory())) }
}

/** Resultat av å lese en mappe; [entries] = null betyr ingen tilgang. */
private class Listing(val path: String, val entries: List<Entry>?)

private class Entry(val file: File, val isDir: Boolean, val size: Long, val date: Long, val children: Int)

/** Leser innholdet i en mappe. Bare lesing – ingenting endres. */
private fun listDir(dir: File, sort: FileSort, showHidden: Boolean): List<Entry>? {
    val all = dir.listFiles() ?: return null
    val entries = all.asSequence()
        .filter { showHidden || !it.name.startsWith(".") }
        .map { f ->
            if (f.isDirectory) Entry(f, true, 0, f.lastModified(), f.list()?.count { showHidden || !it.startsWith(".") } ?: -1)
            else Entry(f, false, f.length(), f.lastModified(), 0)
        }.toList()
    val cmp: Comparator<Entry> = when (sort) {
        FileSort.NAME -> compareBy<Entry> { it.file.name.lowercase() }
        FileSort.NEWEST -> compareByDescending<Entry> { it.date }
        FileSort.LARGEST -> compareByDescending<Entry> { it.size }.thenBy { it.file.name.lowercase() }
    }
    // Mapper først, som i Utforsker
    return entries.sortedWith(compareByDescending<Entry> { it.isDir }.then(cmp))
}

@Composable
fun FolderBrowser(vm: MediaViewModel, onOpen: (FileItem) -> Unit, onDelete: (List<FileItem>) -> Unit) {
    val context = LocalContext.current
    val roots = remember { storageRoots(context) }
    var path by rememberSaveable { mutableStateOf(roots.first().dir.path) }
    val root = roots.firstOrNull { path == it.dir.path || path.startsWith(it.dir.path + "/") } ?: roots.first()
    var sort by rememberSaveable { mutableStateOf(FileSort.NAME) }
    var showHidden by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val index by vm.pathIndex.collectAsStateWithLifecycle()
    // Endringer i fil-/bildelistene (f.eks. etter sletting) gjør at mappa leses på nytt.
    val files by vm.allFiles.collectAsStateWithLifecycle()
    val media by vm.allItems.collectAsStateWithLifecycle()
    val selected = remember { mutableStateMapOf<String, FileItem>() }
    // Merkede mapper (sti → mappe). Kan sendes til nettverksmappe med hele innholdet.
    val selectedDirs = remember { mutableStateMapOf<String, File>() }
    var preparing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val anySelected = selected.isNotEmpty() || selectedDirs.isNotEmpty()
    val listState = rememberLazyListState()
    var infoFor by remember { mutableStateOf<List<FileItem>?>(null) }
    infoFor?.let { FileInfoDialog(it) { infoFor = null } }
    var sendTo by remember { mutableStateOf<List<UploadSource>?>(null) }
    sendTo?.let { SendToNetworkDialog(vm, it) { sendTo = null } }

    val listing by produceState<Listing?>(null, path, sort, showHidden, files, media) {
        val p = path
        value = withContext(Dispatchers.IO) { Listing(p, listDir(File(p), sort, showHidden)) }
    }
    LaunchedEffect(path) { selected.clear(); selectedDirs.clear(); listState.scrollToItem(0) }

    val atRoot = path == root.dir.path
    BackHandler(enabled = anySelected || !atRoot) {
        if (anySelected) { selected.clear(); selectedDirs.clear() } else path = File(path).parent ?: root.dir.path
    }

    fun toItem(f: File): FileItem = index[f.path] ?: run {
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(FileTypes.ext(f.name)) ?: "application/octet-stream"
        val kind = FileTypes.kind(f.name, mime)
        val rel = (f.parentFile?.path ?: "").removePrefix(root.dir.path).trimStart('/')
        FileItem(
            key = "path:${f.path}", uri = Uri.fromFile(f), path = f.path, name = f.name,
            dir = if (rel.isEmpty()) "" else "$rel/", dateMs = f.lastModified(), size = f.length(),
            mime = mime, kind = kind, category = FileTypes.category(kind, f.name),
        )
    }
    fun toggle(it: FileItem) { if (selected.remove(it.path) == null) selected[it.path] = it }
    fun toggleDir(f: File) { if (selectedDirs.remove(f.path) == null) selectedDirs[f.path] = f }

    /** Alle filer i merkede mapper (bare lesing), med undermappe-sti relativt til mappa som ble merket. */
    fun expandDirs(): List<Pair<File, String>> = selectedDirs.values.flatMap { top ->
        top.walkTopDown().filter { it.isFile }.map { f ->
            val rel = f.parentFile!!.path.removePrefix(top.parent ?: "").trim('/').replace('/', '\\')
            f to rel
        }.toList()
    }

    /** Merkede filer + filer i merkede mapper, som FileItem (for filinfo). */
    suspend fun allSelectedItems(): List<FileItem> = withContext(Dispatchers.IO) {
        selected.values.toList() + expandDirs().map { (f, _) -> toItem(f) }
    }

    Column(Modifier.fillMaxSize()) {
        if (roots.size > 1) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                roots.forEach { r ->
                    FilterChip(selected = r == root, onClick = { path = r.dir.path }, label = { Text(r.label) })
                }
            }
        }

        // Sti-linje (brødsmuler) – trykk på et ledd for å hoppe dit
        val crumbs = remember(path, root) {
            val rel = path.removePrefix(root.dir.path).trim('/')
            val parts = if (rel.isEmpty()) emptyList() else rel.split('/')
            listOf(root.label to root.dir.path) +
                parts.mapIndexed { i, p -> p to root.dir.path + "/" + parts.take(i + 1).joinToString("/") }
        }
        val crumbScroll = rememberScrollState()
        LaunchedEffect(path) { crumbScroll.scrollTo(crumbScroll.maxValue) }
        Row(
            Modifier.fillMaxWidth().background(CardColor).padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { if (!atRoot) path = File(path).parent ?: root.dir.path }, enabled = !atRoot) {
                Icon(Icons.Filled.ArrowUpward, "Opp ett nivå")
            }
            Row(Modifier.weight(1f).horizontalScroll(crumbScroll), verticalAlignment = Alignment.CenterVertically) {
                crumbs.forEachIndexed { i, (label, p) ->
                    if (i > 0) Text(" › ", color = Color.Gray)
                    Text(
                        label,
                        fontWeight = if (i == crumbs.lastIndex) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (i == crumbs.lastIndex) Gold else Color.Unspecified,
                        modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable { path = p }.padding(horizontal = 4.dp, vertical = 10.dp),
                    )
                }
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.AutoMirrored.Filled.Sort, "Sortering") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    FileSort.entries.forEach { s ->
                        DropdownMenuItem(
                            text = { Text((if (sort == s) "✓ " else "    ") + s.label) },
                            onClick = { sort = s; menu = false },
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text((if (showHidden) "✓ " else "    ") + "Vis skjulte filer") },
                        onClick = { showHidden = !showHidden; menu = false },
                    )
                }
            }
        }

        Box(Modifier.weight(1f)) {
            val current = listing?.takeIf { it.path == path }
            val entries = current?.entries
            when {
                current == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                entries == null -> Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.Center) {
                    Text("Ingen tilgang til denne mappa.", fontWeight = FontWeight.SemiBold)
                    Text(
                        "Android beskytter noen mapper (f.eks. Android/data) slik at andre apper ikke kan se inn.",
                        color = Color.Gray, fontSize = 13.sp,
                    )
                }
                entries.isEmpty() -> Text("Tom mappe", Modifier.align(Alignment.Center), color = Color.Gray)
                else -> LazyColumn(Modifier.fillMaxSize(), state = listState) {
                    item {
                        val dirs = entries.count { it.isDir }
                        Text(
                            "$dirs mapper · ${entries.size - dirs} filer · ${formatSize(entries.sumOf { it.size })}",
                            fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                    items(entries, key = { it.file.path }) { e ->
                        if (e.isDir) FolderRow(
                            e,
                            isSelected = selectedDirs.containsKey(e.file.path),
                            selecting = anySelected,
                            onClick = { if (anySelected) toggleDir(e.file) else path = e.file.path },
                            onLongClick = { toggleDir(e.file) },
                        )
                        else {
                            val item = remember(e.file.path, index) { toItem(e.file) }
                            FileRow(
                                item = item,
                                isSelected = selected.containsKey(item.path),
                                selecting = anySelected,
                                onClick = { if (anySelected) toggle(item) else onOpen(item) },
                                onLongClick = { toggle(item) },
                                onShare = { shareFiles(context, listOf(item)) },
                            )
                        }
                    }
                }
            }
        }

        if (anySelected) {
            Surface(tonalElevation = 3.dp) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { selected.clear(); selectedDirs.clear() }) { Icon(Icons.Filled.Close, "Fjern valg") }
                    Column(Modifier.weight(1f)) {
                        Text(
                            listOfNotNull(
                                selectedDirs.size.takeIf { it > 0 }?.let { "$it ${if (it == 1) "mappe" else "mapper"}" },
                                selected.size.takeIf { it > 0 }?.let { "$it ${if (it == 1) "fil" else "filer"}" },
                            ).joinToString(" + "),
                            fontWeight = FontWeight.Medium, maxLines = 1,
                        )
                        Text(
                            if (preparing) "Forbereder …" else formatSize(selected.values.sumOf { it.size }) +
                                if (selectedDirs.isNotEmpty()) " + mapper" else "",
                            fontSize = 12.sp, color = Color.Gray, maxLines = 1,
                        )
                    }
                    IconButton(enabled = !preparing, onClick = {
                        preparing = true
                        scope.launch { infoFor = allSelectedItems(); preparing = false }
                    }) { Icon(Icons.Filled.Info, "Filinfo") }
                    // Deling og sletting gjelder bare filer; mapper kan sendes til nettverksmappe
                    IconButton(enabled = selectedDirs.isEmpty(), onClick = { shareFiles(context, selected.values.toList()) }) {
                        Icon(Icons.Filled.Share, "Del")
                    }
                    IconButton(enabled = !preparing, onClick = {
                        preparing = true
                        scope.launch {
                            val dirFiles = withContext(Dispatchers.IO) { expandDirs() }
                            sendTo = selected.values.map { it.toUpload(context) } + dirFiles.map { (f, rel) ->
                                UploadSource(f.name, f.length(), rel) { f.inputStream() }
                            }
                            preparing = false
                        }
                    }) {
                        Icon(Icons.Filled.CloudUpload, "Send til nettverksmappe")
                    }
                    Button(enabled = selectedDirs.isEmpty(), onClick = { onDelete(selected.values.toList()) }) { Text("Slett") }
                }
            }
        }
    }
}

@Composable
private fun FolderRow(
    e: Entry,
    isSelected: Boolean,
    selecting: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .background(if (isSelected) Gold.copy(alpha = 0.2f) else Color.Transparent)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).background(CardColor, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.Folder, null, tint = Gold)
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(e.file.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
            Text(
                (if (e.children >= 0) "${e.children} elementer" else "ingen tilgang") + " · ${formatDate(e.date)}",
                fontSize = 12.sp, color = Color.Gray, maxLines = 1,
            )
        }
        if (selecting) Checkbox(checked = isSelected, onCheckedChange = { onLongClick() })
    }
}

@Composable
private fun FileRow(
    item: FileItem,
    isSelected: Boolean,
    selecting: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onShare: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth()
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .background(if (isSelected) Gold.copy(alpha = 0.2f) else Color.Transparent)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).background(CardColor, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
            if (item.kind == FileKind.IMAGE || item.kind == FileKind.VIDEO) {
                AsyncImage(
                    model = if (item.uri.scheme == "content") Thumb(item.uri) else item.file,
                    contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)),
                )
            } else Icon(fileIcon(item.kind), null, tint = rainbowOr(item.kind.ordinal, Sky))
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${formatSize(item.size)} · ${formatDate(item.dateMs)}", fontSize = 12.sp, color = Color.Gray, maxLines = 1)
        }
        if (selecting) Checkbox(checked = isSelected, onCheckedChange = { onLongClick() })
        else IconButton(onClick = onShare) { Icon(Icons.Filled.Share, "Del", tint = Color.Gray) }
    }
}
