package no.kilemann.mediavault.data

import android.graphics.drawable.BitmapDrawable
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.key.Keyer
import coil.request.Options
import coil.size.Dimension

/**
 * Henter miniatyrbilder fra systemets egen thumbnail-cache (MediaProvider).
 * Mye billigere for batteri/CPU enn å dekode hele JPEG/HEIC-filen for hver rute.
 */
class ThumbFetcher(private val data: Thumb, private val options: Options) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val w = (options.size.width as? Dimension.Pixels)?.px ?: 320
        val h = (options.size.height as? Dimension.Pixels)?.px ?: 320
        val px = maxOf(w, h).coerceIn(96, 1024)
        val bmp = options.context.contentResolver
            .loadThumbnail(data.uri, android.util.Size(px, px), null)
        return DrawableResult(
            drawable = BitmapDrawable(options.context.resources, bmp),
            isSampled = true,
            dataSource = DataSource.DISK,
        )
    }

    class Factory : Fetcher.Factory<Thumb> {
        override fun create(data: Thumb, options: Options, imageLoader: ImageLoader): Fetcher =
            ThumbFetcher(data, options)
    }
}

class ThumbKeyer : Keyer<Thumb> {
    override fun key(data: Thumb, options: Options): String {
        val w = (options.size.width as? Dimension.Pixels)?.px ?: 0
        return "thumb:${data.uri}:$w"
    }
}
