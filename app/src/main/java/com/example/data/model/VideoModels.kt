package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "videos")
data class VideoRecord(
    @PrimaryKey val uriString: String,
    val displayName: String,
    val folderUri: String,
    val folderName: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val dateAddedMs: Long,
    val mimeType: String,
    val lastPositionMs: Long = 0L,
    val isCompleted: Boolean = false,
    val lastPlayedAtMs: Long = 0L,
    val preferredAudioTrackId: String? = null,
    val externalSubtitleUri: String? = null,
    val isRemovedByUser: Boolean = false
)

@Entity(tableName = "watched_folders")
data class WatchedFolder(
    @PrimaryKey val treeUri: String,
    val displayName: String,
    val lastScannedAtMs: Long
)

enum class ThemeMode {
    SYSTEM,
    DARK,
    LIGHT
}

enum class SortOption {
    NAME,
    DATE,
    SIZE
}

enum class DecoderPreference {
    HARDWARE_FIRST,
    SOFTWARE_PREFERRED
}

enum class AspectRatioMode(val label: String) {
    FIT("Fit"),
    FILL("Fill"),
    CROP("Crop"),
    STRETCH("Stretch"),
    ORIGINAL("Original")
}

data class UserPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val defaultSpeed: Float = 1.0f,
    val skipSeconds: Int = 10,
    val subtitleSizeSp: Float = 18f,
    val subtitleBgOpacity: Float = 0.6f,
    val decoderPreference: DecoderPreference = DecoderPreference.HARDWARE_FIRST,
    val sortOption: SortOption = SortOption.NAME,
    val pipEnabled: Boolean = false,
    val backgroundPlayEnabled: Boolean = false
)
