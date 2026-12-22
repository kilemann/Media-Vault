@file:OptIn(ExperimentalFoundationApi::class)

package no.kilemann.mediavault.ui

import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import no.kilemann.mediavault.data.ExternalOpen
import no.kilemann.mediavault.data.FileItem
import no.kilemann.mediavault.data.FileTypes
import no.kilemann.mediavault.data.MediaViewModel
import no.kilemann.mediavault.data.RecentEntry
import no.kilemann.mediavault.data.RemoteEntry
import java.io.File

/** «Nylig»: favoritter øverst, så sist åpnede filer. Trykk åpner, langt trykk fjerner fra lista. */
@Composable
fun RecentScreen(vm: MediaViewModel, onOpen: (FileItem) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val recent by vm.recent.collectAsStateWithLifecycle()
    val favorites by vm.favorites.collectAsStateWithLifecycle()
    val shares by vm.shares.collectAsStateWithLifecycle()
    val favKeys = favorites.map { it.key }.toSet()

    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_LONG).show()

    fun open(e: RecentEntry) {
        when (e.source) {
            "net" -> {
                val share = shares.firstOrNull { it.id == e.shareId }
                    ?: return toast("Nettverksmappa er fjernet fra appen")
                vm.openFromNetwork(share, RemoteEntry(e.remotePath, e.name, false, e.size, e.time))
            }
            "ext" -> scope.launch {
                val r = withContext(Dispatchers.IO) { runCatching { ExternalOpen.prepare(context, Uri.parse(e.uri), e.mime) } }
                r.onSuccess { onOpen(it) }.onFailure {
                    toast("Media Vault har ikke lenger tilgang til denne fila. Åpne den på nytt fra appen den kom fra.")
                }
            }
            else -> {
                val f = File(e.path)
                if (e.path.isNotEmpty() && !f.exists()) return toast("Fila finnes ikke lenger")
                val kind = e.fileKind
                onOpen(
                    FileItem(
                        key = e.path.ifEmpty { e.uri }, uri = if (e.uri.isNotEmpty()) Uri.parse(e.uri) else Uri.fromFile(f),
                        path = e.path, name = e.name, dir = "", dateMs = f.lastModified(), size = if (f.exists()) f.length() else e.size,
                        mime = e.mime, kind = kind, category = FileTypes.category(kind, e.name),
                    ),
                )
            }
        }
    }

    if (recent.isEmpty() && favorites.isEmpty()) {
        Column(
            Modifier.fillMaxSize().padding(28.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Filled.History, null, Modifier.size(48.dp), tint = Gold)
            Spacer(Modifier.height(12.dp))
            Text("Filer du åpner, havner her. Trykk på stjernen når en fil er åpen for å gjøre den til favoritt.", color = Color.Gray)
        }
        return
    }

    LazyColumn(Modifier.fillMaxSize()) {
        if (favorites.isNotEmpty()) {
            item { Header("Favoritter") }
            items(favorites, key = { "f:" + it.key }) { e ->
                RecentRow(e, isFav = true, onOpen = { open(e) }, onStar = { vm.toggleFavorite(e) }, onLong = { vm.toggleFavorite(e) })
            }
        }
        if (recent.isNotEmpty()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Header("Nylig åpnet") }
                    TextButton(onClick = { vm.clearRecent() }) { Text("Tøm lista") }
                }
            }
            items(recent, key = { "r:" + it.key }) { e ->
                RecentRow(
                    e, isFav = e.key in favKeys, onOpen = { open(e) },
                    onStar = { vm.toggleFavorite(e) }, onLong = { vm.removeRecent(e.key) },
                )
            }
            item {
                Text(
                    "Hold inne for å fjerne fra lista. Fila selv slettes ikke.",
                    fontSize = 12.sp, color = Color.Gray, modifier = Modifier.padding(12.dp),
                )
            }
        }
    }
}

@Composable
private fun Header(t: String) {
    Text(t, fontWeight = FontWeight.Bold, color = Gold, modifier = Modifier.padding(start = 14.dp, top = 14.dp, bottom = 6.dp))
}

@Composable
private fun RecentRow(e: RecentEntry, isFav: Boolean, onOpen: () -> Unit, onStar: () -> Unit, onLong: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onOpen, onLongClick = onLong)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).background(CardColor, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
            Icon(fileIcon(e.fileKind), null, tint = Sky)
            if (e.source == "net") Icon(
                Icons.Filled.Computer, "Nettverk", Modifier.align(Alignment.BottomEnd).size(14.dp), tint = Gold,
            )
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(e.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(
                    when (e.source) { "net" -> "Nettverk"; "ext" -> "Fra annen app"; else -> null },
                    if (e.size >= 0) formatSize(e.size) else null,
                    formatDate(e.time),
                ).joinToString(" · "),
                fontSize = 12.sp, color = Color.Gray, maxLines = 1,
            )
        }
        IconButton(onClick = onStar) {
            Icon(if (isFav) Icons.Filled.Star else Icons.Filled.StarBorder, if (isFav) "Fjern favoritt" else "Favoritt", tint = if (isFav) Gold else Color.Gray)
        }
    }
}
