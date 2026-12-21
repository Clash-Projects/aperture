package com.aperture.app

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.aperture.app.data.analytics.InstallationTracker
import com.aperture.app.data.logging.AppLogger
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

    @Inject
    lateinit var installationTracker: InstallationTracker

    override fun onCreate() {
        super.onCreate()
        appLogger.installCrashHandler()
        installationTracker.startTracking()
    }

    override fun newImageLoader(): ImageLoader {
        val imageHttpClient = okHttpClient.newBuilder()
            .dispatcher(
                Dispatcher().apply {
                    maxRequests = 64
                    maxRequestsPerHost = 12
                }
            )
            .build()
        return ImageLoader.Builder(this)
            .okHttpClient(imageHttpClient)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.22)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(120L * 1024L * 1024L)
                    .build()
            }
            .crossfade(200)
            .build()
    }
}
