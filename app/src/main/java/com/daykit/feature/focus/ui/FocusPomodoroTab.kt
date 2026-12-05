package com.daykit.feature.focus.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Coffee
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Tune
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.daykit.core.designsystem.LocalReduceMotion
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.asAccentContainer
import com.daykit.core.designsystem.components.AccentIconTile
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.AppSwitch
import com.daykit.core.designsystem.components.EmptyState
import com.daykit.core.designsystem.components.FilterChipButton
import com.daykit.core.designsystem.components.PrimaryButton
import com.daykit.core.designsystem.components.SecondaryButton
import com.daykit.core.designsystem.components.ditheredGlow
import com.daykit.core.designsystem.extendedColors
import com.daykit.core.designsystem.tabularNums
import com.daykit.core.util.TimeFormat
import com.daykit.feature.dayflow.data.DEFAULT_BREAK_DURATION_MILLIS
import com.daykit.feature.dayflow.data.DEFAULT_WORK_DURATION_MILLIS
import com.daykit.feature.dayflow.data.PomodoroSessionEntity
import com.daykit.feature.dayflow.data.focusedMinutesOn
import com.daykit.feature.dayflow.data.sessionElapsedMillis
import com.daykit.feature.focus.data.FocusModeSnapshot
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.cos
import kotlin.math.sin

internal val FOCUS_DURATION_OPTIONS_MINUTES = listOf(15, 25, 45, 60, 0) // 0 = Open-ended
internal val FOCUS_LABEL_PRESETS = listOf("Deep Work", "Study", "Reading", "Writing")

private fun sessionDateFormatter(): DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d · ${TimeFormat.pattern()}")

/**
 * Populates the unified "Session" tab (Pomodoro + Minimal Focus Mode) inside
 * [FocusScreen]'s LazyColumn.
 */
@OptIn(ExperimentalLayoutApi::class)
internal fun LazyListScope.pomodoroTabItems(
    sessions: List<PomodoroSessionEntity>,
    nowMillis: Long,
    selectedDurationMinutes: Int,
    selectedLabel: String,
    minimalModeEnabled: Boolean,
    hasUsageAccess: Boolean,
    focusModeSnapshot: FocusModeSnapshot,
    onSelectDurationMinutes: (Int) -> Unit,
    onSelectLabel: (String) -> Unit,
    onToggleMinimalMode: (Boolean) -> Unit,
    onOpenMinimalSetup: () -> Unit,
    onGrantUsageAccess: () -> Unit,
    onOpenMinimalScreen: () -> Unit,
    onStartWork: () -> Unit,
    onStartBreak: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onStop: () -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
    val active = sessions.firstOrNull { it.state == "running" || it.state == "paused" }
        ?.takeUnless { it.durationMillis > 0L && it.state == "running" && nowMillis >= it.endAtMillis }

    val minimalRunning = focusModeSnapshot.isRunning(nowMillis)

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
        FocusSessionHeroCard(
            active = active,
            nowMillis = nowMillis,
            selectedDurationMinutes = selectedDurationMinutes,
            selectedLabel = selectedLabel,
            minimalModeEnabled = minimalModeEnabled,
            hasUsageAccess = hasUsageAccess,
            focusModeSnapshot = focusModeSnapshot,
            minimalRunning = minimalRunning,
            onSelectDurationMinutes = onSelectDurationMinutes,
            onSelectLabel = onSelectLabel,
            onToggleMinimalMode = onToggleMinimalMode,
            onOpenMinimalSetup = onOpenMinimalSetup,
            onGrantUsageAccess = onGrantUsageAccess,
            onOpenMinimalScreen = onOpenMinimalScreen,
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
                    description = "Start a Focus timer or Minimal Screen session above to log deep work.",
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FocusSessionHeroCard(
    active: PomodoroSessionEntity?,
    nowMillis: Long,
    selectedDurationMinutes: Int,
    selectedLabel: String,
    minimalModeEnabled: Boolean,
    hasUsageAccess: Boolean,
    focusModeSnapshot: FocusModeSnapshot,
    minimalRunning: Boolean,
    onSelectDurationMinutes: (Int) -> Unit,
    onSelectLabel: (String) -> Unit,
    onToggleMinimalMode: (Boolean) -> Unit,
    onOpenMinimalSetup: () -> Unit,
    onGrantUsageAccess: () -> Unit,
    onOpenMinimalScreen: () -> Unit,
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
    val isActiveMinimal = minimalRunning || (active?.minimalMode == true)
    val isPeeking = minimalRunning && focusModeSnapshot.isQuickPeeking(nowMillis)

    val accent = when {
        isPeeking -> accents.orange
        isPaused -> accents.orange
        isBreak -> accents.mint
        isActiveMinimal || minimalModeEnabled -> accents.blue
        isRunning -> accents.indigo
        else -> accents.indigo
    }
    val badgeText = when {
        isPeeking -> "QUICK PEEK"
        isActiveMinimal -> focusModeSnapshot.label.ifBlank { "MINIMAL FOCUS" }.uppercase()
        isPaused -> "PAUSED"
        isBreak -> "SHORT BREAK"
        isRunning -> active?.label?.takeIf { it.isNotBlank() }?.uppercase() ?: "DEEP FOCUS"
        minimalModeEnabled -> "MINIMAL FOCUS"
        else -> "POMODORO"
    }

    val plannedDurationMillis = if (selectedDurationMinutes <= 0) 0L else selectedDurationMinutes * 60_000L
    val activeDurationMillis = active?.durationMillis ?: if (minimalRunning) focusModeSnapshot.durationMillis else plannedDurationMillis
    val isOpenEnded = activeDurationMillis <= 0L

    val displayMillis = when {
        minimalRunning -> if (focusModeSnapshot.isOpenEnded) {
            focusModeSnapshot.elapsedMillis(nowMillis)
        } else {
            focusModeSnapshot.remainingMillis(nowMillis)
        }
        active != null && active.durationMillis <= 0L -> sessionElapsedMillis(active, nowMillis)
        active?.state == "paused" -> active.remainingMillis
        active?.state == "running" -> (active.endAtMillis - nowMillis).coerceAtLeast(0L)
        else -> plannedDurationMillis
    }

    val rawProgress = when {
        isOpenEnded -> 1f
        active != null || minimalRunning -> (displayMillis.toFloat() / activeDurationMillis.coerceAtLeast(1L)).coerceIn(0f, 1f)
        else -> 1f
    }

    val caption = when {
        isPeeking -> "Resumes in ${formatRemaining(focusModeSnapshot.quickPeekRemainingMillis(nowMillis))}"
        isActiveMinimal -> if (isOpenEnded) "Elapsed · Minimal Screen on" else "Minimal Screen active"
        isPaused -> "Tap Resume when ready"
        isBreak -> "Step away & recharge"
        isRunning -> if (isOpenEnded) "Elapsed · Stay locked in" else "Stay locked in"
        minimalModeEnabled -> "${focusModeSnapshot.allowedPackages.size} allowed apps · ${focusModeSnapshot.unlockStyle.shortLabel}"
        selectedDurationMinutes <= 0 -> "Open-ended timer"
        else -> "$selectedDurationMinutes min focus · 5 min break"
    }

    val timeText = when {
        active == null && !minimalRunning && selectedDurationMinutes <= 0 -> "Open"
        else -> formatClockDisplay(displayMillis)
    }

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
                .ditheredGlow(accent, alpha = if (isRunning || minimalRunning) 0.18f else 0.09f)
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

            Spacer(Modifier.height(Spacing.md))

            PomodoroDial(
                progress = animatedProgress,
                accent = accent,
                timeText = timeText,
                caption = caption,
            )

            // Idle configuration: duration presets, optional label, Minimal Screen switch
            if (active == null && !minimalRunning) {
                Spacer(Modifier.height(Spacing.md))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    FOCUS_DURATION_OPTIONS_MINUTES.forEach { mins ->
                        FilterChipButton(
                            text = if (mins == 0) "Open" else "${mins}m",
                            selected = selectedDurationMinutes == mins,
                            onClick = { onSelectDurationMinutes(mins) },
                        )
                    }
                }

                Spacer(Modifier.height(Spacing.sm))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.xs, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    FOCUS_LABEL_PRESETS.forEach { preset ->
                        val picked = selectedLabel == preset
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(
                                    if (picked) accent.asAccentContainer() else MaterialTheme.extendedColors.inputField,
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (picked) accent.copy(alpha = 0.6f) else Color.Transparent,
                                    shape = CircleShape,
                                )
                                .clickable { onSelectLabel(if (picked) "" else preset) }
                                .padding(horizontal = 11.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = preset,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (picked) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (picked) accent else MaterialTheme.extendedColors.textMuted,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(Spacing.md))

                // Unified Minimal Screen mode panel right inside the Session card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.extendedColors.inputField)
                        .border(
                            width = 1.dp,
                            color = if (minimalModeEnabled) accent.copy(alpha = 0.45f) else MaterialTheme.extendedColors.divider,
                            shape = RoundedCornerShape(16.dp),
                        )
                        .padding(horizontal = Spacing.md, vertical = Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        AccentIconTile(
                            icon = Icons.Rounded.PhoneAndroid,
                            accent = accent,
                            size = 34.dp,
                            iconSize = 18.dp,
                        )
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Minimal Screen",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Only selected apps & Emergency dialer",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.extendedColors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        AppSwitch(
                            checked = minimalModeEnabled,
                            onCheckedChange = onToggleMinimalMode,
                        )
                    }

                    if (minimalModeEnabled) {
                        HorizontalDivider(color = MaterialTheme.extendedColors.divider)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable(onClick = onOpenMinimalSetup)
                                .padding(vertical = 6.dp, horizontal = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(Spacing.xs))
                            Text(
                                text = "${focusModeSnapshot.allowedPackages.size} allowed apps · ${focusModeSnapshot.unlockStyle.shortLabel}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "Customize",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = accent,
                            )
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        if (!hasUsageAccess) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(MaterialTheme.extendedColors.warningContainer)
                                    .clickable(onClick = onGrantUsageAccess)
                                    .padding(horizontal = Spacing.sm, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Grant Usage Access to block other apps",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.extendedColors.warning,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = "Enable",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.extendedColors.warning,
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(Spacing.lg))

            // Primary action controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                when {
                    minimalRunning -> {
                        PrimaryButton(
                            text = "Open Minimal Screen",
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = {
                                Icon(Icons.Rounded.SelfImprovement, contentDescription = null, modifier = Modifier.size(18.dp))
                            },
                            onClick = onOpenMinimalScreen,
                        )
                    }

                    active == null -> {
                        val startLabel = when {
                            minimalModeEnabled && selectedDurationMinutes <= 0 -> "Start Minimal"
                            minimalModeEnabled -> "Minimal ${selectedDurationMinutes}m"
                            selectedDurationMinutes <= 0 -> "Start Focus"
                            else -> "Focus ${selectedDurationMinutes}m"
                        }
                        PrimaryButton(
                            text = startLabel,
                            modifier = Modifier.weight(1.35f),
                            leadingIcon = {
                                Icon(
                                    if (minimalModeEnabled) Icons.Rounded.SelfImprovement else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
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
                    }

                    else -> {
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
    Box(modifier = Modifier.size(204.dp), contentAlignment = Alignment.Center) {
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
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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
    val accent = when {
        isBreak -> accents.mint
        session.minimalMode -> accents.blue
        else -> accents.indigo
    }
    val spentMin = sessionElapsedMillis(session, session.finishedAtMillis ?: session.endAtMillis) / 60_000L
    val whenLabel = Instant.ofEpochMilli(session.startedAtMillis)
        .atZone(zone)
        .format(sessionDateFormatter())
    val title = when {
        isBreak -> "Short Break"
        session.label.isNotBlank() -> session.label
        session.minimalMode -> "Minimal Focus"
        else -> "Focus Session"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AccentIconTile(
            icon = when {
                isBreak -> Icons.Rounded.Coffee
                session.minimalMode -> Icons.Rounded.SelfImprovement
                else -> Icons.Rounded.Timer
            },
            accent = accent,
            size = 34.dp,
            iconSize = 18.dp,
        )
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (session.minimalMode && !isBreak) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(accents.blue.asAccentContainer())
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = "Minimal",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = accents.blue,
                        )
                    }
                }
            }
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
    val seconds = ((millis + 999L) / 1000L).coerceAtLeast(0L)
    return "%02d:%02d".format(seconds / 60L, seconds % 60L)
}

private fun formatClockDisplay(millis: Long): String {
    val totalSeconds = (millis / 1_000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}

private fun formatDurationShort(minutes: Long): String =
    if (minutes < 60L) "${minutes}m" else "${minutes / 60L}h ${(minutes % 60L).toString().padStart(2, '0')}m"
