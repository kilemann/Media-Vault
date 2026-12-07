package no.kilemann.mediavault.data

import android.content.Context
import android.media.ExifInterface
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.Locale

/** Kamerainfo fra EXIF i et bilde. Alt er valgfritt – mange bilder (skjermbilder, apper) har lite eller ingenting. */
data class CameraInfo(
    val make: String?,
    val model: String?,
    val lens: String?,
    val fNumber: Double?,
    val exposureSec: Double?,
    val iso: Int?,
    val focalMm: Double?,
    val focal35: Int?,
    val flash: Boolean?,
) {
    val hasAny get() = model != null || fNumber != null || exposureSec != null || iso != null || focalMm != null

    /** «Google Pixel 10» – uten å gjenta produsenten hvis modellnavnet allerede har den. */
    val camera: String?
        get() {
            val m = model?.trim().orEmpty()
            val mk = make?.trim().orEmpty()
            return when {
                m.isEmpty() && mk.isEmpty() -> null
                m.isEmpty() -> mk
                mk.isEmpty() || m.lowercase().startsWith(mk.lowercase()) -> m
                else -> "$mk $m"
            }
        }
}

object CameraInfoReader {

    private val NB = Locale.forLanguageTag("nb-NO")

    /** Leser EXIF. Bare lesing – fila endres ikke. Video og filer uten EXIF gir null. */
    fun read(context: Context, item: MediaItem): CameraInfo? {
        if (item.isVideo) return null
        return runCatching {
            val stream = item.file?.inputStream() ?: context.contentResolver.openInputStream(item.uri) ?: return null
            stream.use { s ->
                val e = ExifInterface(s)
                fun str(tag: String) = e.getAttribute(tag)?.trim()?.takeIf { it.isNotEmpty() }
                fun dbl(tag: String) = e.getAttributeDouble(tag, -1.0).takeIf { it > 0 }
                fun int(tag: String) = e.getAttributeInt(tag, -1).takeIf { it > 0 }
                CameraInfo(
                    make = str(ExifInterface.TAG_MAKE),
                    model = str(ExifInterface.TAG_MODEL),
                    // Androids egen ExifInterface har ikke konstanter for disse; EXIF-navnene brukes direkte
                    lens = str("LensModel"),
                    fNumber = dbl(ExifInterface.TAG_F_NUMBER),
                    exposureSec = dbl(ExifInterface.TAG_EXPOSURE_TIME),
                    iso = int("PhotographicSensitivity") ?: int(ExifInterface.TAG_ISO_SPEED_RATINGS),
                    focalMm = dbl(ExifInterface.TAG_FOCAL_LENGTH),
                    focal35 = int(ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM),
                    flash = e.getAttributeInt(ExifInterface.TAG_FLASH, -1).takeIf { it >= 0 }?.let { it and 1 == 1 },
                )
            }
        }.getOrNull()?.takeIf { it.hasAny }
    }

    fun exposureText(sec: Double): String =
        if (sec >= 1.0) "%.1f s".format(NB, sec) else "1/${Math.round(1.0 / sec)} s"

    /** Linjer til detaljvisningen. */
    fun lines(c: CameraInfo): List<Pair<String, String>> = buildList {
        c.camera?.let { add("Kamera" to it) }
        c.lens?.let { add("Objektiv" to it) }
        c.fNumber?.let { add("Blender" to "f/%.1f".format(NB, it)) }
        c.exposureSec?.let { add("Lukkertid" to exposureText(it)) }
        c.iso?.let { add("ISO" to it.toString()) }
        c.focalMm?.let { f ->
            add("Brennvidde" to "%.1f mm".format(NB, f) + (c.focal35?.let { " ($it mm i 35 mm-format)" } ?: ""))
        }
        c.flash?.let { add("Blits" to if (it) "Ja" else "Nei") }
    }
}

/** Sammendrag av kamerainfo for mange bilder (Nerd-fanen). */
data class CameraStats(
    val scanned: Int,
    val withExif: Int,
    val cameras: List<StatRow>,
    val lenses: List<StatRow>,
    val iso: List<StatRow>,
    val apertures: List<StatRow>,
    val focal: List<StatRow>,
    val flashUsed: Int,
)

object CameraStatsCalculator {

    private fun rows(values: List<String>, order: List<String>? = null): List<StatRow> {
        val counts = values.groupingBy { it }.eachCount()
        val list = counts.map { (k, v) -> StatRow(k, v, 0) }
        return if (order != null) list.sortedBy { order.indexOf(it.label).let { i -> if (i < 0) Int.MAX_VALUE else i } }
        else list.sortedByDescending { it.count }
    }

    private val isoOrder = listOf("≤ 100", "101–400", "401–1600", "1601–6400", "> 6400")
    private fun isoBucket(iso: Int) = when {
        iso <= 100 -> isoOrder[0]
        iso <= 400 -> isoOrder[1]
        iso <= 1600 -> isoOrder[2]
        iso <= 6400 -> isoOrder[3]
        else -> isoOrder[4]
    }

    private val focalOrder = listOf("< 20 mm", "20–35 mm", "36–70 mm", "71–135 mm", "> 135 mm")
    private fun focalBucket(mm: Int) = when {
        mm < 20 -> focalOrder[0]
        mm <= 35 -> focalOrder[1]
        mm <= 70 -> focalOrder[2]
        mm <= 135 -> focalOrder[3]
        else -> focalOrder[4]
    }

    /** Leser EXIF for alle [items]. Kjøres bare når du trykker på knappen i Nerd-fanen. */
    suspend fun scan(context: Context, items: List<MediaItem>, onProgress: (Int, Int) -> Unit): CameraStats {
        val infos = ArrayList<CameraInfo>()
        items.forEachIndexed { i, m ->
            currentCoroutineContext().ensureActive()
            CameraInfoReader.read(context, m)?.let { infos += it }
            onProgress(i + 1, items.size)
        }
        return CameraStats(
            scanned = items.size,
            withExif = infos.size,
            cameras = rows(infos.mapNotNull { it.camera }),
            lenses = rows(infos.mapNotNull { it.lens }).take(10),
            iso = rows(infos.mapNotNull { it.iso?.let(::isoBucket) }, isoOrder),
            apertures = rows(infos.mapNotNull { f -> f.fNumber?.let { "f/%.1f".format(Locale.forLanguageTag("nb-NO"), it) } }).take(10),
            focal = rows(infos.mapNotNull { it.focal35?.let(::focalBucket) }, focalOrder),
            flashUsed = infos.count { it.flash == true },
        )
    }
}
