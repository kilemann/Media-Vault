package no.kilemann.mediavault.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.InputStream
import java.security.MessageDigest

class MediaRepository(private val context: Context) {

    private val resolver = context.contentResolver
    private val prefs = context.getSharedPreferences("mediavault", Context.MODE_PRIVATE)

    // ---------- Tilganger ----------

    private fun granted(p: String) =
        context.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    fun hasFullMediaAccess(): Boolean =
        granted(Manifest.permission.READ_MEDIA_IMAGES) && granted(Manifest.permission.READ_MEDIA_VIDEO)

    fun hasPartialAccess(): Boolean =
        Build.VERSION.SDK_INT >= 34 && granted(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)

    fun hasAllFilesAccess(): Boolean = Environment.isExternalStorageManager()

    var skinName: String
        get() = prefs.getString("skin", "DARK") ?: "DARK"
        set(v) = prefs.edit().putString("skin", v).apply()

    var includeHidden: Boolean
        get() = prefs.getBoolean("includeHidden", true)
        set(v) = prefs.edit().putBoolean("includeHidden", v).apply()

    /** Summen av MediaStore-generasjon på alle volum. Endres kun når noe er lagt til/endret/slettet. */
    fun generation(): Long = try {
        MediaStore.getExternalVolumeNames(context).sumOf { MediaStore.getGeneration(context, it) }
    } catch (_: Exception) {
        -1L
    }

    // ---------- MediaStore ----------

    class MediaStoreResult(val items: List<MediaItem>, val paths: Set<String>)

    fun queryMediaStore(): MediaStoreResult {
        val items = ArrayList<MediaItem>(4096)
        val paths = HashSet<String>(4096)
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        // Strenger i stedet for konstanter: Kotlin arver ikke statiske felt fra Java-grensesnitt.
        val projection = arrayOf(
            "_id", "_display_name", "relative_path", "datetaken", "date_modified",
            "_size", "width", "height", "duration", "mime_type", "media_type",
            "owner_package_name", "_data",
        )
        val selection = "media_type IN (1, 3)" // 1 = bilde, 3 = video
        resolver.query(collection, projection, selection, null, "date_modified DESC")?.use { c ->
            val iId = c.getColumnIndexOrThrow("_id")
            val iName = c.getColumnIndexOrThrow("_display_name")
            val iRel = c.getColumnIndexOrThrow("relative_path")
            val iTaken = c.getColumnIndexOrThrow("datetaken")
            val iMod = c.getColumnIndexOrThrow("date_modified")
            val iSize = c.getColumnIndexOrThrow("_size")
            val iW = c.getColumnIndexOrThrow("width")
            val iH = c.getColumnIndexOrThrow("height")
            val iDur = c.getColumnIndexOrThrow("duration")
            val iMime = c.getColumnIndexOrThrow("mime_type")
            val iType = c.getColumnIndexOrThrow("media_type")
            val iOwner = c.getColumnIndexOrThrow("owner_package_name")
            val iData = c.getColumnIndexOrThrow("_data")
            while (c.moveToNext()) {
                val id = c.getLong(iId)
                val isVideo = c.getInt(iType) == 3
                val name = c.getString(iName) ?: "?"
                val rel = c.getString(iRel) ?: ""
                val taken = c.getLong(iTaken)
                val date = if (taken > 0) taken else c.getLong(iMod) * 1000L
                val base = if (isVideo) MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                else MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                val dataPath = c.getString(iData)
                dataPath?.let { paths.add(it) }
                items += MediaItem(
                    key = "ms:$id",
                    uri = ContentUris.withAppendedId(base, id),
                    file = null,
                    name = name,
                    dir = rel,
                    dateMs = date,
                    size = c.getLong(iSize),
                    width = c.getInt(iW),
                    height = c.getInt(iH),
                    durationMs = c.getLong(iDur),
                    mime = c.getString(iMime) ?: if (isVideo) "video/*" else "image/*",
                    isVideo = isVideo,
                    source = SourceClassifier.classify(rel, name, c.getString(iOwner)),
                    hidden = false,
                    path = dataPath,
                )
            }
        }
        return MediaStoreResult(items, paths)
    }

    // ---------- Andre filer (dokumenter, lyd, arkiver, APK …) ----------

    /**
     * Alt i MediaStore som ikke er bilde/video. Andre appers dokumenter og nedlastinger
     * er bare synlige med «Tilgang til alle filer».
     */
    fun queryFiles(): List<FileItem> {
        val out = ArrayList<FileItem>(1024)
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val projection = arrayOf("_id", "_display_name", "relative_path", "date_modified", "_size", "mime_type", "_data", "media_type")
        // Alt som ikke er bilde/video, pluss alt (også bilder/video) i Download-mappa.
        val selection = "(media_type NOT IN (1, 3) OR relative_path LIKE 'Download/%' OR relative_path LIKE 'Downloads/%')" +
            " AND mime_type IS NOT NULL AND _size > 0"
        resolver.query(collection, projection, selection, null, "date_modified DESC")?.use { c ->
            val iId = c.getColumnIndexOrThrow("_id")
            val iName = c.getColumnIndexOrThrow("_display_name")
            val iRel = c.getColumnIndexOrThrow("relative_path")
            val iMod = c.getColumnIndexOrThrow("date_modified")
            val iSize = c.getColumnIndexOrThrow("_size")
            val iMime = c.getColumnIndexOrThrow("mime_type")
            val iData = c.getColumnIndexOrThrow("_data")
            val iType = c.getColumnIndexOrThrow("media_type")
            while (c.moveToNext()) {
                val name = c.getString(iName) ?: continue
                if (name.startsWith(".")) continue
                val path = c.getString(iData) ?: continue
                val mime = c.getString(iMime) ?: "application/octet-stream"
                val kind = FileTypes.kind(name, mime)
                val id = c.getLong(iId)
                out += FileItem(
                    key = "file:$id",
                    // Bilder/video får sin egen samlings-URI, så miniatyrer og papirkurv virker som i galleriet.
                    uri = ContentUris.withAppendedId(
                        when (c.getInt(iType)) {
                            1 -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                            3 -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                            else -> collection
                        },
                        id,
                    ),
                    path = path,
                    name = name,
                    dir = c.getString(iRel) ?: "",
                    dateMs = c.getLong(iMod) * 1000L,
                    size = c.getLong(iSize),
                    mime = mime,
                    kind = kind,
                    category = FileTypes.category(kind, name),
                )
            }
        }
        return out
    }

    /**
     * Papirkurv via Androids egen systemdialog. Returnerer null hvis Android avviser URI-ene –
     * da slettes INGENTING her; brukeren må eventuelt bekrefte permanent sletting separat.
     */
    fun trashRequestFiles(items: List<FileItem>): IntentSender? = try {
        MediaStore.createTrashRequest(resolver, items.map { it.uri }, true).intentSender
    } catch (_: Exception) {
        null
    }

    /** Permanent sletting. Kalles KUN etter at brukeren har bekreftet «Slett permanent». */
    fun deleteFilesPermanently(items: List<FileItem>): Int = items.count { File(it.path).delete() }

    // ---------- Skjulte mapper (.nomedia) ----------

    private val root: File get() = Environment.getExternalStorageDirectory()

    private val imageExt = setOf("jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp", "dng", "avif")
    private val videoExt = setOf("mp4", "mkv", "webm", "3gp", "mov", "m4v")
    private val skipDirNames = setOf(".thumbnails", ".trash", ".trashed", ".cache", "cache")

    private fun ext(name: String) = name.substringAfterLast('.', "").lowercase()

    /** Mappelisten fra forrige fullskanning, eller null hvis aldri skannet. */
    fun cachedHiddenDirs(): Set<String>? = prefs.getStringSet("hiddenDirs", null)

    /**
     * Går gjennom hele lagringen én gang og finner mapper som er skjult for MediaStore
     * (har .nomedia selv eller i en foreldremappe, eller er punktum-mapper) og som inneholder media.
     * Kjøres kun ved første gangs bruk eller når brukeren ber om det – resultatet caches.
     */
    suspend fun scanHiddenDirs(): Set<String> {
        val result = HashSet<String>()
        val rootFile = root
        val skipPaths = setOf(
            File(rootFile, "Android/data").path,
            File(rootFile, "Android/obb").path,
        )
        val stack = ArrayDeque<Pair<File, Boolean>>()
        stack.add(rootFile to false)
        while (stack.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val (dir, inheritedHidden) = stack.removeLast()
            val children = dir.listFiles() ?: continue
            val isRoot = dir == rootFile
            val hiddenHere = inheritedHidden ||
                children.any { it.name == ".nomedia" } ||
                (!isRoot && dir.name.startsWith("."))
            var hasMedia = false
            for (f in children) {
                if (f.isDirectory) {
                    if (f.path in skipPaths || f.name.lowercase() in skipDirNames) continue
                    stack.add(f to hiddenHere)
                } else if (hiddenHere && !hasMedia) {
                    val e = ext(f.name)
                    if (e in imageExt || e in videoExt) hasMedia = true
                }
            }
            if (hiddenHere && hasMedia) result.add(dir.path)
        }
        prefs.edit().putStringSet("hiddenDirs", result).apply()
        return result
    }

    /** Lister filene i allerede kjente skjulte mapper (billig, ingen full skanning). */
    fun listHiddenFiles(dirs: Set<String>, knownPaths: Set<String>): List<MediaItem> {
        val out = ArrayList<MediaItem>()
        val rootPath = root.path.trimEnd('/') + "/"
        for (dirPath in dirs) {
            val dir = File(dirPath)
            val files = dir.listFiles() ?: continue
            val rel = (dir.path + "/").removePrefix(rootPath)
            for (f in files) {
                if (!f.isFile || f.name.startsWith(".")) continue
                if (f.path in knownPaths) continue
                val e = ext(f.name)
                val isVideo = e in videoExt
                if (!isVideo && e !in imageExt) continue
                val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(e)
                    ?: if (isVideo) "video/*" else "image/*"
                out += MediaItem(
                    key = "f:${f.path}",
                    uri = Uri.fromFile(f),
                    file = f,
                    name = f.name,
                    dir = rel,
                    dateMs = f.lastModified(),
                    size = f.length(),
                    width = 0,
                    height = 0,
                    durationMs = 0,
                    mime = mime,
                    isVideo = isVideo,
                    source = SourceClassifier.classify(rel, f.name, null),
                    hidden = true,
                )
            }
        }
        return out
    }

    // ---------- Duplikater ----------

    private fun open(item: MediaItem): InputStream? = try {
        item.file?.inputStream() ?: resolver.openInputStream(item.uri)
    } catch (_: Exception) {
        null
    }

    private fun hash(item: MediaItem, limit: Long): String? {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(64 * 1024)
        var left = limit
        open(item)?.use { s ->
            while (left > 0) {
                val n = s.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                if (n <= 0) break
                md.update(buf, 0, n)
                left -= n
            }
        } ?: return null
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Finner identiske filer i tre trinn, så vi leser minst mulig:
     * 1) lik filstørrelse, 2) lik hash av første 128 kB, 3) lik hash av hele filen.
     */
    suspend fun findDuplicates(
        items: List<MediaItem>,
        onProgress: (done: Int, total: Int) -> Unit,
    ): List<List<MediaItem>> {
        val bySize = items.filter { it.size > 0 }.groupBy { it.size }.values.filter { it.size > 1 }
        val total = bySize.sumOf { it.size }
        var done = 0
        val groups = ArrayList<List<MediaItem>>()
        for (sameSize in bySize) {
            val byHead = HashMap<String, MutableList<MediaItem>>()
            for (item in sameSize) {
                currentCoroutineContext().ensureActive()
                hash(item, 128 * 1024L)?.let { byHead.getOrPut(it) { mutableListOf() }.add(item) }
                done++
                onProgress(done, total)
            }
            for (cands in byHead.values.filter { it.size > 1 }) {
                val small = cands.first().size <= 128 * 1024L
                val byFull = if (small) mapOf("x" to cands) else cands.groupBy {
                    currentCoroutineContext().ensureActive()
                    hash(it, Long.MAX_VALUE) ?: it.key
                }
                byFull.values.filter { it.size > 1 }.forEach { groups += sortKeepFirst(it) }
            }
        }
        return groups.sortedByDescending { g -> g.drop(1).sumOf { it.size } }
    }

    /** Den vi foreslår å beholde først: kamera > ikke skjult > eldst. */
    private fun sortKeepFirst(g: List<MediaItem>) = g.sortedWith(
        compareBy<MediaItem>({ it.source != Source.CAMERA }, { it.hidden }, { it.dateMs })
    )

    // ---------- Sletting ----------

    /** Systemdialog som flytter til papirkurven (kan angres i 30 dager). */
    fun trashRequest(items: List<MediaItem>): IntentSender? {
        val uris = items.filter { it.file == null }.map { it.uri }
        if (uris.isEmpty()) return null
        return MediaStore.createTrashRequest(resolver, uris, true).intentSender
    }

    /** Filer i skjulte mapper har ingen papirkurv – slettes permanent. */
    fun deleteFiles(items: List<MediaItem>): Int =
        items.mapNotNull { it.file }.count { it.delete() }
}
