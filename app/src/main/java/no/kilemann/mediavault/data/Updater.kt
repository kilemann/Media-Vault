package no.kilemann.mediavault.data

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.widget.Toast
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

object Versions {
    /** true hvis [remote] er nyere enn [local] (MAJOR.MINOR.PATCH, ev. med «v» foran). */
    fun isNewer(remote: String, local: String): Boolean {
        val r = remote.removePrefix("v").split('.').map { it.toIntOrNull() ?: 0 }
        val l = local.removePrefix("v").split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(r.size, l.size)) {
            val a = r.getOrElse(i) { 0 }
            val b = l.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }
}

data class ReleaseInfo(val version: String, val apkUrl: String, val notes: String, val size: Long)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: ReleaseInfo) : UpdateState
    data class Downloading(val info: ReleaseInfo, val progress: Float) : UpdateState
    data class Installing(val info: ReleaseInfo) : UpdateState
    data class Error(val message: String) : UpdateState
}

/**
 * Sjekker GitHub-releases for kilemann/Media-Vault og installerer ny APK med PackageInstaller.
 * Nettverk brukes bare når du trykker «Se etter oppdateringer», og ellers høyst én gang i døgnet.
 */
class Updater(private val context: Context) {

    private val api = "https://api.github.com/repos/kilemann/Media-Vault/releases/latest"
    private val apkName = "MediaVault.apk"
    private val prefs = context.getSharedPreferences("mediavault", Context.MODE_PRIVATE)

    var lastCheckMs: Long
        get() = prefs.getLong("lastUpdateCheck", 0L)
        set(v) = prefs.edit().putLong("lastUpdateCheck", v).apply()

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "MediaVault-Android")
        }

    fun fetchLatest(): ReleaseInfo {
        val c = open(api)
        c.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            if (c.responseCode != 200) throw IllegalStateException("GitHub svarte ${c.responseCode}")
            val json = JSONObject(c.inputStream.bufferedReader().use { it.readText() })
            val version = json.getString("tag_name").removePrefix("v")
            val assets = json.getJSONArray("assets")
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.getString("name") == apkName) {
                    return ReleaseInfo(
                        version = version,
                        apkUrl = a.getString("browser_download_url"),
                        notes = json.optString("body", "").trim(),
                        size = a.optLong("size", 0L),
                    )
                }
            }
            throw IllegalStateException("Fant ikke $apkName i siste versjon")
        } finally {
            c.disconnect()
        }
    }

    fun isNewer(remote: String, local: String): Boolean = Versions.isNewer(remote, local)

    suspend fun download(info: ReleaseInfo, onProgress: (Float) -> Unit): File {
        val target = File(context.cacheDir, "update.apk")
        val c = open(info.apkUrl)
        try {
            if (c.responseCode != 200) throw IllegalStateException("Nedlasting feilet (${c.responseCode})")
            val total = c.contentLengthLong.takeIf { it > 0 } ?: info.size
            var done = 0L
            c.inputStream.use { input ->
                target.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) onProgress(done.toFloat() / total)
                    }
                }
            }
        } finally {
            c.disconnect()
        }
        return target
    }

    /** Om Android har gitt appen lov til å installere apper (må slås på én gang i innstillinger). */
    fun canInstall(): Boolean = context.packageManager.canRequestPackageInstalls()

    fun install(apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            // Ber om oppdatering uten ekstra bekreftelse; Android avgjør selv om det tillates.
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            apk.inputStream().use { input ->
                session.openWrite("base.apk", 0, apk.length()).use { out ->
                    input.copyTo(out)
                    session.fsync(out)
                }
            }
            val intent = Intent(context, InstallReceiver::class.java)
            val pending = PendingIntent.getBroadcast(
                context, id, intent, PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            session.commit(pending.intentSender)
        }
    }
}

/** Mottar svar fra PackageInstaller: viser bekreftelsesdialogen hvis Android krever det. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -999)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) ?: return
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(confirm)
            }
            PackageInstaller.STATUS_SUCCESS -> Unit // appen startes på nytt av systemet ved neste åpning
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "ukjent feil"
                Toast.makeText(context, "Oppdatering feilet: $msg", Toast.LENGTH_LONG).show()
            }
        }
    }
}
