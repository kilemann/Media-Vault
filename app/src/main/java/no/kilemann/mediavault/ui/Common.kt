package no.kilemann.mediavault.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import no.kilemann.mediavault.data.MediaItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val Gold = Color(0xFFF2B544)
val Sky = Color(0xFF6FB3E0)

@Composable
fun MediaVaultTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Gold,
            onPrimary = Color(0xFF1B1300),
            secondary = Sky,
            background = Color(0xFF101418),
            surface = Color(0xFF101418),
            surfaceVariant = Color(0xFF1F262E),
        ),
        content = content,
    )
}

// ---------- Formatering ----------

fun formatSize(bytes: Long): String = when {
    bytes >= 1L shl 30 -> "%.1f GB".format(Locale.forLanguageTag("nb-NO"), bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> "%.1f MB".format(Locale.forLanguageTag("nb-NO"), bytes / (1L shl 20).toDouble())
    bytes >= 1L shl 10 -> "${bytes / 1024} kB"
    else -> "$bytes B"
}

fun formatDuration(ms: Long): String {
    val s = ms / 1000
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s / 60) % 60, s % 60)
    else "%d:%02d".format(s / 60, s % 60)
}

fun formatDate(ms: Long): String =
    SimpleDateFormat("d. MMM yyyy HH:mm", Locale.forLanguageTag("nb-NO")).format(Date(ms))

// ---------- Miniatyr ----------

/**
 * Én rute i rutenettet. [selected] = null betyr ikke i valgmodus.
 */
@Composable
fun MediaThumb(item: MediaItem, modifier: Modifier = Modifier, selected: Boolean? = null) {
    Box(modifier.aspectRatio(1f).padding(1.dp)) {
        AsyncImage(
            model = item.thumbModel,
            contentDescription = item.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().background(Color(0xFF1F262E)),
        )
        if (item.isVideo) {
            Row(
                Modifier.align(Alignment.BottomEnd).padding(3.dp)
                    .background(Color(0x99000000), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.PlayArrow, null, Modifier.size(12.dp), tint = Color.White)
                if (item.durationMs > 0) Text(formatDuration(item.durationMs), fontSize = 10.sp, color = Color.White)
            }
        }
        if (item.hidden) {
            Icon(
                Icons.Filled.VisibilityOff, "Skjult mappe",
                Modifier.align(Alignment.TopStart).padding(3.dp).size(14.dp)
                    .background(Color(0x99000000), RoundedCornerShape(3.dp)),
                tint = Color.White,
            )
        }
        if (selected != null) {
            if (selected) Box(Modifier.fillMaxSize().background(Color(0x55F2B544)))
            Icon(
                if (selected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                null,
                Modifier.align(Alignment.TopEnd).padding(4.dp).size(22.dp),
                tint = if (selected) Gold else Color.White,
            )
        }
    }
}

// ---------- Deling ----------

private fun shareUri(context: Context, item: MediaItem): Uri =
    item.file?.let { FileProvider.getUriForFile(context, context.packageName + ".files", it) } ?: item.uri

fun shareItem(context: Context, item: MediaItem) = shareItems(context, listOf(item))

/** Deler ett eller flere elementer. Flere går som ACTION_SEND_MULTIPLE med lesetilgang til alle. */
fun shareItems(context: Context, items: List<MediaItem>) {
    if (items.isEmpty()) return
    val uris = items.map { shareUri(context, it) }
    val type = when {
        items.all { !it.isVideo } -> if (items.size == 1) items[0].mime else "image/*"
        items.all { it.isVideo } -> if (items.size == 1) items[0].mime else "video/*"
        else -> "*/*"
    }
    val send = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    }
    send.type = type
    // ClipData sørger for at mottaker-appen får lesetilgang til alle URI-ene, ikke bare den første.
    val clip = ClipData.newRawUri(null, uris[0])
    uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
    send.clipData = clip
    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
}

// ---------- Filer (dokumenter, lyd, arkiver …) ----------

fun fileUri(context: Context, f: no.kilemann.mediavault.data.FileItem): Uri =
    FileProvider.getUriForFile(context, context.packageName + ".files", f.file)

fun shareFiles(context: Context, items: List<no.kilemann.mediavault.data.FileItem>) {
    if (items.isEmpty()) return
    val uris = items.map { fileUri(context, it) }
    val send = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
    else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    send.type = if (items.size == 1) items[0].mime else "*/*"
    val clip = ClipData.newRawUri(null, uris[0])
    uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
    send.clipData = clip
    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
}

/** Reserveløsning: åpne i en annen app. */
fun openWith(context: Context, f: no.kilemann.mediavault.data.FileItem) {
    val view = Intent(Intent.ACTION_VIEW)
        .setDataAndType(fileUri(context, f), f.mime)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        context.startActivity(Intent.createChooser(view, "Åpne med"))
    } catch (_: Exception) {
        android.widget.Toast.makeText(context, "Ingen app kan åpne denne filen", android.widget.Toast.LENGTH_SHORT).show()
    }
}
