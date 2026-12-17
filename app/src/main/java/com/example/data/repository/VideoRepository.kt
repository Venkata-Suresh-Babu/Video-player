package com.example.data.repository

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.data.local.SettingsDataStore
import com.example.data.local.VideoDao
import com.example.data.media.MediaScanner
import com.example.data.model.DecoderPreference
import com.example.data.model.SortOption
import com.example.data.model.UserPreferences
import com.example.data.model.VideoRecord
import com.example.data.model.WatchedFolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

class VideoRepository(
    private val context: Context,
    private val videoDao: VideoDao,
    private val settingsDataStore: SettingsDataStore,
    private val mediaScanner: MediaScanner
) {
    private val persistenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val allVideos: Flow<List<VideoRecord>> = videoDao.observeAllLibraryVideos()
    val continueWatching: Flow<List<VideoRecord>> = videoDao.observeContinueWatching()
    val recentlyPlayed: Flow<List<VideoRecord>> = videoDao.observeRecentlyPlayed()
    val watchedFolders: Flow<List<WatchedFolder>> = videoDao.observeWatchedFolders()
    val preferences: Flow<UserPreferences> = settingsDataStore.preferences

    fun videosForFolder(folderUri: String): Flow<List<VideoRecord>> =
        videoDao.observeVideosByFolder(folderUri)

    fun observeVideo(uriString: String): Flow<VideoRecord?> =
        videoDao.observeVideoByUri(uriString)

    suspend fun getVideo(uriString: String): VideoRecord? =
        videoDao.getVideoByUri(uriString)

    suspend fun addSafFolder(treeUri: Uri): Int {
        runCatching {
            val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(treeUri, takeFlags)
        }
        val result = mediaScanner.scanSafFolder(treeUri)
        videoDao.upsertFolder(result.folder)
        if (result.videos.isNotEmpty()) {
            videoDao.upsertScannedVideos(result.videos)
        }
        return result.videos.size
    }

    suspend fun openDirectVideo(uri: Uri): VideoRecord? {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val existing = videoDao.getVideoByUri(uri.toString())
        val extracted = mediaScanner.extractSingleVideo(uri) ?: return existing
        videoDao.upsertDirectOpenedVideo(extracted)
        return videoDao.getVideoByUri(uri.toString()) ?: extracted
    }

    suspend fun scanDeviceVideos(): Int {
        val result = mediaScanner.scanDeviceMediaStore()
        result.folders.forEach { videoDao.upsertFolder(it) }
        if (result.videos.isNotEmpty()) {
            videoDao.upsertScannedVideos(result.videos)
        }
        return result.videos.size
    }

    suspend fun refreshAllFolders() {
        val folders = videoDao.getAllWatchedFolders()
        for (folder in folders) {
            if (folder.treeUri.startsWith("mediastore:")) continue
            val uri = runCatching { Uri.parse(folder.treeUri) }.getOrNull() ?: continue
            val result = mediaScanner.scanSafFolder(uri)
            videoDao.upsertFolder(result.folder)
            if (result.videos.isNotEmpty()) {
                videoDao.upsertScannedVideos(result.videos)
            }
        }
    }

    fun savePlaybackProgressAsync(
        uriString: String,
        positionMs: Long,
        durationMs: Long,
        isCompleted: Boolean
    ) {
        val clampedPosition = positionMs.coerceAtLeast(0L)
        val now = System.currentTimeMillis()
        persistenceScope.launch(NonCancellable) {
            videoDao.savePlaybackProgress(
                uriString = uriString,
                positionMs = if (isCompleted) 0L else clampedPosition,
                durationMs = durationMs.coerceAtLeast(0L),
                isCompleted = isCompleted,
                playedAtMs = now
            )
        }
    }

    suspend fun savePlaybackProgress(
        uriString: String,
        positionMs: Long,
        durationMs: Long,
        isCompleted: Boolean
    ) {
        val clampedPosition = positionMs.coerceAtLeast(0L)
        val now = System.currentTimeMillis()
        videoDao.savePlaybackProgress(
            uriString = uriString,
            positionMs = if (isCompleted) 0L else clampedPosition,
            durationMs = durationMs.coerceAtLeast(0L),
            isCompleted = isCompleted,
            playedAtMs = now
        )
    }

    suspend fun resetVideoProgress(uriString: String) {
        videoDao.resetVideoProgress(uriString)
    }

    suspend fun updateExternalSubtitle(uriString: String, subtitleUri: String?) {
        if (subtitleUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    Uri.parse(subtitleUri),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        videoDao.updateExternalSubtitle(uriString, subtitleUri)
    }

    suspend fun updatePreferredAudio(uriString: String, trackId: String?) {
        videoDao.updatePreferredAudio(uriString, trackId)
    }

    suspend fun removeVideoFromLibrary(uriString: String) {
        videoDao.markRemovedFromLibrary(uriString)
    }

    suspend fun removeFolder(treeUri: String) {
        if (!treeUri.startsWith("mediastore:")) {
            runCatching {
                context.contentResolver.releasePersistableUriPermission(
                    Uri.parse(treeUri),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
        videoDao.removeFolderAndVideos(treeUri)
    }

    suspend fun clearPlaybackHistory() = videoDao.clearPlaybackHistory()

    suspend fun setThemeMode(mode: com.example.data.model.ThemeMode) = settingsDataStore.setThemeMode(mode)
    suspend fun setDefaultSpeed(speed: Float) = settingsDataStore.setDefaultSpeed(speed)
    suspend fun setSkipSeconds(seconds: Int) = settingsDataStore.setSkipSeconds(seconds)
    suspend fun setSubtitleSizeSp(sizeSp: Float) = settingsDataStore.setSubtitleSizeSp(sizeSp)
    suspend fun setSubtitleBgOpacity(opacity: Float) = settingsDataStore.setSubtitleBgOpacity(opacity)
    suspend fun setDecoderPreference(preference: DecoderPreference) =
        settingsDataStore.setDecoderPreference(preference)
    suspend fun setSortOption(sortOption: SortOption) = settingsDataStore.setSortOption(sortOption)
    suspend fun setPipEnabled(enabled: Boolean) = settingsDataStore.setPipEnabled(enabled)
    suspend fun setBackgroundPlayEnabled(enabled: Boolean) =
        settingsDataStore.setBackgroundPlayEnabled(enabled)
}
