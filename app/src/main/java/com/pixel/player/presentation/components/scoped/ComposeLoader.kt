package com.pixel.player.presentation.components.scoped

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.withFrameNanos
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import com.pixel.player.presentation.utils.LocalPowerSaveMode
import kotlin.math.abs
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive

private const val SEEK_JUMP_THRESHOLD_MS = 350.0
private const val DRIFT_CATCH_UP_MS = 600.0
private const val MAX_FRAME_STEP_NANOS = 100_000_000L

@Composable
fun DeferAt(
    expansionFraction: Float,
    threshold: Float,
    keepAliveKey: Any? = "default",
    content: @Composable () -> Unit
) {
    var ready by rememberSaveable(keepAliveKey) { mutableStateOf(false) }
    LaunchedEffect(expansionFraction) {
        if (!ready && expansionFraction >= threshold) ready = true
    }
    if (ready) content()
}


@Composable
fun DeferUntil(
    condition: Boolean,
    keepAliveKey: Any? = "default",
    content: @Composable () -> Unit
) {
    var ready by rememberSaveable(keepAliveKey) { mutableStateOf(false) }
    LaunchedEffect(condition) { if (condition) ready = true }
    if (ready) content()
}

@Composable
fun rememberSmoothProgress(
    isPlayingProvider: () -> Boolean,
    currentPositionProvider: () -> Long,
    totalDuration: Long,
    sampleWhilePlayingMs: Long = 200L,
    sampleWhilePausedMs: Long = 800L,
    isVisible: Boolean = true,
    playbackSpeedProvider: () -> Float = { 1f },
    halfRate: Boolean = false
): Pair<androidx.compose.runtime.State<Float>, androidx.compose.runtime.State<Long>> {
    // Unused legacy polling args retained for binary/source compatibility; playback progress now
    // extrapolates continuously on display vsync while playing and suspends completely when
    // paused, off-screen, or in the background.
    @Suppress("UNUSED_VARIABLE")
    val ignoredSamplingHints = sampleWhilePlayingMs + sampleWhilePausedMs

    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isStarted = lifecycleState.isAtLeast(Lifecycle.State.STARTED)
    val isPowerSaveMode = LocalPowerSaveMode.current

    // The effect below runs after the first frame, so that one needs the position from here. Reading
    // it unobserved keeps the position's ticks from recomposing the caller.
    val initialPosition = remember {
        Snapshot.withoutReadObservation { currentPositionProvider() }
            .coerceIn(0L, totalDuration.coerceAtLeast(0L))
    }
    var sampledPosition by remember { mutableLongStateOf(initialPosition) }
    var sampledFraction by remember {
        mutableFloatStateOf(initialPosition / totalDuration.coerceAtLeast(1L).toFloat())
    }
    // True ONLY while the active vsync loop owns sampledPosition/sampledFraction. Whenever the
    // slider was minimized/paused and re-appears on Frame 0 before LaunchedEffect wakes up, the
    // derived states fall through directly to latestPositionProvider() so the thumb NEVER flashes
    // or jumps from an old pre-minimize position.
    var isClockActive by remember { mutableStateOf(false) }

    val latestPositionProvider by rememberUpdatedState(newValue = currentPositionProvider)
    val latestIsPlayingProvider by rememberUpdatedState(newValue = isPlayingProvider)
    val latestIsVisible by rememberUpdatedState(isVisible)
    val latestIsStarted by rememberUpdatedState(isStarted)
    val latestPlaybackSpeedProvider by rememberUpdatedState(playbackSpeedProvider)
    val latestHalfRate by rememberUpdatedState(halfRate || isPowerSaveMode)

    val safeUpperBound = totalDuration.coerceAtLeast(0L)
    val safeDuration = totalDuration.coerceAtLeast(1L)

    LaunchedEffect(totalDuration) {
        var exactMs = latestPositionProvider().coerceIn(0L, safeUpperBound).toDouble()
        var lastReportedMs = exactMs.toLong()
        var pace = 1.0

        fun snapTo(positionMs: Long) {
            val clamped = positionMs.coerceIn(0L, safeUpperBound)
            exactMs = clamped.toDouble()
            lastReportedMs = clamped
            pace = 1.0
            sampledPosition = clamped
            sampledFraction = (clamped / safeDuration.toFloat()).coerceIn(0f, 1f)
        }

        snapTo(lastReportedMs)

        try {
            while (isActive) {
                if (!latestIsVisible || !latestIsStarted || !latestIsPlayingProvider()) {
                    isClockActive = false
                    val restingReportedMs = latestPositionProvider().coerceIn(0L, safeUpperBound)
                    if (restingReportedMs != lastReportedMs || sampledPosition != restingReportedMs) {
                        snapTo(restingReportedMs)
                    }
                    val baselinePos = lastReportedMs
                    snapshotFlow {
                        latestIsVisible &&
                            latestIsStarted &&
                            (latestIsPlayingProvider() ||
                                latestPositionProvider().coerceIn(0L, safeUpperBound) != baselinePos)
                    }.first { it }

                    snapTo(latestPositionProvider())
                    if (!latestIsVisible || !latestIsStarted || !latestIsPlayingProvider()) {
                        continue
                    }
                }

                var lastFrameNanos = Long.MIN_VALUE
                var skipNextVsync = false
                pace = 1.0
                isClockActive = true
                while (
                    isActive &&
                    withFrameNanos { frameNanos ->
                        if (!latestIsVisible || !latestIsStarted || !latestIsPlayingProvider()) {
                            return@withFrameNanos false
                        }

                        if (latestHalfRate) {
                            val skip = skipNextVsync
                            skipNextVsync = !skipNextVsync
                            if (skip) return@withFrameNanos true
                        } else {
                            skipNextVsync = false
                        }

                        val reported = latestPositionProvider().coerceIn(0L, safeUpperBound)
                        if (reported != lastReportedMs) {
                            lastReportedMs = reported
                            val driftMs = reported - exactMs
                            if (abs(driftMs) >= SEEK_JUMP_THRESHOLD_MS) {
                                exactMs = reported.toDouble()
                                pace = 1.0
                            } else {
                                // Gently steer pace toward player clock without stalling or stepping back.
                                pace = (1.0 + driftMs / DRIFT_CATCH_UP_MS).coerceIn(0.5, 1.5)
                            }
                        }

                        if (lastFrameNanos != Long.MIN_VALUE) {
                            val stepNanos = (frameNanos - lastFrameNanos).coerceIn(0L, MAX_FRAME_STEP_NANOS)
                            val speed = latestPlaybackSpeedProvider()
                                .takeIf { it.isFinite() && it > 0f } ?: 1f
                            exactMs = (exactMs + (stepNanos / 1_000_000.0) * speed * pace)
                                .coerceIn(0.0, safeUpperBound.toDouble())
                        }
                        lastFrameNanos = frameNanos

                        val nextFraction = (exactMs / safeDuration.toDouble()).toFloat().coerceIn(0f, 1f)
                        if (nextFraction != sampledFraction) {
                            sampledFraction = nextFraction
                        }
                        val nextPosition = exactMs.toLong()
                        if (nextPosition != sampledPosition) {
                            sampledPosition = nextPosition
                        }
                        true
                    }
                ) Unit
                isClockActive = false
            }
        } finally {
            isClockActive = false
        }
    }

    val fractionState = remember(totalDuration) {
        derivedStateOf {
            if (isClockActive) {
                sampledFraction
            } else {
                val live = latestPositionProvider().coerceIn(0L, safeUpperBound)
                (live / safeDuration.toFloat()).coerceIn(0f, 1f)
            }
        }
    }

    val displayedPositionState = remember(totalDuration) {
        derivedStateOf {
            if (isClockActive) {
                sampledPosition.coerceIn(0L, safeUpperBound)
            } else {
                latestPositionProvider().coerceIn(0L, safeUpperBound)
            }
        }
    }

    return fractionState to displayedPositionState
}
