package com.pokemetrics.app

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.SvgDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache

/**
 * La aplicación: prepara el cargador de imágenes de los Pokémon (y de las
 * iconos de los tipos, en SVG). Lo que se
 * baja se guarda en el móvil (en una carpeta que Android no vacía solo) y se
 * usa sin preguntar más a internet: los sprites no cambian.
 */
class PokemetricsApp : Application(), ImageLoaderFactory {
    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components {
                if (Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory()) else add(GifDecoder.Factory())
                add(SvgDecoder.Factory()) // los iconos de los tipos
            }
            .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.20).build() }
            .diskCache {
                DiskCache.Builder()
                    .directory(noBackupFilesDir.resolve("images"))
                    .maxSizeBytes(400L * 1024 * 1024)
                    .build()
            }
            .respectCacheHeaders(false)
            .crossfade(true)
            .build()
}
