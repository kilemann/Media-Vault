package no.kilemann.mediavault.ui

import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import no.kilemann.mediavault.data.ArchiveEntryInfo
import no.kilemann.mediavault.data.ArchiveReader
import no.kilemann.mediavault.data.FileItem
import no.kilemann.mediavault.data.FileKind
import no.kilemann.mediavault.data.OfficeText

/** Fullskjermvisning av en fil inne i appen. */
@Composable
fun FileViewer(
    item: FileItem,
    onClose: () -> Unit,
    onDelete: (FileItem) -> Unit,
    onChanged: () -> Unit,
    /** false = vist som høyre rute på nettbrett (uten fullskjerm-marger, med lukk-kryss). */
    fullscreen: Boolean = true,
) {
    val context = LocalContext.current
    Box(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        Column(if (fullscreen) Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding() else Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().background(BarColor).skinBar().padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    if (fullscreen) Icon(Icons.AutoMirrored.Filled.ArrowBack, "Tilbake")
                    else Icon(Icons.Filled.Close, "Lukk")
                }
                Column(Modifier.weight(1f)) {
                    Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                    Text(
                        "${formatSize(item.size)} · ${formatDate(item.dateMs)}",
                        fontSize = 11.sp, color = Color.Gray, maxLines = 1,
                    )
                }
                IconButton(onClick = { shareFiles(context, listOf(item)) }) { Icon(Icons.Filled.Share, "Del") }
                IconButton(onClick = { openWith(context, item) }) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, "Åpne med annen app")
                }
                IconButton(onClick = { onDelete(item) }) { Icon(Icons.Filled.Delete, "Slett") }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (item.kind) {
                    FileKind.IMAGE -> ZoomableImage(item.toMediaItem(), onTap = {})
                    FileKind.VIDEO -> VideoPage(item.toMediaItem(), active = true, onTap = {})
                    FileKind.PDF -> PdfView(item)
                    FileKind.AUDIO -> AudioView(item)
                    FileKind.TEXT -> TextFileView(item)
                    FileKind.DOCX, FileKind.PPTX, FileKind.ODF -> OfficeTextView(item)
                    FileKind.XLSX -> SheetView(item)
                    FileKind.ZIP, FileKind.TAR, FileKind.TGZ, FileKind.SEVENZ, FileKind.RAR -> ArchiveView(item, onChanged)
                    FileKind.APK -> ApkView(item)
                    FileKind.OTHER -> OtherView(item)
                }
            }
        }
    }
}

@Composable
private fun Message(text: String, item: FileItem? = null) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, color = Color.Gray)
        if (item != null) {
            Spacer(Modifier.height(16.dp))
            OutlinedButton(onClick = { openWith(context, item) }) { Text("Åpne med annen app") }
        }
    }
}

@Composable
private fun Loading() = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }

// ---------------- PDF ----------------

@Composable
private fun PdfView(item: FileItem) {
    val context = LocalContext.current
    val holder = remember(item.key) {
        runCatching {
            val pfd = context.contentResolver.openFileDescriptor(item.uri, "r")
                ?: ParcelFileDescriptor.open(item.file, ParcelFileDescriptor.MODE_READ_ONLY)
            pfd to PdfRenderer(pfd)
        }
    }
    DisposableEffect(holder) {
        onDispose { holder.getOrNull()?.let { (pfd, r) -> runCatching { r.close() }; runCatching { pfd.close() } } }
    }
    val renderer = holder.getOrNull()?.second
    if (renderer == null) {
        Message("Kan ikke åpne PDF-en (den kan være passordbeskyttet eller skadet).", item)
        return
    }
    val mutex = remember { Mutex() }
    val listState = rememberLazyListState()
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }

    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds().background(Color(0xFF2A2F35))) {
        val widthPx = constraints.maxWidth
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = {
                        if (scale > 1f) { scale = 1f; offsetX = 0f } else scale = 2.5f
                    })
                }
                .pointerInput(Unit) {
                    // Klyp for zoom. Når zoomet: én finger panorerer sideveis og blar opp/ned.
                    awaitEachGesture {
                        // Initial-pass: vi ser bevegelsen før LazyColumn sin egen rulling.
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        do {
                            val ev = awaitPointerEvent(PointerEventPass.Initial)
                            val fingers = ev.changes.count { it.pressed }
                            if (fingers > 1 || scale > 1f) {
                                val pan = ev.calculatePan()
                                scale = (scale * ev.calculateZoom()).coerceIn(1f, 5f)
                                val maxX = widthPx * (scale - 1f) / 2f
                                offsetX = if (scale <= 1f) 0f else (offsetX + pan.x).coerceIn(-maxX, maxX)
                                if (scale > 1f) listState.dispatchRawDelta(-pan.y / scale)
                                ev.changes.forEach { if (it.positionChanged()) it.consume() }
                            }
                        } while (ev.changes.any { it.pressed })
                    }
                }
                .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offsetX },
        ) {
            items(renderer.pageCount) { i -> PdfPage(renderer, mutex, i, widthPx) }
        }
        Text(
            "Side ${listState.firstVisibleItemIndex + 1} av ${renderer.pageCount}",
            fontSize = 12.sp, color = Color.White,
            modifier = Modifier.align(Alignment.BottomCenter).padding(10.dp)
                .background(Color(0x99000000), RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@Composable
private fun PdfPage(renderer: PdfRenderer, mutex: Mutex, index: Int, widthPx: Int) {
    val bmp by produceState<Bitmap?>(null, index, widthPx) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                mutex.withLock {
                    renderer.openPage(index).use { p ->
                        val w = (widthPx * 1.5f).toInt().coerceAtMost(2400)
                        val h = (w.toFloat() * p.height / p.width).toInt()
                        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                            it.eraseColor(android.graphics.Color.WHITE)
                            p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        }
                    }
                }
            }.getOrNull()
        }
    }
    val ratio = bmp?.let { it.width.toFloat() / it.height } ?: 0.707f
    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).aspectRatio(ratio).background(Color.White)) {
        bmp?.let { Image(it.asImageBitmap(), "Side ${index + 1}", Modifier.fillMaxSize()) }
    }
}

// ---------------- Lyd ----------------

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun AudioView(item: FileItem) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val player = remember(item.key) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(androidx.media3.common.MediaItem.fromUri(item.uri))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player, lifecycleOwner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) player.pause() }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(obs)
            player.release()
        }
    }
    Column(Modifier.fillMaxSize()) {
        Text(
            item.name, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(16.dp),
        )
        AndroidView(
            factory = {
                PlayerView(it).apply {
                    this.player = player
                    controllerShowTimeoutMs = 0
                    controllerHideOnTouch = false
                    showController()
                }
            },
            modifier = Modifier.fillMaxWidth().weight(1f),
        )
    }
}

// ---------------- Tekst ----------------

private const val MAX_TEXT = 2 * 1024 * 1024

private fun readText(item: FileItem): Pair<List<String>, Boolean> {
    val buf = ByteArray(MAX_TEXT)
    var n = 0
    var more = false
    item.file.inputStream().use { s ->
        while (n < buf.size) {
            val r = s.read(buf, n, buf.size - n)
            if (r < 0) break
            n += r
        }
        if (n == buf.size) more = s.read() >= 0
    }
    return String(buf, 0, n, Charsets.UTF_8).lines() to more
}

@Composable
private fun TextLines(lines: List<String>, monospace: Boolean, note: String?) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 10.dp)) {
        if (note != null) item { Text(note, color = Gold, fontSize = 12.sp, modifier = Modifier.padding(vertical = 6.dp)) }
        if (monospace) {
            itemsIndexed(lines) { i, line ->
                Row {
                    Text(
                        "${i + 1}", fontSize = 11.sp, color = Color.Gray, fontFamily = FontFamily.Monospace,
                        modifier = Modifier.width(44.dp),
                    )
                    Text(line, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                }
            }
        } else {
            items(lines) { line -> Text(line, fontSize = 15.sp, modifier = Modifier.padding(vertical = 3.dp)) }
        }
    }
}

@Composable
private fun TextFileView(item: FileItem) {
    val result by produceState<Result<Pair<List<String>, Boolean>>?>(null, item.key) {
        value = withContext(Dispatchers.IO) { runCatching { readText(item) } }
    }
    val r = result ?: return Loading()
    r.fold(
        onSuccess = { (lines, more) ->
            TextLines(lines, monospace = true, note = if (more) "Viser de første 2 MB av filen." else null)
        },
        onFailure = { Message("Kunne ikke lese filen: ${it.message}", item) },
    )
}

// ---------------- Office ----------------

@Composable
private fun OfficeTextView(item: FileItem) {
    val result by produceState<Result<String>?>(null, item.key) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                when (item.kind) {
                    FileKind.DOCX -> OfficeText.docx(item.file)
                    FileKind.PPTX -> OfficeText.pptx(item.file)
                    else -> OfficeText.odf(item.file)
                }
            }
        }
    }
    val r = result ?: return Loading()
    r.fold(
        onSuccess = { text ->
            if (text.isBlank()) Message("Fant ingen tekst i dokumentet.", item)
            else TextLines(text.lines(), monospace = false, note = "Viser bare teksten – formatering og bilder vises ikke.")
        },
        onFailure = { Message("Kunne ikke lese dokumentet: ${it.message}", item) },
    )
}

@Composable
private fun SheetView(item: FileItem) {
    val result by produceState<Result<List<OfficeText.Sheet>>?>(null, item.key) {
        value = withContext(Dispatchers.IO) { runCatching { OfficeText.xlsx(item.file) } }
    }
    val r = result ?: return Loading()
    val sheets = r.getOrElse { Message("Kunne ikke lese regnearket: ${it.message}", item); return }
    if (sheets.isEmpty()) { Message("Regnearket er tomt.", item); return }
    var current by remember { mutableIntStateOf(0) }
    val sheet = sheets[current.coerceIn(0, sheets.lastIndex)]
    val cols = sheet.rows.maxOfOrNull { it.size } ?: 0
    val cellW = 110.dp
    Column(Modifier.fillMaxSize()) {
        if (sheets.size > 1) ScrollableTabRow(selectedTabIndex = current, edgePadding = 8.dp) {
            sheets.forEachIndexed { i, s -> Tab(selected = i == current, onClick = { current = i }, text = { Text(s.name) }) }
        }
        Text(
            "Viser verdier, ikke formler eller formatering. Datoer kan vises som tall.",
            fontSize = 11.sp, color = Color.Gray, modifier = Modifier.padding(8.dp),
        )
        Box(Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
            LazyColumn(Modifier.width(44.dp + cellW * cols).fillMaxHeight()) {
                itemsIndexed(sheet.rows) { i, row ->
                    Row(Modifier.background(if (i % 2 == 0) CardColor else Color.Transparent)) {
                        Text("${i + 1}", fontSize = 11.sp, color = Color.Gray, modifier = Modifier.width(44.dp).padding(4.dp))
                        for (c in 0 until cols) {
                            Text(
                                row.getOrElse(c) { "" }, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.width(cellW).padding(4.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------- Arkiv ----------------

@Composable
private fun ArchiveView(item: FileItem, onChanged: () -> Unit) {
    if (!ArchiveReader.canRead(item.kind)) {
        Message("RAR-filer kan ikke åpnes inne i appen (lukket format).", item)
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var extracting by remember { mutableStateOf(false) }
    var extracted by remember { mutableIntStateOf(0) }
    val result by produceState<Result<List<ArchiveEntryInfo>>?>(null, item.key) {
        value = withContext(Dispatchers.IO) { runCatching { ArchiveReader.list(item.file, item.kind) } }
    }
    val r = result ?: return Loading()
    val entries = r.getOrElse { Message("Kunne ikke lese arkivet: ${it.message}", item); return }
    val files = entries.count { !it.isDir }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("$files filer", fontWeight = FontWeight.SemiBold)
                Text("Utpakket: ${formatSize(entries.sumOf { it.size.coerceAtLeast(0) })}", fontSize = 12.sp, color = Color.Gray)
            }
            Button(
                enabled = !extracting,
                onClick = {
                    extracting = true
                    scope.launch {
                        val res = withContext(Dispatchers.IO) {
                            runCatching { ArchiveReader.extract(context, item.file, item.kind) { extracted = it } }
                        }
                        extracting = false
                        Toast.makeText(
                            context,
                            res.fold({ "Pakket ut til ${it.name}" }, { "Utpakking feilet: ${it.message}" }),
                            Toast.LENGTH_LONG,
                        ).show()
                        if (res.isSuccess) onChanged()
                    }
                },
            ) { Text(if (extracting) "Pakker ut … $extracted" else "Pakk ut hit") }
        }
        HorizontalDivider()
        LazyColumn(Modifier.fillMaxSize()) {
            items(entries) { e ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (e.isDir) Icons.Filled.Folder else fileIcon(no.kilemann.mediavault.data.FileTypes.kind(e.name, "")),
                        null, Modifier.size(20.dp), tint = if (e.isDir) Gold else Color.Gray,
                    )
                    Text(
                        e.name, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
                    )
                    if (!e.isDir && e.size >= 0) Text(formatSize(e.size), fontSize = 12.sp, color = Color.Gray)
                }
            }
        }
    }
}

// ---------------- APK ----------------

private class ApkInfo(val label: String, val pkg: String, val version: String, val minSdk: Int, val icon: Bitmap?)

@Composable
private fun ApkView(item: FileItem) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val info by produceState<Result<ApkInfo>?>(null, item.key) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val pm = context.packageManager
                val pi = pm.getPackageArchiveInfo(item.path, PackageManager.PackageInfoFlags.of(0))
                    ?: error("Ikke en gyldig APK")
                val ai = pi.applicationInfo
                ai?.sourceDir = item.path
                ai?.publicSourceDir = item.path
                val px = with(density) { 72.dp.roundToPx() }
                ApkInfo(
                    label = ai?.loadLabel(pm)?.toString() ?: item.name,
                    pkg = pi.packageName,
                    version = "${pi.versionName ?: "?"} (${pi.longVersionCode})",
                    minSdk = ai?.minSdkVersion ?: 0,
                    icon = runCatching { ai?.loadIcon(pm)?.toBitmap(px, px) }.getOrNull(),
                )
            }
        }
    }
    val r = info ?: return Loading()
    val apk = r.getOrElse { Message("Kunne ikke lese APK-filen: ${it.message}", item); return }
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        apk.icon?.let { Image(it.asImageBitmap(), null, Modifier.size(72.dp)) }
        Text(apk.label, style = MaterialTheme.typography.titleLarge)
        Text(apk.pkg, fontSize = 12.sp, color = Color.Gray)
        Text("Versjon ${apk.version}")
        if (apk.minSdk > 0) Text("Krever Android API ${apk.minSdk} eller nyere", fontSize = 12.sp, color = Color.Gray)
        Text("Størrelse ${formatSize(item.size)}", fontSize = 12.sp, color = Color.Gray)
        Spacer(Modifier.height(8.dp))
        Button(onClick = {
            if (!context.packageManager.canRequestPackageInstalls()) {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                )
            } else {
                val install = Intent(Intent.ACTION_VIEW)
                    .setDataAndType(fileUri(context, item), "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(install)
            }
        }) { Text("Installer") }
        Text(
            "Installer bare APK-filer du stoler på.",
            fontSize = 12.sp, color = Color.Gray,
        )
    }
}

// ---------------- Annet ----------------

@Composable
private fun OtherView(item: FileItem) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
    ) {
        Icon(fileIcon(item.kind), null, Modifier.size(64.dp), tint = Gold)
        Text(item.name, fontWeight = FontWeight.SemiBold)
        Text("Type: ${item.mime}", fontSize = 12.sp, color = Color.Gray)
        Text("Mappe: ${item.dir.ifEmpty { "/" }}", fontSize = 12.sp, color = Color.Gray)
        Text("Denne filtypen kan ikke vises inne i appen.", color = Color.Gray)
        Spacer(Modifier.height(8.dp))
        Button(onClick = { openWith(context, item) }) { Text("Åpne med annen app") }
    }
}
