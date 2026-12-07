package no.kilemann.mediavault.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import no.kilemann.mediavault.data.CameraScan
import no.kilemann.mediavault.data.MediaViewModel
import no.kilemann.mediavault.data.StatRow
import no.kilemann.mediavault.data.Stats
import no.kilemann.mediavault.data.StatsCalculator
import java.time.format.DateTimeFormatter
import java.util.Locale

private val NB = Locale.forLanguageTag("nb-NO")
private fun n(v: Int) = "%,d".format(NB, v)
private fun hours(ms: Long): String {
    val m = ms / 60000
    return if (m >= 60) "${m / 60} t ${m % 60} min" else "$m min"
}

@Composable
fun StatsScreen(vm: MediaViewModel) {
    val media by vm.allItems.collectAsStateWithLifecycle()
    val files by vm.allFiles.collectAsStateWithLifecycle()
    val access by vm.access.collectAsStateWithLifecycle()
    LaunchedEffect(access.allFiles) { if (access.allFiles) vm.loadFilesIfNeeded() }

    // Regnes bare ut mens fanen vises, og på nytt når innholdet endres.
    val stats by produceState<Stats?>(null, media, files, access.allFiles) {
        value = withContext(Dispatchers.Default) { StatsCalculator.compute(media, files, access.allFiles) }
    }
    val s = stats ?: return Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }

    // Ett kort i bredden på telefon, flere kolonner på nettbrett.
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Adaptive(360.dp),
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        verticalItemSpacing = 12.dp,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = 12.dp),
    ) {
        item { Overview(s) }
        if (s.storageTotal > 0) item { Storage(s) }
        item { Records(s) }
        item { CameraCard(vm) }
        item { RowsCard("Bildeformater", s.imageFormats) }
        if (s.videoFormats.isNotEmpty()) item { RowsCard("Videoformater", s.videoFormats) }
        if (s.filesKnown && s.fileCategories.isNotEmpty()) item { RowsCard("Filer per kategori", s.fileCategories) }
        if (s.filesKnown && s.fileFormats.isNotEmpty()) item { RowsCard("Filformater (topp 25)", s.fileFormats.take(25)) }
        item { RowsCard("Kilder", s.sources) }
        if (s.years.isNotEmpty()) item { RowsCard("Bilder og video per år", s.years, sortByCount = false) }
        item { BarsCard("Ukedag", listOf("Man", "Tir", "Ons", "Tor", "Fre", "Lør", "Søn"), s.weekdays) }
        item { BarsCard("Klokkeslett", (0..23).map { if (it % 3 == 0) "%02d".format(it) else "" }, s.hours) }
    }
}

@Composable
private fun StatCard(title: String, content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontWeight = FontWeight.Bold, color = Gold)
            content()
        }
    }
}

@Composable
private fun Big(value: String, label: String, sub: String?, modifier: Modifier) {
    Column(modifier) {
        Text(value, fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
        Text(label, fontSize = 12.sp)
        if (sub != null) Text(sub, fontSize = 11.sp, color = Color.Gray)
    }
}

@Composable
private fun Overview(s: Stats) = StatCard("Oversikt") {
    Row {
        Big(n(s.images), "bilder", formatSize(s.imageBytes), Modifier.weight(1f))
        Big(n(s.videos), "videoer", formatSize(s.videoBytes), Modifier.weight(1f))
        Big(
            if (s.filesKnown) n(s.files) else "–", "filer",
            if (s.filesKnown) formatSize(s.fileBytes) else "krever alle filer", Modifier.weight(1f),
        )
    }
    Text(
        "Totalt ${formatSize(s.imageBytes + s.videoBytes + s.fileBytes)} · video totalt ${hours(s.videoMs)}" +
            if (s.hidden > 0) " · ${n(s.hidden)} fra skjulte mapper" else "",
        fontSize = 12.sp, color = Color.Gray,
    )
}

@Composable
private fun Storage(s: Stats) = StatCard("Lagring") {
    val used = s.storageTotal - s.storageFree
    val media = s.imageBytes + s.videoBytes
    val files = s.fileBytes
    val t = s.storageTotal.toFloat()
    Row(Modifier.fillMaxWidth().height(16.dp).background(Color.Gray.copy(alpha = 0.2f), RoundedCornerShape(4.dp))) {
        Box(Modifier.fillMaxHeight().weight((media / t).coerceAtLeast(0.001f)).background(Gold))
        Box(Modifier.fillMaxHeight().weight((files / t).coerceAtLeast(0.001f)).background(Sky))
        Box(Modifier.fillMaxHeight().weight(((used - media - files) / t).coerceAtLeast(0.001f)).background(Color.Gray.copy(alpha = 0.6f)))
        Box(Modifier.fillMaxHeight().weight((s.storageFree / t).coerceAtLeast(0.001f)))
    }
    Legend(Gold, "Bilder og video", media)
    Legend(Sky, "Filer", files)
    Legend(Color.Gray.copy(alpha = 0.6f), "Apper, system og annet", (used - media - files).coerceAtLeast(0))
    Legend(Color.Gray.copy(alpha = 0.2f), "Ledig", s.storageFree)
    Text("Totalt ${formatSize(s.storageTotal)}", fontSize = 12.sp, color = Color.Gray)
}

@Composable
private fun Legend(color: Color, label: String, bytes: Long) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(10.dp).height(10.dp).background(color, RoundedCornerShape(2.dp)))
        Text(label, fontSize = 13.sp, modifier = Modifier.weight(1f).padding(start = 8.dp))
        Text(formatSize(bytes), fontSize = 13.sp, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun Records(s: Stats) = StatCard("Rekorder") {
    val day = DateTimeFormatter.ofPattern("d. MMMM yyyy", NB)
    @Composable
    fun Rec(label: String, value: String) {
        Row {
            Text(label, fontSize = 13.sp, color = Color.Gray, modifier = Modifier.width(130.dp))
            Text(value, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
    s.oldest?.let { Rec("Eldste", "${formatDate(it.dateMs)} · ${it.name}") }
    s.newest?.let { Rec("Nyeste", formatDate(it.dateMs)) }
    s.busiestDay?.let { (d, c) -> Rec("Travleste dag", "${d.format(day)} · ${n(c)} stk") }
    s.largestMedia?.let { Rec("Største bilde/video", "${formatSize(it.size)} · ${it.name}") }
    s.longestVideo?.let { Rec("Lengste video", "${formatDuration(it.durationMs)} · ${it.name}") }
    s.largestFile?.let { Rec("Største fil", "${formatSize(it.size)} · ${it.name}") }
    s.commonResolution?.let { (r, c) -> Rec("Vanligste oppløsning", "$r (${n(c)} bilder)") }
    if (s.maxMegapixels > 0) Rec("Høyeste oppløsning", "%.1f MP".format(NB, s.maxMegapixels))
    if (s.avgImageBytes > 0) Rec("Snitt per bilde", formatSize(s.avgImageBytes))
}

@Composable
private fun RowsCard(
    title: String,
    rows: List<StatRow>,
    sortByCount: Boolean = true,
    showBytes: Boolean = true,
) = StatCard(title) {
    if (rows.isEmpty()) {
        Text("Ingen", color = Color.Gray, fontSize = 13.sp)
        return@StatCard
    }
    val max = rows.maxOf { it.count }.coerceAtLeast(1)
    val list = if (sortByCount) rows.sortedByDescending { it.count } else rows
    list.forEachIndexed { idx, r ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(r.label, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(96.dp))
            Box(Modifier.weight(1f).height(10.dp)) {
                Box(
                    Modifier.fillMaxHeight().fillMaxWidth(r.count / max.toFloat())
                        .background(rainbowOr(idx, Gold).copy(alpha = 0.8f), RoundedCornerShape(3.dp)),
                )
            }
            Text(
                if (showBytes) "${n(r.count)} · ${formatSize(r.bytes)}" else n(r.count),
                fontSize = 12.sp, fontFamily = FontFamily.Monospace,
                modifier = Modifier.width(if (showBytes) 132.dp else 64.dp).padding(start = 8.dp),
            )
        }
    }
}

@Composable
private fun BarsCard(title: String, labels: List<String>, values: IntArray) = StatCard(title) {
    val max = (values.maxOrNull() ?: 0).coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().height(90.dp), verticalAlignment = Alignment.Bottom) {
        values.forEachIndexed { idx, v ->
            Box(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 1.dp), contentAlignment = Alignment.BottomCenter) {
                Box(
                    Modifier.fillMaxWidth().fillMaxHeight((v / max.toFloat()).coerceAtLeast(0.01f))
                        .background(rainbowOr(idx, Sky), RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)),
                )
            }
        }
    }
    Row(Modifier.fillMaxWidth()) {
        labels.forEach { l -> Text(l, fontSize = 10.sp, color = Color.Gray, modifier = Modifier.weight(1f)) }
    }
    val best = values.indices.maxByOrNull { values[it] }
    if (best != null && values[best] > 0) Text(
        "Flest: ${labels[best].ifEmpty { "%02d".format(best) }}${if (labels.size == 24) ":00" else ""} (${n(values[best])})",
        fontSize = 12.sp, color = Color.Gray,
    )
}

@Composable
private fun CameraCard(vm: MediaViewModel) {
    val scan by vm.cameraScan.collectAsStateWithLifecycle()
    when (val c = scan) {
        is CameraScan.Idle -> StatCard("Kamerainfo") {
            Text(
                "Leser kamera, objektiv, ISO, blender og brennvidde fra bildene (EXIF). " +
                    "Kan ta et minutt med mange bilder, og kjøres bare når du trykker.",
                fontSize = 13.sp, color = Color.Gray,
            )
            Button(onClick = vm::startCameraScan) { Text("Les kamerainfo") }
        }
        is CameraScan.Running -> StatCard("Kamerainfo") {
            LinearProgressIndicator(
                progress = { if (c.total == 0) 0f else c.done / c.total.toFloat() },
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Leser ${n(c.done)} av ${n(c.total)} bilder", fontSize = 13.sp)
            OutlinedButton(onClick = vm::cancelCameraScan) { Text("Avbryt") }
        }
        is CameraScan.Done -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val st = c.stats
            StatCard("Kamerainfo") {
                Text(
                    "${n(st.withExif)} av ${n(st.scanned)} bilder har kamerainfo" +
                        if (st.flashUsed > 0) " · blits brukt på ${n(st.flashUsed)}" else "",
                    fontSize = 13.sp,
                )
                OutlinedButton(onClick = vm::startCameraScan) { Text("Les på nytt") }
            }
            if (st.cameras.isNotEmpty()) RowsCard("Kameraer", st.cameras, showBytes = false)
            if (st.lenses.isNotEmpty()) RowsCard("Objektiver (topp 10)", st.lenses, showBytes = false)
            if (st.focal.isNotEmpty()) RowsCard("Brennvidde (35 mm-format)", st.focal, sortByCount = false, showBytes = false)
            if (st.apertures.isNotEmpty()) RowsCard("Blender (topp 10)", st.apertures, showBytes = false)
            if (st.iso.isNotEmpty()) RowsCard("ISO", st.iso, sortByCount = false, showBytes = false)
        }
    }
}
