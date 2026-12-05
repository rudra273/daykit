package com.daykit.feature.focus.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.daykit.core.designsystem.LocalReduceMotion
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.asAccentContainer
import com.daykit.core.designsystem.components.AccentIconTile
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.EmptyState
import com.daykit.core.designsystem.components.PrimaryButton
import com.daykit.core.designsystem.components.SecondaryButton
import com.daykit.core.designsystem.components.ditheredGlow
import com.daykit.core.designsystem.extendedColors
import com.daykit.core.designsystem.tabularNums
import com.daykit.core.util.TimeFormat
import com.daykit.feature.dayflow.data.PomodoroSessionEntity
import com.daykit.feature.dayflow.data.focusedMinutesOn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.cos
import kotlin.math.sin

private const val WORK_MILLIS = 25 * 60_000L
private const val BREAK_MILLIS = 5 * 60_000L

private fun sessionDateFormatter(): DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d · ${TimeFormat.pattern()}")

/**
 * Populates the "Timer" (Pomodoro) tab inside [FocusScreen]'s LazyColumn.
 */
internal fun LazyListScope.pomodoroTabItems(
    sessions: List<PomodoroSessionEntity>,
    nowMillis: Long,
    onStartWork: () -> Unit,
    onStartBreak: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val active = sessions.firstOrNull { it.state == "running" || it.state == "paused" }
        ?.takeUnless { it.state == "running" && nowMillis >= it.endAtMillis }

    val focusedToday = focusedMinutesOn(sessions, today, nowMillis, zone)
    val completedToday = sessions.count {
        it.state == "completed" && it.kind == "work" &&
            Instant.ofEpochMilli(it.startedAtMillis).atZone(zone).toLocalDate() == today
    }
    val weekMinutes = (0L..6L).sumOf { offset ->
        focusedMinutesOn(sessions, today.minusDays(offset), nowMillis, zone)
    }
    val finished = sessions.filter { it.state == "completed" || it.state == "stopped" }.take(20)

    item(key = "pomo-hero") {
        PomodoroHeroCard(
            active = active,
            nowMillis = nowMillis,
            onStartWork = onStartWork,
            onStartBreak = onStartBreak,
            onPause = onPause,
            onResume = onResume,
            onStop = onStop,
        )
    }

    item(key = "pomo-stats") {
        PomodoroStatsCard(
            focusedToday = focusedToday,
            completedToday = completedToday,
            weekMinutes = weekMinutes,
        )
    }

    item(key = "pomo-history-header") {
        FocusModeHeader(
            mode = null,
            title = "Recent sessions",
        )
    }

    if (finished.isEmpty()) {
        item(key = "pomo-history-empty") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                EmptyState(
                    icon = Icons.Rounded.Timer,
                    title = "No sessions yet",
                    description = "Start a 25-minute Pomodoro above to log focused work.",
                    accent = MaterialTheme.extendedColors.accents.indigo,
                )
            }
        }
    } else {
        item(key = "pomo-history-list") {
            AppCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(vertical = Spacing.xs)) {
                finished.forEachIndexed { index, session ->
                    PomodoroHistoryRow(session = session, zone = zone)
                    if (index < finished.lastIndex) {
                        HorizontalDivider(
                            color = MaterialTheme.extendedColors.divider,
                            modifier = Modifier.padding(start = 62.dp, end = Spacing.lg),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PomodoroHeroCard(
    active: PomodoroSessionEntity?,
    nowMillis: Long,
    onStartWork: () -> Unit,
    onStartBreak: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
) {
    val accents = MaterialTheme.extendedColors.accents
    val isBreak = active?.kind == "break"
    val isPaused = active?.state == "paused"
    val isRunning = active?.state == "running"
    val accent = when {
        isPaused -> accents.orange
        isBreak -> accents.mint
        isRunning -> accents.indigo
        else -> accents.indigo
    }
    val badgeText = when {
        isPaused -> "PAUSED"
        isBreak -> "SHORT BREAK"
        isRunning -> "DEEP FOCUS"
        else -> "POMODORO"
    }
    val caption = when {
        isPaused -> "Tap Resume when ready"
        isBreak -> "Step away & recharge"
        isRunning -> "Stay locked in"
        else -> "25 min focus · 5 min break"
    }

    val duration = if (isBreak) BREAK_MILLIS else WORK_MILLIS
    val remainingMillis = when (active?.state) {
        "paused" -> active.remainingMillis
        "running" -> (active.endAtMillis - nowMillis).coerceAtLeast(0L)
        else -> duration
    }
    val rawProgress = (remainingMillis.toFloat() / duration).coerceIn(0f, 1f)
    val reduceMotion = LocalReduceMotion.current
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = if (reduceMotion) tween(0) else tween(650),
        label = "PomodoroRingProgress",
    )

    AppCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(0.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .ditheredGlow(accent, alpha = if (isRunning) 0.18f else 0.09f)
                .padding(Spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(accent.asAccentContainer())
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                )
            }

            Spacer(Modifier.height(Spacing.lg))

            PomodoroDial(
                progress = animatedProgress,
                accent = accent,
                timeText = formatRemaining(remainingMillis),
                caption = caption,
            )

            Spacer(Modifier.height(Spacing.lg))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                if (active == null) {
                    PrimaryButton(
                        text = "Focus 25m",
                        modifier = Modifier.weight(1f),
                        leadingIcon = {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        onClick = onStartWork,
                    )
                    SecondaryButton(
                        text = "Break 5m",
                        modifier = Modifier.weight(1f),
                        leadingIcon = {
                            Icon(Icons.Rounded.Coffee, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        onClick = onStartBreak,
                    )
                } else {
                    if (isRunning) {
                        PrimaryButton(
                            text = "Pause",
                            modifier = Modifier.weight(1f),
                            leadingIcon = {
                                Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            onClick = onPause,
                        )
                    } else {
                        PrimaryButton(
                            text = "Resume",
                            modifier = Modifier.weight(1f),
                            leadingIcon = {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            onClick = onResume,
                        )
                    }
                    SecondaryButton(
                        text = "Stop",
                        modifier = Modifier.weight(1f),
                        leadingIcon = {
                            Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                        },
                        onClick = onStop,
                    )
                }
            }
        }
    }
}

@Composable
private fun PomodoroDial(
    progress: Float,
    accent: Color,
    timeText: String,
    caption: String,
) {
    val trackColor = MaterialTheme.extendedColors.inputField
    val tickMuted = MaterialTheme.extendedColors.divider
    Box(modifier = Modifier.size(212.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 10.dp.toPx()
            val inset = stroke / 2f + 10.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val arcTopLeft = Offset(inset, inset)

            // Outer precision ticks
            val cx = size.width / 2f
            val cy = size.height / 2f
            val outerR = size.minDimension * 0.495f
            val innerR = outerR - 4.5.dp.toPx()
            val totalTicks = 60
            val activeTicks = (progress * totalTicks).toInt()
            for (i in 0 until totalTicks) {
                val deg = -90.0 + i * (360.0 / totalTicks)
                val rad = Math.toRadians(deg)
                val isMajor = i % 5 == 0
                val rIn = if (isMajor) innerR - 2.dp.toPx() else innerR
                drawLine(
                    color = if (i < activeTicks) accent.copy(alpha = 0.65f) else tickMuted,
                    start = Offset(cx + (cos(rad) * rIn).toFloat(), cy + (sin(rad) * rIn).toFloat()),
                    end = Offset(cx + (cos(rad) * outerR).toFloat(), cy + (sin(rad) * outerR).toFloat()),
                    strokeWidth = if (isMajor) 2.dp.toPx() else 1.2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            // Smooth inner progress ring
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
            if (progress > 0f) {
                drawArc(
                    color = accent,
                    startAngle = -90f,
                    sweepAngle = 360f * progress,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = timeText,
                style = MaterialTheme.typography.displayMedium.tabularNums,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = caption,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.extendedColors.textMuted,
            )
        }
    }
}

@Composable
private fun PomodoroStatsCard(
    focusedToday: Long,
    completedToday: Int,
    weekMinutes: Long,
) {
    val accents = MaterialTheme.extendedColors.accents
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            TimerMetric(
                value = formatDurationShort(focusedToday),
                label = "Focused today",
                color = accents.indigo,
                modifier = Modifier.weight(1f),
            )
            TimerMetric(
                value = completedToday.toString(),
                label = "Completed",
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            TimerMetric(
                value = formatDurationShort(weekMinutes),
                label = "Last 7 days",
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun TimerMetric(
    value: String,
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.tabularNums,
            fontWeight = FontWeight.SemiBold,
            color = color,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.extendedColors.textMuted,
        )
    }
}

@Composable
private fun PomodoroHistoryRow(
    session: PomodoroSessionEntity,
    zone: ZoneId,
) {
    val accents = MaterialTheme.extendedColors.accents
    val isBreak = session.kind == "break"
    val accent = if (isBreak) accents.mint else accents.indigo
    val totalDuration = if (isBreak) BREAK_MILLIS else WORK_MILLIS
    val spentMin = ((totalDuration - if (session.state == "completed") 0L else session.remainingMillis)
        .coerceIn(0L, totalDuration)) / 60_000L
    val whenLabel = Instant.ofEpochMilli(session.startedAtMillis)
        .atZone(zone)
        .format(sessionDateFormatter())

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AccentIconTile(
            icon = if (isBreak) Icons.Rounded.Coffee else Icons.Rounded.Timer,
            accent = accent,
            size = 34.dp,
            iconSize = 18.dp,
        )
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(
                text = if (isBreak) "Short Break" else "Focus Session",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "$whenLabel · ${session.state.replaceFirstChar { it.uppercase() }}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.extendedColors.textMuted,
            )
        }
        Text(
            text = "${spentMin}m",
            style = MaterialTheme.typography.labelLarge.tabularNums,
            color = if (session.state == "completed") accent else MaterialTheme.extendedColors.textMuted,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private fun formatRemaining(millis: Long): String {
    val seconds = (millis + 999L) / 1000L
    return "%02d:%02d".format(seconds / 60L, seconds % 60L)
}

private fun formatDurationShort(minutes: Long): String =
    if (minutes < 60L) "${minutes}m" else "${minutes / 60L}h ${(minutes % 60L).toString().padStart(2, '0')}m"
