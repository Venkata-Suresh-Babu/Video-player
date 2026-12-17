package com.example.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.media.VideoFormats
import com.example.data.model.AspectRatioMode

enum class PlayerSheet {
    SPEED,
    ASPECT,
    AUDIO,
    SUBTITLE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerOptionsSheet(
    activeSheet: PlayerSheet,
    isHorizontal: Boolean,
    state: PlayerUiState,
    onDismiss: () -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onSelectAspect: (AspectRatioMode) -> Unit,
    onSelectAudio: (TrackOption) -> Unit,
    onSelectSubtitle: (TrackOption?) -> Unit,
    onLoadExternalSubtitle: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        when (activeSheet) {
            PlayerSheet.SPEED -> {
                SheetHeader(stringResource(R.string.sheet_speed_title))
                val speeds = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f)
                if (isHorizontal) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(speeds) { speed ->
                            val label = if (speed == 1.0f) "1.0x (Normal)" else "${speed}x"
                            HorizontalSheetPill(
                                label = label,
                                selected = state.playbackSpeed == speed,
                                onClick = {
                                    onSelectSpeed(speed)
                                    onDismiss()
                                }
                            )
                        }
                    }
                } else {
                    speeds.forEach { speed ->
                        val label = if (speed == 1.0f) "1.0x (Normal)" else "${speed}x"
                        SheetOptionRow(
                            label = label,
                            selected = state.playbackSpeed == speed,
                            onClick = {
                                onSelectSpeed(speed)
                                onDismiss()
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }

            PlayerSheet.ASPECT -> {
                SheetHeader(stringResource(R.string.sheet_aspect_title))
                if (isHorizontal) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(AspectRatioMode.entries) { mode ->
                            HorizontalSheetPill(
                                label = mode.label,
                                selected = state.aspectRatioMode == mode,
                                onClick = {
                                    onSelectAspect(mode)
                                    onDismiss()
                                }
                            )
                        }
                    }
                } else {
                    AspectRatioMode.entries.forEach { mode ->
                        SheetOptionRow(
                            label = mode.label,
                            selected = state.aspectRatioMode == mode,
                            onClick = {
                                onSelectAspect(mode)
                                onDismiss()
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }

            PlayerSheet.AUDIO -> {
                SheetHeader(stringResource(R.string.sheet_audio_title))
                if (state.audioTracks.isEmpty()) {
                    Text(
                        text = stringResource(R.string.no_audio_tracks),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                    )
                } else if (isHorizontal) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(state.audioTracks) { track ->
                            HorizontalSheetPill(
                                label = "${track.label} (${track.details})",
                                selected = track.isSelected,
                                onClick = {
                                    onSelectAudio(track)
                                    onDismiss()
                                }
                            )
                        }
                    }
                } else {
                    state.audioTracks.forEach { track ->
                        SheetOptionRow(
                            label = "${track.label} (${track.details})",
                            selected = track.isSelected,
                            onClick = {
                                onSelectAudio(track)
                                onDismiss()
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }

            PlayerSheet.SUBTITLE -> {
                SheetHeader(stringResource(R.string.sheet_subtitle_title))
                if (isHorizontal) {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        item {
                            HorizontalSheetPill(
                                label = stringResource(R.string.subtitles_off),
                                selected = state.subtitlesDisabled,
                                onClick = {
                                    onSelectSubtitle(null)
                                    onDismiss()
                                }
                            )
                        }
                        items(state.subtitleTracks) { track ->
                            HorizontalSheetPill(
                                label = "${track.label} (${track.details})",
                                selected = track.isSelected && !state.subtitlesDisabled,
                                onClick = {
                                    onSelectSubtitle(track)
                                    onDismiss()
                                }
                            )
                        }
                        item {
                            HorizontalSheetPill(
                                label = stringResource(R.string.load_external_subtitle),
                                selected = false,
                                onClick = {
                                    onDismiss()
                                    onLoadExternalSubtitle()
                                },
                                modifier = Modifier.testTag("load_external_subtitle_button")
                            )
                        }
                    }
                } else {
                    SheetOptionRow(
                        label = stringResource(R.string.subtitles_off),
                        selected = state.subtitlesDisabled,
                        onClick = {
                            onSelectSubtitle(null)
                            onDismiss()
                        }
                    )
                    state.subtitleTracks.forEach { track ->
                        SheetOptionRow(
                            label = "${track.label} (${track.details})",
                            selected = track.isSelected && !state.subtitlesDisabled,
                            onClick = {
                                onSelectSubtitle(track)
                                onDismiss()
                            }
                        )
                    }
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onDismiss()
                                onLoadExternalSubtitle()
                            }
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                            .testTag("load_external_subtitle_button"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.load_external_subtitle),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
    }
}

@Composable
private fun HorizontalSheetPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outline
    }
    val textColor = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .border(if (selected) 1.5.dp else 0.8.dp, borderColor, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = textColor
        )
    }
}

@Composable
fun ReferenceVideoProgressBar(
    isPlaying: Boolean,
    isMuted: Boolean,
    isFullscreen: Boolean,
    positionMs: Long,
    durationMs: Long,
    isScrubbing: Boolean,
    onTogglePlayPause: () -> Unit,
    onSeekPreview: (Long) -> Unit,
    onSeekCommit: (Long) -> Unit,
    onToggleMute: () -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val fraction = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        IconButton(
            onClick = onTogglePlayPause,
            modifier = Modifier.testTag("player_bar_play_pause_button")
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                contentDescription = if (isPlaying) {
                    stringResource(R.string.cd_pause)
                } else {
                    stringResource(R.string.cd_play)
                },
                tint = Color.White,
                modifier = Modifier.size(24.dp)
            )
        }

        Text(
            text = "${VideoFormats.formatDuration(positionMs)} / ${VideoFormats.formatDuration(durationMs)}",
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = Color.White.copy(alpha = 0.90f),
            maxLines = 1,
            modifier = Modifier.padding(end = 8.dp)
        )

        ReferenceSeekBar(
            progress = fraction,
            durationMs = safeDuration,
            isScrubbing = isScrubbing,
            onSeekPreview = onSeekPreview,
            onSeekCommit = onSeekCommit,
            modifier = Modifier
                .weight(1f)
                .testTag("player_seek_bar")
        )

        IconButton(
            onClick = onToggleMute,
            modifier = Modifier.testTag("player_mute_button")
        ) {
            Icon(
                imageVector = if (isMuted) {
                    Icons.AutoMirrored.Outlined.VolumeOff
                } else {
                    Icons.AutoMirrored.Outlined.VolumeUp
                },
                contentDescription = if (isMuted) {
                    stringResource(R.string.cd_unmute)
                } else {
                    stringResource(R.string.cd_mute)
                },
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }

        IconButton(
            onClick = onToggleFullscreen,
            modifier = Modifier.testTag("player_fullscreen_button")
        ) {
            Icon(
                imageVector = if (isFullscreen) {
                    Icons.Outlined.FullscreenExit
                } else {
                    Icons.Outlined.Fullscreen
                },
                contentDescription = stringResource(R.string.cd_fullscreen),
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun ReferenceSeekBar(
    progress: Float,
    durationMs: Long,
    isScrubbing: Boolean,
    onSeekPreview: (Long) -> Unit,
    onSeekCommit: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    var dragFraction by remember { mutableFloatStateOf(progress) }
    val activeTrackColor = Color(0xFF1791FE)
    val inactiveTrackColor = Color(0xFF5D5E60)

    Box(
        modifier = modifier
            .height(48.dp)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1).toFloat() }
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(progress.coerceIn(0f, 1f), 0f..1f)
            }
            .pointerInput(durationMs) {
                detectTapGestures { offset ->
                    val tapped = (offset.x / widthPx).coerceIn(0f, 1f)
                    val targetMs = (tapped * durationMs).toLong()
                    onSeekPreview(targetMs)
                    onSeekCommit(targetMs)
                }
            }
            .pointerInput(durationMs) {
                detectHorizontalDragGestures(
                    onDragStart = { startOffset ->
                        dragFraction = (startOffset.x / widthPx).coerceIn(0f, 1f)
                        onSeekPreview((dragFraction * durationMs).toLong())
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        dragFraction = (dragFraction + dragAmount / widthPx).coerceIn(0f, 1f)
                        onSeekPreview((dragFraction * durationMs).toLong())
                    },
                    onDragEnd = {
                        onSeekCommit((dragFraction * durationMs).toLong())
                    },
                    onDragCancel = {
                        onSeekCommit((dragFraction * durationMs).toLong())
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(20.dp)
        ) {
            val trackHeight = 5.dp.toPx()
            val thumbRadius = if (isScrubbing) 8.5.dp.toPx() else 7.dp.toPx()
            val startX = thumbRadius
            val endX = (size.width - thumbRadius).coerceAtLeast(startX)
            val centerY = size.height / 2f
            val clampedProgress = progress.coerceIn(0f, 1f)
            val thumbX = startX + (endX - startX) * clampedProgress

            drawLine(
                color = inactiveTrackColor,
                start = Offset(startX, centerY),
                end = Offset(endX, centerY),
                strokeWidth = trackHeight,
                cap = StrokeCap.Round
            )

            if (thumbX > startX) {
                drawLine(
                    color = activeTrackColor,
                    start = Offset(startX, centerY),
                    end = Offset(thumbX, centerY),
                    strokeWidth = trackHeight,
                    cap = StrokeCap.Round
                )
            }

            drawCircle(
                color = Color.White,
                radius = thumbRadius,
                center = Offset(thumbX, centerY)
            )
        }
    }
}

@Composable
fun PlayerBottomChip(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier
            .height(48.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White
        )
    }
}

@Composable
fun PlayerErrorOverlay(
    error: PlaybackError,
    onUseSoftwareDecoder: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit
) {
    val message = when (error) {
        is PlaybackError.UnsupportedCodec -> stringResource(R.string.error_unsupported_codec)
        is PlaybackError.FileMissing -> stringResource(R.string.error_file_missing)
        is PlaybackError.CorruptedFile -> stringResource(R.string.error_corrupted_file)
        is PlaybackError.Generic -> error.detail
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.92f))
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(40.dp)
            )
            Text(
                text = stringResource(R.string.error_playback_title),
                style = MaterialTheme.typography.titleLarge,
                color = Color.White
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.72f),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))

            if (error is PlaybackError.UnsupportedCodec) {
                Button(
                    onClick = onUseSoftwareDecoder,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.White,
                        contentColor = Color.Black
                    ),
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(stringResource(R.string.action_retry_software))
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(
                    onClick = onRetry,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(stringResource(R.string.action_retry), color = Color.White)
                }
                TextButton(
                    onClick = onBack,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text(stringResource(R.string.cd_back), color = Color.White.copy(alpha = 0.8f))
                }
            }
        }
    }
}

@Composable
private fun SheetHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp)
    )
}

@Composable
private fun SheetOptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (selected) "✓  $label" else "    $label",
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}
