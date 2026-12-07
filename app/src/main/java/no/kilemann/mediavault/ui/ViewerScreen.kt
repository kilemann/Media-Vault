package no.kilemann.mediavault.ui

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import coil.request.ImageRequest
import no.kilemann.mediavault.data.CameraInfoReader
import no.kilemann.mediavault.data.MediaItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.text.font.FontWeight

@Composable
fun ViewerScreen(
    items: List<MediaItem>,
    startIndex: Int,
    onClose: () -> Unit,
    onDelete: (MediaItem) -> Unit,
    /** Fra Rydd: vis «Merk for sletting» i stedet for Slett. */
    isMarked: ((MediaItem) -> Boolean)? = null,
    onToggleMark: ((MediaItem) -> Unit)? = null,
) {
    if (items.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val context = LocalContext.current
    val pager = rememberPagerState(initialPage = startIndex.coerceIn(0, items.lastIndex)) { items.size }
    var overlay by remember { mutableStateOf(true) }
    var info by remember { mutableStateOf<MediaItem?>(null) }

    Box(
        Modifier.fillMaxSize().background(Color.Black)
            // Blokkerer trykk mot galleriet som ligger under visningen.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        HorizontalPager(
            state = pager,
            key = { i -> items.getOrNull(i)?.key ?: i },
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val item = items[page]
            if (item.isVideo) {
                VideoPage(item, active = pager.settledPage == page, onTap = { overlay = !overlay })
            } else {
                ZoomableImage(item, onTap = { overlay = !overlay })
            }
        }

        val current = items.getOrNull(pager.currentPage)
        if (overlay && current != null) {
            Row(
                Modifier.fillMaxWidth().background(Color(0x88000000)).statusBarsPadding().padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Tilbake", tint = Color.White)
                }
                Column(Modifier.weight(1f)) {
                    Text(current.name, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${formatDate(current.dateMs)} · ${current.source.label}",
                        color = Color.LightGray, fontSize = 11.sp, maxLines = 1,
                    )
                }
                IconButton(onClick = { info = current }) { Icon(Icons.Filled.Info, "Detaljer", tint = Color.White) }
                IconButton(onClick = { shareItem(context, current) }) {
                    Icon(Icons.Filled.Share, "Del", tint = Color.White)
                }
                if (onToggleMark != null && isMarked != null) {
                    val marked = isMarked(current)
                    TextButton(onClick = { onToggleMark(current) }) {
                        Icon(
                            if (marked) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                            null, tint = if (marked) Gold else Color.White,
                        )
                        Text(if (marked) " Merket" else " Merk", color = if (marked) Gold else Color.White)
                    }
                } else {
                    IconButton(onClick = { onDelete(current) }) {
                        Icon(Icons.Filled.Delete, "Slett", tint = Color.White)
                    }
                }
            }
        }
    }

    info?.let { m ->
        AlertDialog(
            onDismissRequest = { info = null },
            title = { Text(m.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Mappe: ${m.dir.ifEmpty { "/" }}")
                    Text("Kilde: ${m.source.label}" + if (m.hidden) " (skjult mappe)" else "")
                    Text("Dato: ${formatDate(m.dateMs)}")
                    Text("Størrelse: ${formatSize(m.size)}")
                    if (m.width > 0) Text("Oppløsning: ${m.width} × ${m.height}")
                    if (m.durationMs > 0) Text("Lengde: ${formatDuration(m.durationMs)}")
                    Text("Type: ${m.mime}")
                    val cam by produceState<List<Pair<String, String>>?>(null, m.key) {
                        value = withContext(Dispatchers.IO) {
                            CameraInfoReader.read(context, m)?.let { CameraInfoReader.lines(it) } ?: emptyList()
                        }
                    }
                    if (!m.isVideo) {
                        cam?.takeIf { it.isNotEmpty() }?.let { lines ->
                            Text("Kamera", fontWeight = FontWeight.SemiBold, color = Gold, modifier = Modifier.padding(top = 8.dp))
                            lines.forEach { (k, v) -> Text("$k: $v") }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { info = null }) { Text("Lukk") } },
        )
    }
}

/**
 * Bilde med klype-zoom og dobbelttrykk. Når bildet ikke er zoomet og det bare er én finger,
 * slipper vi bevegelsen videre slik at pageren kan bla til neste bilde.
 */
@Composable
internal fun ZoomableImage(item: MediaItem, onTap: () -> Unit) {
    val context = LocalContext.current
    var scale by remember(item.key) { mutableFloatStateOf(1f) }
    var offset by remember(item.key) { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }

    fun clamp(o: Offset, s: Float): Offset {
        val maxX = box.width * (s - 1f) / 2f
        val maxY = box.height * (s - 1f) / 2f
        return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
    }

    Box(
        Modifier.fillMaxSize()
            .onSizeChanged { box = it }
            .pointerInput(item.key) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { tap ->
                        if (scale > 1f) {
                            scale = 1f; offset = Offset.Zero
                        } else {
                            scale = 2.5f
                            val center = Offset(box.width / 2f, box.height / 2f)
                            offset = clamp((center - tap) * 1.5f, scale)
                        }
                    },
                )
            }
            .pointerInput(item.key) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val fingers = event.changes.count { it.pressed }
                        if (fingers > 1 || scale > 1f) {
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            scale = (scale * zoom).coerceIn(1f, 8f)
                            offset = if (scale <= 1f) Offset.Zero else clamp(offset + pan, scale)
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(item.file ?: item.uri)
                .size(2560)
                .build(),
            contentDescription = item.name,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale; scaleY = scale
                translationX = offset.x; translationY = offset.y
            },
        )
    }
}

/** Video: viser miniatyr til du trykker spill – spilleren lages bare for den aktive siden. */
@Composable
internal fun VideoPage(item: MediaItem, active: Boolean, onTap: () -> Unit) {
    var playing by remember(item.key) { mutableStateOf(false) }
    LaunchedEffect(active) { if (!active) playing = false }

    if (playing) {
        VideoPlayer(item.uri)
    } else {
        Box(Modifier.fillMaxSize().clickable(onClick = onTap)) {
            AsyncImage(
                model = item.thumbModel,
                contentDescription = item.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            IconButton(onClick = { playing = true }, modifier = Modifier.align(Alignment.Center).size(96.dp)) {
                Icon(Icons.Filled.PlayCircle, "Spill av", Modifier.size(80.dp), tint = Color.White)
            }
        }
    }
}

@Composable
private fun VideoPlayer(uri: Uri) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val player = remember(uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(androidx.media3.common.MediaItem.fromUri(uri))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player, lifecycleOwner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) player.pause() }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(obs)
            player.release()
        }
    }
    AndroidView(
        factory = { PlayerView(it).apply { this.player = player } },
        modifier = Modifier.fillMaxSize(),
    )
}
