package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.example.data.model.VideoRecord
import com.example.data.model.WatchedFolder
import kotlinx.coroutines.flow.Flow

@Dao
interface VideoDao {

    @Query("SELECT * FROM videos WHERE isRemovedByUser = 0")
    fun observeAllLibraryVideos(): Flow<List<VideoRecord>>

    @Query(
        "SELECT * FROM videos WHERE isRemovedByUser = 0 AND lastPositionMs > 0 AND isCompleted = 0 ORDER BY lastPlayedAtMs DESC"
    )
    fun observeContinueWatching(): Flow<List<VideoRecord>>

    @Query(
        "SELECT * FROM videos WHERE isRemovedByUser = 0 AND lastPlayedAtMs > 0 ORDER BY lastPlayedAtMs DESC LIMIT 20"
    )
    fun observeRecentlyPlayed(): Flow<List<VideoRecord>>

    @Query("SELECT * FROM videos WHERE isRemovedByUser = 0 AND folderUri = :folderUri")
    fun observeVideosByFolder(folderUri: String): Flow<List<VideoRecord>>

    @Query("SELECT * FROM videos WHERE uriString = :uriString LIMIT 1")
    suspend fun getVideoByUri(uriString: String): VideoRecord?

    @Query("SELECT * FROM videos WHERE uriString = :uriString LIMIT 1")
    fun observeVideoByUri(uriString: String): Flow<VideoRecord?>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(video: VideoRecord): Long

    @Query(
        """
        UPDATE videos SET
            displayName = :displayName,
            folderUri = :folderUri,
            folderName = :folderName,
            durationMs = CASE WHEN :durationMs > 0 THEN :durationMs ELSE durationMs END,
            sizeBytes = CASE WHEN :sizeBytes > 0 THEN :sizeBytes ELSE sizeBytes END,
            dateAddedMs = :dateAddedMs,
            mimeType = :mimeType
        WHERE uriString = :uriString
        """
    )
    suspend fun updateMetadataPreservingProgress(
        uriString: String,
        displayName: String,
        folderUri: String,
        folderName: String,
        durationMs: Long,
        sizeBytes: Long,
        dateAddedMs: Long,
        mimeType: String
    )

    @Transaction
    suspend fun upsertScannedVideos(videos: List<VideoRecord>) {
        for (video in videos) {
            val insertedId = insertIfAbsent(video)
            if (insertedId == -1L) {
                updateMetadataPreservingProgress(
                    uriString = video.uriString,
                    displayName = video.displayName,
                    folderUri = video.folderUri,
                    folderName = video.folderName,
                    durationMs = video.durationMs,
                    sizeBytes = video.sizeBytes,
                    dateAddedMs = video.dateAddedMs,
                    mimeType = video.mimeType
                )
            }
        }
    }

    @Transaction
    suspend fun upsertDirectOpenedVideo(video: VideoRecord) {
        val existing = getVideoByUri(video.uriString)
        if (existing == null) {
            insertIfAbsent(video)
        } else {
            restoreAndRefreshMetadata(
                uriString = video.uriString,
                displayName = video.displayName,
                durationMs = if (video.durationMs > 0) video.durationMs else existing.durationMs,
                sizeBytes = if (video.sizeBytes > 0) video.sizeBytes else existing.sizeBytes,
                mimeType = video.mimeType
            )
        }
    }

    @Query(
        """
        UPDATE videos SET
            isRemovedByUser = 0,
            displayName = :displayName,
            durationMs = :durationMs,
            sizeBytes = :sizeBytes,
            mimeType = :mimeType
        WHERE uriString = :uriString
        """
    )
    suspend fun restoreAndRefreshMetadata(
        uriString: String,
        displayName: String,
        durationMs: Long,
        sizeBytes: Long,
        mimeType: String
    )

    @Query(
        """
        UPDATE videos SET
            lastPositionMs = :positionMs,
            durationMs = CASE WHEN :durationMs > 0 THEN :durationMs ELSE durationMs END,
            isCompleted = :isCompleted,
            lastPlayedAtMs = :playedAtMs
        WHERE uriString = :uriString
        """
    )
    suspend fun savePlaybackProgress(
        uriString: String,
        positionMs: Long,
        durationMs: Long,
        isCompleted: Boolean,
        playedAtMs: Long
    )

    @Query("UPDATE videos SET lastPositionMs = 0, isCompleted = 0 WHERE uriString = :uriString")
    suspend fun resetVideoProgress(uriString: String)

    @Query("UPDATE videos SET externalSubtitleUri = :subtitleUri WHERE uriString = :uriString")
    suspend fun updateExternalSubtitle(uriString: String, subtitleUri: String?)

    @Query("UPDATE videos SET preferredAudioTrackId = :trackId WHERE uriString = :uriString")
    suspend fun updatePreferredAudio(uriString: String, trackId: String?)

    @Query("UPDATE videos SET isRemovedByUser = 1 WHERE uriString = :uriString")
    suspend fun markRemovedFromLibrary(uriString: String)

    @Query("UPDATE videos SET lastPositionMs = 0, isCompleted = 0, lastPlayedAtMs = 0")
    suspend fun clearPlaybackHistory()

    @Query("DELETE FROM videos WHERE folderUri = :folderUri")
    suspend fun deleteVideosByFolder(folderUri: String)

    @Query("SELECT * FROM watched_folders ORDER BY displayName ASC")
    fun observeWatchedFolders(): Flow<List<WatchedFolder>>

    @Query("SELECT * FROM watched_folders")
    suspend fun getAllWatchedFolders(): List<WatchedFolder>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFolder(folder: WatchedFolder)

    @Query("DELETE FROM watched_folders WHERE treeUri = :treeUri")
    suspend fun deleteFolder(treeUri: String)

    @Transaction
    suspend fun removeFolderAndVideos(treeUri: String) {
        deleteVideosByFolder(treeUri)
        deleteFolder(treeUri)
    }
}
