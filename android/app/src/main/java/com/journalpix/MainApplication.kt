package com.journalpix

import android.app.Application
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.journalpix.data.OfflineStore
import com.journalpix.util.LocalThumbnailInterceptor

class MainApplication:Application(), ImageLoaderFactory {

  override fun newImageLoader():ImageLoader {
    val diskCacheDir = cacheDir.resolve("image_cache")
    val localThumbDir = cacheDir.resolve("local_thumbs").apply {mkdirs()}
    return ImageLoader.Builder(this).memoryCache {
        MemoryCache.Builder(this).maxSizePercent(0.35).build()
      }.diskCache {
        DiskCache.Builder().directory(diskCacheDir).maxSizeBytes(256L * 1024 * 1024).build()
      }.components {
        add(LocalThumbnailInterceptor(localThumbDir))
      }.respectCacheHeaders(false).allowRgb565(true).build()
  }
    override fun onCreate() {
        super.onCreate()
        // Offline-first: load persisted trips / places / photo paths from filesDir
        OfflineStore.init(this)

        // Load the saved home address for the Profile page
        com.journalpix.viewmodel.AppSession.loadHomeAddress(this)

        // MapLibre GL must be initialized before any MapView is created.
        // Empty API key + MapLibre tile server: we use our own free style URL (OpenFreeMap), no key needed.
        org.maplibre.android.MapLibre.getInstance(
            this,
            "",
            org.maplibre.android.WellKnownTileServer.MapLibre
        )

        // Workaround for openmapview crash on view detach:
        // MapController.onDestroy -> cancelChildren throws during teardown,
        // which propagates as an uncaught exception and kills the process.
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            if (throwable.stackTrace.any {
                    it.className.contains("openmapview") ||
                    it.className.contains("MapController")
                }) {
                Log.w("MainApplication", "Ignoring openmapview teardown crash", throwable)
                return@setDefaultUncaughtExceptionHandler
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }
}
