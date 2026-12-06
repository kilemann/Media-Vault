package no.kilemann.mediavault.data

import android.content.Context
import android.media.MediaScannerConnection
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import org.apache.commons.compress.archivers.sevenz.SevenZFile
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

data class ArchiveEntryInfo(val name: String, val size: Long, val isDir: Boolean)

/** Lister og pakker ut ZIP, TAR, TAR.GZ og 7z. RAR støttes ikke (lukket format). */
object ArchiveReader {

    fun canRead(kind: FileKind) = kind in setOf(FileKind.ZIP, FileKind.TAR, FileKind.TGZ, FileKind.SEVENZ)

    /** Kaller [block] for hver oppføring; returner false for å stoppe. */
    private fun forEachEntry(
        file: File,
        kind: FileKind,
        block: (name: String, size: Long, isDir: Boolean, data: InputStream) -> Boolean,
    ) {
        when (kind) {
            FileKind.ZIP -> ZipInputStream(BufferedInputStream(FileInputStream(file))).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    if (!block(e.name, e.size, e.isDirectory, z)) break
                }
            }
            FileKind.TAR, FileKind.TGZ -> {
                val raw: InputStream = BufferedInputStream(FileInputStream(file))
                val src = if (kind == FileKind.TGZ) GZIPInputStream(raw) else raw
                TarArchiveInputStream(src).use { t ->
                    while (true) {
                        val e = t.nextEntry ?: break
                        if (!block(e.name, e.size, e.isDirectory, t)) break
                    }
                }
            }
            FileKind.SEVENZ -> SevenZFile.builder().setFile(file).get().use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    val data = if (e.isDirectory || !e.hasStream()) InputStream.nullInputStream() else z.getInputStream(e)
                    if (!block(e.name, e.size, e.isDirectory, data)) break
                }
            }
            else -> throw IllegalArgumentException("Formatet kan ikke åpnes i appen")
        }
    }

    fun list(file: File, kind: FileKind, limit: Int = 5000): List<ArchiveEntryInfo> {
        val out = ArrayList<ArchiveEntryInfo>()
        forEachEntry(file, kind) { name, size, isDir, _ ->
            out += ArchiveEntryInfo(name, size, isDir)
            out.size < limit
        }
        return out
    }

    /**
     * Pakker ut til en ny mappe ved siden av arkivet («navn» eller «navn (2)» …).
     * Beskytter mot «zip slip» (stier som prøver å skrive utenfor mappa).
     */
    suspend fun extract(context: Context, file: File, kind: FileKind, onProgress: (Int) -> Unit): File {
        val job = currentCoroutineContext()[Job]
        val base = file.name.removeSuffix(".tar.gz").substringBeforeLast('.')
        var target = File(file.parentFile, base)
        var n = 2
        while (target.exists()) target = File(file.parentFile, "$base ($n)").also { n++ }
        target.mkdirs()
        val root = target.canonicalPath + File.separator
        val written = ArrayList<String>()
        forEachEntry(file, kind) { name, _, isDir, data ->
            if (job?.isActive == false) return@forEachEntry false
            val out = File(target, name).canonicalFile
            if (!out.path.startsWith(root)) return@forEachEntry true // hopp over farlig sti (zip slip)
            if (isDir) {
                out.mkdirs()
            } else {
                out.parentFile?.mkdirs()
                out.outputStream().use { data.copyTo(it) }
                written += out.path
                onProgress(written.size)
            }
            true
        }
        if (written.isNotEmpty()) MediaScannerConnection.scanFile(context, written.toTypedArray(), null, null)
        return target
    }
}
