package no.kilemann.mediavault

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.VideoFrameDecoder
import no.kilemann.mediavault.data.ThumbFetcher
import no.kilemann.mediavault.data.ThumbKeyer

class MediaVaultApp : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components {
                add(ThumbKeyer())
                add(ThumbFetcher.Factory())
                add(VideoFrameDecoder.Factory())
            }
            .crossfade(false)
            .build()
}
