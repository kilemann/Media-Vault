package no.kilemann.mediavault.data

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import java.io.File
import java.util.EnumSet

/**
 * Åpne en fil rett fra nettverksmappa: den hentes til appens EGEN private cache (cache/netview) og vises derfra.
 * Fila på maskinen åpnes bare for lesing. Forrige midlertidige kopi ryddes bort før ny hentes.
 */
object SmbPreview {

    fun dir(context: Context) = File(context.cacheDir, "netview")

    suspend fun fetch(
        context: Context,
        s: NetShare,
        password: String,
        entry: RemoteEntry,
        onProgress: (done: Long, total: Long) -> Unit,
    ): FileItem {
        val job = currentCoroutineContext()[Job]
        val dir = dir(context)
        dir.listFiles()?.forEach { it.delete() }
        dir.mkdirs()
        val target = File(dir, ExternalOpen.safeName(entry.name))
        var ok = false
        try {
            SmbClientHelper.withShare(s, password) { share ->
                share.openFile(
                    entry.path, EnumSet.of(AccessMask.GENERIC_READ), null,
                    SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OPEN, null,
                ).use { rf ->
                    rf.inputStream.use { inp ->
                        target.outputStream().use { out ->
                            val buf = ByteArray(256 * 1024)
                            var done = 0L
                            while (true) {
                                if (job?.isActive == false) throw kotlinx.coroutines.CancellationException()
                                val n = inp.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                done += n
                                onProgress(done, entry.size)
                            }
                        }
                    }
                }
            }
            ok = true
        } finally {
            if (!ok) target.delete()
        }
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(FileTypes.ext(entry.name)) ?: "application/octet-stream"
        val kind = FileTypes.kind(entry.name, mime)
        return FileItem(
            key = "net:${s.id}:${entry.path}", uri = Uri.fromFile(target), path = target.path,
            name = entry.name, dir = "", dateMs = entry.modifiedMs, size = target.length(),
            mime = mime, kind = kind, category = FileTypes.category(kind, entry.name),
        )
    }
}
