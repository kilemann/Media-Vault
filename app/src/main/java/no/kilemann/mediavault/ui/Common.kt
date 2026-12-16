package no.kilemann.mediavault.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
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

// ---------- Skins ----------

enum class Skin(val label: String) {
    DARK("Mørk"), LIGHT("Lys"), OLED("OLED-svart"), AURORA("Nordlys"), RAINBOW("Regnbue")
}

val RainbowColors = listOf(
    Color(0xFFFF4F6D), Color(0xFFFF8A3D), Color(0xFFFFC947), Color(0xFF5BD66B),
    Color(0xFF2EC5E8), Color(0xFF6A6CFF), Color(0xFFC84BD9),
)

@Immutable
data class SkinStyle(
    val skin: Skin,
    val scheme: ColorScheme,
    val accent: Color,
    val accent2: Color,
    val card: Color,
    val bar: Color,
    val light: Boolean = false,
    val rainbow: List<Color>? = null,
)

private fun dark(bg: Color, card: Color, bar: Color, accent: Color, accent2: Color, onAccent: Color) = darkColorScheme(
    primary = accent, onPrimary = onAccent, secondary = accent2,
    background = bg, surface = bg, surfaceVariant = card,
    surfaceContainer = bar, surfaceContainerLow = bar, surfaceContainerHigh = card, surfaceContainerHighest = card,
)

fun skinStyle(skin: Skin): SkinStyle = when (skin) {
    Skin.DARK -> SkinStyle(
        skin, dark(Color(0xFF101418), Color(0xFF1F262E), Color(0xFF161C22), Color(0xFFF2B544), Color(0xFF6FB3E0), Color(0xFF1B1300)),
        Color(0xFFF2B544), Color(0xFF6FB3E0), Color(0xFF1F262E), Color(0xFF161C22),
    )
    Skin.LIGHT -> SkinStyle(
        skin,
        lightColorScheme(
            primary = Color(0xFFB06F00), onPrimary = Color.White, secondary = Color(0xFF1F6FB2),
            background = Color(0xFFF6F7F9), surface = Color(0xFFF6F7F9), surfaceVariant = Color(0xFFE3E7ED),
            surfaceContainer = Color.White, surfaceContainerLow = Color.White,
            surfaceContainerHigh = Color(0xFFE3E7ED), surfaceContainerHighest = Color(0xFFE3E7ED),
        ),
        Color(0xFFB06F00), Color(0xFF1F6FB2), Color(0xFFE3E7ED), Color.White, light = true,
    )
    Skin.OLED -> SkinStyle(
        skin, dark(Color.Black, Color(0xFF121212), Color.Black, Color(0xFFF2B544), Color(0xFF6FB3E0), Color(0xFF1B1300)),
        Color(0xFFF2B544), Color(0xFF6FB3E0), Color(0xFF121212), Color.Black,
    )
    Skin.AURORA -> SkinStyle(
        skin, dark(Color(0xFF0B1426), Color(0xFF15233D), Color(0xFF0F1B31), Color(0xFF5CF2B5), Color(0xFFB57CFF), Color(0xFF00261A)),
        Color(0xFF5CF2B5), Color(0xFFB57CFF), Color(0xFF15233D), Color(0xFF0F1B31),
    )
    Skin.RAINBOW -> SkinStyle(
        skin, dark(Color(0xFF14101E), Color(0xFF241C33), Color(0xFF1B1528), Color(0xFFFF4F9A), Color(0xFF2EC5E8), Color.White),
        Color(0xFFFF4F9A), Color(0xFF2EC5E8), Color(0xFF241C33), Color(0xFF1B1528), rainbow = RainbowColors,
    )
}

val LocalSkin = staticCompositionLocalOf { skinStyle(Skin.DARK) }

/** Hovedaksent (gull i Mørk). Følger valgt skin. */
val Gold: Color @Composable @ReadOnlyComposable get() = LocalSkin.current.accent
/** Andre aksent (himmelblå i Mørk). */
val Sky: Color @Composable @ReadOnlyComposable get() = LocalSkin.current.accent2
val CardColor: Color @Composable @ReadOnlyComposable get() = LocalSkin.current.card
val BarColor: Color @Composable @ReadOnlyComposable get() = LocalSkin.current.bar

/** Regnbuefarge nr. [i] i Regnbue-skin, ellers [fallback]. */
@Composable
@ReadOnlyComposable
fun rainbowOr(i: Int, fallback: Color): Color =
    LocalSkin.current.rainbow?.let { it[Math.floorMod(i, it.size)] } ?: fallback

/** Regnbue-gradient bak topp- og bunnlinja i Regnbue-skin (statisk – ingen animasjon som bruker batteri). */
@Composable
fun Modifier.skinBar(): Modifier =
    LocalSkin.current.rainbow?.let { c -> this.background(Brush.horizontalGradient(c.map { it.copy(alpha = 0.55f) })) } ?: this

@Composable
fun skinBarColor(): Color = if (LocalSkin.current.rainbow != null) Color.Transparent else BarColor

@Composable
fun MediaVaultTheme(skin: Skin = Skin.DARK, content: @Composable () -> Unit) {
    val style = skinStyle(skin)
    CompositionLocalProvider(LocalSkin provides style) {
        MaterialTheme(colorScheme = style.scheme, content = content)
    }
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
fun MediaThumb(
    item: MediaItem,
    modifier: Modifier = Modifier,
    selected: Boolean? = null,
    /** Hvis satt: trykk på sirkelen i hjørnet merker/avmerker (resten av ruta kan da åpne bildet). */
    onToggle: (() -> Unit)? = null,
) {
    Box(modifier.aspectRatio(1f).padding(1.dp)) {
        AsyncImage(
            model = item.thumbModel,
            contentDescription = item.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().background(CardColor),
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
            if (selected) Box(Modifier.fillMaxSize().background(Gold.copy(alpha = 0.33f)))
            Box(
                Modifier.align(Alignment.TopEnd).size(44.dp)
                    .then(if (onToggle != null) Modifier.clickable(onClick = onToggle) else Modifier),
                contentAlignment = Alignment.TopEnd,
            ) {
                Icon(
                    if (selected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                    if (selected) "Merket" else "Merk",
                    Modifier.padding(4.dp).size(22.dp)
                        .background(Color(0x55000000), androidx.compose.foundation.shape.CircleShape),
                    tint = if (selected) Gold else Color.White,
                )
            }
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
    // Filer åpnet fra andre apper deles videre med samme adresse; egne filer via FileProvider som før
    if (f.key.startsWith("ext:") && f.uri.scheme == "content") f.uri
    else FileProvider.getUriForFile(context, context.packageName + ".files", f.file)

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
