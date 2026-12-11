@file:OptIn(ExperimentalMaterial3Api::class)

package no.kilemann.mediavault.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import no.kilemann.mediavault.BuildConfig
import no.kilemann.mediavault.data.FileItem
import no.kilemann.mediavault.data.MediaItem
import no.kilemann.mediavault.data.MediaViewModel
import no.kilemann.mediavault.data.SortOrder
import no.kilemann.mediavault.data.UpdateState

private enum class Tab(val label: String) { GALLERY("Galleri"), SOURCES("Kilder"), FILES("Filer"), CLEANUP("Rydd"), STATS("Nerd") }

private val mediaPermissions: Array<String> =
    if (Build.VERSION.SDK_INT >= 34) arrayOf(
        Manifest.permission.READ_MEDIA_IMAGES,
        Manifest.permission.READ_MEDIA_VIDEO,
        Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED,
    ) else arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)

@Composable
fun AppRoot(vm: MediaViewModel) {
    val context = LocalContext.current
    val access by vm.access.collectAsStateWithLifecycle()
    val gallery by vm.gallery.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val updateState by vm.updateState.collectAsStateWithLifecycle()
    val updateAvailable = updateState is UpdateState.Available

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { vm.reload() }

    var tab by rememberSaveable { mutableStateOf(Tab.GALLERY) }
    var cameFromSources by rememberSaveable { mutableStateOf(false) }
    var viewerIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    var showInfo by remember { mutableStateOf(false) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    // Rutestørrelse i galleriet; antall per rad følger skjermbredden (telefon ≈ 4, nettbrett ≈ 8).
    var cellIdx by rememberSaveable { mutableIntStateOf(1) }
    val cellSize = GRID_SIZES[cellIdx.coerceIn(0, GRID_SIZES.lastIndex)]
    // Bred skjerm (nettbrett, eller telefon liggende): sidemeny og filvisning side om side.
    val wide = LocalConfiguration.current.screenWidthDp >= 840

    // ---- Flervalg i galleriet (hold inne for å starte) ----
    val selection = remember { mutableStateMapOf<String, MediaItem>() }
    val selecting = selection.isNotEmpty()
    val toggle: (MediaItem) -> Unit = { m -> if (selection.remove(m.key) == null) selection[m.key] = m }
    val toggleGroup: (List<MediaItem>) -> Unit = { group ->
        if (group.all { selection.containsKey(it.key) }) group.forEach { selection.remove(it.key) }
        else group.forEach { selection[it.key] = it }
    }
    // Fjern valg som ikke lenger finnes (etter sletting) eller er filtrert bort.
    LaunchedEffect(gallery.items) {
        val keys = gallery.items.mapTo(HashSet()) { it.key }
        selection.keys.filter { it !in keys }.forEach { selection.remove(it) }
    }

    // ---- Sletting: bekreft -> skjulte filer slettes, resten via systemets papirkurv-dialog ----
    var pendingDelete by remember { mutableStateOf<List<MediaItem>?>(null) }
    var sendTo by remember { mutableStateOf<List<no.kilemann.mediavault.data.UploadSource>?>(null) }
    var openFile by remember { mutableStateOf<FileItem?>(null) }
    var pendingFileDelete by remember { mutableStateOf<List<FileItem>?>(null) }
    val trashLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { vm.reload() }
    val requestDelete: (List<MediaItem>) -> Unit = { if (it.isNotEmpty()) pendingDelete = it }

    if (!access.full && !access.partial && !access.allFiles) {
        PermissionScreen(
            onRequest = { permLauncher.launch(mediaPermissions) },
            onOpenSettings = {
                context.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                )
            },
        )
        return
    }

    // ---- Tilbake (knapp/sveip): ett steg om gangen. Appen lukkes bare fra hovedvisningen
    //      (Galleri, uten søk, filter eller valg). Registreres før skjermene, så en skjerm med
    //      egen BackHandler (f.eks. valg i Rydd) får forrang mens den er aktiv.
    val filtered = filter.source != null || filter.dir != null
    BackHandler(enabled = openFile != null || viewerIndex != null || selecting || searchOpen || filtered || tab != Tab.GALLERY) {
        when {
            openFile != null -> openFile = null
            viewerIndex != null -> viewerIndex = null
            selecting -> selection.clear()
            searchOpen -> { searchOpen = false; vm.setQuery("") }
            filtered -> {
                vm.showSource(null)
                if (cameFromSources) tab = Tab.SOURCES
                cameFromSources = false
            }
            else -> { tab = Tab.GALLERY; selection.clear() }
        }
    }

    Scaffold(
        topBar = {
            if (selecting && tab == Tab.GALLERY) SelectionBar(
                count = selection.size,
                bytes = selection.values.sumOf { it.size },
                onClose = { selection.clear() },
                onSelectAll = { gallery.items.forEach { selection[it.key] = it } },
                onShare = { shareItems(context, selection.values.toList()) },
                onSend = { sendTo = selection.values.map { it.toUpload(context) } },
                onDelete = { requestDelete(selection.values.toList()) },
            ) else TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { showInfo = true }) {
                        BadgedBox(badge = { if (updateAvailable) Badge() }) { Icon(Icons.Filled.Info, "Info") }
                    }
                },
                title = {
                    Column {
                        Text("Media Vault", fontWeight = FontWeight.SemiBold)
                        Text("v${BuildConfig.VERSION_NAME}", fontSize = 11.sp, color = Color.Gray)
                    }
                },
                actions = {
                    if (tab == Tab.GALLERY) {
                        IconButton(onClick = {
                            searchOpen = !searchOpen
                            if (!searchOpen) vm.setQuery("")
                        }) { Icon(if (searchOpen) Icons.Filled.Close else Icons.Filled.Search, "Søk") }
                        Box {
                            IconButton(onClick = { sortMenu = true }) {
                                Icon(Icons.AutoMirrored.Filled.Sort, "Sortering")
                            }
                            DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                                SortOrder.entries.forEach { s ->
                                    DropdownMenuItem(
                                        text = { Text((if (filter.sort == s) "✓ " else "    ") + s.label) },
                                        onClick = { vm.setSort(s); sortMenu = false },
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { cellIdx = (cellIdx + 1) % GRID_SIZES.size }) {
                            Icon(Icons.Filled.GridView, "Rutestørrelse")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = skinBarColor()),
                modifier = Modifier.skinBar(),
            )
        },
        bottomBar = {
            if (!wide) NavigationBar(containerColor = skinBarColor(), modifier = Modifier.skinBar()) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = tab == t,
                        onClick = { tab = t; selection.clear(); cameFromSources = false },
                        icon = {
                            Icon(tabIcon(t), null)
                        },
                        label = { Text(t.label) },
                    )
                }
            }
        },
    ) { pad ->
        Row(Modifier.padding(pad).fillMaxSize()) {
            if (wide) NavigationRail(containerColor = skinBarColor(), modifier = Modifier.skinBar()) {
                Tab.entries.forEach { t ->
                    NavigationRailItem(
                        selected = tab == t,
                        onClick = { tab = t; selection.clear(); cameFromSources = false },
                        icon = { Icon(tabIcon(t), null) },
                        label = { Text(t.label) },
                    )
                }
            }
          Box(Modifier.weight(1f).fillMaxHeight()) {
            when (tab) {
                Tab.GALLERY -> GalleryScreen(
                    vm = vm,
                    searchOpen = searchOpen,
                    cellSize = cellSize,
                    partialAccess = !access.full && access.partial,
                    onRequestFull = { permLauncher.launch(mediaPermissions) },
                    onOpen = { viewerIndex = it },
                    selection = selection,
                    onToggle = toggle,
                    onToggleGroup = toggleGroup,
                    onSet = { m, on -> if (on) selection[m.key] = m else selection.remove(m.key) },
                )
                Tab.SOURCES -> SourcesScreen(vm = vm, onPicked = { tab = Tab.GALLERY; cameFromSources = true })
                Tab.FILES -> {
                    val f = openFile
                    if (wide && f != null) {
                        // Nettbrett: lista til venstre, fila til høyre
                        Row(Modifier.fillMaxSize()) {
                            Box(Modifier.weight(0.42f).fillMaxHeight()) {
                                FilesScreen(vm = vm, onOpen = { openFile = it }, onDelete = { pendingFileDelete = it })
                            }
                            VerticalDivider()
                            Box(Modifier.weight(0.58f).fillMaxHeight()) {
                                key(f.key) {
                                    FileViewer(
                                        item = f, onClose = { openFile = null },
                                        onDelete = { pendingFileDelete = listOf(it) },
                                        onChanged = { vm.reloadFiles() }, fullscreen = false,
                                    )
                                }
                            }
                        }
                    } else {
                        FilesScreen(vm = vm, onOpen = { openFile = it }, onDelete = { pendingFileDelete = it })
                    }
                }
                Tab.CLEANUP -> CleanupScreen(vm = vm, onDelete = requestDelete)
                Tab.STATS -> StatsScreen(vm = vm)
            }
          }
        }
    }

    viewerIndex?.let { start ->
        ViewerScreen(
            items = gallery.items,
            startIndex = start,
            onClose = { viewerIndex = null },
            onDelete = { requestDelete(listOf(it)) },
        )
    }

    openFile?.takeIf { !(wide && tab == Tab.FILES) }?.let { f ->
        FileViewer(
            item = f,
            onClose = { openFile = null },
            onDelete = { pendingFileDelete = listOf(it) },
            onChanged = { vm.reloadFiles() },
        )
    }

    pendingFileDelete?.let { items ->
        AlertDialog(
            onDismissRequest = { pendingFileDelete = null },
            title = { Text("Slette ${items.size} ${if (items.size == 1) "fil" else "filer"}?") },
            text = { Text("Totalt ${formatSize(items.sumOf { it.size })}. Flyttes til papirkurven (kan gjenopprettes i 30 dager).") },
            confirmButton = {
                TextButton(onClick = {
                    pendingFileDelete = null
                    if (openFile?.let { o -> items.any { it.key == o.key } } == true) openFile = null
                    val sender = vm.prepareDeleteFiles(items)
                    if (sender != null) trashLauncher.launch(IntentSenderRequest.Builder(sender).build())
                }) { Text("Slett") }
            },
            dismissButton = { TextButton(onClick = { pendingFileDelete = null }) { Text("Avbryt") } },
        )
    }

    val permanent by vm.needsPermanentDelete.collectAsStateWithLifecycle()
    permanent?.let { items ->
        AlertDialog(
            onDismissRequest = { vm.needsPermanentDelete.value = null },
            title = { Text("Papirkurv er ikke mulig") },
            text = {
                Text(
                    "Android godtok ikke å flytte ${items.size} ${if (items.size == 1) "fil" else "filer"} til papirkurven. " +
                        "Vil du slette ${if (items.size == 1) "den" else "dem"} PERMANENT? Dette kan ikke angres.",
                    color = MaterialTheme.colorScheme.error,
                )
            },
            confirmButton = { TextButton(onClick = { vm.confirmPermanentDelete(items) }) { Text("Slett permanent") } },
            dismissButton = { TextButton(onClick = { vm.needsPermanentDelete.value = null }) { Text("Avbryt") } },
        )
    }

    pendingDelete?.let { items ->
        val hidden = items.count { it.file != null }
        val normal = items.size - hidden
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Slette ${items.size} ${if (items.size == 1) "element" else "elementer"}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Totalt ${formatSize(items.sumOf { it.size })}")
                    if (normal > 0) Text("$normal flyttes til papirkurven (kan gjenopprettes i 30 dager).")
                    if (hidden > 0) Text(
                        "$hidden ligger i skjulte mapper og slettes PERMANENT.",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    items.forEach { selection.remove(it.key) }
                    val sender = vm.prepareDelete(items)
                    if (sender != null) trashLauncher.launch(IntentSenderRequest.Builder(sender).build())
                    else vm.reload()
                }) { Text("Slett") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Avbryt") } },
        )
    }

    if (showInfo) InfoDialog(vm = vm, onDismiss = { showInfo = false })
    sendTo?.let { SendToNetworkDialog(vm, it) { sendTo = null } }
}

@Composable
private fun SelectionBar(
    count: Int,
    bytes: Long,
    onClose: () -> Unit,
    onSelectAll: () -> Unit,
    onShare: () -> Unit,
    onSend: () -> Unit,
    onDelete: () -> Unit,
) {
    TopAppBar(
        navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Avslutt valg") } },
        title = {
            Column {
                Text("$count valgt", fontWeight = FontWeight.SemiBold)
                Text(formatSize(bytes), fontSize = 11.sp, color = Color.Gray)
            }
        },
        actions = {
            IconButton(onClick = onSelectAll) { Icon(Icons.Filled.SelectAll, "Velg alle") }
            IconButton(onClick = onShare) { Icon(Icons.Filled.Share, "Del") }
            IconButton(onClick = onSend) { Icon(Icons.Filled.CloudUpload, "Send til nettverksmappe") }
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Slett") }
        },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Gold.copy(alpha = 0.22f)),
    )
}

@Composable
private fun PermissionScreen(onRequest: () -> Unit, onOpenSettings: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Media Vault", style = MaterialTheme.typography.headlineMedium, color = Gold)
            Spacer(Modifier.height(16.dp))
            Text(
                "Appen trenger tilgang til bilder og videoer for å vise alt på telefonen. " +
                    "Velg «Tillat alle» når Android spør.",
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = onRequest) { Text("Gi tilgang") }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onOpenSettings) { Text("Åpne app-innstillinger") }
        }
    }
}

@Composable
private fun InfoDialog(vm: MediaViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val access by vm.access.collectAsStateWithLifecycle()
    val all by vm.allItems.collectAsStateWithLifecycle()
    val includeHidden by vm.includeHidden.collectAsStateWithLifecycle()
    val scanning by vm.hiddenScanning.collectAsStateWithLifecycle()
    var doc by remember { mutableIntStateOf(0) } // 0 = ingen, 1 = bruksanvisning, 2 = endringslogg
    var netShares by remember { mutableStateOf(false) }
    if (netShares) ManageSharesDialog(vm) { netShares = false }
    val changelog = rememberChangelog()
    when (doc) {
        1 -> DocDialog("Bruksanvisning", USER_GUIDE) { doc = 0 }
        2 -> DocDialog("Endringslogg", changelog) { doc = 0 }
    }

    val images = all.count { !it.isVideo }
    val videos = all.size - images
    val hiddenCount = all.count { it.hidden }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Media Vault v${BuildConfig.VERSION_NAME}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Alle bilder og videoer på telefonen samlet: kamera, skjermbilder og bilder fra apper.")
                Text("$images bilder · $videos videoer · ${formatSize(all.sumOf { it.size })}")
                if (hiddenCount > 0) Text("Herav $hiddenCount fra skjulte mapper", color = Color.Gray)
                HorizontalDivider()
                Text("Tilgang til bilder/video: " + when {
                    access.full -> "Full"
                    access.partial -> "Kun utvalgte"
                    else -> "Ingen"
                })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Ta med skjulte mapper (.nomedia)")
                        Text(
                            if (access.allFiles) "Tilgang til alle filer: gitt" else "Krever «Tilgang til alle filer»",
                            fontSize = 12.sp, color = Color.Gray,
                        )
                    }
                    Switch(checked = includeHidden && access.allFiles, onCheckedChange = { on ->
                        if (on && !access.allFiles) {
                            context.startActivity(
                                Intent(
                                    Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                    Uri.parse("package:${context.packageName}"),
                                )
                            )
                            vm.setIncludeHidden(true)
                        } else vm.setIncludeHidden(on)
                    })
                }
                OutlinedButton(
                    onClick = { vm.reload(rescanHidden = true) },
                    enabled = access.allFiles && includeHidden && !scanning,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (scanning) "Skanner …" else "Skann skjulte mapper på nytt") }
                HorizontalDivider()
                OutlinedButton(onClick = { netShares = true }, modifier = Modifier.fillMaxWidth()) { Text("Nettverksmapper") }
                HorizontalDivider()
                SkinPicker(vm)
                HorizontalDivider()
                UpdateSection(vm)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { doc = 1 }, modifier = Modifier.weight(1f)) { Text("Bruksanvisning") }
                    OutlinedButton(onClick = { doc = 2 }, modifier = Modifier.weight(1f)) { Text("Endringslogg") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Lukk") } },
        modifier = Modifier.background(Color.Transparent),
    )
}

@Composable
private fun UpdateSection(vm: MediaViewModel) {
    val context = LocalContext.current
    val state by vm.updateState.collectAsStateWithLifecycle()
    val current = BuildConfig.VERSION_NAME

    Text("Oppdateringer", fontWeight = FontWeight.SemiBold)
    when (val s = state) {
        is UpdateState.Idle, is UpdateState.UpToDate, is UpdateState.Error, is UpdateState.Checking -> {
            when (s) {
                is UpdateState.UpToDate -> Text("Du har nyeste versjon (v$current).", fontSize = 13.sp)
                is UpdateState.Error -> Text(s.message, fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                else -> Text("Du har v$current.", fontSize = 13.sp, color = Color.Gray)
            }
            OutlinedButton(
                onClick = { vm.checkForUpdate(current) },
                enabled = s !is UpdateState.Checking,
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (s is UpdateState.Checking) "Sjekker …" else "Se etter oppdateringer") }
        }
        is UpdateState.Available -> {
            Text("Ny versjon: v${s.info.version} (du har v$current)", color = Gold, fontWeight = FontWeight.SemiBold)
            if (s.info.notes.isNotBlank()) {
                Text(s.info.notes.take(600), fontSize = 12.sp, color = Color.Gray)
            }
            Button(
                onClick = {
                    if (vm.canInstallUpdates()) vm.downloadAndInstall(s.info)
                    else context.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:${context.packageName}"),
                        )
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (vm.canInstallUpdates()) "Last ned og installer (${formatSize(s.info.size)})" else "Gi lov til å installere først") }
            if (!vm.canInstallUpdates()) Text(
                "Første gang må du tillate at Media Vault installerer apper. Kom tilbake hit etterpå.",
                fontSize = 12.sp, color = Color.Gray,
            )
        }
        is UpdateState.Downloading -> {
            Text("Laster ned v${s.info.version} …", fontSize = 13.sp)
            LinearProgressIndicator(progress = { s.progress }, modifier = Modifier.fillMaxWidth())
        }
        is UpdateState.Installing -> {
            Text("Installerer v${s.info.version}. Bekreft i dialogen fra Android hvis den dukker opp.", fontSize = 13.sp)
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun SkinPicker(vm: MediaViewModel) {
    val current by vm.skin.collectAsStateWithLifecycle()
    Text("Utseende", fontWeight = FontWeight.SemiBold)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Skin.entries.forEach { sk ->
            val st = skinStyle(sk)
            val selected = sk == current
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable { vm.setSkin(sk) }.padding(2.dp),
            ) {
                Box(
                    Modifier.size(38.dp)
                        .border(if (selected) 3.dp else 1.dp, if (selected) Gold else Color.Gray, CircleShape)
                        .padding(4.dp)
                        .background(
                            st.rainbow?.let { Brush.sweepGradient(it + it.first()) }
                                ?: Brush.linearGradient(listOf(st.scheme.background, st.accent)),
                            CircleShape,
                        ),
                )
                Text(sk.label, fontSize = 10.sp, color = if (selected) Gold else Color.Gray)
            }
        }
    }
}

/** Rutestørrelser i galleriet (minste bredde per rute). */
private val GRID_SIZES = listOf(72.dp, 96.dp, 128.dp, 176.dp)

private fun tabIcon(t: Tab) = when (t) {
    Tab.GALLERY -> Icons.Filled.PhotoLibrary
    Tab.SOURCES -> Icons.Filled.FolderSpecial
    Tab.FILES -> Icons.Filled.Folder
    Tab.CLEANUP -> Icons.Filled.CleaningServices
    Tab.STATS -> Icons.Filled.Insights
}
