package no.kilemann.mediavault.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.RectF
import android.graphics.pdf.LoadParams
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.widget.Toast
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Description
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.clickable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import no.kilemann.mediavault.data.FileItem

/** Søk, tekst, lenker og passord finnes i Androids PDF-motor fra Android 15 (API 35). */
private val ADVANCED = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

private class PdfDoc(val pfd: ParcelFileDescriptor, val renderer: PdfRenderer) {
    fun close() { runCatching { renderer.close() }; runCatching { pfd.close() } }
}

/** Ett søketreff: side og rektanglene (i PDF-punkter) som skal utheves. */
private class Match(val page: Int, val rects: List<RectF>)

/** Lenke på en side: rektangler i PDF-punkter og adressen. */
private class PdfLink(val rects: List<RectF>, val uri: Uri)

/** Info om en side når den er tegnet: størrelse i PDF-punkter og lenker. */
private class PageInfo(val widthPts: Int, val heightPts: Int, val links: List<PdfLink>)

private fun openPdf(context: Context, item: FileItem, password: String?): PdfDoc {
    val pfd = context.contentResolver.openFileDescriptor(item.uri, "r")
        ?: ParcelFileDescriptor.open(item.file, ParcelFileDescriptor.MODE_READ_ONLY)
    return try {
        val r = if (ADVANCED && password != null) openWithPassword(pfd, password) else PdfRenderer(pfd)
        PdfDoc(pfd, r)
    } catch (e: Exception) {
        runCatching { pfd.close() }
        throw e
    }
}

@RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
private fun openWithPassword(pfd: ParcelFileDescriptor, password: String) =
    PdfRenderer(pfd, LoadParams.Builder().setPassword(password).build())

@RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
private fun search(page: PdfRenderer.Page, index: Int, query: String): List<Match> =
    page.searchText(query).map { Match(index, it.bounds.toList()) }

@RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
private fun pageText(page: PdfRenderer.Page): String =
    page.textContents.joinToString("\n") { it.text }

@RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
private fun pageLinks(page: PdfRenderer.Page): List<PdfLink> =
    page.linkContents.map { PdfLink(it.bounds.toList(), it.uri) }

@Composable
internal fun PdfView(item: FileItem) {
    val context = LocalContext.current
    var password by remember(item.key) { mutableStateOf<String?>(null) }
    val holder = remember(item.key, password) { runCatching { openPdf(context, item, password) } }
    DisposableEffect(holder) { onDispose { holder.getOrNull()?.close() } }

    val doc = holder.getOrNull()
    if (doc == null) {
        val err = holder.exceptionOrNull()
        if (err is SecurityException && ADVANCED) {
            PasswordPrompt(wrong = password != null) { password = it }
        } else {
            PdfMessage(
                if (err is SecurityException) "PDF-en er passordbeskyttet. Det krever Android 15 eller nyere å åpne den her."
                else "Kan ikke åpne PDF-en (den kan være skadet).",
                item,
            )
        }
        return
    }
    // Husk side per fil (navn + størrelse), også for PDF-er åpnet fra andre apper
    PdfDocument(doc.renderer, memoryKey = "${item.name}|${item.size}")
}

@Composable
private fun PasswordPrompt(wrong: Boolean, onSubmit: (String) -> Unit) {
    var pw by remember { mutableStateOf("") }
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("PDF-en er passordbeskyttet", fontWeight = FontWeight.SemiBold)
        if (wrong) Text("Feil passord – prøv igjen.", color = androidx.compose.material3.MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = pw, onValueChange = { pw = it }, singleLine = true, label = { Text("Passord") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { if (pw.isNotEmpty()) onSubmit(pw) }),
        )
        Spacer(Modifier.height(12.dp))
        Button(onClick = { onSubmit(pw) }, enabled = pw.isNotEmpty()) { Text("Åpne") }
        Text("Passordet brukes bare til å åpne fila nå og lagres ikke.", fontSize = 12.sp, color = Color.Gray)
    }
}

@Composable
private fun PdfMessage(text: String, item: FileItem) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, color = Color.Gray)
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = { openWith(context, item) }) { Text("Åpne med annen app") }
    }
}

@Composable
private fun PdfDocument(renderer: PdfRenderer, memoryKey: String) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val mutex = remember { Mutex() }
    val prefs = remember { context.getSharedPreferences("pdf_pages", Context.MODE_PRIVATE) }
    val startPage = remember(memoryKey) {
        prefs.getInt(memoryKey, 0).coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = startPage)
    // Lagre side når du blar (bare hvilken side – fila endres ikke)
    LaunchedEffect(listState, memoryKey) {
        snapshotFlow { listState.firstVisibleItemIndex }.collect { prefs.edit().putInt(memoryKey, it).apply() }
    }
    var goTo by remember { mutableStateOf(false) }
    if (goTo) GoToPageDialog(renderer.pageCount, listState.firstVisibleItemIndex + 1, onDismiss = { goTo = false }) { p ->
        goTo = false
        scope.launch { listState.scrollToItem(p - 1) }
    }
    val pages = remember { mutableStateMapOf<Int, PageInfo>() }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }

    // Søk
    var searchOpen by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var matches by remember { mutableStateOf<List<Match>>(emptyList()) }
    var current by remember { mutableIntStateOf(-1) }
    var searching by remember { mutableStateOf(false) }
    var searched by remember { mutableIntStateOf(0) }
    var searchJob by remember { mutableStateOf<Job?>(null) }
    // Sidetekst
    var textPage by remember { mutableStateOf<Int?>(null) }

    fun goTo(i: Int) {
        if (matches.isEmpty()) return
        current = Math.floorMod(i, matches.size)
        scope.launch { listState.animateScrollToItem(matches[current].page) }
    }

    fun runSearch() {
        if (!ADVANCED || query.isBlank()) return
        searchJob?.cancel()
        matches = emptyList(); current = -1; searching = true; searched = 0
        val q = query.trim()
        searchJob = scope.launch {
            val found = ArrayList<Match>()
            for (i in 0 until renderer.pageCount) {
                val m = withContext(Dispatchers.IO) {
                    mutex.withLock { runCatching { renderer.openPage(i).use { search(it, i, q) } }.getOrDefault(emptyList()) }
                }
                found += m
                searched = i + 1
                if (found.isNotEmpty() && current < 0) { matches = found.toList(); goTo(0) }
            }
            matches = found
            searching = false
            if (found.isEmpty()) Toast.makeText(context, "Fant ikke «$q»", Toast.LENGTH_SHORT).show()
        }
    }

    Column(Modifier.fillMaxSize()) {
        if (ADVANCED) {
            if (searchOpen) {
                Row(Modifier.fillMaxWidth().background(CardColor).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        placeholder = { Text("Søk i PDF") },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                        modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                    )
                    Text(
                        when {
                            matches.isNotEmpty() -> "${current + 1}/${matches.size}"
                            searching -> "…"
                            else -> ""
                        },
                        fontSize = 12.sp, modifier = Modifier.padding(horizontal = 6.dp),
                    )
                    IconButton(onClick = { goTo(current - 1) }, enabled = matches.isNotEmpty()) {
                        Icon(Icons.Filled.KeyboardArrowUp, "Forrige treff")
                    }
                    IconButton(onClick = { goTo(current + 1) }, enabled = matches.isNotEmpty()) {
                        Icon(Icons.Filled.KeyboardArrowDown, "Neste treff")
                    }
                    IconButton(onClick = {
                        searchJob?.cancel(); searchOpen = false; matches = emptyList(); current = -1; searching = false
                    }) { Icon(Icons.Filled.Close, "Lukk søk") }
                }
                if (searching) LinearProgressIndicator(
                    progress = { searched / renderer.pageCount.toFloat().coerceAtLeast(1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Row(Modifier.fillMaxWidth().background(CardColor).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { searchOpen = true }) {
                        Icon(Icons.Filled.Search, null); Spacer(Modifier.padding(2.dp)); Text("Søk")
                    }
                    TextButton(onClick = { textPage = listState.firstVisibleItemIndex }) {
                        Icon(Icons.Filled.Description, null); Spacer(Modifier.padding(2.dp)); Text("Tekst på siden")
                    }
                }
            }
        }

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().clipToBounds().background(Color(0xFF2A2F35))) {
            val widthPx = constraints.maxWidth
            val heightPx = constraints.maxHeight
            val pagePadPx = with(density) { 4.dp.toPx() }

            /** Trykk: finn side og punkt i PDF-koordinater, og åpne lenke hvis det er en der. */
            fun onTap(pos: Offset) {
                if (!ADVANCED) return
                // Opphev zoom (graphicsLayer skalerer rundt midten og flytter sideveis)
                val cx = (pos.x - widthPx / 2f - offsetX) / scale + widthPx / 2f
                val cy = (pos.y - heightPx / 2f) / scale + heightPx / 2f
                val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { cy >= it.offset && cy < it.offset + it.size } ?: return
                val info = pages[item.index] ?: return
                val k = widthPx / info.widthPts.toFloat()
                val px = cx / k
                val py = (cy - item.offset - pagePadPx) / k
                val link = info.links.firstOrNull { l -> l.rects.any { it.contains(px, py) } } ?: return
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, link.uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }.onFailure { Toast.makeText(context, "Kan ikke åpne lenken", Toast.LENGTH_SHORT).show() }
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { onTap(it) },
                            onDoubleTap = { if (scale > 1f) { scale = 1f; offsetX = 0f } else scale = 2.5f },
                        )
                    }
                    .pointerInput(Unit) {
                        // Klyp for zoom. Når zoomet: én finger panorerer sideveis og blar opp/ned.
                        awaitEachGesture {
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
                items(renderer.pageCount) { i ->
                    PdfPage(
                        renderer, mutex, i, widthPx,
                        highlights = matches.filter { it.page == i },
                        currentMatch = matches.getOrNull(current)?.takeIf { it.page == i },
                        onInfo = { pages[i] = it },
                    )
                }
            }
            Text(
                "Side ${listState.firstVisibleItemIndex + 1} av ${renderer.pageCount}  ›",
                fontSize = 13.sp, color = Color.White,
                modifier = Modifier.align(Alignment.BottomCenter).padding(10.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0x99000000))
                    .clickable { goTo = true }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }

    textPage?.let { p ->
        if (ADVANCED) PageTextDialog(renderer, mutex, p) { textPage = null }
    }
}

/** Tegnet side: bildet og sidebredden i PDF-punkter (for å plassere uthevinger riktig). */
private class Rendered(val bitmap: Bitmap, val widthPts: Int)

@Composable
private fun PdfPage(
    renderer: PdfRenderer,
    mutex: Mutex,
    index: Int,
    widthPx: Int,
    highlights: List<Match>,
    currentMatch: Match?,
    onInfo: (PageInfo) -> Unit,
) {
    val page by produceState<Rendered?>(null, index, widthPx) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                mutex.withLock {
                    renderer.openPage(index).use { p ->
                        val links = if (ADVANCED) runCatching { pageLinks(p) }.getOrDefault(emptyList()) else emptyList()
                        val info = PageInfo(p.width, p.height, links)
                        withContext(Dispatchers.Main) { onInfo(info) }
                        val w = (widthPx * 1.5f).toInt().coerceAtMost(2400)
                        val h = (w.toFloat() * p.height / p.width).toInt()
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
                            it.eraseColor(android.graphics.Color.WHITE)
                            p.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        }
                        Rendered(bmp, p.width)
                    }
                }
            }.getOrNull()
        }
    }
    val r = page
    val ratio = r?.let { it.bitmap.width.toFloat() / it.bitmap.height } ?: 0.707f
    Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).aspectRatio(ratio).background(Color.White)) {
        if (r != null) {
            Image(r.bitmap.asImageBitmap(), "Side ${index + 1}", Modifier.fillMaxSize())
            if (highlights.isNotEmpty()) {
                Canvas(Modifier.fillMaxSize()) {
                    // Treffene er i PDF-punkter (1/72 tomme); skaler til skjermpiksler
                    val k = size.width / r.widthPts
                    for (m in highlights) {
                        val color = if (m === currentMatch) Color(0x88FF8A00) else Color(0x66FFEB3B)
                        for (rect in m.rects) {
                            drawRect(
                                color,
                                Offset(rect.left * k, rect.top * k),
                                Size((rect.right - rect.left) * k, (rect.bottom - rect.top) * k),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PageTextDialog(renderer: PdfRenderer, mutex: Mutex, page: Int, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val text by produceState<String?>(null, page) {
        value = withContext(Dispatchers.IO) {
            mutex.withLock {
                runCatching { renderer.openPage(page).use { if (ADVANCED) pageText(it) else "" } }.getOrDefault("")
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tekst på side ${page + 1}") },
        text = {
            val t = text
            when {
                t == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                t.isBlank() -> Text("Fant ingen tekst. Siden kan være et skannet bilde.", color = Color.Gray)
                else -> Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Text("Hold inne for å markere og kopiere deler av teksten.", fontSize = 12.sp, color = Color.Gray)
                    Spacer(Modifier.height(8.dp))
                    SelectionContainer { Text(t, fontSize = 14.sp) }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !text.isNullOrBlank(),
                onClick = {
                    val cm = context.getSystemService(ClipboardManager::class.java)
                    cm.setPrimaryClip(ClipData.newPlainText("PDF-tekst", text))
                    Toast.makeText(context, "Kopiert", Toast.LENGTH_SHORT).show()
                },
            ) { Text("Kopier alt") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Lukk") } },
    )
}

/** «Gå til side»: trykk på sidetelleren nederst. */
@Composable
private fun GoToPageDialog(pages: Int, current: Int, onDismiss: () -> Unit, onGo: (Int) -> Unit) {
    var text by remember { mutableStateOf(current.toString()) }
    val n = text.toIntOrNull()?.takeIf { it in 1..pages }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Gå til side") },
        text = {
            OutlinedTextField(
                value = text, onValueChange = { v -> text = v.filter { it.isDigit() }.take(6) },
                singleLine = true, label = { Text("Side (1–$pages)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { n?.let(onGo) }),
            )
        },
        confirmButton = { TextButton(enabled = n != null, onClick = { n?.let(onGo) }) { Text("Gå") } },
        dismissButton = {
            Row {
                TextButton(onClick = { onGo(1) }) { Text("Første") }
                TextButton(onClick = { onGo(pages) }) { Text("Siste") }
            }
        },
    )
}
