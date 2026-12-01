package com.worldiptvbest.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import android.os.Build
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.worldiptvbest.app.di.AppContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class WorldApp : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        appScope.launch { startupTasks() }
    }

    /** Tareas al arrancar: actualización automática de listas y de la guía EPG si corresponde. */
    private suspend fun startupTasks() {
        container.profiles.ensureDefault()
        val s = container.settings.current()
        if (s.autoRefreshPlaylists) {
            container.playlists.getAll().filter {
                it.enabled && System.currentTimeMillis() - it.lastUpdated > 12 * 3600_000L
            }.forEach { container.playlists.refresh(it.id) }
        }
        if (s.epgAutoRefresh && System.currentTimeMillis() - s.lastEpgRefresh > 12 * 3600_000L) {
            container.epg.refresh(s.epgUrl).onSuccess {
                container.settings.setLastEpgRefresh(System.currentTimeMillis())
            }
        }
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient { container.http }
        .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.20).build() }
        .diskCache { DiskCache.Builder().directory(cacheDir.resolve("images")).maxSizeBytes(150L * 1024 * 1024).build() }
        .components {
            // Emojis animados (WebP/GIF animados)
            if (Build.VERSION.SDK_INT >= 28) add(ImageDecoderDecoder.Factory()) else add(GifDecoder.Factory())
        }
        .crossfade(true)
        .build()
}
