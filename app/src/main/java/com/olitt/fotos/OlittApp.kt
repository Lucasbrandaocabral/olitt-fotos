package com.olitt.fotos

import android.app.Application
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.util.Size
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.key.Keyer
import coil.request.ImageRequest
import coil.request.Options
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import java.io.IOException

/** Miniatura pronta do Android: muito mais leve do que abrir a foto inteira. */
data class Thumb(val uri: Uri, val px: Int)

private class ThumbFetcher(
    private val thumb: Thumb,
    private val options: Options,
    private val loader: ImageLoader,
) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val ctx = options.context
        val drawable = try {
            BitmapDrawable(ctx.resources, ctx.contentResolver.loadThumbnail(thumb.uri, Size(thumb.px, thumb.px), null))
        } catch (e: IOException) {
            // O Android não conseguiu gerar a miniatura: abre a foto reduzida.
            loader.execute(ImageRequest.Builder(ctx).data(thumb.uri).size(thumb.px).build()).drawable ?: throw e
        }
        return DrawableResult(drawable, isSampled = true, dataSource = DataSource.DISK)
    }

    class Factory : Fetcher.Factory<Thumb> {
        override fun create(data: Thumb, options: Options, imageLoader: ImageLoader): Fetcher =
            ThumbFetcher(data, options, imageLoader)
    }
}

private class ThumbKeyer : Keyer<Thumb> {
    override fun key(data: Thumb, options: Options): String = "thumb:${data.px}:${data.uri}"
}

class OlittApp : Application(), ImageLoaderFactory {
    @OptIn(ExperimentalCoroutinesApi::class)
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components {
                add(ThumbKeyer())
                add(ThumbFetcher.Factory())
            }
            // Poucas miniaturas por vez, para sobrar processador para a rolagem.
            .fetcherDispatcher(Dispatchers.IO.limitedParallelism(4))
            .build()
}
