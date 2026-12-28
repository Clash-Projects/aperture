package com.aperture.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.aperture.app.data.logging.AppLogger
import com.aperture.app.ui.components.isTelevisionDevice
import dagger.hilt.android.HiltAndroidApp
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import javax.inject.Inject

@HiltAndroidApp
class ApertureApp : Application(), ImageLoaderFactory {

    @Inject
    lateinit var okHttpClient: OkHttpClient

    @Inject
    lateinit var appLogger: AppLogger

    override fun onCreate() {
        super.onCreate()
        appLogger.installCrashHandler()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_LOW || level >= TRIM_MEMORY_UI_HIDDEN) {
            runCatching {
                coil.Coil.imageLoader(this).memoryCache?.trimMemory(level)
            }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        runCatching {
            coil.Coil.imageLoader(this).memoryCache?.clear()
        }
    }

    override fun newImageLoader(): ImageLoader {
        val isTv = isTelevisionDevice(this)
        val imageHttpClient = okHttpClient.newBuilder()
            .dispatcher(
                Dispatcher().apply {
                    maxRequests = if (isTv) 32 else 64
                    maxRequestsPerHost = if (isTv) 8 else 12
                }
            )
            .build()
        return ImageLoader.Builder(this)
            .okHttpClient(imageHttpClient)
            .allowRgb565(isTv)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(if (isTv) 0.18 else 0.22)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(120L * 1024L * 1024L)
                    .build()
            }
            .crossfade(if (isTv) 0 else 200)
            .build()
    }
}
