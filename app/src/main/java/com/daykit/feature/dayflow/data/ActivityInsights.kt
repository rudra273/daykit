package com.daykit.feature.dayflow.data

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class BloodPressureLevel(val label: String) {
    Normal("Normal"),
    Elevated("Elevated"),
    HighStage1("High · Stage 1"),
    HighStage2("High · Stage 2"),
}

data class CycleSummary(
    val lastStartDate: LocalDate,
    val lastPeriodDate: LocalDate,
    val isOnPeriod: Boolean,
    val periodDay: Int?,
    val cycleDay: Int,
    val averageCycleLength: Int,
    val predictedNextStart: LocalDate,
    val daysUntilNext: Int,
    val trackedCycles: Int,
)

/**
 * Pure domain calculations for Dayflow activity logs: recency, average intervals,
 * blood-pressure classification, menstrual cycle estimates, and value formatting.
 */
object ActivityInsights {
    const val DEFAULT_CYCLE_LENGTH_DAYS = 28

    fun formatRelativeDays(lastDate: LocalDate, today: LocalDate): String {
        val diff = ChronoUnit.DAYS.between(lastDate, today)
        return when {
            diff == 0L -> "Today"
            diff == 1L -> "Yesterday"
            diff < 0L -> if (diff == -1L) "Tomorrow" else "In ${-diff} days"
            diff < 60L -> "$diff days ago"
            diff < 365L -> {
                val months = (diff / 30L).coerceAtLeast(2L)
                "$months months ago"
            }
            else -> {
                val years = (diff / 365L).coerceAtLeast(1L)
                if (years == 1L) "1 year ago" else "$years years ago"
            }
        }
    }

    /**
     * Average days between distinct logged dates, or null if fewer than two distinct dates exist.
     */
    fun averageIntervalDays(dates: List<LocalDate>): Int? {
        val sorted = dates.distinct().sorted()
        if (sorted.size < 2) return null
        val gaps = sorted.zipWithNext { a, b -> ChronoUnit.DAYS.between(a, b) }.filter { it > 0 }
        if (gaps.isEmpty()) return null
        return gaps.average().roundToInt().coerceAtLeast(1)
    }

    fun classifyBloodPressure(systolic: Int, diastolic: Int): BloodPressureLevel = when {
        systolic >= 140 || diastolic >= 90 -> BloodPressureLevel.HighStage2
        systolic >= 130 || diastolic >= 80 -> BloodPressureLevel.HighStage1
        systolic >= 120 && diastolic < 80 -> BloodPressureLevel.Elevated
        else -> BloodPressureLevel.Normal
    }

    /**
     * Groups period logs into cycles (a gap > 2 days starts a new cycle) and computes
     * the current cycle day, average length (when >= 2 cycles exist), and next window.
     */
    fun computeCycleSummary(
        logs: List<DayflowActivityLogEntity>,
        today: LocalDate,
    ): CycleSummary? {
        val dates = logs.mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }
            .filter { !it.isAfter(today.plusDays(1)) }
            .distinct()
            .sorted()
        if (dates.isEmpty()) return null

        val episodes = mutableListOf<MutableList<LocalDate>>()
        for (date in dates) {
            val current = episodes.lastOrNull()
            if (current == null || ChronoUnit.DAYS.between(current.last(), date) > 2L) {
                episodes.add(mutableListOf(date))
            } else {
                current.add(date)
            }
        }

        val starts = episodes.map { it.first() }
        val cycleLengths = starts.zipWithNext { a, b -> ChronoUnit.DAYS.between(a, b).toInt() }
            .filter { it in 18..60 }
        val avgLength = if (cycleLengths.isNotEmpty()) {
            cycleLengths.average().roundToInt()
        } else {
            DEFAULT_CYCLE_LENGTH_DAYS
        }

        val latestEpisode = episodes.last()
        val lastStart = latestEpisode.first()
        val lastPeriodDate = latestEpisode.last()
        val cycleDay = ChronoUnit.DAYS.between(lastStart, today).toInt().coerceAtLeast(0) + 1
        val isOnPeriod = !today.isBefore(lastStart) &&
            ChronoUnit.DAYS.between(lastPeriodDate, today) <= 0L
        val periodDay = if (isOnPeriod) {
            ChronoUnit.DAYS.between(lastStart, today).toInt().coerceAtLeast(0) + 1
        } else {
            null
        }
        val predictedNext = lastStart.plusDays(avgLength.toLong())
        val daysUntilNext = ChronoUnit.DAYS.between(today, predictedNext).toInt()

        return CycleSummary(
            lastStartDate = lastStart,
            lastPeriodDate = lastPeriodDate,
            isOnPeriod = isOnPeriod,
            periodDay = periodDay,
            cycleDay = cycleDay,
            averageCycleLength = avgLength,
            predictedNextStart = predictedNext,
            daysUntilNext = daysUntilNext,
            trackedCycles = episodes.size,
        )
    }

    fun formatNumber(value: Double): String {
        if (!value.isFinite()) return "0"
        val rounded = value.roundToLong()
        return if (abs(value - rounded.toDouble()) < 0.005) {
            rounded.toString()
        } else {
            String.format(Locale.US, "%.1f", value)
        }
    }

    fun dailySum(
        logs: List<DayflowActivityLogEntity>,
        activityId: String,
        date: LocalDate,
    ): Double {
        val key = date.toString()
        return logs.asSequence()
            .filter { it.activityId == activityId && it.date == key }
            .sumOf { it.value ?: 0.0 }
    }

    fun latestLog(
        logs: List<DayflowActivityLogEntity>,
        activityId: String,
    ): DayflowActivityLogEntity? = logs
        .asSequence()
        .filter { it.activityId == activityId }
        .maxWithOrNull(compareBy<DayflowActivityLogEntity> { it.date }.thenBy { it.loggedAtMillis })

    fun formatLogSummary(
        activity: ActivityDefinition,
        log: DayflowActivityLogEntity,
        formatMoney: (Long) -> String,
    ): String {
        val unit = log.unit.ifBlank { activity.unit }
        val parts = mutableListOf<String>()
        when (activity.inputType) {
            ActivityInputType.BloodPressure -> {
                val sys = log.value?.roundToInt()
                val dia = log.secondaryValue?.roundToInt()
                if (sys != null && dia != null) {
                    val level = classifyBloodPressure(sys, dia)
                    parts.add("$sys/$dia mmHg")
                    parts.add(level.label)
                }
                if (log.tag.isNotBlank()) parts.add(log.tag)
            }
            ActivityInputType.Workout -> {
                log.value?.takeIf { it > 0 }?.let { parts.add("${formatNumber(it)} min") }
                log.secondaryValue?.takeIf { it > 0 }?.let { parts.add("${formatNumber(it)} km") }
                if (log.tag.isNotBlank()) parts.add(log.tag)
            }
            ActivityInputType.Duration -> {
                log.value?.takeIf { it > 0 }?.let { parts.add("${formatNumber(it)} min") }
                if (log.tag.isNotBlank()) parts.add(log.tag)
            }
            ActivityInputType.Counter, ActivityInputType.Number -> {
                log.value?.let { v ->
                    val label = if (unit.isNotBlank()) "${formatNumber(v)} $unit" else formatNumber(v)
                    parts.add(label)
                }
                if (log.tag.isNotBlank()) parts.add(log.tag)
            }
            ActivityInputType.Cycle -> {
                if (log.tag.isNotBlank()) parts.add("${log.tag} flow") else parts.add("Period day")
            }
            ActivityInputType.Maintenance -> {
                if (log.tag.isNotBlank()) parts.add(log.tag)
                log.secondaryValue?.takeIf { it > 0 }?.let { parts.add("${formatNumber(it)} km") }
                log.costMinor?.takeIf { it > 0 }?.let { parts.add(formatMoney(it)) }
            }
            ActivityInputType.Event -> {
                if (log.tag.isNotBlank()) parts.add(log.tag)
                log.costMinor?.takeIf { it > 0 }?.let { parts.add(formatMoney(it)) }
            }
        }
        return if (parts.isEmpty()) "Logged" else parts.joinToString(" · ")
    }

    /** Short single-line card subtitle for the Activities hub. */
    fun trackerStatusLine(
        activity: ActivityDefinition,
        allLogs: List<DayflowActivityLogEntity>,
        today: LocalDate,
        formatMoney: (Long) -> String,
    ): String {
        val activityLogs = allLogs.filter { it.activityId == activity.id }
        if (activityLogs.isEmpty()) return "Not logged yet"

        if (activity.inputType == ActivityInputType.Cycle) {
            val cycle = computeCycleSummary(activityLogs, today)
            if (cycle != null) {
                return when {
                    cycle.isOnPeriod && cycle.periodDay != null -> "Period day ${cycle.periodDay}"
                    cycle.daysUntilNext in 0..5 -> "Cycle day ${cycle.cycleDay} · due in ${cycle.daysUntilNext}d"
                    else -> "Cycle day ${cycle.cycleDay}"
                }
            }
        }

        if (activity.inputType == ActivityInputType.Counter && activity.dailyGoal != null) {
            val todayTotal = dailySum(activityLogs, activity.id, today)
            if (todayTotal > 0.0) {
                val unitSuffix = if (activity.unit.isNotBlank()) " ${activity.unit}" else ""
                return "${formatNumber(todayTotal)} / ${formatNumber(activity.dailyGoal)}$unitSuffix today"
            }
        }

        val latest = latestLog(activityLogs, activity.id) ?: return "Not logged yet"
        val latestDate = runCatching { LocalDate.parse(latest.date) }.getOrNull() ?: today
        val whenText = formatRelativeDays(latestDate, today)

        return if (activity.isPeriodic) {
            val dates = activityLogs.mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }
            val avg = averageIntervalDays(dates)
            if (avg != null) "$whenText · ~${avg}d avg" else whenText
        } else {
            val summary = formatLogSummary(activity, latest, formatMoney)
            if (latestDate == today) "$summary · today" else "$summary · $whenText"
        }
    }
}
