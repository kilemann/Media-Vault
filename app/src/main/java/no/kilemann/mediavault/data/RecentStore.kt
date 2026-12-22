package no.kilemann.mediavault.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * En fil i «Nylig» eller «Favoritter». Bare en henvisning – fila selv endres eller kopieres ikke.
 * [source]: "local" (på telefonen), "ext" (åpnet fra annen app), "net" (nettverksmappe).
 */
data class RecentEntry(
    val key: String,
    val name: String,
    val mime: String,
    val kind: String,
    val size: Long,
    val source: String,
    val path: String = "",
    val uri: String = "",
    val shareId: String = "",
    val remotePath: String = "",
    val time: Long = System.currentTimeMillis(),
) {
    val fileKind: FileKind get() = runCatching { FileKind.valueOf(kind) }.getOrDefault(FileKind.OTHER)

    fun toJson(): JSONObject = JSONObject()
        .put("key", key).put("name", name).put("mime", mime).put("kind", kind).put("size", size)
        .put("source", source).put("path", path).put("uri", uri).put("shareId", shareId)
        .put("remotePath", remotePath).put("time", time)

    companion object {
        fun fromJson(o: JSONObject) = RecentEntry(
            key = o.getString("key"), name = o.optString("name"), mime = o.optString("mime"),
            kind = o.optString("kind", "OTHER"), size = o.optLong("size", -1), source = o.optString("source", "local"),
            path = o.optString("path"), uri = o.optString("uri"), shareId = o.optString("shareId"),
            remotePath = o.optString("remotePath"), time = o.optLong("time"),
        )

        fun listToJson(list: List<RecentEntry>): String = JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()

        fun listFromJson(s: String?): List<RecentEntry> = runCatching {
            val a = JSONArray(s ?: "[]")
            (0 until a.length()).map { fromJson(a.getJSONObject(it)) }
        }.getOrDefault(emptyList())

        /** Nyeste først, ingen dubletter, maks [max]. */
        fun addTo(list: List<RecentEntry>, e: RecentEntry, max: Int): List<RecentEntry> =
            (listOf(e) + list.filterNot { it.key == e.key }).take(max)
    }
}

/** Filer fra andre apper har nøkkel «ext:<opprinnelig adresse>»; det er den som huskes, ikke den midlertidige kopien. */
fun FileItem.toRecent(source: String = if (key.startsWith("ext:")) "ext" else "local"): RecentEntry {
    val original = if (key.startsWith("ext:")) key.removePrefix("ext:") else uri.toString()
    return RecentEntry(
        key = if (source == "ext") original else path.ifEmpty { original },
        name = name, mime = mime, kind = kind.name, size = size, source = source,
        path = if (source == "ext") "" else path, uri = original,
    )
}

/** Lagres i appens egne innstillinger. */
class RecentStore(context: Context) {
    private val prefs = context.getSharedPreferences("recent", Context.MODE_PRIVATE)
    private val maxRecent = 40

    fun recent(): List<RecentEntry> = RecentEntry.listFromJson(prefs.getString("recent", null))
    fun favorites(): List<RecentEntry> = RecentEntry.listFromJson(prefs.getString("favorites", null))

    fun add(e: RecentEntry) = prefs.edit().putString("recent", RecentEntry.listToJson(RecentEntry.addTo(recent(), e, maxRecent))).apply()

    fun isFavorite(key: String) = favorites().any { it.key == key }

    fun toggleFavorite(e: RecentEntry) {
        val fav = favorites()
        val next = if (fav.any { it.key == e.key }) fav.filterNot { it.key == e.key } else listOf(e) + fav
        prefs.edit().putString("favorites", RecentEntry.listToJson(next)).apply()
    }

    fun remove(key: String) {
        prefs.edit().putString("recent", RecentEntry.listToJson(recent().filterNot { it.key == key })).apply()
    }

    fun clearRecent() = prefs.edit().remove("recent").apply()
}
