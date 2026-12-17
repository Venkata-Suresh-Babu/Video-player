package com.example.data.media

import androidx.media3.common.MimeTypes
import java.util.Locale
import java.util.concurrent.TimeUnit

object VideoFormats {

    val SUPPORTED_EXTENSIONS = setOf(
        "mp4", "m4v", "mkv", "avi", "mov", "wmv", "flv",
        "webm", "mpeg", "mpg", "ts", "mts", "m2ts", "3gp", "3g2", "vob"
    )

    val SUBTITLE_EXTENSIONS = setOf("srt", "vtt", "ass", "ssa", "ttml", "dfxp")

    fun isSupportedVideo(displayName: String, mimeType: String?): Boolean {
        val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext in SUPPORTED_EXTENSIONS) return true
        val mime = mimeType?.lowercase(Locale.US) ?: return false
        return mime.startsWith("video/") || mime == "application/x-matroska" || mime == "application/mp4"
    }

    fun resolveSubtitleMimeType(displayName: String, rawMimeType: String?): String {
        val ext = displayName.substringAfterLast('.', "").lowercase(Locale.US)
        return when (ext) {
            "srt" -> MimeTypes.APPLICATION_SUBRIP
            "vtt" -> MimeTypes.TEXT_VTT
            "ass", "ssa" -> MimeTypes.TEXT_SSA
            "ttml", "dfxp" -> MimeTypes.APPLICATION_TTML
            else -> rawMimeType?.takeIf { it.isNotBlank() } ?: MimeTypes.APPLICATION_SUBRIP
        }
    }

    fun formatDuration(durationMs: Long): String {
        if (durationMs <= 0L) return "0:00"
        val totalSeconds = TimeUnit.MILLISECONDS.toSeconds(durationMs)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.1f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }
}
