package no.kilemann.mediavault.data

import android.os.Environment
import android.os.StatFs
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** En linje i en oversikt: navn, antall og størrelse. */
data class StatRow(val label: String, val count: Int, val bytes: Long)

data class Stats(
    val images: Int,
    val imageBytes: Long,
    val videos: Int,
    val videoBytes: Long,
    val videoMs: Long,
    val files: Int,
    val fileBytes: Long,
    val filesKnown: Boolean,
    val hidden: Int,
    val storageTotal: Long,
    val storageFree: Long,
    val imageFormats: List<StatRow>,
    val videoFormats: List<StatRow>,
    val fileFormats: List<StatRow>,
    val fileCategories: List<StatRow>,
    val sources: List<StatRow>,
    val years: List<StatRow>,
    val weekdays: IntArray,   // man..søn
    val hours: IntArray,      // 0..23
    val oldest: MediaItem?,
    val newest: MediaItem?,
    val busiestDay: Pair<LocalDate, Int>?,
    val largestMedia: MediaItem?,
    val longestVideo: MediaItem?,
    val largestFile: FileItem?,
    val commonResolution: Pair<String, Int>?,
    val maxMegapixels: Double,
    val avgImageBytes: Long,
)

object StatsCalculator {

    private fun ext(name: String) = name.substringAfterLast('.', "?").uppercase().ifEmpty { "?" }

    private fun rows(items: List<Pair<String, Long>>): List<StatRow> =
        items.groupBy({ it.first }, { it.second })
            .map { (k, v) -> StatRow(k, v.size, v.sum()) }
            .sortedByDescending { it.count }

    fun compute(media: List<MediaItem>, files: List<FileItem>, filesKnown: Boolean): Stats {
        val zone = ZoneId.systemDefault()
        val imgs = media.filter { !it.isVideo }
        val vids = media.filter { it.isVideo }
        // Bilder/video i Download ligger også i fil-lista; tell dem bare som media.
        val other = files.filter { it.kind != FileKind.IMAGE && it.kind != FileKind.VIDEO }

        val weekdays = IntArray(7)
        val hours = IntArray(24)
        val perDay = HashMap<LocalDate, Int>()
        val perYear = HashMap<Int, MutableList<Long>>()
        for (m in media) {
            if (m.dateMs <= 0) continue
            val dt = Instant.ofEpochMilli(m.dateMs).atZone(zone)
            weekdays[dt.dayOfWeek.value - DayOfWeek.MONDAY.value]++
            hours[dt.hour]++
            perDay.merge(dt.toLocalDate(), 1, Int::plus)
            perYear.getOrPut(dt.year) { mutableListOf() }.add(m.size)
        }

        val res = imgs.filter { it.width > 0 && it.height > 0 }
        val common = res.groupingBy {
            val a = maxOf(it.width, it.height); val b = minOf(it.width, it.height); "$a × $b"
        }.eachCount().maxByOrNull { it.value }?.toPair()
        val maxMp = res.maxOfOrNull { it.width.toLong() * it.height } ?: 0L

        val stat = runCatching { StatFs(Environment.getExternalStorageDirectory().path) }.getOrNull()
        val dated = media.filter { it.dateMs > 0 }

        return Stats(
            images = imgs.size,
            imageBytes = imgs.sumOf { it.size },
            videos = vids.size,
            videoBytes = vids.sumOf { it.size },
            videoMs = vids.sumOf { it.durationMs },
            files = other.size,
            fileBytes = other.sumOf { it.size },
            filesKnown = filesKnown,
            hidden = media.count { it.hidden },
            storageTotal = stat?.totalBytes ?: 0L,
            storageFree = stat?.availableBytes ?: 0L,
            imageFormats = rows(imgs.map { ext(it.name) to it.size }),
            videoFormats = rows(vids.map { ext(it.name) to it.size }),
            fileFormats = rows(other.map { ext(it.name) to it.size }),
            fileCategories = rows(other.map { it.category.label to it.size }),
            sources = rows(media.map { it.source.label to it.size }),
            years = perYear.entries.sortedBy { it.key }.map { StatRow(it.key.toString(), it.value.size, it.value.sum()) },
            weekdays = weekdays,
            hours = hours,
            oldest = dated.minByOrNull { it.dateMs },
            newest = dated.maxByOrNull { it.dateMs },
            busiestDay = perDay.maxByOrNull { it.value }?.toPair(),
            largestMedia = media.maxByOrNull { it.size },
            longestVideo = vids.maxByOrNull { it.durationMs }?.takeIf { it.durationMs > 0 },
            largestFile = other.maxByOrNull { it.size },
            commonResolution = common,
            maxMegapixels = maxMp / 1_000_000.0,
            avgImageBytes = if (imgs.isEmpty()) 0 else imgs.sumOf { it.size } / imgs.size,
        )
    }
}
