package no.kilemann.mediavault.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import no.kilemann.mediavault.BuildConfig
import no.kilemann.mediavault.R
import no.kilemann.mediavault.data.MediaViewModel
import no.kilemann.mediavault.data.UpdateState
import java.util.Locale

/** (i)-sida: info, innstillinger og hjelp, gruppert i kort som Androids egne innstillinger. */
@Composable
internal fun InfoScreen(vm: MediaViewModel, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val access by vm.access.collectAsStateWithLifecycle()
    val all by vm.allItems.collectAsStateWithLifecycle()
    val includeHidden by vm.includeHidden.collectAsStateWithLifecycle()
    val scanning by vm.hiddenScanning.collectAsStateWithLifecycle()
    val shares by vm.shares.collectAsStateWithLifecycle()
    val update by vm.updateState.collectAsStateWithLifecycle()

    var doc by remember { mutableIntStateOf(0) } // 0 = ingen, 1 = bruksanvisning, 2 = endringslogg
    var netShares by remember { mutableStateOf(false) }
    if (netShares) ManageSharesDialog(vm) { netShares = false }
    val changelog = rememberChangelog()
    when (doc) {
        1 -> DocDialog("Bruksanvisning", USER_GUIDE) { doc = 0 }
        2 -> DocDialog("Endringslogg", changelog) { doc = 0 }
    }

    fun openAllFilesSettings() = context.startActivity(
        Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${context.packageName}")),
    )
    fun openAppSettings() = context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Lukk") }
                    Text("Om Media Vault", style = MaterialTheme.typography.titleLarge)
                }
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp).padding(bottom = 24.dp)
                        .widthIn(max = 720.dp).align(Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    // ---- Topp: logo, navn, versjon ----
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(72.dp).clip(RoundedCornerShape(18.dp))
                                .background(Brush.verticalGradient(listOf(Color(0xFF1B2A44), Color(0xFF0A1120)))),
                        ) {
                            Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.fillMaxSize())
                        }
                        Column(Modifier.padding(start = 16.dp)) {
                            Text("Media Vault", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text("Versjon ${BuildConfig.VERSION_NAME}", color = Color.Gray)
                            if (update is UpdateState.Available) Text(
                                "Ny versjon tilgjengelig", color = Gold, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
                            )
                        }
                    }
                    Text(
                        "Alle bilder, videoer og filer på telefonen samlet – med rydding, statistikk og nettverksmapper.",
                        fontSize = 14.sp, color = Color.Gray,
                    )

                    Section("Oppdatering") { UpdateSection(vm) }

                    Section("Bibliotek") {
                        val images = all.count { !it.isVideo }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatTile("%,d".format(Locale.forLanguageTag("nb-NO"), images), "bilder", Modifier.weight(1f))
                            StatTile("%,d".format(Locale.forLanguageTag("nb-NO"), all.size - images), "videoer", Modifier.weight(1f))
                            StatTile(formatSize(all.sumOf { it.size }), "totalt", Modifier.weight(1f))
                        }
                        val hidden = all.count { it.hidden }
                        if (hidden > 0) Text(
                            "Herav $hidden fra skjulte mapper", fontSize = 12.sp, color = Color.Gray,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }

                    Section("Tilganger") {
                        SettingRow(
                            Icons.Filled.PhotoLibrary, "Bilder og video",
                            when { access.full -> "Full tilgang"; access.partial -> "Bare utvalgte bilder"; else -> "Ingen tilgang" },
                            trailing = if (!access.full) ({ TextButton(onClick = ::openAppSettings) { Text("Endre") } }) else null,
                        )
                        RowDivider()
                        SettingRow(
                            Icons.Filled.FolderOpen, "Alle filer",
                            if (access.allFiles) "Gitt – brukes av Filer og skjulte mapper" else "Ikke gitt – trengs for Filer og skjulte mapper",
                            trailing = if (!access.allFiles) ({ TextButton(onClick = ::openAllFilesSettings) { Text("Gi tilgang") } }) else null,
                        )
                    }

                    Section("Skjulte mapper") {
                        SettingRow(
                            Icons.Filled.VisibilityOff, "Ta med skjulte mapper",
                            "Mapper med .nomedia, f.eks. sendte WhatsApp-bilder",
                            onClick = { vm.setIncludeHidden(!includeHidden) },
                            trailing = {
                                Switch(checked = includeHidden && access.allFiles, onCheckedChange = { on ->
                                    if (on && !access.allFiles) openAllFilesSettings()
                                    vm.setIncludeHidden(on)
                                })
                            },
                        )
                        RowDivider()
                        SettingRow(
                            Icons.Filled.Refresh, "Skann på nytt",
                            if (scanning) "Skanner …" else "Finn nye skjulte mapper (kjøres ellers bare første gang)",
                            enabled = access.allFiles && includeHidden && !scanning,
                            onClick = { vm.reload(rescanHidden = true) },
                            trailing = if (scanning) ({ CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) }) else null,
                        )
                    }

                    Section("Nettverksmapper") {
                        SettingRow(
                            Icons.Filled.Computer, "PC og Linux (SMB)",
                            when (shares.size) {
                                0 -> "Ingen lagt til"
                                1 -> shares[0].name.ifBlank { shares[0].label }
                                else -> "${shares.size} maskiner: " + shares.joinToString { it.name.ifBlank { it.host } }
                            },
                            onClick = { netShares = true },
                            trailing = { Chevron() },
                        )
                    }

                    Section("Utseende") { SkinPicker(vm) }

                    Section("Hjelp") {
                        SettingRow(Icons.Filled.Description, "Bruksanvisning", "Slik bruker du appen", onClick = { doc = 1 }, trailing = { Chevron() })
                        RowDivider()
                        SettingRow(Icons.Filled.History, "Endringslogg", "Hva er nytt i hver versjon", onClick = { doc = 2 }, trailing = { Chevron() })
                    }

                    Text(
                        "Privat app · jobber bare når den er åpen · endrer aldri filene dine uten at du bekrefter",
                        fontSize = 11.sp, color = Color.Gray, modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Text(
            title, color = Gold, fontWeight = FontWeight.SemiBold, fontSize = 13.sp,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
        )
        Surface(shape = RoundedCornerShape(16.dp), color = CardColor, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), content = content)
        }
    }
}

@Composable
private fun SettingRow(
    icon: ImageVector,
    title: String,
    subtitle: String?,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val alpha = if (enabled) 1f else 0.45f
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null && enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Sky.copy(alpha = alpha), modifier = Modifier.size(22.dp))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha))
            if (subtitle != null) Text(subtitle, fontSize = 12.sp, color = Color.Gray.copy(alpha = alpha), maxLines = 2)
        }
        trailing?.invoke()
    }
}

@Composable
private fun RowDivider() = HorizontalDivider(Modifier.padding(start = 36.dp), color = Color.Gray.copy(alpha = 0.2f))

@Composable
private fun Chevron() = Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = Color.Gray)

@Composable
private fun StatTile(value: String, label: String, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.background.copy(alpha = 0.5f)).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(value, fontWeight = FontWeight.Bold, fontSize = 18.sp, fontFamily = FontFamily.Monospace, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(label, fontSize = 12.sp, color = Color.Gray)
    }
}
