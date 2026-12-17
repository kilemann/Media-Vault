package no.kilemann.mediavault.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.media.MediaMetadataRetriever
import android.os.storage.StorageManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import no.kilemann.mediavault.data.ArchiveReader
import no.kilemann.mediavault.data.CameraInfoReader
import no.kilemann.mediavault.data.FileItem
import no.kilemann.mediavault.data.FileKind
import no.kilemann.mediavault.data.FileTypes
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes
import java.util.Locale

private val NB = Locale.forLanguageTag("nb-NO")

fun kindLabel(k: FileKind): String = when (k) {
    FileKind.IMAGE -> "Bilde"
    FileKind.VIDEO -> "Video"
    FileKind.GOOGLE -> "Google-snarvei (innholdet ligger i Drive)"
    FileKind.PDF -> "PDF-dokument"
    FileKind.AUDIO -> "Lyd"
    FileKind.TEXT -> "Tekst / kode"
    FileKind.DOCX -> "Word-dokument"
    FileKind.XLSX -> "Excel-regneark"
    FileKind.PPTX -> "PowerPoint-presentasjon"
    FileKind.ODF -> "OpenDocument"
    FileKind.ZIP -> "ZIP-arkiv"
    FileKind.TAR -> "TAR-arkiv"
    FileKind.TGZ -> "TAR.GZ-arkiv"
    FileKind.SEVENZ -> "7z-arkiv"
    FileKind.RAR -> "RAR-arkiv"
    FileKind.APK -> "Android-app (APK)"
    FileKind.OTHER -> "Annen fil"
}

private fun bytesExact(b: Long) = "%,d byte".format(NB, b)

/** Hvilket lagringsvolum fila ligger på («Intern lagring», «SD-kort» …). */
private fun volumeLabel(context: Context, path: String): String? = runCatching {
    context.getSystemService(StorageManager::class.java).storageVolumes
        .firstOrNull { v -> v.directory?.let { path.startsWith(it.path + "/") } == true }
        ?.getDescription(context)
}.getOrNull()

/** Detaljer som krever at fila leses (gjøres i bakgrunnen, bare lesing). */
private fun extraDetails(context: Context, f: FileItem): List<Pair<String, String>> = buildList {
    val file = File(f.path)
    runCatching {
        val attrs = Files.readAttributes(file.toPath(), BasicFileAttributes::class.java)
        add("Opprettet" to formatDate(attrs.creationTime().toMillis()))
        add("Sist åpnet" to formatDate(attrs.lastAccessTime().toMillis()))
    }
    when (f.kind) {
        FileKind.IMAGE -> {
            runCatching {
                val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(f.uri)?.use { BitmapFactory.decodeStream(it, null, o) }
                if (o.outWidth > 0) add("Oppløsning" to "${o.outWidth} × ${o.outHeight} (%.1f MP)".format(NB, o.outWidth * o.outHeight / 1e6))
            }
            CameraInfoReader.read(context, f.toMediaItemForInfo())?.let { addAll(CameraInfoReader.lines(it)) }
        }
        FileKind.VIDEO, FileKind.AUDIO -> runCatching {
            MediaMetadataRetriever().apply { setDataSource(context, f.uri) }.use { r ->
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let { add("Lengde" to formatDuration(it)) }
                if (f.kind == FileKind.VIDEO) {
                    val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    if (w != null && h != null) add("Oppløsning" to "$w × $h")
                }
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()?.let {
                    add("Bitrate" to "${it / 1000} kbit/s")
                }
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.let { add("Artist" to it) }
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.let { add("Album" to it) }
                r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.let { add("Tittel" to it) }
            }
        }
        FileKind.PDF -> runCatching {
            context.contentResolver.openFileDescriptor(f.uri, "r")?.use { pfd ->
                PdfRenderer(pfd).use { add("Sider" to it.pageCount.toString()) }
            }
        }.onFailure { add("Sider" to "ukjent (kan være passordbeskyttet)") }
        FileKind.ZIP, FileKind.TAR, FileKind.TGZ, FileKind.SEVENZ -> runCatching {
            val e = ArchiveReader.list(file, f.kind)
            add("Innhold" to "${e.count { !it.isDir }} filer, ${formatSize(e.sumOf { it.size.coerceAtLeast(0) })} utpakket")
        }
        else -> Unit
    }
}

/** For å gjenbruke EXIF-leseren, som tar et galleri-element. */
private fun FileItem.toMediaItemForInfo() = toMediaItem()

@Composable
fun FileInfoDialog(items: List<FileItem>, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (items.size == 1) "Filinfo" else "${items.size} filer") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                if (items.size == 1) SingleInfo(context, items[0]) else MultiInfo(items)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Lukk") } },
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(label, fontSize = 13.sp, color = Color.Gray, modifier = Modifier.width(104.dp))
        Text(value, fontSize = 13.sp)
    }
}

@Composable
private fun SingleInfo(context: Context, f: FileItem) {
    val extra by produceState<List<Pair<String, String>>?>(null, f.key) {
        value = withContext(Dispatchers.IO) { runCatching { extraDetails(context, f) }.getOrDefault(emptyList()) }
    }
    SelectionContainer {
        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
            Text(f.name, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 6.dp))
            InfoRow("Type", kindLabel(f.kind))
            InfoRow("MIME-type", f.mime)
            InfoRow("Endelse", FileTypes.ext(f.name).ifEmpty { "–" }.let { if (it == "–") it else ".$it" })
            InfoRow("Kategori", f.category.label)
            InfoRow("Størrelse", "${formatSize(f.size)} (${bytesExact(f.size)})")
            InfoRow("Endret", formatDate(f.dateMs))
            volumeLabel(context, f.path)?.let { InfoRow("Lagret på", it) }
            InfoRow("Mappe", f.dir.ifEmpty { "/" })
            InfoRow("Full sti", f.path)
            InfoRow(
                "Sletting",
                if (f.uri.scheme == "content") "Til papirkurven (kan angres i 30 dager)"
                else "Permanent – Android kjenner ikke fila, så den har ingen papirkurv",
            )
            if (f.name.startsWith(".")) InfoRow("Skjult", "Ja (navnet starter med punktum)")
            val e = extra
            if (e == null) LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
            else e.forEach { (k, v) -> InfoRow(k, v) }
        }
    }
}

@Composable
private fun MultiInfo(items: List<FileItem>) {
    Column {
        InfoRow("Antall", "%,d".format(NB, items.size))
        InfoRow("Totalt", "${formatSize(items.sumOf { it.size })} (${bytesExact(items.sumOf { it.size })})")
        InfoRow("Mapper", items.map { it.dir }.distinct().size.toString())
        items.minByOrNull { it.dateMs }?.let { InfoRow("Eldste", formatDate(it.dateMs)) }
        items.maxByOrNull { it.dateMs }?.let { InfoRow("Nyeste", formatDate(it.dateMs)) }
        Text("Typer", fontWeight = FontWeight.SemiBold, color = Gold, modifier = Modifier.padding(top = 8.dp))
        items.groupBy { it.kind }.entries.sortedByDescending { it.value.size }.forEach { (k, l) ->
            InfoRow(kindLabel(k), "${l.size} · ${formatSize(l.sumOf { it.size })}")
        }
        val permanent = items.count { it.uri.scheme != "content" }
        if (permanent > 0) Text(
            "$permanent av filene har ingen papirkurv og slettes permanent hvis du sletter dem.",
            fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(top = 8.dp),
        )
    }
}

// ---------- Filinfo for nettverksmappe ----------

@Composable
fun RemoteInfoDialog(
    vm: no.kilemann.mediavault.data.MediaViewModel,
    share: no.kilemann.mediavault.data.NetShare,
    entries: List<no.kilemann.mediavault.data.RemoteEntry>,
    onDismiss: () -> Unit,
) {
    val info by produceState<Result<List<no.kilemann.mediavault.data.RemoteInfo>>?>(null, entries) {
        value = withContext(Dispatchers.IO) {
            runCatching { no.kilemann.mediavault.data.SmbInfo.info(share, vm.shareStore.password(share.id), entries) }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (entries.size == 1) (if (entries[0].isDir) "Mappeinfo" else "Filinfo") + " (nettverk)"
                else "${entries.size} elementer (nettverk)",
            )
        },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
                val r = info
                when {
                    r == null -> {
                        Text("Leser fra ${share.label} …", fontSize = 13.sp, color = Color.Gray)
                        LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 8.dp))
                    }
                    r.isFailure -> Text(
                        "Feil: ${no.kilemann.mediavault.data.SmbClientHelper.friendlyError(r.exceptionOrNull()!!)}",
                        color = androidx.compose.material3.MaterialTheme.colorScheme.error,
                    )
                    else -> SelectionContainer { RemoteInfoContent(share, r.getOrThrow()) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Lukk") } },
    )
}

@Composable
private fun RemoteInfoContent(share: no.kilemann.mediavault.data.NetShare, list: List<no.kilemann.mediavault.data.RemoteInfo>) {
    Column {
        if (list.size == 1) {
            val i = list[0]
            val e = i.entry
            Text(e.name, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 6.dp))
            InfoRow("Type", if (e.isDir) "Mappe" else kindLabel(FileTypes.kind(e.name, "")))
            if (!e.isDir) InfoRow("Endelse", FileTypes.ext(e.name).let { if (it.isEmpty()) "–" else ".$it" })
            InfoRow("Størrelse", "${formatSize(i.bytes)} (${bytesExact(i.bytes)})")
            if (e.isDir) InfoRow("Innhold", "%,d filer i %,d undermapper".format(NB, i.files, i.folders))
            InfoRow("Endret", formatDate(i.modifiedMs))
            i.createdMs?.let { InfoRow("Opprettet", formatDate(it)) }
            i.accessedMs?.let { InfoRow("Sist åpnet", formatDate(it)) }
            InfoRow("Maskin", share.name.ifBlank { share.host })
            InfoRow("Full sti", share.label + "\\" + e.path)
            InfoRow("Egenskaper", i.attributes.ifEmpty { listOf("Ingen") }.joinToString(", "))
            if (e.isDir && i.kinds.isNotEmpty()) KindsBlock(i.kinds)
        } else {
            val files = list.sumOf { it.files }
            val bytes = list.sumOf { it.bytes }
            InfoRow("Valgt", "${list.count { it.entry.isDir }} mapper, ${list.count { !it.entry.isDir }} filer")
            InfoRow("Filer totalt", "%,d".format(NB, files))
            InfoRow("Størrelse", "${formatSize(bytes)} (${bytesExact(bytes)})")
            list.minByOrNull { it.modifiedMs }?.let { InfoRow("Eldste", formatDate(it.modifiedMs)) }
            list.maxByOrNull { it.modifiedMs }?.let { InfoRow("Nyeste", formatDate(it.modifiedMs)) }
            InfoRow("Maskin", share.label)
            val kinds = HashMap<FileKind, Int>()
            list.forEach { r -> r.kinds.forEach { (k, n) -> kinds.merge(k, n, Int::plus) } }
            if (kinds.isNotEmpty()) KindsBlock(kinds)
        }
    }
}

@Composable
private fun KindsBlock(kinds: Map<FileKind, Int>) {
    Text("Typer", fontWeight = FontWeight.SemiBold, color = Gold, modifier = Modifier.padding(top = 8.dp))
    kinds.entries.sortedByDescending { it.value }.forEach { (k, n) -> InfoRow(kindLabel(k), "%,d".format(NB, n)) }
}
