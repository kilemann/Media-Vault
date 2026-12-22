package no.kilemann.mediavault

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import no.kilemann.mediavault.data.ExternalOpen
import no.kilemann.mediavault.data.FileItem
import no.kilemann.mediavault.data.MediaRepository
import no.kilemann.mediavault.data.RecentStore
import no.kilemann.mediavault.data.toRecent
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import no.kilemann.mediavault.ui.FileViewer
import no.kilemann.mediavault.ui.MediaVaultTheme
import no.kilemann.mediavault.ui.Skin
import no.kilemann.mediavault.ui.skinStyle
import android.graphics.Color as AColor

/**
 * «Åpne med Media Vault» fra andre apper (Filer, Gmail, Drive …).
 * Viser fila med Media Vaults egne lesere. Bare lesing: ingen sletting, utpakking eller endring av originalen.
 */
class ViewerActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val skin = Skin.entries.firstOrNull { it.name == MediaRepository(this).skinName } ?: Skin.DARK
        val bar = if (skinStyle(skin).light) SystemBarStyle.light(AColor.TRANSPARENT, AColor.TRANSPARENT)
        else SystemBarStyle.dark(AColor.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = bar)

        val uri: Uri? = intent?.data ?: intent?.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        val type = intent?.type

        setContent {
            MediaVaultTheme(skin) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (uri == null) {
                        Message("Fant ingen fil å åpne.") { finish() }
                        return@Surface
                    }
                    val item by produceState<Result<FileItem>?>(null, uri) {
                        value = withContext(Dispatchers.IO) {
                            runCatching { ExternalOpen.prepare(this@ViewerActivity, uri, type) }
                        }
                    }
                    val r = item
                    when {
                        r == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        r.isFailure -> Message("Kunne ikke åpne fila: ${r.exceptionOrNull()?.message ?: "ukjent feil"}") { finish() }
                        else -> {
                            val f = r.getOrThrow()
                            // Husk den opprinnelige adressen (ikke den midlertidige kopien), så den kan åpnes igjen fra «Nylig»
                            val entry = remember(f) { f.toRecent("ext") }
                            val store = remember { RecentStore(this@ViewerActivity) }
                            var fav by remember { mutableStateOf(store.isFavorite(entry.key)) }
                            LaunchedEffect(entry.key) { store.add(entry) }
                            FileViewer(
                                item = f,
                                onClose = { finish() },
                                onDelete = null,
                                onChanged = {},
                                external = true,
                                isFavorite = fav,
                                onToggleFavorite = { store.toggleFavorite(entry); fav = store.isFavorite(entry.key) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun Message(text: String, onClose: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onClose) { Text("Lukk") }
    }
}
