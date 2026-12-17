package com.example.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.graphics.Color as AndroidColor
import android.graphics.Rect
import android.media.AudioManager
import android.util.TypedValue
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.Audiotrack
import androidx.compose.material.icons.outlined.BrightnessMedium
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.FastRewind
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SkipPrevious
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.media.VideoFormats
import com.example.data.model.AspectRatioMode
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class GestureHudType {
    BRIGHTNESS,
    VOLUME,
    SEEK_BACKWARD,
    SEEK_FORWARD
}

private enum class SwipeAxis {
    NONE,
    HORIZONTAL_SEEK,
    VERTICAL_BRIGHTNESS,
    VERTICAL_VOLUME
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    videoUri: String,
    queueUris: List<String>,
    viewModel: PlayerViewModel,
    isInPipMode: Boolean,
    onPipStateConfig: (aspectRatio: Float, shouldAutoEnter: Boolean, sourceRect: Rect?) -> Unit,
    onRequestPip: (aspectRatio: Float) -> Unit,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val player by viewModel.playerFlow.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current

    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var isFullscreen by remember { mutableStateOf(true) }
    var isMuted by remember { mutableStateOf(false) }
    var activeSheet by remember { mutableStateOf<PlayerSheet?>(null) }
    var lockPillVisible by remember { mutableStateOf(false) }

    var containerSize by remember { mutableStateOf(IntSize(1, 1)) }
    var videoSourceRect by remember { mutableStateOf<Rect?>(null) }
    var gestureHudType by remember { mutableStateOf<GestureHudType?>(null) }
    var gestureHudText by remember { mutableStateOf("") }
    var gestureHudTick by remember { mutableIntStateOf(0) }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableFloatStateOf(0f) }
    val latestPositionMs by rememberUpdatedState(state.positionMs)
    val latestDurationMs by rememberUpdatedState(state.durationMs)

    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val maxVolume = remember(audioManager) {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }

    val externalSubtitleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.attachExternalSubtitle(uri)
        }
    }

    LaunchedEffect(videoUri) {
        viewModel.startPlayback(videoUri, queueUris)
    }

    LaunchedEffect(
        state.videoAspectRatio,
        state.isPlaying,
        state.error,
        videoSourceRect,
        state.pipEnabled
    ) {
        onPipStateConfig(
            state.videoAspectRatio,
            state.pipEnabled && state.isPlaying && state.error == null,
            videoSourceRect
        )
    }

    // Auto-hide controls after 3.5 seconds of inactivity
    LaunchedEffect(controlsVisible, interactionTick, state.isPlaying, activeSheet, isInPipMode) {
        if (controlsVisible && state.isPlaying && activeSheet == null && !isInPipMode) {
            delay(3500L)
            controlsVisible = false
        }
    }

    // Auto-hide lock unlock pill
    LaunchedEffect(lockPillVisible) {
        if (lockPillVisible) {
            delay(2500L)
            lockPillVisible = false
        }
    }

    // Auto-hide gesture HUD
    LaunchedEffect(gestureHudTick) {
        if (gestureHudType != null) {
            delay(1100L)
            gestureHudType = null
        }
    }

    // Auto-hide transient toast
    LaunchedEffect(state.transientToast) {
        if (state.transientToast != null) {
            delay(2500L)
            viewModel.clearTransientToast()
        }
    }

    // Keep screen on while actively playing + manage immersive fullscreen bars
    DisposableEffect(activity, isFullscreen, state.isPlaying) {
        val window = activity?.window
        if (window != null) {
            if (state.isPlaying) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            val insetsController = WindowCompat.getInsetsController(window, window.decorView)
            insetsController.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (isFullscreen) {
                insetsController.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                insetsController.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose { }
    }

    // Restore system bars, orientation, and brightness when leaving PlayerScreen
    DisposableEffect(activity) {
        val window = activity?.window
        val initialBrightness = window?.attributes?.screenBrightness
            ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        onDispose {
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                val attrs = window.attributes
                attrs.screenBrightness = initialBrightness
                window.attributes = attrs
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Pause playback on minimize unless background play or PiP is active; always save position
    DisposableEffect(lifecycleOwner, isInPipMode, state.backgroundPlayEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP -> {
                    val inPip = isInPipMode || (activity?.isInPictureInPictureMode == true)
                    val changingConfig = activity?.isChangingConfigurations == true
                    if (!inPip && !changingConfig && !state.backgroundPlayEnabled) {
                        viewModel.pauseForMinimize()
                    } else {
                        viewModel.saveCurrentPositionImmediate()
                    }
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    BackHandler {
        if (activeSheet != null) {
            activeSheet = null
        } else if (state.isControlsLocked) {
            viewModel.toggleScreenLock()
            controlsVisible = true
        } else {
            viewModel.saveCurrentPositionImmediate()
            onBack()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clipToBounds()
            .onSizeChanged { containerSize = it }
            .pointerInput(state.isControlsLocked, isInPipMode, state.skipSeconds) {
                if (isInPipMode) return@pointerInput
                detectTapGestures(
                    onTap = {
                        if (state.isControlsLocked) {
                            lockPillVisible = !lockPillVisible
                        } else {
                            controlsVisible = !controlsVisible
                            interactionTick++
                        }
                    },
                    onDoubleTap = { offset ->
                        if (state.isControlsLocked) return@detectTapGestures
                        val isLeft = offset.x < (containerSize.width / 2f)
                        if (isLeft) {
                            viewModel.skipBackward()
                            gestureHudType = GestureHudType.SEEK_BACKWARD
                            gestureHudText = "-${state.skipSeconds}s"
                        } else {
                            viewModel.skipForward()
                            gestureHudType = GestureHudType.SEEK_FORWARD
                            gestureHudText = "+${state.skipSeconds}s"
                        }
                        gestureHudTick++
                        interactionTick++
                    }
                )
            }
            .pointerInput(state.isControlsLocked, isInPipMode) {
                if (isInPipMode) return@pointerInput
                val touchSlop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (state.isControlsLocked) return@awaitEachGesture

                    val startX = down.position.x
                    var totalDx = 0f
                    var totalDy = 0f
                    var axis = SwipeAxis.NONE
                    var dragStartPosMs = latestPositionMs
                    var accumulatedVolume = audioManager
                        .getStreamVolume(AudioManager.STREAM_MUSIC)
                        .toFloat()

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                if (axis == SwipeAxis.HORIZONTAL_SEEK) {
                                    viewModel.seekTo(scrubPositionMs.toLong())
                                    interactionTick++
                                }
                                break
                            }

                            val delta = change.positionChange()
                            if (delta == Offset.Zero) continue

                            totalDx += delta.x
                            totalDy += delta.y

                            if (axis == SwipeAxis.NONE) {
                                if (abs(totalDx) > touchSlop || abs(totalDy) > touchSlop) {
                                    axis = if (abs(totalDx) >= abs(totalDy)) {
                                        if (latestDurationMs > 0L) {
                                            dragStartPosMs = latestPositionMs
                                            SwipeAxis.HORIZONTAL_SEEK
                                        } else {
                                            SwipeAxis.NONE
                                        }
                                    } else {
                                        val isLeftSide = startX < (containerSize.width / 2f)
                                        if (isLeftSide) {
                                            SwipeAxis.VERTICAL_BRIGHTNESS
                                        } else {
                                            SwipeAxis.VERTICAL_VOLUME
                                        }
                                    }
                                }
                            }

                            if (axis == SwipeAxis.NONE) continue
                            change.consume()

                            val widthPx = containerSize.width.coerceAtLeast(1).toFloat()
                            val heightPx = containerSize.height.coerceAtLeast(1).toFloat()
                            val isLandscape = widthPx >= heightPx

                            when (axis) {
                                SwipeAxis.HORIZONTAL_SEEK -> {
                                    val swipeSpanMs = if (isLandscape) {
                                        latestDurationMs.coerceIn(20_000L, 120_000L)
                                    } else {
                                        latestDurationMs.coerceIn(15_000L, 60_000L)
                                    }
                                    val deltaMs = ((totalDx / widthPx) * swipeSpanMs).toLong()
                                    val targetMs = (dragStartPosMs + deltaMs).coerceIn(0L, latestDurationMs)
                                    isScrubbing = true
                                    scrubPositionMs = targetMs.toFloat()

                                    val deltaSec = (targetMs - dragStartPosMs) / 1000L
                                    val sign = if (deltaSec >= 0L) "+" else "-"
                                    gestureHudType = if (targetMs >= dragStartPosMs) {
                                        GestureHudType.SEEK_FORWARD
                                    } else {
                                        GestureHudType.SEEK_BACKWARD
                                    }
                                    gestureHudText =
                                        "${VideoFormats.formatDuration(targetMs)} ($sign${abs(deltaSec)}s)"
                                    gestureHudTick++
                                }

                                SwipeAxis.VERTICAL_BRIGHTNESS -> {
                                    val verticalRange = if (isLandscape) heightPx * 0.70f else heightPx * 0.50f
                                    val deltaRatio = -delta.y / verticalRange
                                    val window = activity?.window
                                    if (window != null) {
                                        val attrs = window.attributes
                                        val current = if (attrs.screenBrightness < 0f) {
                                            0.5f
                                        } else {
                                            attrs.screenBrightness
                                        }
                                        val next = (current + deltaRatio).coerceIn(0.02f, 1.0f)
                                        attrs.screenBrightness = next
                                        window.attributes = attrs
                                        gestureHudType = GestureHudType.BRIGHTNESS
                                        gestureHudText = "${(next * 100).toInt()}%"
                                        gestureHudTick++
                                    }
                                }

                                SwipeAxis.VERTICAL_VOLUME -> {
                                    val verticalRange = if (isLandscape) heightPx * 0.70f else heightPx * 0.50f
                                    val deltaRatio = -delta.y / verticalRange
                                    accumulatedVolume = (accumulatedVolume + deltaRatio * maxVolume)
                                        .coerceIn(0f, maxVolume.toFloat())
                                    val targetVol = accumulatedVolume.toInt().coerceIn(0, maxVolume)
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                    if (targetVol > 0 && isMuted) {
                                        isMuted = false
                                        player?.volume = 1f
                                    }
                                    gestureHudType = GestureHudType.VOLUME
                                    gestureHudText =
                                        "${((targetVol.toFloat() / maxVolume) * 100).toInt()}%"
                                    gestureHudTick++
                                }

                                SwipeAxis.NONE -> {}
                            }
                        }
                    } finally {
                        if (isScrubbing) {
                            isScrubbing = false
                        }
                    }
                }
            }
    ) {
        // Video Surface bounded strictly to screen dimensions (never crops/overflows unexpectedly)
        if (player != null) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .clipToBounds(),
                contentAlignment = Alignment.Center
            ) {
                val playerModifier = if (
                    state.aspectRatioMode == AspectRatioMode.ORIGINAL &&
                    state.videoWidth > 0 &&
                    state.videoHeight > 0
                ) {
                    val nativeW = with(density) { state.videoWidth.toDp() }
                    val nativeH = with(density) { state.videoHeight.toDp() }
                    val scale = minOf(
                        1f,
                        maxWidth.value / nativeW.value.coerceAtLeast(1f),
                        maxHeight.value / nativeH.value.coerceAtLeast(1f)
                    )
                    Modifier
                        .size(
                            width = (nativeW * scale).coerceAtMost(maxWidth),
                            height = (nativeH * scale).coerceAtMost(maxHeight)
                        )
                        .clipToBounds()
                } else {
                    Modifier
                        .fillMaxSize()
                        .clipToBounds()
                }

                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            clipChildren = true
                            clipToOutline = true
                            useController = false
                            setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                            setKeepContentOnPlayerReset(true)
                        }
                    },
                    update = { view ->
                        view.player = player
                        view.resizeMode = when (state.aspectRatioMode) {
                            AspectRatioMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                            AspectRatioMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                            AspectRatioMode.CROP -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            AspectRatioMode.STRETCH -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                            AspectRatioMode.ORIGINAL -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                        }
                        view.subtitleView?.let { subView ->
                            subView.setFixedTextSize(TypedValue.COMPLEX_UNIT_SP, state.subtitleSizeSp)
                            val bgAlpha = (state.subtitleBgOpacity.coerceIn(0f, 1f) * 255).toInt()
                            val style = CaptionStyleCompat(
                                AndroidColor.WHITE,
                                AndroidColor.argb(bgAlpha, 0, 0, 0),
                                AndroidColor.TRANSPARENT,
                                CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
                                AndroidColor.BLACK,
                                null
                            )
                            subView.setStyle(style)
                        }
                    },
                    modifier = playerModifier.onGloballyPositioned { coords ->
                        val bounds = coords.boundsInWindow()
                        videoSourceRect = Rect(
                            bounds.left.roundToInt(),
                            bounds.top.roundToInt(),
                            bounds.right.roundToInt(),
                            bounds.bottom.roundToInt()
                        )
                    }
                )
            }
        }

        // Buffering Spinner
        if (state.isBuffering && state.error == null) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.5.dp,
                modifier = Modifier
                    .size(40.dp)
                    .align(Alignment.Center)
            )
        }

        // Gesture Feedback HUD
        AnimatedVisibility(
            visible = gestureHudType != null && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            val icon = when (gestureHudType) {
                GestureHudType.BRIGHTNESS -> Icons.Outlined.BrightnessMedium
                GestureHudType.VOLUME -> Icons.AutoMirrored.Outlined.VolumeUp
                GestureHudType.SEEK_BACKWARD -> Icons.Outlined.FastRewind
                GestureHudType.SEEK_FORWARD -> Icons.Outlined.FastForward
                null -> Icons.Outlined.PlayArrow
            }
            Row(
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(10.dp))
                    .border(0.6.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = gestureHudText,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
            }
        }

        // Transient Toast Banner
        AnimatedVisibility(
            visible = state.transientToast != null && !isInPipMode,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(top = 64.dp)
        ) {
            Text(
                text = state.transientToast.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.78f), RoundedCornerShape(8.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }

        // Screen Locked Pill
        if (state.isControlsLocked && !isInPipMode && lockPillVisible) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(bottom = 28.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.Black.copy(alpha = 0.8f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.35f), RoundedCornerShape(24.dp))
                    .clickable {
                        viewModel.toggleScreenLock()
                        lockPillVisible = false
                        controlsVisible = true
                        interactionTick++
                    }
                    .padding(horizontal = 18.dp, vertical = 12.dp)
                    .testTag("unlock_screen_pill"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.LockOpen,
                    contentDescription = stringResource(R.string.cd_unlock_screen),
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = stringResource(R.string.screen_locked_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White
                )
            }
        }

        // Adaptive Main Overlay Controls
        AnimatedVisibility(
            visible = controlsVisible && !state.isControlsLocked && !isInPipMode && state.error == null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.42f))
                    .windowInsetsPadding(WindowInsets.safeDrawing)
            ) {
                val isCompactHeight = maxHeight < 430.dp
                val isNarrowWidth = maxWidth < 380.dp
                val isLandscapeLayout = maxWidth > maxHeight
                val transportSpacing = when {
                    isNarrowWidth -> 8.dp
                    isCompactHeight -> 18.dp
                    else -> 22.dp
                }
                val playButtonSize = if (isCompactHeight) 54.dp else 64.dp
                val bottomVerticalPad = if (isCompactHeight) 4.dp else 10.dp

                // Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 8.dp, vertical = if (isCompactHeight) 2.dp else 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            viewModel.saveCurrentPositionImmediate()
                            onBack()
                        },
                        modifier = Modifier.testTag("player_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = Color.White
                        )
                    }

                    Text(
                        text = state.currentVideo?.displayName.orEmpty(),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 6.dp)
                    )

                    IconButton(
                        onClick = {
                            interactionTick++
                            viewModel.toggleScreenLock()
                            lockPillVisible = true
                        },
                        modifier = Modifier.testTag("player_lock_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Lock,
                            contentDescription = stringResource(R.string.cd_lock_screen),
                            tint = Color.White
                        )
                    }

                    IconButton(
                        onClick = {
                            interactionTick++
                            activity?.let { act ->
                                val isLandscape = containerSize.width > containerSize.height
                                act.requestedOrientation = if (isLandscape) {
                                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                } else {
                                    ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                }
                            }
                        },
                        modifier = Modifier.testTag("player_rotate_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ScreenRotation,
                            contentDescription = stringResource(R.string.cd_rotate_screen),
                            tint = Color.White
                        )
                    }

                    if (state.pipEnabled) {
                        IconButton(
                            onClick = {
                                interactionTick++
                                onRequestPip(state.videoAspectRatio)
                            },
                            modifier = Modifier.testTag("player_pip_button")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PictureInPictureAlt,
                                contentDescription = stringResource(R.string.cd_pip),
                                tint = Color.White
                            )
                        }
                    }
                }

                // Center Transport Controls
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(transportSpacing)
                ) {
                    IconButton(
                        onClick = {
                            interactionTick++
                            viewModel.playPrevious()
                        },
                        enabled = state.hasPrevious || state.positionMs > 4_000L,
                        modifier = Modifier.testTag("player_prev_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SkipPrevious,
                            contentDescription = stringResource(R.string.cd_previous_video),
                            tint = if (state.hasPrevious || state.positionMs > 4_000L) {
                                Color.White
                            } else {
                                Color.White.copy(alpha = 0.35f)
                            },
                            modifier = Modifier.size(if (isNarrowWidth) 26.dp else 30.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            interactionTick++
                            viewModel.skipBackward()
                        },
                        modifier = Modifier.testTag("player_rewind_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FastRewind,
                            contentDescription = stringResource(R.string.cd_rewind, state.skipSeconds),
                            tint = Color.White,
                            modifier = Modifier.size(if (isNarrowWidth) 28.dp else 32.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(playButtonSize)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.18f))
                            .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                            .clickable {
                                interactionTick++
                                viewModel.togglePlayPause()
                            }
                            .testTag("player_play_pause_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                state.isEnded -> Icons.Outlined.Replay
                                state.isPlaying -> Icons.Outlined.Pause
                                else -> Icons.Outlined.PlayArrow
                            },
                            contentDescription = if (state.isPlaying) {
                                stringResource(R.string.cd_pause)
                            } else {
                                stringResource(R.string.cd_play)
                            },
                            tint = Color.White,
                            modifier = Modifier.size(if (isCompactHeight) 28.dp else 34.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            interactionTick++
                            viewModel.skipForward()
                        },
                        modifier = Modifier.testTag("player_forward_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FastForward,
                            contentDescription = stringResource(R.string.cd_forward, state.skipSeconds),
                            tint = Color.White,
                            modifier = Modifier.size(if (isNarrowWidth) 28.dp else 32.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            interactionTick++
                            viewModel.playNext()
                        },
                        enabled = state.hasNext,
                        modifier = Modifier.testTag("player_next_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.SkipNext,
                            contentDescription = stringResource(R.string.cd_next_video),
                            tint = if (state.hasNext) Color.White else Color.White.copy(alpha = 0.35f),
                            modifier = Modifier.size(if (isNarrowWidth) 26.dp else 30.dp)
                        )
                    }
                }

                // Bottom Reference Progress Control Bar + Secondary Option Chips
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 12.dp, vertical = bottomVerticalPad)
                ) {
                    val displayedPos = if (isScrubbing) scrubPositionMs.toLong() else state.positionMs

                    ReferenceVideoProgressBar(
                        isPlaying = state.isPlaying,
                        isMuted = isMuted,
                        isFullscreen = isFullscreen,
                        positionMs = displayedPos,
                        durationMs = state.durationMs,
                        isScrubbing = isScrubbing,
                        onTogglePlayPause = {
                            interactionTick++
                            viewModel.togglePlayPause()
                        },
                        onSeekPreview = { previewMs ->
                            isScrubbing = true
                            scrubPositionMs = previewMs.toFloat()
                            interactionTick++
                        },
                        onSeekCommit = { targetMs ->
                            viewModel.seekTo(targetMs)
                            isScrubbing = false
                            interactionTick++
                        },
                        onToggleMute = {
                            interactionTick++
                            isMuted = !isMuted
                            player?.volume = if (isMuted) 0f else 1f
                        },
                        onToggleFullscreen = {
                            interactionTick++
                            isFullscreen = !isFullscreen
                        }
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = if (isLandscapeLayout) {
                            Arrangement.SpaceEvenly
                        } else {
                            Arrangement.SpaceBetween
                        },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PlayerBottomChip(
                            icon = Icons.Outlined.Speed,
                            label = if (state.playbackSpeed == 1.0f) "1x" else "${state.playbackSpeed}x",
                            contentDescription = stringResource(R.string.cd_speed),
                            onClick = {
                                interactionTick++
                                activeSheet = PlayerSheet.SPEED
                            },
                            testTag = "player_speed_button"
                        )

                        PlayerBottomChip(
                            icon = Icons.Outlined.Subtitles,
                            label = "Subtitles",
                            contentDescription = stringResource(R.string.cd_subtitles),
                            onClick = {
                                interactionTick++
                                activeSheet = PlayerSheet.SUBTITLE
                            },
                            testTag = "player_subtitle_button"
                        )

                        PlayerBottomChip(
                            icon = Icons.Outlined.Audiotrack,
                            label = "Audio",
                            contentDescription = stringResource(R.string.cd_audio_tracks),
                            onClick = {
                                interactionTick++
                                activeSheet = PlayerSheet.AUDIO
                            },
                            testTag = "player_audio_button"
                        )

                        PlayerBottomChip(
                            icon = Icons.Outlined.AspectRatio,
                            label = state.aspectRatioMode.label,
                            contentDescription = stringResource(R.string.cd_aspect_ratio),
                            onClick = {
                                interactionTick++
                                activeSheet = PlayerSheet.ASPECT
                            },
                            testTag = "player_aspect_button"
                        )
                    }
                }
            }
        }

        // Friendly Error Overlay
        state.error?.let { error ->
            PlayerErrorOverlay(
                error = error,
                onUseSoftwareDecoder = { viewModel.switchToSoftwareDecoderAndRetry() },
                onRetry = { viewModel.retryPlayback() },
                onBack = onBack
            )
        }
    }

    // Bottom Sheets for Speed, Aspect Ratio, Audio Tracks, Subtitles
    activeSheet?.let { sheet ->
        PlayerOptionsSheet(
            activeSheet = sheet,
            isHorizontal = containerSize.width > containerSize.height,
            state = state,
            onDismiss = { activeSheet = null },
            onSelectSpeed = viewModel::setPlaybackSpeed,
            onSelectAspect = viewModel::setAspectRatioMode,
            onSelectAudio = viewModel::selectAudioTrack,
            onSelectSubtitle = viewModel::selectSubtitleTrack,
            onLoadExternalSubtitle = {
                externalSubtitleLauncher.launch(
                    arrayOf(
                        "application/x-subrip",
                        "text/vtt",
                        "text/plain",
                        "application/octet-stream",
                        "*/*"
                    )
                )
            }
        )
    }
}

private tailrec fun Context.findActivity(): Activity? {
    return when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
