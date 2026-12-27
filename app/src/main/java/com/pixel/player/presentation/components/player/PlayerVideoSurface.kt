package com.pixel.player.presentation.components.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.view.TextureView
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Brightness6
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.pixel.player.R
import com.pixel.player.data.model.Song
import com.pixel.player.data.service.player.VideoPlaybackBridge
import com.pixel.player.presentation.components.LocalMaterialTheme
import com.pixel.player.presentation.components.scoped.rememberSmoothProgress
import com.pixel.player.ui.theme.LocalAnimationSpeed
import com.pixel.player.ui.theme.RoundedSans
import com.pixel.player.utils.formatDuration
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/**
 * Hardware-accelerated video surface rendered directly inside the Full Player's cover frame
 * so video playback shares the exact Material 3 Expressive player UI, equalizer, speed, sleep
 * timer, output picker, and background playback seamlessly.
 */
@Composable
internal fun EmbeddedPlayerVideoCard(
    aspectRatio: Float,
    resolutionLabel: String?,
    isAttached: Boolean,
    maxHeight: Dp,
    skipBackSeconds: Int,
    skipForwardSeconds: Int,
    onSkipByMs: (Long) -> Unit,
    onOpenFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeRatio = aspectRatio.coerceIn(0.65f, 2.35f)
    var skipFlashLabel by remember { mutableStateOf<String?>(null) }
    var skipFlashNonce by remember { mutableIntStateOf(0) }

    LaunchedEffect(skipFlashNonce) {
        if (skipFlashLabel != null) {
            delay(650L)
            skipFlashLabel = null
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = Color.Black,
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(maxHeight.coerceIn(180.dp, 340.dp))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(skipBackSeconds, skipForwardSeconds) {
                        detectTapGestures(
                            onDoubleTap = { offset ->
                                if (offset.x < size.width / 2f) {
                                    onSkipByMs(-skipBackSeconds * 1_000L)
                                    skipFlashLabel = "-${skipBackSeconds}s"
                                } else {
                                    onSkipByMs(skipForwardSeconds * 1_000L)
                                    skipFlashLabel = "+${skipForwardSeconds}s"
                                }
                                skipFlashNonce++
                            },
                            onTap = { onOpenFullscreen() }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                VideoTextureHost(
                    aspectRatio = safeRatio,
                    fillViewport = false,
                    isAttached = isAttached,
                )

                // Top-end resolution badge
                resolutionLabel?.let { res ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.Black.copy(alpha = 0.62f),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(12.dp)
                    ) {
                        Text(
                            text = res,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = RoundedSans,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                // Bottom-end Fullscreen pill button
                Surface(
                    onClick = onOpenFullscreen,
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.64f),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp)
                        .size(42.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Fullscreen,
                            contentDescription = stringResource(R.string.video_fullscreen_enter_cd),
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                // Double-tap skip feedback badge
                AnimatedVisibility(
                    visible = skipFlashLabel != null,
                    enter = fadeIn(tween(110)),
                    exit = fadeOut(tween(220))
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.72f)
                    ) {
                        Text(
                            text = skipFlashLabel.orEmpty(),
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = RoundedSans,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Immersive edge-to-edge Fullscreen Video Player matching PixelPlayer's Material 3 Expressive UI,
 * with brightness/volume gestures, double-tap skip, Fit/Fill aspect toggle, orientation toggle,
 * speed cycle, Connect Device output switcher, and 144 Hz smooth seekbar.
 */
@Composable
internal fun FullscreenVideoDialog(
    song: Song,
    aspectRatio: Float,
    resolutionLabel: String?,
    isPlayingProvider: () -> Boolean,
    currentPositionProvider: () -> Long,
    totalDuration: Long,
    playbackSpeed: Float,
    skipBackSeconds: Int,
    skipForwardSeconds: Int,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onCyclePlaybackSpeed: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var forceLandscape by rememberSaveable { mutableStateOf(false) }

    // Cleanly restore original activity orientation on exit.
    DisposableEffect(activity, forceLandscape) {
        if (forceLandscape && activity != null) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        onDispose {
            if (forceLandscape && activity != null) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        )
    ) {
        val view = LocalView.current
        val dialogWindow = (view.parent as? DialogWindowProvider)?.window

        DisposableEffect(dialogWindow, view) {
            dialogWindow?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            val controller = dialogWindow?.let { WindowCompat.getInsetsController(it, view) }
            controller?.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
            onDispose {
                controller?.show(WindowInsetsCompat.Type.systemBars())
                dialogWindow?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }

        FullscreenVideoContent(
            song = song,
            aspectRatio = aspectRatio,
            resolutionLabel = resolutionLabel,
            isPlayingProvider = isPlayingProvider,
            currentPositionProvider = currentPositionProvider,
            totalDuration = totalDuration,
            playbackSpeed = playbackSpeed,
            skipBackSeconds = skipBackSeconds,
            skipForwardSeconds = skipForwardSeconds,
            dialogWindow = dialogWindow,
            onPlayPause = onPlayPause,
            onPrevious = onPrevious,
            onNext = onNext,
            onSeekTo = onSeekTo,
            onCyclePlaybackSpeed = onCyclePlaybackSpeed,
            onOpenAudioOutput = onOpenAudioOutput,
            onToggleOrientation = { forceLandscape = !forceLandscape },
            onDismiss = onDismiss,
        )
    }
}

@Composable
private fun FullscreenVideoContent(
    song: Song,
    aspectRatio: Float,
    resolutionLabel: String?,
    isPlayingProvider: () -> Boolean,
    currentPositionProvider: () -> Long,
    totalDuration: Long,
    playbackSpeed: Float,
    skipBackSeconds: Int,
    skipForwardSeconds: Int,
    dialogWindow: android.view.Window?,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onCyclePlaybackSpeed: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onToggleOrientation: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val colorScheme = LocalMaterialTheme.current
    val animationSpeed = LocalAnimationSpeed.current
    val isPlaying = isPlayingProvider()

    var showControls by remember { mutableStateOf(true) }
    var controlsLocked by rememberSaveable { mutableStateOf(false) }
    var fillViewport by rememberSaveable { mutableStateOf(false) }
    var interactionNonce by remember { mutableIntStateOf(0) }

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    var skipFlashLabel by remember { mutableStateOf<String?>(null) }
    var skipFlashNonce by remember { mutableIntStateOf(0) }

    // Brightness & volume vertical swipe overlay
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }
    val maxVolume = remember(audioManager) {
        (audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15).coerceAtLeast(1)
    }
    var gestureHudKind by remember { mutableStateOf<String?>(null) }
    var gestureHudFraction by remember { mutableFloatStateOf(0.5f) }
    var brightnessFraction by remember {
        mutableFloatStateOf(
            dialogWindow?.attributes?.screenBrightness?.takeIf { it in 0.05f..1f } ?: 0.5f
        )
    }
    var volumeFraction by remember {
        mutableFloatStateOf(
            ((audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 8).toFloat() / maxVolume)
                .coerceIn(0f, 1f)
        )
    }

    val (progressFractionState, displayedPositionState) = rememberSmoothProgress(
        isPlayingProvider = isPlayingProvider,
        currentPositionProvider = currentPositionProvider,
        totalDuration = totalDuration,
        isVisible = showControls && !controlsLocked,
    )

    // Auto-hide controls cleanly while playing.
    LaunchedEffect(showControls, isPlaying, interactionNonce, isScrubbing) {
        if (showControls && isPlaying && !isScrubbing) {
            delay(3_500L)
            showControls = false
        }
    }

    LaunchedEffect(skipFlashNonce) {
        if (skipFlashLabel != null) {
            delay(650L)
            skipFlashLabel = null
        }
    }

    val playCorner by animateDpAsState(
        targetValue = if (isPlaying) 18.dp else 32.dp,
        animationSpec = tween(animationSpeed.scaledDuration(180)),
        label = "fullscreenVideoPlayCorner"
    )

    val safeTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val safeBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(controlsLocked, skipBackSeconds, skipForwardSeconds) {
                detectTapGestures(
                    onTap = {
                        showControls = !showControls
                        interactionNonce++
                    },
                    onDoubleTap = { offset ->
                        if (controlsLocked) return@detectTapGestures
                        val currentPos = currentPositionProvider()
                        if (offset.x < size.width / 2f) {
                            onSeekTo((currentPos - skipBackSeconds * 1_000L).coerceAtLeast(0L))
                            skipFlashLabel = "-${skipBackSeconds}s"
                        } else {
                            val upper = totalDuration.coerceAtLeast(0L)
                            val target = currentPos + skipForwardSeconds * 1_000L
                            onSeekTo(if (upper > 0L) target.coerceAtMost(upper) else target)
                            skipFlashLabel = "+${skipForwardSeconds}s"
                        }
                        skipFlashNonce++
                    }
                )
            }
            .pointerInput(controlsLocked, dialogWindow, audioManager, maxVolume) {
                var isLeftSide = true
                detectVerticalDragGestures(
                    onDragStart = { startOffset ->
                        if (controlsLocked) return@detectVerticalDragGestures
                        isLeftSide = startOffset.x < size.width / 2f
                        if (!isLeftSide && audioManager != null) {
                            volumeFraction = (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume)
                                .coerceIn(0f, 1f)
                        }
                    },
                    onVerticalDrag = { _, dragAmount ->
                        if (controlsLocked) return@detectVerticalDragGestures
                        val delta = -dragAmount / (size.height.coerceAtLeast(1) * 0.65f)
                        if (isLeftSide) {
                            brightnessFraction = (brightnessFraction + delta).coerceIn(0.05f, 1f)
                            dialogWindow?.let { win ->
                                val lp = win.attributes
                                lp.screenBrightness = brightnessFraction
                                win.attributes = lp
                            }
                            gestureHudKind = "brightness"
                            gestureHudFraction = brightnessFraction
                        } else {
                            volumeFraction = (volumeFraction + delta).coerceIn(0f, 1f)
                            val idx = (volumeFraction * maxVolume).roundToInt().coerceIn(0, maxVolume)
                            audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, idx, 0)
                            gestureHudKind = "volume"
                            gestureHudFraction = volumeFraction
                        }
                    },
                    onDragEnd = { gestureHudKind = null },
                    onDragCancel = { gestureHudKind = null }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        VideoTextureHost(
            aspectRatio = aspectRatio,
            fillViewport = fillViewport,
            isAttached = true,
        )

        // Gesture brightness / volume pill HUD
        AnimatedVisibility(
            visible = gestureHudKind != null,
            enter = fadeIn(tween(100)),
            exit = fadeOut(tween(200))
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.74f),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = if (gestureHudKind == "brightness") {
                            Icons.Rounded.Brightness6
                        } else {
                            Icons.AutoMirrored.Rounded.VolumeUp
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "${(gestureHudFraction * 100).roundToInt()}%",
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = RoundedSans,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }

        // Double-tap skip feedback badge
        AnimatedVisibility(
            visible = skipFlashLabel != null,
            enter = fadeIn(tween(100)),
            exit = fadeOut(tween(220))
        ) {
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.74f)
            ) {
                Text(
                    text = skipFlashLabel.orEmpty(),
                    style = MaterialTheme.typography.titleLarge,
                    fontFamily = RoundedSans,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp)
                )
            }
        }

        // Lock-only floating unlock chip
        AnimatedVisibility(
            visible = showControls && controlsLocked,
            enter = fadeIn(tween(160)),
            exit = fadeOut(tween(160)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = safeBottom + 24.dp)
        ) {
            Surface(
                onClick = {
                    controlsLocked = false
                    interactionNonce++
                },
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.74f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.video_unlock_controls),
                        style = MaterialTheme.typography.labelLarge,
                        fontFamily = RoundedSans,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }
            }
        }

        // Full Material 3 Expressive Video Controls Overlay
        AnimatedVisibility(
            visible = showControls && !controlsLocked,
            enter = fadeIn(tween(animationSpeed.scaledDuration(180))),
            exit = fadeOut(tween(animationSpeed.scaledDuration(180))),
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top scrim & bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.78f), Color.Transparent)
                            )
                        )
                        .padding(
                            top = safeTop + 12.dp,
                            bottom = 24.dp,
                            start = 16.dp,
                            end = 16.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = onDismiss,
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = Color.White.copy(alpha = 0.14f),
                            contentColor = Color.White
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FullscreenExit,
                            contentDescription = stringResource(R.string.video_fullscreen_exit_cd)
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = song.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = RoundedSans,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        resolutionLabel?.let { res ->
                            Text(
                                text = res,
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = RoundedSans,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                    }

                    // Playback speed pill
                    Surface(
                        onClick = {
                            onCyclePlaybackSpeed()
                            interactionNonce++
                        },
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.14f)
                    ) {
                        val speedLabel = if (playbackSpeed == playbackSpeed.toInt().toFloat()) {
                            "${playbackSpeed.toInt()}.0×"
                        } else {
                            "${playbackSpeed}×"
                        }
                        Text(
                            text = speedLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = RoundedSans,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }

                    IconButton(
                        onClick = {
                            fillViewport = !fillViewport
                            interactionNonce++
                        },
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = if (fillViewport) colorScheme.primary else Color.White.copy(alpha = 0.14f),
                            contentColor = if (fillViewport) colorScheme.onPrimary else Color.White
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AspectRatio,
                            contentDescription = stringResource(R.string.video_aspect_toggle_cd)
                        )
                    }

                    IconButton(
                        onClick = {
                            onToggleOrientation()
                            interactionNonce++
                        },
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = Color.White.copy(alpha = 0.14f),
                            contentColor = Color.White
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ScreenRotation,
                            contentDescription = stringResource(R.string.video_rotate_cd)
                        )
                    }

                    IconButton(
                        onClick = {
                            onOpenAudioOutput()
                            interactionNonce++
                        },
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = Color.White.copy(alpha = 0.14f),
                            contentColor = Color.White
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Headphones,
                            contentDescription = stringResource(R.string.connect_device_title)
                        )
                    }

                    IconButton(
                        onClick = {
                            controlsLocked = true
                            interactionNonce++
                        },
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = Color.White.copy(alpha = 0.14f),
                            contentColor = Color.White
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LockOpen,
                            contentDescription = stringResource(R.string.video_lock_controls_cd)
                        )
                    }
                }

                // Bottom scrim & playback controls
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.84f))
                            )
                        )
                        .padding(
                            top = 24.dp,
                            bottom = safeBottom + 16.dp,
                            start = 20.dp,
                            end = 20.dp
                        ),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    val activeFraction = if (isScrubbing) scrubFraction else progressFractionState.value
                    val shownMs = if (isScrubbing) {
                        (scrubFraction * totalDuration.coerceAtLeast(0L)).toLong()
                    } else {
                        displayedPositionState.value
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = formatDuration(shownMs),
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = RoundedSans,
                            color = Color.White
                        )
                        Text(
                            text = formatDuration(totalDuration),
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = RoundedSans,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                    }

                    Slider(
                        value = activeFraction.coerceIn(0f, 1f),
                        onValueChange = { next ->
                            isScrubbing = true
                            scrubFraction = next
                            interactionNonce++
                        },
                        onValueChangeFinished = {
                            val targetMs = (scrubFraction * totalDuration.coerceAtLeast(0L)).toLong()
                            isScrubbing = false
                            onSeekTo(targetMs)
                            interactionNonce++
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = colorScheme.primary,
                            activeTrackColor = colorScheme.primary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.28f),
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(6.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            onClick = {
                                onSeekTo((currentPositionProvider() - skipBackSeconds * 1_000L).coerceAtLeast(0L))
                                interactionNonce++
                            },
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Replay,
                                    contentDescription = "-${skipBackSeconds}s",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Surface(
                            onClick = {
                                onPrevious()
                                interactionNonce++
                            },
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.18f),
                            modifier = Modifier.size(52.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(R.drawable.rounded_skip_previous_filled_24),
                                    contentDescription = stringResource(R.string.previous_track),
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }

                        Surface(
                            onClick = {
                                onPlayPause()
                                interactionNonce++
                            },
                            shape = RoundedCornerShape(playCorner),
                            color = colorScheme.primary,
                            modifier = Modifier.size(68.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(
                                        if (isPlaying) R.drawable.rounded_pause_filled_24
                                        else R.drawable.rounded_play_arrow_filled_24
                                    ),
                                    contentDescription = stringResource(if (isPlaying) R.string.cd_pause else R.string.cd_play),
                                    tint = colorScheme.onPrimary,
                                    modifier = Modifier.size(32.dp)
                                )
                            }
                        }

                        Surface(
                            onClick = {
                                onNext()
                                interactionNonce++
                            },
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.18f),
                            modifier = Modifier.size(52.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(R.drawable.rounded_skip_next_filled_24),
                                    contentDescription = stringResource(R.string.next_track),
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }

                        Surface(
                            onClick = {
                                val upper = totalDuration.coerceAtLeast(0L)
                                val target = currentPositionProvider() + skipForwardSeconds * 1_000L
                                onSeekTo(if (upper > 0L) target.coerceAtMost(upper) else target)
                                interactionNonce++
                            },
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.FastForward,
                                    contentDescription = "+${skipForwardSeconds}s",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoTextureHost(
    aspectRatio: Float,
    fillViewport: Boolean,
    isAttached: Boolean,
) {
    val safeRatio = aspectRatio.coerceIn(0.35f, 3.5f)
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    val lifecycleOwner = LocalLifecycleOwner.current
    var isScreenActive by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }

    // Automatically detach the GPU video surface when the screen turns off or app backgrounds
    // (ON_STOP) so ExoPlayer's audio keeps playing seamlessly as background audio with zero wasted
    // GPU rendering, and re-attach instantly on ON_START when the screen turns back on.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> isScreenActive = true
                Lifecycle.Event.ON_STOP -> isScreenActive = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val shouldAttachSurface = isAttached && isScreenActive
    DisposableEffect(textureViewRef, shouldAttachSurface) {
        val tv = textureViewRef
        if (tv != null && shouldAttachSurface) {
            VideoPlaybackBridge.pushTextureView(tv)
            onDispose { VideoPlaybackBridge.popTextureView(tv) }
        } else {
            onDispose {}
        }
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val containerRatio = if (maxHeight > 0.dp) maxWidth / maxHeight else 16f / 9f
        val videoModifier = if (fillViewport) {
            if (safeRatio > containerRatio) {
                Modifier
                    .fillMaxHeight()
                    .aspectRatio(safeRatio, matchHeightConstraintsFirst = true)
            } else {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(safeRatio, matchHeightConstraintsFirst = false)
            }
        } else {
            if (safeRatio > containerRatio) {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(safeRatio, matchHeightConstraintsFirst = false)
            } else {
                Modifier
                    .fillMaxHeight()
                    .aspectRatio(safeRatio, matchHeightConstraintsFirst = true)
            }
        }

        AndroidView(
            factory = { ctx ->
                TextureView(ctx).also { tv ->
                    tv.keepScreenOn = true
                    textureViewRef = tv
                }
            },
            modifier = videoModifier
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
