package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.media.VideoFormats
import com.example.data.media.VideoThumbnailRequest
import com.example.data.model.VideoRecord

@Composable
fun VideoListItem(
    video: VideoRecord,
    onClick: () -> Unit,
    onStartFromBeginning: () -> Unit,
    modifier: Modifier = Modifier,
    thumbnailWidth: Dp = 112.dp
) {
    val context = LocalContext.current
    var menuExpanded by remember { mutableStateOf(false) }

    val progressFraction = remember(video.lastPositionMs, video.durationMs, video.isCompleted) {
        when {
            video.isCompleted -> 1f
            video.durationMs > 0L && video.lastPositionMs > 0L ->
                (video.lastPositionMs.toFloat() / video.durationMs.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }
    }

    val thumbnailRequest = remember(video.uriString) {
        ImageRequest.Builder(context)
            .data(VideoThumbnailRequest(Uri.parse(video.uriString)))
            .crossfade(false)
            .build()
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(
                start = 16.dp,
                end = if (video.lastPositionMs > 0L || video.isCompleted) 4.dp else 16.dp,
                top = 10.dp,
                bottom = 10.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(thumbnailWidth)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Outlined.PlayArrow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.size(22.dp)
            )
            AsyncImage(
                model = thumbnailRequest,
                contentDescription = stringResource(R.string.cd_video_thumbnail, video.displayName),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            if (progressFraction > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.25f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progressFraction)
                            .height(2.5.dp)
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = video.displayName,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            val durationText = if (video.durationMs > 0L) {
                VideoFormats.formatDuration(video.durationMs)
            } else {
                "--:--"
            }

            val positionText = when {
                video.isCompleted -> stringResource(R.string.completed_badge)
                video.lastPositionMs > 0L ->
                    "Paused ${VideoFormats.formatDuration(video.lastPositionMs)}"
                else -> null
            }

            val sizeText = if (video.sizeBytes > 0L) {
                VideoFormats.formatFileSize(video.sizeBytes)
            } else {
                null
            }

            val metaParts = listOfNotNull(durationText, positionText, sizeText)
            Text(
                text = metaParts.joinToString("  ·  "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (video.lastPositionMs > 0L || video.isCompleted) {
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("video_overflow_${video.uriString.hashCode()}")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = stringResource(R.string.cd_more_options),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = stringResource(R.string.start_from_beginning),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onStartFromBeginning()
                        }
                    )
                }
            }
        }
    }
}
