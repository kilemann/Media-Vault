package no.kilemann.mediavault.data

import android.os.Environment
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.protocol.commons.EnumWithValue
import com.hierynomus.smbj.share.DiskShare
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import java.io.File
import java.util.EnumSet

/** Fil eller mappe på nettverksmappa. [path] er full sti på delingen. */
data class RemoteEntry(val path: String, val name: String, val isDir: Boolean, val size: Long, val modifiedMs: Long)

class DownloadResult(
    val copied: Int,
    val targetDir: File,
    val renamed: List<Pair<String, String>>,
    val failed: List<Pair<String, String>>,
    val cancelled: Boolean,
    val writtenPaths: List<String>,
)

/**
 * Kopiering fra nettverksmappe til telefonen. Filene på maskinen bare leses.
 * På telefonen lages det bare NYE filer og mapper under Download/Media Vault – ingenting overskrives.
 */
object SmbDownload {

    /** Målmappe på telefonen. */
    fun targetRoot(): File = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Media Vault",
    )

    private fun isDir(attrs: Long) = EnumWithValue.EnumUtils.isSet(attrs, FileAttributes.FILE_ATTRIBUTE_DIRECTORY)
    private fun isHidden(attrs: Long) = EnumWithValue.EnumUtils.isSet(attrs, FileAttributes.FILE_ATTRIBUTE_HIDDEN)

    private fun list(share: DiskShare, dir: String): List<RemoteEntry> =
        share.list(dir)
            .filter { it.fileName != "." && it.fileName != ".." && !isHidden(it.fileAttributes) }
            .map {
                RemoteEntry(
                    path = RemoteNames.join(dir, it.fileName),
                    name = it.fileName,
                    isDir = isDir(it.fileAttributes),
                    size = it.endOfFile,
                    modifiedMs = it.lastWriteTime.toEpochMillis(),
                )
            }

    /** Innholdet i [dir]: mapper først, så filer (bare lesing). */
    fun listEntries(s: NetShare, password: String, dir: String): List<RemoteEntry> =
        SmbClientHelper.withShare(s, password) { share ->
            list(share, dir).sortedWith(compareByDescending<RemoteEntry> { it.isDir }.thenBy { it.name.lowercase() })
        }

    /**
     * Kopierer [entries] (filer og hele mapper) til [targetRoot]. Mapper kopieres med undermapper.
     * Avbrytes eller feiler en fil, slettes bare den uferdige kopien appen selv laget.
     */
    suspend fun download(
        s: NetShare,
        password: String,
        entries: List<RemoteEntry>,
        onProgress: (index: Int, count: Int, name: String, done: Long, total: Long) -> Unit,
    ): DownloadResult {
        val job = currentCoroutineContext()[Job]
        val root = targetRoot()
        val renamed = ArrayList<Pair<String, String>>()
        val failed = ArrayList<Pair<String, String>>()
        val written = ArrayList<String>()
        var copied = 0
        var cancelled = false

        SmbClientHelper.withShare(s, password) { share ->
            // 1) Finn alle filer, med lokal undermappe. Toppmapper får ledig navn på telefonen.
            class Job2(val remote: RemoteEntry, val localDir: File)
            val jobs = ArrayList<Job2>()
            root.mkdirs()
            fun collect(dir: RemoteEntry, local: File) {
                for (e in list(share, dir.path)) {
                    if (e.isDir) collect(e, File(local, e.name)) else jobs += Job2(e, local)
                }
            }
            for (e in entries) {
                if (e.isDir) {
                    val name = RemoteNames.freeName(e.name, isDir = true) { File(root, it).exists() }
                    if (name != e.name) renamed += e.name to name
                    collect(e, File(root, name))
                } else jobs += Job2(e, root)
            }
            val total = jobs.sumOf { it.remote.size }
            var done = 0L

            // 2) Kopier fil for fil
            for ((i, j) in jobs.withIndex()) {
                if (job?.isActive == false) { cancelled = true; break }
                onProgress(i, jobs.size, j.remote.name, done, total)
                j.localDir.mkdirs()
                val name = RemoteNames.freeName(j.remote.name) { File(j.localDir, it).exists() }
                if (name != j.remote.name && j.localDir == root) renamed += j.remote.name to name
                val target = File(j.localDir, name)
                var created = false
                try {
                    share.openFile(
                        j.remote.path, EnumSet.of(AccessMask.GENERIC_READ), null,
                        SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_OPEN, null,
                    ).use { rf ->
                        rf.inputStream.use { inp ->
                            // Lager fila bare hvis navnet er ledig – dobbel sikring mot overskriving
                            if (!target.createNewFile()) error("Fila finnes allerede på telefonen")
                            created = true
                            target.outputStream().use { out ->
                                val buf = ByteArray(256 * 1024)
                                while (true) {
                                    if (job?.isActive == false) throw kotlinx.coroutines.CancellationException()
                                    val n = inp.read(buf)
                                    if (n < 0) break
                                    out.write(buf, 0, n)
                                    done += n
                                    onProgress(i, jobs.size, j.remote.name, done, total)
                                }
                            }
                        }
                    }
                    target.setLastModified(j.remote.modifiedMs)
                    written += target.path
                    copied++
                } catch (e: Throwable) {
                    if (created) target.delete() // bare den uferdige kopien vi selv laget
                    if (e is kotlinx.coroutines.CancellationException) { cancelled = true; break }
                    failed += j.remote.name to SmbClientHelper.friendlyError(e)
                }
            }
        }
        return DownloadResult(copied, root, renamed, failed, cancelled, written)
    }
}

/** Filinfo for elementer på nettverksmappa. Bare lesing. */
data class RemoteInfo(
    val entry: RemoteEntry,
    val createdMs: Long?,
    val accessedMs: Long?,
    val modifiedMs: Long,
    val attributes: List<String>,
    /** For mapper: antall filer og undermapper og samlet størrelse (alt under mappa). */
    val files: Int,
    val folders: Int,
    val bytes: Long,
    /** Filtype → antall (for mapper og flere valgte). */
    val kinds: Map<FileKind, Int>,
)

object SmbInfo {

    private val attrNames = listOf(
        com.hierynomus.msfscc.FileAttributes.FILE_ATTRIBUTE_READONLY to "Skrivebeskyttet",
        com.hierynomus.msfscc.FileAttributes.FILE_ATTRIBUTE_HIDDEN to "Skjult",
        com.hierynomus.msfscc.FileAttributes.FILE_ATTRIBUTE_SYSTEM to "System",
        com.hierynomus.msfscc.FileAttributes.FILE_ATTRIBUTE_ARCHIVE to "Arkiv",
        com.hierynomus.msfscc.FileAttributes.FILE_ATTRIBUTE_COMPRESSED to "Komprimert",
        com.hierynomus.msfscc.FileAttributes.FILE_ATTRIBUTE_ENCRYPTED to "Kryptert",
    )

    fun info(s: NetShare, password: String, entries: List<RemoteEntry>): List<RemoteInfo> =
        SmbClientHelper.withShare(s, password) { share ->
            entries.map { e ->
                val all = runCatching { share.getFileInformation(e.path) }.getOrNull()
                val basic = all?.basicInformation
                val attrs = basic?.fileAttributes ?: 0L
                var files = 0
                var folders = 0
                var bytes = 0L
                val kinds = HashMap<FileKind, Int>()
                if (e.isDir) {
                    // Gå gjennom alt under mappa og tell (bare lesing av mappelister)
                    val stack = ArrayDeque<String>().apply { add(e.path) }
                    while (stack.isNotEmpty()) {
                        val dir = stack.removeLast()
                        val list = runCatching { share.list(dir) }.getOrDefault(emptyList())
                        for (i in list) {
                            if (i.fileName == "." || i.fileName == "..") continue
                            val p = RemoteNames.join(dir, i.fileName)
                            if (EnumWithValue.EnumUtils.isSet(i.fileAttributes, FileAttributes.FILE_ATTRIBUTE_DIRECTORY)) {
                                folders++; stack.add(p)
                            } else {
                                files++; bytes += i.endOfFile
                                kinds.merge(FileTypes.kind(i.fileName, ""), 1, Int::plus)
                            }
                        }
                    }
                } else {
                    files = 1
                    bytes = all?.standardInformation?.endOfFile ?: e.size
                    kinds[FileTypes.kind(e.name, "")] = 1
                }
                RemoteInfo(
                    entry = e,
                    createdMs = basic?.creationTime?.toEpochMillis(),
                    accessedMs = basic?.lastAccessTime?.toEpochMillis(),
                    modifiedMs = basic?.lastWriteTime?.toEpochMillis() ?: e.modifiedMs,
                    attributes = attrNames.filter { (a, _) -> EnumWithValue.EnumUtils.isSet(attrs, a) }.map { it.second },
                    files = files, folders = folders, bytes = bytes, kinds = kinds,
                )
            }
        }
}
