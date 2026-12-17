package com.example.data.media

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import com.example.data.model.VideoRecord
import com.example.data.model.WatchedFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class MediaScanner(private val context: Context) {

    data class ScanResult(
        val folder: WatchedFolder,
        val videos: List<VideoRecord>
    )

    data class DeviceScanResult(
        val folders: List<WatchedFolder>,
        val videos: List<VideoRecord>
    )

    suspend fun scanSafFolder(treeUri: Uri): ScanResult = withContext(Dispatchers.IO) {
        val treeDoc = DocumentFile.fromTreeUri(context, treeUri)
        val folderName = treeDoc?.name?.takeIf { it.isNotBlank() } ?: "Selected Folder"
        val folderUriString = treeUri.toString()
        val now = System.currentTimeMillis()
        val videos = mutableListOf<VideoRecord>()

        val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
        traverseSafDirectory(
            treeUri = treeUri,
            documentId = rootDocId,
            folderUriString = folderUriString,
            folderName = folderName,
            outVideos = videos
        )

        ScanResult(
            folder = WatchedFolder(
                treeUri = folderUriString,
                displayName = folderName,
                lastScannedAtMs = now
            ),
            videos = videos
        )
    }

    private fun traverseSafDirectory(
        treeUri: Uri,
        documentId: String,
        folderUriString: String,
        folderName: String,
        outVideos: MutableList<VideoRecord>,
        depth: Int = 0
    ) {
        if (depth > 8) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, documentId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (cursor.moveToNext()) {
                    val childId = if (idCol >= 0) cursor.getString(idCol) else continue
                    val name = if (nameCol >= 0) cursor.getString(nameCol) ?: "Video" else "Video"
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "" else ""

                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        if (!name.startsWith(".")) {
                            traverseSafDirectory(
                                treeUri = treeUri,
                                documentId = childId,
                                folderUriString = folderUriString,
                                folderName = folderName,
                                outVideos = outVideos,
                                depth = depth + 1
                            )
                        }
                    } else if (VideoFormats.isSupportedVideo(name, mime)) {
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                        val sizeBytes = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
                        val modified = if (modCol >= 0 && !cursor.isNull(modCol)) cursor.getLong(modCol) else System.currentTimeMillis()
                        val durationMs = probeDurationSafely(docUri)

                        outVideos.add(
                            VideoRecord(
                                uriString = docUri.toString(),
                                displayName = name,
                                folderUri = folderUriString,
                                folderName = folderName,
                                durationMs = durationMs,
                                sizeBytes = sizeBytes,
                                dateAddedMs = modified,
                                mimeType = mime.ifBlank { "video/*" }
                            )
                        )
                    }
                }
            }
        }
    }

    suspend fun extractSingleVideo(uri: Uri): VideoRecord? = withContext(Dispatchers.IO) {
        var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "Video"
        var sizeBytes = 0L
        val mimeType = context.contentResolver.getType(uri) ?: "video/*"

        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0) displayName = cursor.getString(nameIdx) ?: displayName
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
                }
            }
        }

        val durationMs = probeDurationSafely(uri)
        VideoRecord(
            uriString = uri.toString(),
            displayName = displayName,
            folderUri = "direct_files",
            folderName = "Opened Files",
            durationMs = durationMs,
            sizeBytes = sizeBytes,
            dateAddedMs = System.currentTimeMillis(),
            mimeType = mimeType
        )
    }

    suspend fun scanDeviceMediaStore(): DeviceScanResult = withContext(Dispatchers.IO) {
        val videos = mutableListOf<VideoRecord>()
        val foldersMap = linkedMapOf<String, WatchedFolder>()
        val now = System.currentTimeMillis()

        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.BUCKET_ID,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME
        )

        runCatching {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val modCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val bucketIdCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_ID)
                val bucketNameCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)

                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: "Video"
                    val mime = cursor.getString(mimeCol) ?: "video/*"
                    if (!VideoFormats.isSupportedVideo(name, mime)) continue

                    val contentUri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    val durationMs = if (!cursor.isNull(durCol)) cursor.getLong(durCol) else 0L
                    val sizeBytes = if (!cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
                    val modifiedMs = if (!cursor.isNull(modCol)) cursor.getLong(modCol) * 1000L else now
                    val bucketId = if (bucketIdCol >= 0 && !cursor.isNull(bucketIdCol)) cursor.getString(bucketIdCol) else "device"
                    val bucketName = if (bucketNameCol >= 0 && !cursor.isNull(bucketNameCol)) cursor.getString(bucketNameCol) else "Device Videos"
                    val folderKey = "mediastore:$bucketId"

                    if (!foldersMap.containsKey(folderKey)) {
                        foldersMap[folderKey] = WatchedFolder(
                            treeUri = folderKey,
                            displayName = bucketName,
                            lastScannedAtMs = now
                        )
                    }

                    videos.add(
                        VideoRecord(
                            uriString = contentUri.toString(),
                            displayName = name,
                            folderUri = folderKey,
                            folderName = bucketName,
                            durationMs = durationMs,
                            sizeBytes = sizeBytes,
                            dateAddedMs = modifiedMs,
                            mimeType = mime
                        )
                    )
                }
            }
        }

        DeviceScanResult(folders = foldersMap.values.toList(), videos = videos)
    }

    private fun probeDurationSafely(uri: Uri): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (_: Throwable) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }
}
