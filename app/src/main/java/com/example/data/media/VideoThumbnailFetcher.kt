package com.example.data.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import coil.ImageLoader
import coil.decode.DataSource
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.key.Keyer
import coil.request.Options

data class VideoThumbnailRequest(val uri: Uri)

class VideoThumbnailKeyer : Keyer<VideoThumbnailRequest> {
    override fun key(data: VideoThumbnailRequest, options: Options): String {
        return "video_thumb:${data.uri}"
    }
}

class VideoThumbnailFetcher(
    private val context: Context,
    private val data: VideoThumbnailRequest
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        val bitmap = extractThumbnail() ?: return null
        return DrawableResult(
            drawable = BitmapDrawable(context.resources, bitmap),
            isSampled = true,
            dataSource = DataSource.DISK
        )
    }

    private fun extractThumbnail(): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            data.uri.authority == "media"
        ) {
            val osThumb = runCatching {
                context.contentResolver.loadThumbnail(data.uri, Size(320, 180), null)
            }.getOrNull()
            if (osThumb != null) return osThumb
        }

        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, data.uri)
            val durationMs = retriever.extractMetadata(
                MediaMetadataRetriever.METADATA_KEY_DURATION
            )?.toLongOrNull() ?: 0L
            val targetTimeUs = when {
                durationMs > 10_000L -> 5_000_000L
                durationMs > 2_000L -> 1_000_000L
                else -> 0L
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(
                    targetTimeUs,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    320,
                    180
                ) ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } else {
                retriever.getFrameAtTime(targetTimeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    class Factory(private val context: Context) : Fetcher.Factory<VideoThumbnailRequest> {
        override fun create(
            data: VideoThumbnailRequest,
            options: Options,
            imageLoader: ImageLoader
        ): Fetcher = VideoThumbnailFetcher(context, data)
    }
}
