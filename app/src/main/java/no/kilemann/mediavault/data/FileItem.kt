package no.kilemann.mediavault.data

import android.net.Uri
import java.io.File

enum class FileCategory(val label: String) {
    IMAGES("Bilder"), VIDEOS("Video"), DOCUMENTS("Dokumenter"), AUDIO("Lyd"), ARCHIVES("Arkiver"), APK("APK"), OTHER("Annet")
}

/** Hvilken visning inne i appen filen får. */
enum class FileKind { IMAGE, VIDEO, GOOGLE, PDF, AUDIO, TEXT, DOCX, XLSX, PPTX, ODF, ZIP, TAR, TGZ, SEVENZ, RAR, APK, OTHER }

data class FileItem(
    val key: String,
    val uri: Uri,
    val path: String,
    val name: String,
    val dir: String,
    val dateMs: Long,
    val size: Long,
    val mime: String,
    val kind: FileKind,
    val category: FileCategory,
) {
    val file: File get() = File(path)

    /** Ligger i Download-mappa (på hvilket som helst lagringsvolum). */
    val inDownloads: Boolean get() = dir.startsWith("Download/", ignoreCase = true) || dir.startsWith("Downloads/", ignoreCase = true)

    /** For å gjenbruke bildevisning og videospiller fra galleriet. */
    fun toMediaItem() = MediaItem(
        key = key, uri = uri, file = null, name = name, dir = dir, dateMs = dateMs, size = size,
        width = 0, height = 0, durationMs = 0, mime = mime, isVideo = kind == FileKind.VIDEO,
        source = Source.DOWNLOADS, hidden = false,
    )
}

/** Bilde/video fra galleriet som fil, så mappevisningen kan åpne og slette den som andre filer. */
fun MediaItem.toFileItem(fullPath: String): FileItem {
    val kind = FileTypes.kind(name, mime)
    return FileItem(
        key = key, uri = uri, path = fullPath, name = name, dir = dir, dateMs = dateMs, size = size,
        mime = mime, kind = kind, category = FileTypes.category(kind, name),
    )
}

object FileTypes {
    private val audioExt = setOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav", "amr", "wma", "mid", "midi", "3ga")
    private val textExt = setOf(
        "txt", "md", "csv", "tsv", "json", "xml", "log", "ini", "cfg", "conf", "yaml", "yml", "toml",
        "kt", "kts", "java", "py", "js", "ts", "html", "htm", "css", "sh", "bat", "ps1", "srt", "vtt",
        "sql", "gradle", "properties", "c", "cpp", "h", "hpp", "cs", "scl", "awl", "st", "gpx", "kml", "nfo",
    )
    private val docExt = setOf("doc", "xls", "ppt", "rtf", "epub", "odt", "ods", "odp", "pages", "numbers", "key")
    private val archiveExt = setOf("zip", "jar", "tar", "tgz", "gz", "bz2", "xz", "7z", "rar", "zst")

    private val googleExt = setOf("gdoc", "gsheet", "gslides", "gdraw", "gform", "gmap", "gsite")

    fun ext(name: String) = name.substringAfterLast('.', "").lowercase()

    fun kind(name: String, mime: String): FileKind {
        val e = ext(name)
        val n = name.lowercase()
        return when {
            e in googleExt || mime.startsWith("application/vnd.google-apps") -> FileKind.GOOGLE
            mime.startsWith("image/") -> FileKind.IMAGE
            mime.startsWith("video/") -> FileKind.VIDEO
            e == "pdf" || mime == "application/pdf" -> FileKind.PDF
            e == "apk" || mime == "application/vnd.android.package-archive" -> FileKind.APK
            mime.startsWith("audio/") || e in audioExt -> FileKind.AUDIO
            e == "docx" -> FileKind.DOCX
            e == "xlsx" -> FileKind.XLSX
            e == "pptx" -> FileKind.PPTX
            e == "odt" || e == "ods" || e == "odp" -> FileKind.ODF
            e == "zip" || e == "jar" -> FileKind.ZIP
            n.endsWith(".tar.gz") || e == "tgz" -> FileKind.TGZ
            e == "tar" -> FileKind.TAR
            e == "7z" -> FileKind.SEVENZ
            e == "rar" -> FileKind.RAR
            mime.startsWith("text/") || e in textExt -> FileKind.TEXT
            else -> FileKind.OTHER
        }
    }

    fun category(kind: FileKind, name: String): FileCategory = when (kind) {
        FileKind.IMAGE -> FileCategory.IMAGES
        FileKind.VIDEO -> FileCategory.VIDEOS
        FileKind.GOOGLE, FileKind.PDF, FileKind.TEXT, FileKind.DOCX, FileKind.XLSX, FileKind.PPTX, FileKind.ODF -> FileCategory.DOCUMENTS
        FileKind.AUDIO -> FileCategory.AUDIO
        FileKind.ZIP, FileKind.TAR, FileKind.TGZ, FileKind.SEVENZ, FileKind.RAR -> FileCategory.ARCHIVES
        FileKind.APK -> FileCategory.APK
        FileKind.OTHER -> when (ext(name)) {
            in docExt -> FileCategory.DOCUMENTS
            in archiveExt -> FileCategory.ARCHIVES
            else -> FileCategory.OTHER
        }
    }
}
