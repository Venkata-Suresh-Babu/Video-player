package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.local.AppDatabase
import com.example.data.local.SettingsDataStore
import com.example.data.media.MediaScanner
import com.example.data.media.VideoThumbnailFetcher
import com.example.data.media.VideoThumbnailKeyer
import com.example.data.repository.VideoRepository

class VideoPlayerApp : Application(), ImageLoaderFactory {

    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val settingsDataStore: SettingsDataStore by lazy { SettingsDataStore(this) }
    val mediaScanner: MediaScanner by lazy { MediaScanner(this) }
    val repository: VideoRepository by lazy {
        VideoRepository(
            context = this,
            videoDao = database.videoDao(),
            settingsDataStore = settingsDataStore,
            mediaScanner = mediaScanner
        )
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(VideoThumbnailKeyer())
                add(VideoThumbnailFetcher.Factory(this@VideoPlayerApp))
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.15)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("video_thumbnails"))
                    .maxSizeBytes(64L * 1024L * 1024L)
                    .build()
            }
            .crossfade(false)
            .build()
    }
}
