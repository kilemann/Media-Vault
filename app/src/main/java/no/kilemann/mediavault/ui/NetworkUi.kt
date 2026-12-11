package no.kilemann.mediavault.ui

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import no.kilemann.mediavault.data.FileItem
import no.kilemann.mediavault.data.MediaItem
import no.kilemann.mediavault.data.MediaViewModel
import no.kilemann.mediavault.data.NetShare
import no.kilemann.mediavault.data.RemoteNames
import no.kilemann.mediavault.data.SmbClientHelper
import no.kilemann.mediavault.data.UploadSource
import no.kilemann.mediavault.data.UploadState
import java.io.File

// ---------- Fra telefon-element til noe som kan sendes (bare lesing) ----------

fun MediaItem.toUpload(context: Context) = UploadSource(name, size) {
    file?.inputStream() ?: context.contentResolver.openInputStream(uri)
}

fun FileItem.toUpload(context: Context) = UploadSource(name, size) {
    if (uri.scheme == "content") context.contentResolver.openInputStream(uri) else File(path).inputStream()
}

// ---------- Administrer delinger ----------

@Composable
fun ManageSharesDialog(vm: MediaViewModel, onDismiss: () -> Unit) {
    val shares by vm.shares.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf<NetShare?>(null) }
    var adding by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<NetShare?>(null) }

    if (adding || editing != null) {
        ShareEditorDialog(vm, editing) { adding = false; editing = null }
        return
    }
    removing?.let { s ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text("Fjerne ${s.name.ifBlank { s.label }}?") },
            text = { Text("Delingen og det lagrede passordet fjernes fra Media Vault. Ingenting på maskinen endres.") },
            confirmButton = { TextButton(onClick = { vm.removeShare(s.id); removing = null }) { Text("Fjern") } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Avbryt") } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nettverksmapper") },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                if (shares.isEmpty()) Text(
                    "Legg til delte mapper på PC eller Linux (SMB), så kan du sende filer dit fra telefonen.",
                    color = Color.Gray, fontSize = 13.sp,
                )
                shares.forEach { s ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Icon(Icons.Filled.Computer, null, tint = Gold)
                        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                            Text(s.name.ifBlank { s.host }, fontWeight = FontWeight.Medium)
                            Text(s.label, fontSize = 12.sp, color = Color.Gray)
                        }
                        IconButton(onClick = { editing = s }) { Icon(Icons.Filled.Edit, "Endre") }
                        IconButton(onClick = { removing = s }) { Icon(Icons.Filled.Delete, "Fjern fra appen") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { adding = true }) { Text("Legg til") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Lukk") } },
    )
}

@Composable
private fun ShareEditorDialog(vm: MediaViewModel, initial: NetShare?, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var host by remember { mutableStateOf(initial?.host ?: "") }
    var share by remember { mutableStateOf(initial?.share ?: "") }
    var user by remember { mutableStateOf(initial?.user ?: "") }
    var domain by remember { mutableStateOf(initial?.domain ?: "") }
    var password by remember { mutableStateOf("") }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<String?>(null) }

    /** Godtar også \\192.168.1.20\Bilder limt inn i adressefeltet. */
    fun normalize() {
        val h = host.trim().trimStart('\\', '/').replace('/', '\\')
        if ('\\' in h) {
            host = h.substringBefore('\\')
            if (share.isBlank()) share = h.substringAfter('\\').trimEnd('\\')
        } else host = h
        share = share.trim().trim('\\', '/')
    }

    fun current() = NetShare(initial?.id ?: "", name.trim(), host.trim(), share.trim(), user.trim(), domain.trim())
    fun pw() = if (password.isEmpty() && initial != null) vm.shareStore.password(initial.id) else password

    AlertDialog(
        onDismissRequest = onDone,
        title = { Text(if (initial == null) "Ny nettverksmappe" else "Endre nettverksmappe") },
        text = {
            Column(Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Navn (f.eks. PC eller Linux)") }, singleLine = true)
                OutlinedTextField(
                    host, { host = it }, label = { Text("Adresse (IP eller maskinnavn)") }, singleLine = true,
                    placeholder = { Text("192.168.1.20") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                )
                OutlinedTextField(share, { share = it }, label = { Text("Delingsnavn") }, singleLine = true, placeholder = { Text("Bilder") })
                OutlinedTextField(user, { user = it }, label = { Text("Brukernavn") }, singleLine = true)
                OutlinedTextField(
                    password, { password = it }, singleLine = true,
                    label = { Text(if (initial == null) "Passord" else "Passord (tomt = uendret)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
                OutlinedTextField(domain, { domain = it }, label = { Text("Domene / arbeidsgruppe (valgfritt)") }, singleLine = true)
                Text(
                    "Windows: brukernavn og passord for kontoen på PC-en. Linux: Samba-brukeren (smbpasswd). " +
                        "Passordet lagres kryptert på telefonen.",
                    fontSize = 12.sp, color = Color.Gray,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        enabled = !testing && host.isNotBlank() && share.isNotBlank(),
                        onClick = {
                            normalize()
                            testing = true; testResult = null
                            val s = current(); val p = pw()
                            scope.launch {
                                val err = withContext(Dispatchers.IO) { SmbClientHelper.test(s, p) }
                                testing = false
                                testResult = err?.let { "Feil: $it" } ?: "Tilkobling OK"
                            }
                        },
                    ) { Text("Test tilkobling") }
                    if (testing) CircularProgressIndicator(Modifier.padding(start = 10.dp).size(20.dp), strokeWidth = 2.dp)
                }
                testResult?.let {
                    Text(it, color = if (it.startsWith("Feil")) MaterialTheme.colorScheme.error else Gold, fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = host.isNotBlank() && share.isNotBlank(),
                onClick = {
                    normalize()
                    vm.saveShare(current(), password.takeIf { it.isNotEmpty() || initial == null })
                    onDone()
                },
            ) { Text("Lagre") }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("Avbryt") } },
    )
}

// ---------- Send til nettverksmappe ----------

/**
 * Velg deling og mappe, og send. Overskriver aldri noe på maskinen; finnes navnet, får fila «navn (2)».
 * Filene på telefonen bare leses.
 */
@Composable
fun SendToNetworkDialog(vm: MediaViewModel, sources: List<UploadSource>, onDismiss: () -> Unit) {
    val shares by vm.shares.collectAsStateWithLifecycle()
    val state by vm.upload.collectAsStateWithLifecycle()
    var chosen by remember { mutableStateOf<NetShare?>(null) }
    var dir by remember { mutableStateOf("") }
    var manage by remember { mutableStateOf(false) }
    var refresh by remember { mutableIntStateOf(0) }

    if (manage) { ManageSharesDialog(vm) { manage = false }; return }

    // Pågående eller ferdig sending vises uansett
    when (val st = state) {
        is UploadState.Running -> {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Sender til nettverksmappe") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Fil ${st.index + 1} av ${st.count}: ${st.name}", maxLines = 2, overflow = TextOverflow.Ellipsis)
                        LinearProgressIndicator(
                            progress = { if (st.total > 0) st.done / st.total.toFloat() else 0f },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text("${formatSize(st.done)} av ${formatSize(st.total)}", fontSize = 12.sp, color = Color.Gray)
                        Text("Hold Media Vault åpen til sendingen er ferdig.", fontSize = 12.sp, color = Color.Gray)
                    }
                },
                confirmButton = { TextButton(onClick = { vm.cancelUpload() }) { Text("Avbryt") } },
            )
            return
        }
        is UploadState.Done -> {
            val r = st.result
            AlertDialog(
                onDismissRequest = { vm.clearUpload(); onDismiss() },
                title = { Text(if (r.failed.isEmpty() && !r.cancelled) "Ferdig" else "Sending avsluttet") },
                text = {
                    Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("${r.sent} ${if (r.sent == 1) "fil" else "filer"} sendt til ${st.share.label}${if (st.dir.isEmpty()) "" else "\\" + st.dir}")
                        if (r.cancelled) Text("Avbrutt. Den uferdige fila ble fjernet fra maskinen.", color = Color.Gray, fontSize = 13.sp)
                        if (r.renamed.isNotEmpty()) {
                            Text("Fikk nytt navn fordi navnet fantes fra før (ingenting ble overskrevet):", fontSize = 13.sp)
                            r.renamed.forEach { (from, to) -> Text("• $from → $to", fontSize = 12.sp, color = Color.Gray) }
                        }
                        if (r.failed.isNotEmpty()) {
                            Text("Feilet:", fontSize = 13.sp, color = MaterialTheme.colorScheme.error)
                            r.failed.forEach { (n, e) -> Text("• $n: $e", fontSize = 12.sp, color = Color.Gray) }
                        }
                    }
                },
                confirmButton = { TextButton(onClick = { vm.clearUpload(); onDismiss() }) { Text("Lukk") } },
            )
            return
        }
        UploadState.Idle -> Unit
    }

    val s = chosen
    if (s == null) {
        // Steg 1: velg maskin
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Send ${sources.size} ${if (sources.size == 1) "fil" else "filer"} til …") },
            text = {
                Column {
                    if (shares.isEmpty()) Text("Ingen nettverksmapper lagt til ennå.", color = Color.Gray)
                    shares.forEach { sh ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                chosen = sh
                                dir = vm.shareStore.lastTarget?.takeIf { it.first == sh.id }?.second ?: ""
                            }.padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Filled.Computer, null, tint = Gold)
                            Column(Modifier.padding(start = 10.dp)) {
                                Text(sh.name.ifBlank { sh.host }, fontWeight = FontWeight.Medium)
                                Text(sh.label, fontSize = 12.sp, color = Color.Gray)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { manage = true }) { Text(if (shares.isEmpty()) "Legg til" else "Administrer") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Avbryt") } },
        )
        return
    }

    // Steg 2: velg mappe på maskinen (bare lesing av mappenavn)
    val listing by produceState<Result<List<String>>?>(null, s.id, dir, refresh) {
        value = null
        value = withContext(Dispatchers.IO) { runCatching { SmbClientHelper.listDirs(s, vm.shareStore.password(s.id), dir) } }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Velg mappe") },
        text = {
            Column {
                Text(
                    s.label + if (dir.isEmpty()) "" else "\\" + dir,
                    fontSize = 12.sp, color = Gold, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                Box(Modifier.heightIn(min = 120.dp, max = 340.dp)) {
                    val l = listing
                    when {
                        l == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                        l.isFailure -> Column {
                            Text("Feil: ${SmbClientHelper.friendlyError(l.exceptionOrNull()!!)}", color = MaterialTheme.colorScheme.error, fontSize = 13.sp)
                            Spacer(Modifier.height(8.dp))
                            Row {
                                OutlinedButton(onClick = { refresh++ }) { Text("Prøv igjen") }
                                Spacer(Modifier.size(8.dp))
                                OutlinedButton(onClick = { manage = true }) { Text("Endre innlogging") }
                            }
                        }
                        else -> Column(Modifier.verticalScroll(rememberScrollState())) {
                            if (dir.isNotEmpty()) FolderLine(Icons.Filled.ArrowUpward, "Opp ett nivå") { dir = RemoteNames.parent(dir) }
                            val dirs = l.getOrDefault(emptyList())
                            if (dirs.isEmpty()) Text("Ingen undermapper", fontSize = 13.sp, color = Color.Gray, modifier = Modifier.padding(8.dp))
                            dirs.forEach { d -> FolderLine(Icons.Filled.Folder, d) { dir = RemoteNames.join(dir, d) } }
                        }
                    }
                }
                Text(
                    "Ingenting blir overskrevet. Finnes navnet, får fila «navn (2)».",
                    fontSize = 11.sp, color = Color.Gray, modifier = Modifier.padding(top = 6.dp),
                )
            }
        },
        confirmButton = {
            Button(enabled = listing?.isSuccess == true, onClick = { vm.startUpload(s, dir, sources) }) {
                Text("Send hit (${formatSize(sources.sumOf { it.size.coerceAtLeast(0) })})")
            }
        },
        dismissButton = { TextButton(onClick = { chosen = null }) { Text("Tilbake") } },
    )
}

@Composable
private fun FolderLine(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Gold, modifier = Modifier.size(20.dp))
        Text(label, modifier = Modifier.padding(start = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
