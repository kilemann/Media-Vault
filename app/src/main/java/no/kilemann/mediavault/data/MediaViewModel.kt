package no.kilemann.mediavault.data

import android.app.Application
import android.content.IntentSender
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class TypeFilter(val label: String) { ALL("Alle"), IMAGES("Bilder"), VIDEOS("Video") }

enum class SortOrder(val label: String) {
    NEWEST("Nyeste først"), OLDEST("Eldste først"), LARGEST("Største først"), NAME("Navn")
}

data class Filter(
    val type: TypeFilter = TypeFilter.ALL,
    val source: Source? = null,
    val dir: String? = null,
    val query: String = "",
    val sort: SortOrder = SortOrder.NEWEST,
)

enum class FileSort(val label: String) { NEWEST("Nyeste først"), LARGEST("Største først"), NAME("Navn") }

data class FileFilter(
    val category: FileCategory? = null,
    val query: String = "",
    val sort: FileSort = FileSort.NEWEST,
    val downloads: Boolean = false,
)

data class FilesData(
    val items: List<FileItem> = emptyList(),
    val counts: Map<FileCategory, Int> = emptyMap(),
    val total: Int = 0,
)

sealed interface GridEntry {
    val key: String

    data class Header(val label: String) : GridEntry {
        override val key get() = "h:$label"
    }

    data class Cell(val item: MediaItem, val index: Int) : GridEntry {
        override val key get() = item.key
    }
}

data class GalleryData(val items: List<MediaItem> = emptyList(), val entries: List<GridEntry> = emptyList())

data class AccessState(
    val full: Boolean = false,
    val partial: Boolean = false,
    val allFiles: Boolean = false,
)

sealed interface CameraScan {
    data object Idle : CameraScan
    data class Running(val done: Int, val total: Int) : CameraScan
    data class Done(val stats: CameraStats) : CameraScan
}

sealed interface UploadState {
    data object Idle : UploadState
    data class Running(val index: Int, val count: Int, val name: String, val done: Long, val total: Long) : UploadState
    data class Done(val share: NetShare, val dir: String, val result: UploadResult) : UploadState
}

sealed interface DownloadState {
    data object Idle : DownloadState
    data class Running(val index: Int, val count: Int, val name: String, val done: Long, val total: Long) : DownloadState
    data class Done(val result: DownloadResult) : DownloadState
    data class Failed(val message: String) : DownloadState
}

sealed interface NetPreviewState {
    data object Idle : NetPreviewState
    data class Loading(val name: String, val done: Long, val total: Long) : NetPreviewState
    data class Ready(val item: FileItem, val entry: RecentEntry) : NetPreviewState
    data class Failed(val message: String) : NetPreviewState
}

sealed interface DupState {
    data object Idle : DupState
    data class Running(val done: Int, val total: Int) : DupState
    data class Done(val groups: List<List<MediaItem>>) : DupState
}

class MediaViewModel(app: Application) : AndroidViewModel(app) {

    val repo = MediaRepository(app)
    private val updater = Updater(app)
    val updateState = MutableStateFlow<UpdateState>(UpdateState.Idle)
    private var updateJob: Job? = null

    private val msItems = MutableStateFlow<List<MediaItem>>(emptyList())
    private val hiddenItems = MutableStateFlow<List<MediaItem>>(emptyList())

    val includeHidden = MutableStateFlow(repo.includeHidden)
    val skin = MutableStateFlow(
        no.kilemann.mediavault.ui.Skin.entries.firstOrNull { it.name == repo.skinName } ?: no.kilemann.mediavault.ui.Skin.DARK
    )

    fun setSkin(s: no.kilemann.mediavault.ui.Skin) {
        skin.value = s
        repo.skinName = s.name
    }
    val filter = MutableStateFlow(Filter())
    val loading = MutableStateFlow(false)
    val hiddenScanning = MutableStateFlow(false)
    val access = MutableStateFlow(AccessState())
    val dupState = MutableStateFlow<DupState>(DupState.Idle)

    // Filer lastes først når Filer-fanen åpnes, deretter holdes de oppdatert som bildene.
    private val filesRaw = MutableStateFlow<List<FileItem>>(emptyList())
    private var filesLoaded = false
    val allFiles: StateFlow<List<FileItem>> = filesRaw

    /** Filsti → kjent element (med MediaStore-URI). Regnes bare ut mens mappevisningen er åpen. */
    val pathIndex: StateFlow<Map<String, FileItem>> by lazy {
        combine(allItems, filesRaw) { media, files ->
            HashMap<String, FileItem>(media.size + files.size).apply {
                for (m in media) {
                    val p = m.path ?: m.file?.path ?: continue
                    put(p, m.toFileItem(p))
                }
                for (f in files) put(f.path, f)
            }
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())
    }
    val filesLoading = MutableStateFlow(false)
    val fileFilter = MutableStateFlow(FileFilter())
    val files: StateFlow<FilesData> =
        combine(filesRaw, fileFilter) { all, f ->
            val q = f.query.trim().lowercase()
            // Nedlastinger: alt i Download. Ellers: ikke bilder/video (de ligger i galleriet).
            val base = if (f.downloads) all.filter { it.inDownloads }
            else all.filter { it.kind != FileKind.IMAGE && it.kind != FileKind.VIDEO }
            val matching = base.filter { q.isEmpty() || it.name.lowercase().contains(q) || it.dir.lowercase().contains(q) }
            val counts = matching.groupingBy { it.category }.eachCount()
            val shown = matching.filter { f.category == null || it.category == f.category }
            val sorted = when (f.sort) {
                FileSort.NEWEST -> shown.sortedByDescending { it.dateMs }
                FileSort.LARGEST -> shown.sortedByDescending { it.size }
                FileSort.NAME -> shown.sortedBy { it.name.lowercase() }
            }
            FilesData(sorted, counts, matching.size)
        }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, FilesData())

    private var lastGeneration = Long.MIN_VALUE
    private var loadJob: Job? = null
    private var changeJob: Job? = null
    private var dupJob: Job? = null

    val allItems: StateFlow<List<MediaItem>> =
        combine(msItems, hiddenItems, includeHidden) { ms, hid, inc -> if (inc) ms + hid else ms }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val gallery: StateFlow<GalleryData> =
        combine(allItems, filter) { items, f -> buildGallery(items, f) }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, GalleryData())

    // ---------- Lasting (kun når appen er åpen – ingen bakgrunnsjobber) ----------

    fun refreshAccess() {
        access.value = AccessState(repo.hasFullMediaAccess(), repo.hasPartialAccess(), repo.hasAllFilesAccess())
    }

    fun reload(rescanHidden: Boolean = false) {
        refreshAccess()
        loadJob?.cancel()
        loadJob = viewModelScope.launch(Dispatchers.IO) {
            val acc = access.value
            if (!acc.full && !acc.partial && !acc.allFiles) {
                msItems.value = emptyList(); hiddenItems.value = emptyList(); return@launch
            }
            loading.value = true
            val ms = try { repo.queryMediaStore() } catch (_: Exception) { null }
            lastGeneration = repo.generation()
            if (ms != null) msItems.value = ms.items
            loading.value = false

            if (filesLoaded && acc.allFiles) {
                filesRaw.value = try { repo.queryFiles() } catch (_: Exception) { filesRaw.value }
            }

            if (acc.allFiles && includeHidden.value) {
                var dirs = repo.cachedHiddenDirs()
                if (rescanHidden || dirs == null) {
                    hiddenScanning.value = true
                    dirs = try { repo.scanHiddenDirs() } finally { hiddenScanning.value = false }
                }
                hiddenItems.value = repo.listHiddenFiles(dirs ?: emptySet(), ms?.paths ?: emptySet())
            } else {
                hiddenItems.value = emptyList()
            }
        }
    }

    /** Kalles fra onResume: laster bare på nytt hvis MediaStore faktisk er endret. */
    fun onResume() {
        val before = access.value
        refreshAccess()
        val now = access.value
        val gen = repo.generation()
        if (now != before || gen != lastGeneration || msItems.value.isEmpty()) reload()
    }

    /** ContentObserver-varsel: vent til det roer seg (f.eks. burst-bilder) før vi laster. */
    fun onMediaChanged() {
        changeJob?.cancel()
        changeJob = viewModelScope.launch {
            delay(1500)
            if (repo.generation() != lastGeneration) reload()
        }
    }

    fun setIncludeHidden(v: Boolean) {
        repo.includeHidden = v
        includeHidden.value = v
        reload()
    }

    // ---------- Filter ----------

    fun setType(t: TypeFilter) { filter.value = filter.value.copy(type = t) }
    fun setSort(s: SortOrder) { filter.value = filter.value.copy(sort = s) }
    fun setQuery(q: String) { filter.value = filter.value.copy(query = q) }
    fun showSource(s: Source?) { filter.value = filter.value.copy(source = s, dir = null) }
    fun showDir(d: String?) { filter.value = filter.value.copy(dir = d, source = null) }

    private val monthFmt = DateTimeFormatter.ofPattern("LLLL yyyy", Locale.forLanguageTag("nb-NO"))
    private val zone = ZoneId.systemDefault()

    private fun buildGallery(items: List<MediaItem>, f: Filter): GalleryData {
        val q = f.query.trim().lowercase()
        val filtered = items.filter { m ->
            (f.type == TypeFilter.ALL || (f.type == TypeFilter.VIDEOS) == m.isVideo) &&
                (f.source == null || m.source == f.source) &&
                (f.dir == null || m.dir == f.dir) &&
                (q.isEmpty() || m.name.lowercase().contains(q) || m.dir.lowercase().contains(q) ||
                    m.source.label.lowercase().contains(q))
        }
        val sorted = when (f.sort) {
            SortOrder.NEWEST -> filtered.sortedByDescending { it.dateMs }
            SortOrder.OLDEST -> filtered.sortedBy { it.dateMs }
            SortOrder.LARGEST -> filtered.sortedByDescending { it.size }
            SortOrder.NAME -> filtered.sortedBy { it.name.lowercase() }
        }
        val byDate = f.sort == SortOrder.NEWEST || f.sort == SortOrder.OLDEST
        val entries = ArrayList<GridEntry>(sorted.size + 64)
        var lastMonth = Int.MIN_VALUE
        sorted.forEachIndexed { i, m ->
            if (byDate) {
                val dt = Instant.ofEpochMilli(m.dateMs).atZone(zone)
                val monthKey = dt.year * 12 + dt.monthValue
                if (monthKey != lastMonth) {
                    lastMonth = monthKey
                    entries += GridEntry.Header(monthFmt.format(dt).replaceFirstChar { it.uppercase() })
                }
            }
            entries += GridEntry.Cell(m, i)
        }
        return GalleryData(sorted, entries)
    }

    // ---------- Nettverksmapper (SMB) ----------

    val shareStore = ShareStore(app)
    val shares = MutableStateFlow(shareStore.list())
    val upload = MutableStateFlow<UploadState>(UploadState.Idle)
    private var uploadJob: Job? = null

    fun saveShare(s: NetShare, password: String?): NetShare {
        val saved = shareStore.save(s, password)
        shares.value = shareStore.list()
        return saved
    }

    fun removeShare(id: String) {
        shareStore.remove(id)
        shares.value = shareStore.list()
    }

    /** Send til nettverksmappe. Kjører mens appen er åpen; filene på telefonen bare leses. */
    fun startUpload(share: NetShare, dir: String, sources: List<UploadSource>) {
        if (uploadJob?.isActive == true || sources.isEmpty()) return
        shareStore.lastTarget = share.id to dir
        val total = sources.sumOf { it.size.coerceAtLeast(0) }
        upload.value = UploadState.Running(0, sources.size, sources.first().name, 0, total)
        uploadJob = viewModelScope.launch(Dispatchers.IO) {
            var last = 0L
            val res = try {
                SmbClientHelper.upload(share, shareStore.password(share.id), dir, sources) { i, name, done, tot ->
                    val now = System.currentTimeMillis()
                    if (now - last > 150 || done == tot) {
                        last = now
                        upload.value = UploadState.Running(i, sources.size, name, done, tot)
                    }
                }
            } catch (e: Throwable) {
                UploadResult(0, emptyList(), listOf("Tilkobling" to SmbClientHelper.friendlyError(e)), false)
            }
            upload.value = UploadState.Done(share, dir, res)
        }
    }

    val download = MutableStateFlow<DownloadState>(DownloadState.Idle)
    private var downloadJob: Job? = null

    /** Kopier fra nettverksmappe til Download/Media Vault. Lager bare nye filer, overskriver aldri. */
    fun startDownload(share: NetShare, entries: List<RemoteEntry>) {
        if (downloadJob?.isActive == true || entries.isEmpty()) return
        download.value = DownloadState.Running(0, 0, "Finner filer …", 0, 0)
        downloadJob = viewModelScope.launch(Dispatchers.IO) {
            var last = 0L
            download.value = try {
                val res = SmbDownload.download(share, shareStore.password(share.id), entries) { i, n, name, done, tot ->
                    val now = System.currentTimeMillis()
                    if (now - last > 150 || done == tot) {
                        last = now
                        download.value = DownloadState.Running(i, n, name, done, tot)
                    }
                }
                // La Android registrere de nye filene, så de vises i Galleri og Filer
                if (res.writtenPaths.isNotEmpty()) {
                    android.media.MediaScannerConnection.scanFile(getApplication(), res.writtenPaths.toTypedArray(), null, null)
                }
                DownloadState.Done(res)
            } catch (e: Throwable) {
                DownloadState.Failed(SmbClientHelper.friendlyError(e))
            }
            reload()
            reloadFiles()
        }
    }

    fun cancelDownload() { downloadJob?.cancel() }
    fun clearDownload() { if (downloadJob?.isActive != true) download.value = DownloadState.Idle }

    fun cancelUpload() { uploadJob?.cancel() }
    fun clearUpload() { if (uploadJob?.isActive != true) upload.value = UploadState.Idle }

    // ---------- Nylig åpnet og favoritter (bare henvisninger, i appens innstillinger) ----------

    val recentStore = RecentStore(app)
    val recent = MutableStateFlow(recentStore.recent())
    val favorites = MutableStateFlow(recentStore.favorites())

    fun recordOpened(e: RecentEntry) { recentStore.add(e); recent.value = recentStore.recent() }
    fun toggleFavorite(e: RecentEntry) { recentStore.toggleFavorite(e); favorites.value = recentStore.favorites() }
    fun removeRecent(key: String) { recentStore.remove(key); recent.value = recentStore.recent() }
    fun clearRecent() { recentStore.clearRecent(); recent.value = emptyList() }

    // ---------- Åpne rett fra nettverksmappe ----------

    val netPreview = MutableStateFlow<NetPreviewState>(NetPreviewState.Idle)
    private var previewJob: Job? = null

    fun openFromNetwork(share: NetShare, entry: RemoteEntry) {
        previewJob?.cancel()
        netPreview.value = NetPreviewState.Loading(entry.name, 0, entry.size)
        previewJob = viewModelScope.launch(Dispatchers.IO) {
            netPreview.value = try {
                var last = 0L
                val item = SmbPreview.fetch(getApplication(), share, shareStore.password(share.id), entry) { done, total ->
                    val now = System.currentTimeMillis()
                    if (now - last > 120) { last = now; netPreview.value = NetPreviewState.Loading(entry.name, done, total) }
                }
                val rec = RecentEntry(
                    key = "net:${share.id}:${entry.path}", name = entry.name, mime = item.mime, kind = item.kind.name,
                    size = entry.size, source = "net", shareId = share.id, remotePath = entry.path,
                )
                recordOpened(rec)
                NetPreviewState.Ready(item, rec)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e // avbrutt: closeNetPreview har allerede satt Idle
            } catch (e: Throwable) {
                NetPreviewState.Failed(SmbClientHelper.friendlyError(e))
            }
        }
    }

    fun closeNetPreview() { previewJob?.cancel(); netPreview.value = NetPreviewState.Idle }

    // ---------- Kamerainfo (EXIF) for Nerd-fanen ----------

    val cameraScan = MutableStateFlow<CameraScan>(CameraScan.Idle)
    private var cameraJob: Job? = null

    /** Leser EXIF for alle bilder (ikke skjermbilder). Bare når du trykker – kan ta litt tid. */
    fun startCameraScan() {
        cameraJob?.cancel()
        val images = allItems.value.filter {
            !it.isVideo && it.source != Source.SCREENSHOTS && it.source != Source.SCREEN_RECORDINGS
        }
        cameraScan.value = CameraScan.Running(0, images.size)
        cameraJob = viewModelScope.launch(Dispatchers.IO) {
            var last = 0L
            val stats = CameraStatsCalculator.scan(getApplication(), images) { done, total ->
                val now = System.currentTimeMillis()
                if (now - last > 200 || done == total) { last = now; cameraScan.value = CameraScan.Running(done, total) }
            }
            cameraScan.value = CameraScan.Done(stats)
        }
    }

    fun cancelCameraScan() {
        cameraJob?.cancel()
        cameraScan.value = CameraScan.Idle
    }

    // ---------- Duplikater ----------

    fun startDuplicateScan() {
        dupJob?.cancel()
        dupState.value = DupState.Running(0, 0)
        val snapshot = allItems.value
        dupJob = viewModelScope.launch(Dispatchers.IO) {
            var lastReport = 0L
            val groups = repo.findDuplicates(snapshot) { done, total ->
                val now = System.currentTimeMillis()
                if (now - lastReport > 200 || done == total) {
                    lastReport = now
                    dupState.value = DupState.Running(done, total)
                }
            }
            dupState.value = DupState.Done(groups)
        }
    }

    fun cancelDuplicateScan() {
        dupJob?.cancel()
        dupState.value = DupState.Idle
    }

    // ---------- Filer ----------

    fun loadFilesIfNeeded() { if (!filesLoaded) reloadFiles() }

    fun reloadFiles() {
        filesLoaded = true
        viewModelScope.launch(Dispatchers.IO) {
            filesLoading.value = true
            filesRaw.value = try { repo.queryFiles() } catch (_: Exception) { emptyList() }
            filesLoading.value = false
        }
    }

    fun setFileCategory(c: FileCategory?) { fileFilter.value = fileFilter.value.copy(category = c) }
    fun setFileQuery(q: String) { fileFilter.value = fileFilter.value.copy(query = q) }
    fun setFileSort(s: FileSort) { fileFilter.value = fileFilter.value.copy(sort = s) }
    fun setDownloads(on: Boolean) { fileFilter.value = fileFilter.value.copy(downloads = on, category = null) }

    /** Filer der papirkurv ikke var mulig. Brukeren må bekrefte permanent sletting (egen dialog). */
    val needsPermanentDelete = MutableStateFlow<List<FileItem>?>(null)

    /**
     * Filer kjent av MediaStore (content://) går til papirkurven via Androids dialog.
     * Filer uten papirkurv-støtte (file://, eller avvist av Android) slettes IKKE her –
     * de legges i [needsPermanentDelete] og krever egen bekreftelse.
     */
    fun prepareDeleteFiles(items: List<FileItem>): IntentSender? {
        val (indexed, plain) = items.partition { it.uri.scheme == "content" }
        val sender = if (indexed.isEmpty()) null else repo.trashRequestFiles(indexed)
        val permanent = plain + if (indexed.isNotEmpty() && sender == null) indexed else emptyList()
        if (permanent.isNotEmpty()) needsPermanentDelete.value = permanent
        return sender
    }

    fun confirmPermanentDelete(items: List<FileItem>) {
        needsPermanentDelete.value = null
        repo.deleteFilesPermanently(items)
        reloadFiles()
    }

    // ---------- Oppdateringer ----------

    /** Stille sjekk høyst én gang i døgnet når appen åpnes. Feil vises ikke. */
    fun autoCheckForUpdate(currentVersion: String) {
        if (System.currentTimeMillis() - updater.lastCheckMs < 24L * 3600 * 1000) return
        checkForUpdate(currentVersion, silent = true)
    }

    fun checkForUpdate(currentVersion: String, silent: Boolean = false) {
        if (updateJob?.isActive == true) return
        if (!silent) updateState.value = UpdateState.Checking
        updateJob = viewModelScope.launch(Dispatchers.IO) {
            updateState.value = try {
                val info = updater.fetchLatest()
                updater.lastCheckMs = System.currentTimeMillis()
                if (updater.isNewer(info.version, currentVersion)) UpdateState.Available(info)
                else if (silent) UpdateState.Idle else UpdateState.UpToDate
            } catch (e: Exception) {
                if (silent) UpdateState.Idle else UpdateState.Error(e.message ?: "Fikk ikke kontakt med GitHub")
            }
        }
    }

    fun canInstallUpdates(): Boolean = updater.canInstall()

    fun downloadAndInstall(info: ReleaseInfo) {
        if (updateJob?.isActive == true) return
        updateState.value = UpdateState.Downloading(info, 0f)
        updateJob = viewModelScope.launch(Dispatchers.IO) {
            try {
                var last = 0f
                val apk = updater.download(info) { p ->
                    if (p - last >= 0.02f || p >= 1f) { last = p; updateState.value = UpdateState.Downloading(info, p) }
                }
                updateState.value = UpdateState.Installing(info)
                updater.install(apk)
            } catch (e: Exception) {
                updateState.value = UpdateState.Error(e.message ?: "Oppdateringen feilet")
            }
        }
    }

    /** Etter avbrutt installasjon: vis «ny versjon» igjen. */
    fun resetUpdate() {
        val s = updateState.value
        if (s is UpdateState.Installing) updateState.value = UpdateState.Available(s.info)
    }

    // ---------- Sletting ----------

    /** Sletter skjulte filer direkte og returnerer systemdialog for resten (papirkurv). */
    fun prepareDelete(items: List<MediaItem>): IntentSender? {
        val hidden = items.filter { it.file != null }
        if (hidden.isNotEmpty()) {
            repo.deleteFiles(hidden)
            val gone = hidden.map { it.key }.toSet()
            hiddenItems.value = hiddenItems.value.filterNot { it.key in gone }
        }
        return repo.trashRequest(items)
    }
}
