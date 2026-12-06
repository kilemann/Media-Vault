package no.kilemann.mediavault.data

import android.net.Uri
import java.io.File

/** Hvor et bilde/video kommer fra. Rekkefølgen her er visningsrekkefølgen i «Kilder». */
enum class Source(val label: String) {
    CAMERA("Kamera"),
    SCREENSHOTS("Skjermbilder"),
    SCREEN_RECORDINGS("Skjermopptak"),
    WHATSAPP("WhatsApp"),
    MESSENGER("Messenger"),
    SNAPCHAT("Snapchat"),
    INSTAGRAM("Instagram"),
    FACEBOOK("Facebook"),
    TELEGRAM("Telegram"),
    SIGNAL("Signal"),
    DOWNLOADS("Nedlastinger"),
    OTHER("Andre"),
}

/**
 * Ett bilde eller én video.
 * - Fra MediaStore: [uri] er content://, [file] er null.
 * - Fra skjult mappe (.nomedia): [file] er satt og [hidden] er true.
 */
data class MediaItem(
    val key: String,
    val uri: Uri,
    val file: File?,
    val name: String,
    val dir: String,
    val dateMs: Long,
    val size: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val mime: String,
    val isVideo: Boolean,
    val source: Source,
    val hidden: Boolean,
    /** Full filsti (fra MediaStore `_data`), brukes av mappevisningen. */
    val path: String? = null,
) {
    /** Modell til Coil: systemets thumbnail-cache for MediaStore, fil direkte for skjulte. */
    val thumbModel: Any get() = file ?: Thumb(uri)
}

/** Egen modelltype slik at Coil bruker [ThumbFetcher] (ContentResolver.loadThumbnail). */
data class Thumb(val uri: Uri)

object SourceClassifier {
    fun classify(relativeDir: String, name: String, owner: String?): Source {
        val d = relativeDir.lowercase()
        val n = name.lowercase()
        val o = owner?.lowercase().orEmpty()
        return when {
            "screenshots" in d || n.startsWith("screenshot") -> Source.SCREENSHOTS
            "screen recordings" in d || "screenrecord" in d ||
                n.startsWith("screen_recording") || n.startsWith("screenrecord") -> Source.SCREEN_RECORDINGS
            "whatsapp" in d || o.startsWith("com.whatsapp") -> Source.WHATSAPP
            "messenger" in d || o == "com.facebook.orca" -> Source.MESSENGER
            "snapchat" in d || o == "com.snapchat.android" -> Source.SNAPCHAT
            "instagram" in d || o == "com.instagram.android" -> Source.INSTAGRAM
            "telegram" in d || o == "org.telegram.messenger" -> Source.TELEGRAM
            "signal" in d || o == "org.thoughtcrime.securesms" -> Source.SIGNAL
            "facebook" in d || o == "com.facebook.katana" -> Source.FACEBOOK
            d.startsWith("dcim/camera") || d.startsWith("dcim/") ||
                o == "com.google.android.googlecamera" -> Source.CAMERA
            d.startsWith("download") -> Source.DOWNLOADS
            else -> Source.OTHER
        }
    }
}
