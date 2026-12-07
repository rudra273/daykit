package com.daykit.feature.focus.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daykit.core.designsystem.LocalReduceMotion
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.tabularNums
import com.daykit.feature.focus.data.FocusUnlockStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** Normalized point (0.14..0.86) for one star node in the Constellation unlock. */
internal data class ConstellationNode(
    val number: Int,
    val xFraction: Float,
    val yFraction: Float,
)

/**
 * Generates 3 well-spaced target tick positions in `0 until 60` so each step of
 * the Safe Dial requires deliberate rotation across the ring.
 */
internal fun generateDialTargets(seed: Long = System.nanoTime()): List<Int> {
    val rng = Random(seed)
    val first = rng.nextInt(10, 24)
    val second = (first + rng.nextInt(16, 26)) % 60
    val third = (second + rng.nextInt(16, 24)) % 60
    return listOf(first, second, third)
}

/** Shortest circular distance between two positions on a 60-tick dial. */
internal fun circularTickDistance(a: Float, b: Float, ticks: Int = 60): Float {
    val diff = abs(((a - b) % ticks + ticks) % ticks)
    return minOf(diff, ticks - diff)
}

/**
 * Generates 5 non-overlapping normalized star positions inside a square canvas
 * with guaranteed minimum spacing so every touch target stays comfortably tappable.
 */
internal fun generateConstellationNodes(seed: Long = System.nanoTime()): List<ConstellationNode> {
    val rng = Random(seed)
    val points = mutableListOf<Pair<Float, Float>>()
    var attempts = 0
    while (points.size < 5 && attempts < 200) {
        attempts++
        val x = 0.16f + rng.nextFloat() * 0.68f
        val y = 0.16f + rng.nextFloat() * 0.68f
        if (points.all { (px, py) -> hypot((x - px).toDouble(), (y - py).toDouble()) >= 0.27 }) {
            points.add(x to y)
        }
    }
    if (points.size < 5) {
        // Deterministic well-spaced fallback if random sampling misses.
        points.clear()
        points.addAll(
            listOf(
                0.22f to 0.24f,
                0.76f to 0.22f,
                0.50f to 0.50f,
                0.24f to 0.78f,
                0.78f to 0.74f,
            ),
        )
    }
    return points.mapIndexed { index, (x, y) -> ConstellationNode(index + 1, x, y) }
}

private val UnlockCanvasBg = Color(0xFF0A0B0F)
private val UnlockSurface = Color(0xFF171922)
private val UnlockAccent = Color(0xFF5E9CFF)
private val UnlockSuccess = Color(0xFF34D399)
private val UnlockMuted = Color(0xFF8E92A4)

/**
 * Full-overlay mindful unlock experience shared between `FocusModeActivity` and
 * the interactive "Try preview" dialog inside Focus settings.
 */
@Composable
fun FocusUnlockChallengeOverlay(
    style: FocusUnlockStyle,
    onUnlocked: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
    isPreview: Boolean = false,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(UnlockCanvasBg.copy(alpha = 0.97f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .statusBarsPadding()
            .padding(horizontal = Spacing.xl, vertical = Spacing.xl),
    ) {
        IconButton(
            onClick = onCancel,
            modifier = Modifier.align(Alignment.TopEnd),
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Keep focusing",
                tint = Color.White.copy(alpha = 0.78f),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(UnlockAccent.copy(alpha = 0.16f))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Text(
                    text = if (isPreview) "PREVIEW · ${style.label.uppercase()}" else style.label.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = UnlockAccent,
                )
            }
            Spacer(Modifier.height(Spacing.md))

            when (style) {
                FocusUnlockStyle.Dial -> SafeDialUnlock(onUnlocked = onUnlocked)
                FocusUnlockStyle.BreatheSlide -> BreatheSlideUnlock(onUnlocked = onUnlocked)
                FocusUnlockStyle.Constellation -> ConstellationUnlock(onUnlocked = onUnlocked)
            }

            Spacer(Modifier.height(Spacing.xl))
            Text(
                text = if (isPreview) "Close preview" else "Stay in Focus Mode",
                style = MaterialTheme.typography.labelLarge,
                color = UnlockMuted,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onCancel)
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun SafeDialUnlock(
    onUnlocked: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val latestOnUnlocked by rememberUpdatedState(onUnlocked)
    val targets = remember { generateDialTargets() }
    var stage by remember { mutableIntStateOf(0) }
    var dialTick by remember { mutableFloatStateOf(0f) }
    var lastHapticTick by remember { mutableIntStateOf(0) }
    var holdFraction by remember { mutableFloatStateOf(0f) }
    var dialSize by remember { mutableStateOf(IntSize.Zero) }

    val activeTarget = targets.getOrElse(stage) { targets.last() }
    val isAligned = stage < targets.size && circularTickDistance(dialTick, activeTarget.toFloat()) <= 1.85f

    LaunchedEffect(isAligned, stage) {
        if (!isAligned || stage >= targets.size) {
            holdFraction = 0f
            return@LaunchedEffect
        }
        val holdTargetMs = 380L
        val startNanos = withFrameNanos { it }
        while (true) {
            val elapsedMs = (withFrameNanos { it } - startNanos) / 1_000_000L
            holdFraction = (elapsedMs.toFloat() / holdTargetMs).coerceIn(0f, 1f)
            if (holdFraction >= 1f) break
        }
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        holdFraction = 0f
        if (stage + 1 >= targets.size) {
            stage = targets.size
            delay(140L)
            latestOnUnlocked()
        } else {
            stage += 1
        }
    }

    Text(
        text = "Rotate to align notch ${minOf(stage + 1, targets.size)} of ${targets.size}",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = Color.White,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(Spacing.xs))
    Text(
        text = "Turn the glowing marker onto the target dot and pause briefly",
        style = MaterialTheme.typography.bodySmall,
        color = UnlockMuted,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(Spacing.lg))

    // Stage indicator pills
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        targets.forEachIndexed { idx, target ->
            val solved = idx < stage
            val current = idx == stage
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        when {
                            solved -> UnlockSuccess.copy(alpha = 0.2f)
                            current -> UnlockAccent.copy(alpha = 0.2f)
                            else -> UnlockSurface
                        },
                    )
                    .border(
                        width = 1.dp,
                        color = when {
                            solved -> UnlockSuccess
                            current -> UnlockAccent
                            else -> Color.White.copy(alpha = 0.08f)
                        },
                        shape = CircleShape,
                    )
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (solved) {
                    Icon(Icons.Rounded.Check, contentDescription = null, tint = UnlockSuccess, modifier = Modifier.size(14.dp))
                }
                Text(
                    text = "%02d".format(target),
                    style = MaterialTheme.typography.labelMedium.tabularNums,
                    fontWeight = FontWeight.SemiBold,
                    color = when {
                        solved -> UnlockSuccess
                        current -> UnlockAccent
                        else -> UnlockMuted
                    },
                )
            }
        }
    }

    Spacer(Modifier.height(Spacing.xl))

    Box(
        modifier = Modifier
            .size(248.dp)
            .onSizeChanged { dialSize = it }
            .pointerInput(Unit) {
                fun updateAngle(pos: Offset) {
                    val cx = dialSize.width / 2f
                    val cy = dialSize.height / 2f
                    if (cx <= 0f || cy <= 0f) return
                    val rad = atan2((pos.y - cy).toDouble(), (pos.x - cx).toDouble())
                    // 12 o'clock = 0 ticks, clockwise = 0..60
                    val deg = ((Math.toDegrees(rad) + 90.0) % 360.0 + 360.0) % 360.0
                    val tick = (deg / 6.0).toFloat()
                    dialTick = tick
                    val discrete = tick.roundToInt() % 60
                    if (discrete != lastHapticTick) {
                        lastHapticTick = discrete
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
                detectDragGestures(
                    onDragStart = { offset -> updateAngle(offset) },
                    onDrag = { change, _ ->
                        change.consume()
                        updateAngle(change.position)
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val ringR = size.minDimension * 0.42f
            val tickOuter = size.minDimension * 0.49f

            // Subtle dial face
            drawCircle(color = UnlockSurface, radius = ringR + 12.dp.toPx(), center = Offset(cx, cy))

            // 60 radial mechanical ticks
            for (i in 0 until 60) {
                val rad = Math.toRadians(-90.0 + i * 6.0)
                val major = i % 5 == 0
                val inner = tickOuter - if (major) 9.dp.toPx() else 5.dp.toPx()
                drawLine(
                    color = if (major) Color.White.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.14f),
                    start = Offset(cx + (cos(rad) * inner).toFloat(), cy + (sin(rad) * inner).toFloat()),
                    end = Offset(cx + (cos(rad) * tickOuter).toFloat(), cy + (sin(rad) * tickOuter).toFloat()),
                    strokeWidth = if (major) 2.dp.toPx() else 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            // Inner track
            drawCircle(
                color = Color.White.copy(alpha = 0.08f),
                radius = ringR,
                center = Offset(cx, cy),
                style = Stroke(width = 6.dp.toPx()),
            )

            // Alignment hold progress arc
            if (holdFraction > 0f) {
                drawArc(
                    color = UnlockSuccess,
                    startAngle = -90f,
                    sweepAngle = 360f * holdFraction,
                    useCenter = false,
                    topLeft = Offset(cx - ringR, cy - ringR),
                    size = Size(ringR * 2f, ringR * 2f),
                    style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            // Target notch dot
            if (stage < targets.size) {
                val targetRad = Math.toRadians(-90.0 + activeTarget * 6.0)
                val tx = cx + (cos(targetRad) * ringR).toFloat()
                val ty = cy + (sin(targetRad) * ringR).toFloat()
                val targetColor = if (isAligned) UnlockSuccess else UnlockAccent
                drawCircle(color = targetColor.copy(alpha = 0.25f), radius = 16.dp.toPx(), center = Offset(tx, ty))
                drawCircle(color = targetColor, radius = 7.dp.toPx(), center = Offset(tx, ty))
            }

            // User's draggable dial knob
            val knobRad = Math.toRadians(-90.0 + dialTick * 6.0)
            val kx = cx + (cos(knobRad) * ringR).toFloat()
            val ky = cy + (sin(knobRad) * ringR).toFloat()
            drawLine(
                color = Color.White.copy(alpha = 0.25f),
                start = Offset(cx + (cos(knobRad) * (ringR - 26.dp.toPx())).toFloat(), cy + (sin(knobRad) * (ringR - 26.dp.toPx())).toFloat()),
                end = Offset(kx, ky),
                strokeWidth = 2.5.dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawCircle(color = Color.White, radius = 12.dp.toPx(), center = Offset(kx, ky))
            drawCircle(
                color = if (isAligned) UnlockSuccess else UnlockAccent,
                radius = 5.dp.toPx(),
                center = Offset(kx, ky),
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "%02d".format(dialTick.roundToInt() % 60),
                style = MaterialTheme.typography.headlineLarge.tabularNums,
                fontWeight = FontWeight.Bold,
                color = if (isAligned) UnlockSuccess else Color.White,
            )
            Text(
                text = if (isAligned) "Hold steady…" else "Target %02d".format(activeTarget),
                style = MaterialTheme.typography.labelMedium,
                color = if (isAligned) UnlockSuccess else UnlockMuted,
            )
        }
    }

    Spacer(Modifier.height(Spacing.md))
    // Accessible fine-step controls for Reduce Motion / motor accessibility
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = {
                dialTick = ((dialTick - 1f) % 60f + 60f) % 60f
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            },
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(UnlockSurface),
        ) {
            Icon(Icons.Rounded.Remove, contentDescription = "Turn counter-clockwise", tint = Color.White)
        }
        IconButton(
            onClick = {
                dialTick = (dialTick + 1f) % 60f
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            },
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(UnlockSurface),
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Turn clockwise", tint = Color.White)
        }
    }
}

@Composable
private fun BreatheSlideUnlock(
    onUnlocked: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current
    val latestOnUnlocked by rememberUpdatedState(onUnlocked)

    val holdProgress = remember { Animatable(0f) }
    var holding by remember { mutableStateOf(false) }
    var breatheDone by remember { mutableStateOf(false) }

    AnimatedContent(
        targetState = breatheDone,
        label = "BreatheSlideStage",
    ) { readyToSlide ->
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!readyToSlide) {
                val p = holdProgress.value
                val cue = when {
                    !holding -> "Press and hold the orb for 4 seconds"
                    p < 0.45f -> "Breathe in slowly…"
                    p < 0.85f -> "Pause and check in…"
                    else -> "Almost ready…"
                }
                Text(
                    text = "Take a mindful breath",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = cue,
                    style = MaterialTheme.typography.bodySmall,
                    color = UnlockMuted,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(Spacing.xxl))

                Box(
                    modifier = Modifier
                        .size(210.dp)
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Press and hold for 4 seconds to prepare unlock"
                            // Accessible alternative for TalkBack / Switch Access users who cannot hold.
                            onClick(label = "Start 4-second mindful pause") {
                                if (!holding && !breatheDone) {
                                    holding = true
                                    scope.launch {
                                        val startNanos = withFrameNanos { it }
                                        do {
                                            val heldMillis = (withFrameNanos { it } - startNanos) / 1_000_000L
                                            holdProgress.snapTo(holdProgress(0f, heldMillis, BREATHE_HOLD_MILLIS))
                                        } while (holdProgress.value < 1f)
                                        holding = false
                                        breatheDone = true
                                    }
                                }
                                true
                            }
                        }
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onPress = {
                                    holding = true
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val job = scope.launch {
                                        val startProgress = holdProgress.value
                                        val startNanos = withFrameNanos { it }
                                        var lastBeat = -1
                                        do {
                                            val heldMillis = (withFrameNanos { it } - startNanos) / 1_000_000L
                                            val next = holdProgress(startProgress, heldMillis, BREATHE_HOLD_MILLIS)
                                            holdProgress.snapTo(next)
                                            val beat = (next * 4f).toInt()
                                            if (beat > lastBeat && beat in 1..3) {
                                                lastBeat = beat
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        } while (holdProgress.value < 1f)
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        breatheDone = true
                                    }
                                    tryAwaitRelease()
                                    holding = false
                                    if (!breatheDone) {
                                        job.cancel()
                                        scope.launch { holdProgress.animateTo(0f, tween(if (reduceMotion) 0 else 280)) }
                                    }
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    val pulseScale = if (reduceMotion) 1f else 0.72f + 0.28f * p
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        val outerR = size.minDimension * 0.46f
                        drawCircle(
                            color = UnlockAccent.copy(alpha = 0.10f + 0.16f * p),
                            radius = outerR * pulseScale,
                            center = Offset(cx, cy),
                        )
                        drawCircle(
                            color = UnlockSurface,
                            radius = outerR * 0.62f,
                            center = Offset(cx, cy),
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.10f),
                            radius = outerR,
                            center = Offset(cx, cy),
                            style = Stroke(width = 6.dp.toPx()),
                        )
                        if (p > 0f) {
                            drawArc(
                                color = if (p > 0.85f) UnlockSuccess else UnlockAccent,
                                startAngle = -90f,
                                sweepAngle = 360f * p,
                                useCenter = false,
                                topLeft = Offset(cx - outerR, cy - outerR),
                                size = Size(outerR * 2f, outerR * 2f),
                                style = Stroke(width = 6.dp.toPx(), cap = StrokeCap.Round),
                            )
                        }
                    }
                    Text(
                        text = if (holding) "${((1f - p) * 4f).toInt() + 1}s" else "Hold",
                        style = MaterialTheme.typography.headlineMedium.tabularNums,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
            } else {
                Text(
                    text = "Slide to unlock",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
                Spacer(Modifier.height(Spacing.xs))
                Text(
                    text = "Swipe all the way across to open unlock options",
                    style = MaterialTheme.typography.bodySmall,
                    color = UnlockMuted,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(Spacing.xxl))

                val density = LocalDensity.current
                val thumbSize = 52.dp
                val thumbPadding = 4.dp
                var trackWidthPx by remember { mutableFloatStateOf(0f) }
                val thumbSizePx = with(density) { thumbSize.toPx() }
                val padPx = with(density) { thumbPadding.toPx() }
                val maxDragPx = (trackWidthPx - thumbSizePx - padPx * 2f).coerceAtLeast(1f)
                val offsetX = remember { Animatable(0f) }
                var completed by remember { mutableStateOf(false) }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .clip(CircleShape)
                        .background(UnlockSurface)
                        .border(1.dp, UnlockAccent.copy(alpha = 0.35f), CircleShape)
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Slide to unlock"
                            onClick(label = "Unlock") {
                                if (!completed) {
                                    completed = true
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    latestOnUnlocked()
                                }
                                true
                            }
                        }
                        .onSizeChanged { trackWidthPx = it.width.toFloat() }
                        .padding(thumbPadding),
                ) {
                    val fraction = (offsetX.value / maxDragPx).coerceIn(0f, 1f)
                    Text(
                        text = "Slide to unlock",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = (0.72f * (1f - fraction)).coerceAtLeast(0.15f)),
                        modifier = Modifier.align(Alignment.Center),
                    )
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                            .size(thumbSize)
                            .clip(CircleShape)
                            .background(if (fraction > 0.8f) UnlockSuccess else UnlockAccent)
                            .pointerInput(maxDragPx, completed) {
                                if (completed) return@pointerInput
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        if (offsetX.value / maxDragPx >= 0.82f) {
                                            completed = true
                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            scope.launch {
                                                offsetX.animateTo(maxDragPx, tween(if (reduceMotion) 0 else 120))
                                                latestOnUnlocked()
                                            }
                                        } else {
                                            scope.launch {
                                                offsetX.animateTo(0f, tween(if (reduceMotion) 0 else 220))
                                            }
                                        }
                                    },
                                    onDragCancel = {
                                        scope.launch {
                                            offsetX.animateTo(0f, tween(if (reduceMotion) 0 else 220))
                                        }
                                    },
                                    onHorizontalDrag = { change, dragAmount ->
                                        change.consume()
                                        val next = (offsetX.value + dragAmount).coerceIn(0f, maxDragPx)
                                        scope.launch { offsetX.snapTo(next) }
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (fraction > 0.8f) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Slide thumb",
                            tint = Color.White,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConstellationUnlock(
    onUnlocked: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val latestOnUnlocked by rememberUpdatedState(onUnlocked)
    val nodes = remember { generateConstellationNodes() }
    var nextExpected by remember { mutableIntStateOf(1) }
    var misstep by remember { mutableStateOf(false) }

    Text(
        text = "Trace the constellation",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = Color.White,
    )
    Spacer(Modifier.height(Spacing.xs))
    Text(
        text = if (misstep) "Start again from 1" else "Tap the glowing stars in order: 1 → 5",
        style = MaterialTheme.typography.bodySmall,
        color = if (misstep) Color(0xFFFF6B6B) else UnlockMuted,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(Spacing.xl))

    BoxWithConstraints(
        modifier = Modifier
            .size(272.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(UnlockSurface)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(28.dp)),
    ) {
        val boxW = maxWidth
        val boxH = maxHeight
        val connectedCount = (nextExpected - 1).coerceIn(0, nodes.size)

        Canvas(modifier = Modifier.fillMaxSize()) {
            // Subtle background dust dots
            for (i in 0 until 12) {
                val angle = i * (2.0 * PI / 12.0)
                val rx = size.width * (0.5f + 0.42f * cos(angle).toFloat())
                val ry = size.height * (0.5f + 0.42f * sin(angle).toFloat())
                drawCircle(color = Color.White.copy(alpha = 0.06f), radius = 1.5.dp.toPx(), center = Offset(rx, ry))
            }
            // Faint guide lines for full constellation
            for (i in 0 until nodes.lastIndex) {
                val a = nodes[i]
                val b = nodes[i + 1]
                drawLine(
                    color = Color.White.copy(alpha = 0.07f),
                    start = Offset(size.width * a.xFraction, size.height * a.yFraction),
                    end = Offset(size.width * b.xFraction, size.height * b.yFraction),
                    strokeWidth = 1.5.dp.toPx(),
                )
            }
            // Lit constellation paths between completed stars
            for (i in 0 until (connectedCount - 1).coerceAtLeast(0)) {
                val a = nodes[i]
                val b = nodes[i + 1]
                drawLine(
                    color = UnlockSuccess.copy(alpha = 0.85f),
                    start = Offset(size.width * a.xFraction, size.height * a.yFraction),
                    end = Offset(size.width * b.xFraction, size.height * b.yFraction),
                    strokeWidth = 2.8.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }

        val nodeSize = 48.dp
        nodes.forEach { node ->
            val solved = node.number < nextExpected
            val isNext = node.number == nextExpected
            val pulse by animateFloatAsState(
                targetValue = if (isNext) 1f else 0f,
                animationSpec = tween(250),
                label = "StarPulse${node.number}",
            )
            Box(
                modifier = Modifier
                    .offset(
                        x = boxW * node.xFraction - nodeSize / 2,
                        y = boxH * node.yFraction - nodeSize / 2,
                    )
                    .size(nodeSize)
                    .clip(CircleShape)
                    .background(
                        when {
                            solved -> UnlockSuccess.copy(alpha = 0.22f)
                            isNext -> UnlockAccent.copy(alpha = 0.22f + 0.1f * pulse)
                            else -> Color.White.copy(alpha = 0.06f)
                        },
                    )
                    .border(
                        width = if (isNext || solved) 1.5.dp else 1.dp,
                        color = when {
                            solved -> UnlockSuccess
                            isNext -> UnlockAccent
                            else -> Color.White.copy(alpha = 0.18f)
                        },
                        shape = CircleShape,
                    )
                    .clickable {
                        if (node.number == nextExpected) {
                            misstep = false
                            haptics.performHapticFeedback(
                                if (node.number == nodes.size) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove,
                            )
                            nextExpected += 1
                            if (nextExpected > nodes.size) {
                                scope.launch {
                                    delay(160L)
                                    latestOnUnlocked()
                                }
                            }
                        } else if (node.number > nextExpected) {
                            misstep = true
                            nextExpected = 1
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                if (solved) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Star ${node.number} connected",
                        tint = UnlockSuccess,
                        modifier = Modifier.size(18.dp),
                    )
                } else {
                    Text(
                        text = node.number.toString(),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isNext) Color.White else UnlockMuted,
                    )
                }
            }
        }
    }
}

private const val BREATHE_HOLD_MILLIS = 4_000
