package no.kilemann.mediavault.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import org.json.JSONObject
import java.io.File

/**
 * Filer som åpnes fra andre apper («Åpne med Media Vault»).
 * Media Vault får bare midlertidig lesetilgang til fila. Typer som må leses som fil (Word, Excel, arkiv …)
 * kopieres til appens egen private cache-mappe; den tømmes neste gang en fil åpnes. Originalen endres aldri.
 */
object ExternalOpen {

    /** Typer som leses rett fra den andre appen uten kopi. */
    private val direct = setOf(FileKind.PDF, FileKind.IMAGE, FileKind.VIDEO, FileKind.AUDIO)

    /** Trygt filnavn for kopien (ingen mapper, ingen rare tegn). */
    fun safeName(name: String): String {
        val cleaned = name.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("""[\u0000-\u001f:*?"<>|]"""), "_").trim().trimStart('.')
        return cleaned.ifEmpty { "fil" }.take(120)
    }

    private fun cacheDir(context: Context) = File(context.cacheDir, "open")

    fun prepare(context: Context, uri: Uri, typeHint: String?): FileItem {
        val resolver = context.contentResolver
        var name: String? = null
        var size = -1L
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }?.let { name = c.getString(it) }
                    c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !c.isNull(it) }?.let { size = c.getLong(it) }
                }
            }
        }
        val fileName = safeName(name ?: uri.lastPathSegment ?: "fil")
        val mime = typeHint?.takeIf { it != "*/*" && it.isNotBlank() }
            ?: resolver.getType(uri)
            ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(FileTypes.ext(fileName))
            ?: "application/octet-stream"
        val kind = FileTypes.kind(fileName, mime)

        if (kind in direct) {
            return FileItem(
                key = "ext:$uri", uri = uri, path = "", name = fileName, dir = "",
                dateMs = System.currentTimeMillis(), size = size, mime = mime, kind = kind,
                category = FileTypes.category(kind, fileName),
            )
        }
        // Kopi i appens private cache (ikke dine filer). Forrige kopi ryddes først.
        val dir = cacheDir(context)
        dir.listFiles()?.forEach { it.delete() }
        dir.mkdirs()
        val copy = File(dir, fileName)
        resolver.openInputStream(uri)?.use { input -> copy.outputStream().use { input.copyTo(it) } }
            ?: error("Fikk ikke lese fila")
        return FileItem(
            key = "ext:$uri", uri = Uri.fromFile(copy), path = copy.path, name = fileName, dir = "",
            dateMs = System.currentTimeMillis(), size = if (size >= 0) size else copy.length(),
            mime = mime, kind = kind, category = FileTypes.category(kind, fileName),
        )
    }
}

/** Google Docs/Sheets/Slides-snarveier (.gdoc, .gsheet …) er små JSON-filer med lenke til dokumentet i Drive. */
object GoogleShortcut {
    fun url(json: String): String? = runCatching {
        val o = JSONObject(json)
        o.optString("url").takeIf { it.startsWith("http") }
            ?: o.optString("doc_id").takeIf { it.isNotBlank() }?.let { "https://drive.google.com/open?id=$it" }
    }.getOrNull()

    fun label(name: String): String = when (FileTypes.ext(name)) {
        "gdoc" -> "Google Dokumenter"
        "gsheet" -> "Google Regneark"
        "gslides" -> "Google Presentasjoner"
        "gdraw" -> "Google Tegninger"
        "gform" -> "Google Skjemaer"
        else -> "Google-dokument"
    }
}
