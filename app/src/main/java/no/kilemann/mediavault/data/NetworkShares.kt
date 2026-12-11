package no.kilemann.mediavault.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.protocol.commons.EnumWithValue
import com.hierynomus.security.bc.BCSecurityProvider
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.share.DiskShare
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.security.KeyStore
import java.util.EnumSet
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** En nettverksmappe (SMB-deling) på PC eller Linux, f.eks. \\192.168.1.20\Bilder. */
data class NetShare(
    val id: String,
    val name: String,
    val host: String,
    val share: String,
    val user: String,
    val domain: String = "",
) {
    val label: String get() = "\\\\$host\\$share"
}

/** Lagrer delinger i appens egne innstillinger. Passord krypteres med en nøkkel i Android Keystore. */
class ShareStore(context: Context) {

    private val prefs = context.getSharedPreferences("netshares", Context.MODE_PRIVATE)
    private val alias = "mediavault_smb"

    fun list(): List<NetShare> = runCatching {
        val arr = JSONArray(prefs.getString("shares", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            NetShare(
                id = o.getString("id"), name = o.optString("name"), host = o.getString("host"),
                share = o.getString("share"), user = o.optString("user"), domain = o.optString("domain"),
            )
        }
    }.getOrDefault(emptyList())

    private fun saveList(list: List<NetShare>) {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(
                JSONObject().put("id", s.id).put("name", s.name).put("host", s.host)
                    .put("share", s.share).put("user", s.user).put("domain", s.domain),
            )
        }
        prefs.edit().putString("shares", arr.toString()).apply()
    }

    /** Lagre ny eller endret deling. [password] = null betyr «behold lagret passord». */
    fun save(share: NetShare, password: String?): NetShare {
        val s = if (share.id.isEmpty()) share.copy(id = UUID.randomUUID().toString()) else share
        saveList(list().filterNot { it.id == s.id } + s)
        if (password != null) prefs.edit().putString("pw_${s.id}", encrypt(password)).apply()
        return s
    }

    /** Fjerner delingen fra appen (rører ikke maskinen). */
    fun remove(id: String) {
        saveList(list().filterNot { it.id == id })
        prefs.edit().remove("pw_$id").apply()
    }

    fun password(id: String): String = prefs.getString("pw_$id", null)?.let { runCatching { decrypt(it) }.getOrNull() } ?: ""

    var lastTarget: Pair<String, String>?
        get() = prefs.getString("lastShare", null)?.let { it to (prefs.getString("lastPath", "") ?: "") }
        set(v) = prefs.edit().putString("lastShare", v?.first).putString("lastPath", v?.second).apply()

    // ---- Kryptering (AES-GCM, nøkkelen forlater aldri Android Keystore) ----

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return gen.generateKey()
    }

    private fun encrypt(plain: String): String {
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val data = c.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(data, Base64.NO_WRAP)
    }

    private fun decrypt(stored: String): String {
        val (iv, data) = stored.split(":").map { Base64.decode(it, Base64.NO_WRAP) }
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv)) }
        return String(c.doFinal(data), Charsets.UTF_8)
    }
}

/** Navn på nettverksmappa: aldri overskrive, men finne «navn (2).jpg», «navn (3).jpg» … */
object RemoteNames {
    fun join(dir: String, name: String): String =
        if (dir.isEmpty()) name else dir.trimEnd('\\', '/') + "\\" + name

    fun parent(dir: String): String = dir.trimEnd('\\', '/').substringBeforeLast('\\', "")

    /** [isDir] = mappe: «Ferie.2025» blir «Ferie.2025 (2)» (punktum er ikke filendelse). */
    fun freeName(name: String, isDir: Boolean = false, exists: (String) -> Boolean): String {
        if (!exists(name)) return name
        val dot = if (isDir) name.length else name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        val base = name.substring(0, dot)
        val ext = name.substring(dot)
        var n = 2
        while (exists("$base ($n)$ext")) n++
        return "$base ($n)$ext"
    }
}

/**
 * Noe som skal sendes: navn, størrelse og hvordan det leses fra telefonen (bare lesing).
 * [relDir] = undermappe på maskinen (f.eks. «Ferie\\Dag 1») når en hel mappe sendes.
 */
class UploadSource(val name: String, val size: Long, val relDir: String = "", val open: () -> InputStream?)

class UploadResult(val sent: Int, val renamed: List<Pair<String, String>>, val failed: List<Pair<String, String>>, val cancelled: Boolean)

/** SMB-klient (SMB2/3) via smbj. Bouncy Castle gir MD4, som NTLM-innlogging trenger og Android mangler. */
object SmbClientHelper {

    private val config: SmbConfig = SmbConfig.builder()
        .withSecurityProvider(BCSecurityProvider())
        .withTimeout(30, TimeUnit.SECONDS)
        .withSoTimeout(30, TimeUnit.SECONDS)
        .build()

    fun <T> withShare(s: NetShare, password: String, block: (DiskShare) -> T): T =
        SMBClient(config).use { client ->
            client.connect(s.host).use { conn ->
                val auth = if (s.user.isBlank() && password.isEmpty()) AuthenticationContext.guest()
                else AuthenticationContext(s.user, password.toCharArray(), s.domain.ifBlank { null })
                val session = conn.authenticate(auth)
                (session.connectShare(s.share) as DiskShare).use { block(it) }
            }
        }

    /** Undermapper i [dir] (bare lesing). */
    fun listDirs(s: NetShare, password: String, dir: String): List<String> = withShare(s, password) { share ->
        share.list(dir)
            .filter { it.fileName != "." && it.fileName != ".." }
            .filter { EnumWithValue.EnumUtils.isSet(it.fileAttributes, FileAttributes.FILE_ATTRIBUTE_DIRECTORY) }
            .filter { !EnumWithValue.EnumUtils.isSet(it.fileAttributes, FileAttributes.FILE_ATTRIBUTE_HIDDEN) }
            .map { it.fileName }
            .sortedBy { it.lowercase() }
    }

    /** Prøver å logge inn og lese rotmappa. Returnerer feilmelding eller null hvis OK. */
    fun test(s: NetShare, password: String): String? = runCatching { listDirs(s, password, ""); null }
        .getOrElse { friendlyError(it) }

    fun friendlyError(e: Throwable): String {
        val m = (e.message ?: e.javaClass.simpleName)
        return when {
            "LOGON_FAILURE" in m -> "Feil brukernavn eller passord"
            "BAD_NETWORK_NAME" in m -> "Fant ikke delingen – sjekk delingsnavnet"
            "ACCESS_DENIED" in m -> "Ingen tilgang – sjekk rettighetene på delingen"
            "UnknownHost" in m || "UnresolvedAddress" in m -> "Fant ikke maskinen – sjekk adressen"
            "timed out" in m.lowercase() || "Connect" in m -> "Får ikke kontakt – er maskinen på og på samme nett?"
            else -> m
        }
    }

    /**
     * Sender filer til [dir] på delingen. Overskriver ALDRI: filer opprettes med FILE_CREATE, som feiler
     * hvis navnet finnes, og ledig navn velges først. Filene på telefonen bare leses.
     * Avbrytes en fil midt i, slettes bare den uferdige fila appen selv har laget.
     */
    suspend fun upload(
        s: NetShare,
        password: String,
        dir: String,
        sources: List<UploadSource>,
        onProgress: (index: Int, name: String, done: Long, total: Long) -> Unit,
    ): UploadResult {
        val job = currentCoroutineContext()[Job]
        val total = sources.sumOf { it.size.coerceAtLeast(0) }
        var done = 0L
        var sent = 0
        val renamed = ArrayList<Pair<String, String>>()
        val failed = ArrayList<Pair<String, String>>()
        var cancelled = false
        withShare(s, password) { share ->
            // Hele mapper: toppmappa får ledig navn («Ferie (2)» hvis «Ferie» finnes), undermapper lages ved behov
            val topNames = HashMap<String, String>()
            val madeDirs = HashSet<String>()
            fun exists(p: String) = share.folderExists(p) || share.fileExists(p)
            fun targetDir(rel: String): String {
                if (rel.isEmpty()) return dir
                val top = rel.substringBefore('\\')
                val chosen = topNames.getOrPut(top) { RemoteNames.freeName(top, isDir = true) { exists(RemoteNames.join(dir, it)) } }
                return RemoteNames.join(dir, chosen + rel.removePrefix(top))
            }
            fun ensureDir(target: String) {
                if (target == dir || target in madeDirs) return
                ensureDir(RemoteNames.parent(target).takeIf { it.length >= dir.length } ?: dir)
                if (!share.folderExists(target)) share.mkdir(target)
                madeDirs += target
            }
            for ((i, src) in sources.withIndex()) {
                if (job?.isActive == false) { cancelled = true; break }
                onProgress(i, src.name, done, total)
                val folder = try {
                    targetDir(src.relDir).also { ensureDir(it) }
                } catch (e: Throwable) {
                    failed += src.name to friendlyError(e); continue
                }
                val name = RemoteNames.freeName(src.name) { share.fileExists(RemoteNames.join(folder, it)) }
                val path = RemoteNames.join(folder, name)
                var created = false
                try {
                    val input = src.open() ?: error("Kunne ikke lese fila på telefonen")
                    input.use { inp ->
                        share.openFile(
                            path, EnumSet.of(AccessMask.GENERIC_WRITE), null,
                            SMB2ShareAccess.ALL, SMB2CreateDisposition.FILE_CREATE, null,
                        ).use { f ->
                            created = true
                            f.outputStream.use { out ->
                                val buf = ByteArray(256 * 1024)
                                while (true) {
                                    if (job?.isActive == false) throw kotlinx.coroutines.CancellationException()
                                    val n = inp.read(buf)
                                    if (n < 0) break
                                    out.write(buf, 0, n)
                                    done += n
                                    onProgress(i, src.name, done, total)
                                }
                            }
                        }
                    }
                    sent++
                    if (name != src.name) renamed += src.name to name
                } catch (e: Throwable) {
                    // Rydd bort bare den uferdige fila vi selv opprettet
                    if (created) runCatching { share.rm(path) }
                    if (e is kotlinx.coroutines.CancellationException) { cancelled = true; break }
                    failed += src.name to friendlyError(e)
                }
            }
        }
        return UploadResult(sent, renamed, failed, cancelled)
    }
}
