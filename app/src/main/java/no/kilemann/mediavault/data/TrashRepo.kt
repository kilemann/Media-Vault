package no.kilemann.mediavault.data

import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore

/** Et element i Androids papirkurv (slettet med Media Vault eller andre apper; forsvinner av seg selv etter 30 dager). */
data class TrashedItem(
    val key: String,
    val uri: Uri,
    val name: String,
    val dir: String,
    val size: Long,
    val mime: String,
    val isImage: Boolean,
    val isVideo: Boolean,
    val expiresMs: Long,
)

object TrashRepo {

    private val trashedPrefix = Regex("""^\.trashed-\d+-""")

    /** Android legger «.trashed-<tid>-» foran navnet i papirkurven; vis det opprinnelige navnet. */
    fun displayName(raw: String): String = raw.replace(trashedPrefix, "")

    /** Leser papirkurven (bare lesing). */
    fun query(context: Context): List<TrashedItem> {
        val collection = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL)
        val projection = arrayOf("_id", "_display_name", "relative_path", "_size", "mime_type", "media_type", "date_expires")
        val args = Bundle().apply {
            putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "date_expires ASC")
        }
        val out = ArrayList<TrashedItem>()
        context.contentResolver.query(collection, projection, args, null)?.use { c ->
            val iId = c.getColumnIndexOrThrow("_id")
            val iName = c.getColumnIndexOrThrow("_display_name")
            val iRel = c.getColumnIndexOrThrow("relative_path")
            val iSize = c.getColumnIndexOrThrow("_size")
            val iMime = c.getColumnIndexOrThrow("mime_type")
            val iType = c.getColumnIndexOrThrow("media_type")
            val iExp = c.getColumnIndexOrThrow("date_expires")
            while (c.moveToNext()) {
                val id = c.getLong(iId)
                val type = c.getInt(iType)
                val base = when (type) {
                    1 -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    3 -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                    else -> collection
                }
                out += TrashedItem(
                    key = "trash:$id",
                    uri = ContentUris.withAppendedId(base, id),
                    name = displayName(c.getString(iName) ?: "?"),
                    dir = c.getString(iRel) ?: "",
                    size = c.getLong(iSize),
                    mime = c.getString(iMime) ?: "",
                    isImage = type == 1,
                    isVideo = type == 3,
                    expiresMs = c.getLong(iExp) * 1000L,
                )
            }
        }
        return out
    }

    /** Gjenopprett: Androids systemdialog spør før noe flyttes tilbake. */
    fun restoreRequest(context: Context, items: List<TrashedItem>): IntentSender =
        MediaStore.createTrashRequest(context.contentResolver, items.map { it.uri }, false).intentSender

    /** Slett for godt: Androids systemdialog spør før noe slettes. */
    fun deleteForeverRequest(context: Context, items: List<TrashedItem>): IntentSender =
        MediaStore.createDeleteRequest(context.contentResolver, items.map { it.uri }).intentSender
}
