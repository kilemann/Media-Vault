package no.kilemann.mediavault.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import no.kilemann.mediavault.data.MediaItem
import no.kilemann.mediavault.data.MediaViewModel
import no.kilemann.mediavault.data.Source

private class Group(
    val title: String,
    val subtitle: String?,
    val cover: MediaItem,
    val images: Int,
    val videos: Int,
    val bytes: Long,
    val hidden: Boolean,
    val source: Source?,
    val dir: String?,
)

private class SourcesData(val sources: List<Group>, val dirs: List<Group>)

private fun group(title: String, subtitle: String?, list: List<MediaItem>, source: Source?, dir: String?) = Group(
    title = title,
    subtitle = subtitle,
    cover = list.maxBy { it.dateMs },
    images = list.count { !it.isVideo },
    videos = list.count { it.isVideo },
    bytes = list.sumOf { it.size },
    hidden = list.all { it.hidden },
    source = source,
    dir = dir,
)

@Composable
fun SourcesScreen(vm: MediaViewModel, onPicked: () -> Unit) {
    val all by vm.allItems.collectAsStateWithLifecycle()
    val data by produceState(SourcesData(emptyList(), emptyList()), all) {
        value = withContext(Dispatchers.Default) {
            val sources = all.groupBy { it.source }.entries
                .sortedBy { it.key.ordinal }
                .map { (s, l) -> group(s.label, null, l, s, null) }
            val dirs = all.groupBy { it.dir }.entries
                .sortedByDescending { it.value.size }
                .map { (d, l) ->
                    val name = d.trimEnd('/').substringAfterLast('/').ifEmpty { "(rot)" }
                    group(name, d.ifEmpty { "/" }, l, null, d)
                }
            SourcesData(sources, dirs)
        }
    }

    LazyColumn(Modifier.fillMaxSize()) {
        item { SectionTitle("Kilder") }
        items(data.sources, key = { "s:" + it.title }) { g ->
            GroupRow(g) { vm.showSource(g.source); onPicked() }
        }
        item { SectionTitle("Mapper") }
        items(data.dirs, key = { "d:" + (it.dir ?: "") }) { g ->
            GroupRow(g) { vm.showDir(g.dir); onPicked() }
        }
    }
}

@Composable
private fun SectionTitle(t: String) {
    Text(t, fontWeight = FontWeight.Bold, color = Gold, modifier = Modifier.padding(start = 14.dp, top = 16.dp, bottom = 6.dp))
}

@Composable
private fun GroupRow(g: Group, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MediaThumb(g.cover, Modifier.size(56.dp).clip(RoundedCornerShape(6.dp)))
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(g.title, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (g.hidden) Icon(
                    Icons.Filled.VisibilityOff, "Skjult", Modifier.padding(start = 6.dp).size(14.dp), tint = Color.Gray,
                )
            }
            g.subtitle?.let {
                Text(it, fontSize = 11.sp, color = Color.Gray, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                listOfNotNull(
                    g.images.takeIf { it > 0 }?.let { "$it bilder" },
                    g.videos.takeIf { it > 0 }?.let { "$it videoer" },
                    formatSize(g.bytes),
                ).joinToString(" · "),
                fontSize = 12.sp, color = Color.Gray,
            )
        }
    }
}
