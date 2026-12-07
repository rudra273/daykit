package com.daykit.feature.reminder.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class ReminderFrequency { MINUTELY, HOURLY, DAILY, WEEKLY, MONTHLY, YEARLY }

/** Calendar recurrence anchored to the original local time, including across DST changes. */
data class ReminderRecurrence(
    val frequency: ReminderFrequency,
    val interval: Int = 1,
    val weekdays: Int = 0,
    val untilEpochDay: Long? = null,
    val zoneId: String = ZoneId.systemDefault().id,
    val anchorMillis: Long,
) {
    init {
        require(interval in 1..999) { "Repeat interval must be between 1 and 999" }
        require(weekdays in 0..127)
        require(frequency != ReminderFrequency.WEEKLY || weekdays != 0) { "Choose at least one weekday" }
        val anchor = Instant.ofEpochMilli(anchorMillis).atZone(ZoneId.of(zoneId)).toLocalDate()
        require(untilEpochDay == null || untilEpochDay >= anchor.toEpochDay()) { "End date must be on or after the start date" }
    }

    /** First occurrence strictly after [afterMillis]. End date is inclusive in the saved timezone. */
    fun nextAfter(afterMillis: Long): Long? {
        val zone = ZoneId.of(zoneId)
        val fixedIntervalMillis = when (frequency) {
            ReminderFrequency.MINUTELY -> interval * 60_000L
            ReminderFrequency.HOURLY -> interval * 3_600_000L
            else -> null
        }
        if (fixedIntervalMillis != null) {
            val steps = if (afterMillis < anchorMillis) 0L else (afterMillis - anchorMillis) / fixedIntervalMillis + 1L
            val candidate = runCatching { Math.addExact(anchorMillis, Math.multiplyExact(steps, fixedIntervalMillis)) }
                .getOrNull() ?: return null
            if (untilEpochDay != null && Instant.ofEpochMilli(candidate).atZone(zone).toLocalDate().toEpochDay() > untilEpochDay) {
                return null
            }
            return candidate
        }
        val anchor = Instant.ofEpochMilli(anchorMillis).atZone(zone)
        val start = anchor.toLocalDate()
        val anchorTime = anchor.toLocalTime()
        val baseDate = maxOf(start, Instant.ofEpochMilli(afterMillis).atZone(zone).toLocalDate())

        fun withinUntil(date: LocalDate): Boolean =
            untilEpochDay == null || date.toEpochDay() <= untilEpochDay

        fun candidateMillis(date: LocalDate): Long =
            date.atTime(anchorTime).atZone(zone).toInstant().toEpochMilli()

        return when (frequency) {
            ReminderFrequency.MINUTELY, ReminderFrequency.HOURLY -> error("Handled above")

            ReminderFrequency.DAILY -> {
                val diffDays = ChronoUnit.DAYS.between(start, baseDate)
                val rem = diffDays % interval
                var date = if (rem == 0L) baseDate else baseDate.plusDays(interval - rem)
                repeat(3) {
                    if (!withinUntil(date)) return null
                    val candidate = candidateMillis(date)
                    if (candidate >= anchorMillis && candidate > afterMillis) return candidate
                    date = date.plusDays(interval.toLong())
                }
                null
            }

            ReminderFrequency.WEEKLY -> {
                val startWeek = start.minusDays((start.dayOfWeek.value - 1).toLong())
                val baseWeek = baseDate.minusDays((baseDate.dayOfWeek.value - 1).toLong())
                val weeksBetween = ChronoUnit.WEEKS.between(startWeek, baseWeek)
                val rem = weeksBetween % interval
                var weekStart = if (rem == 0L) baseWeek else baseWeek.plusWeeks(interval - rem)
                repeat(3) {
                    for (offset in 0..6) {
                        if (weekdays and (1 shl offset) == 0) continue
                        val date = weekStart.plusDays(offset.toLong())
                        if (!withinUntil(date)) return null
                        if (!date.isBefore(baseDate)) {
                            val candidate = candidateMillis(date)
                            if (candidate >= anchorMillis && candidate > afterMillis) return candidate
                        }
                    }
                    weekStart = weekStart.plusWeeks(interval.toLong())
                }
                null
            }

            ReminderFrequency.MONTHLY -> {
                val startMonth = start.withDayOfMonth(1)
                val baseMonth = baseDate.withDayOfMonth(1)
                val monthsBetween = ChronoUnit.MONTHS.between(startMonth, baseMonth)
                val rem = monthsBetween % interval
                var month = if (rem == 0L) baseMonth else baseMonth.plusMonths(interval - rem)
                repeat(3) {
                    val date = month.withDayOfMonth(minOf(start.dayOfMonth, month.lengthOfMonth()))
                    if (!withinUntil(date)) return null
                    if (!date.isBefore(baseDate)) {
                        val candidate = candidateMillis(date)
                        if (candidate >= anchorMillis && candidate > afterMillis) return candidate
                    }
                    month = month.plusMonths(interval.toLong())
                }
                null
            }

            ReminderFrequency.YEARLY -> {
                val yearsBetween = (baseDate.year - start.year).toLong()
                val rem = yearsBetween % interval
                var year = baseDate.year.toLong() + if (rem == 0L) 0L else (interval - rem)
                repeat(3) {
                    if (year > java.time.Year.MAX_VALUE.toLong()) return null
                    val ym = java.time.YearMonth.of(year.toInt(), start.month)
                    val date = ym.atDay(minOf(start.dayOfMonth, ym.lengthOfMonth()))
                    if (!withinUntil(date)) return null
                    if (!date.isBefore(baseDate)) {
                        val candidate = candidateMillis(date)
                        if (candidate >= anchorMillis && candidate > afterMillis) return candidate
                    }
                    year += interval.toLong()
                }
                null
            }
        }
    }

    fun encode(): String = listOf(frequency.name, interval, weekdays, untilEpochDay ?: "", zoneId, anchorMillis).joinToString("|")

    fun describe(): String {
        val unit = when (frequency) {
            ReminderFrequency.MINUTELY -> "minute"
            ReminderFrequency.HOURLY -> "hour"
            ReminderFrequency.DAILY -> "day"
            ReminderFrequency.WEEKLY -> "week"
            ReminderFrequency.MONTHLY -> "month"
            ReminderFrequency.YEARLY -> "year"
        }
        val days = if (frequency == ReminderFrequency.WEEKLY) " on " + java.time.DayOfWeek.entries
            .filter { weekdays and (1 shl (it.value - 1)) != 0 }
            .joinToString(", ") { it.name.take(3).lowercase().replaceFirstChar(Char::uppercase) } else ""
        return "Every ${if (interval == 1) "" else "$interval "}$unit${if (interval == 1) "" else "s"}$days" +
            (untilEpochDay?.let { " · until ${LocalDate.ofEpochDay(it)}" } ?: "")
    }

    companion object {
        fun decode(value: String): ReminderRecurrence {
            val parts = value.split('|')
            require(parts.size == 6)
            return ReminderRecurrence(ReminderFrequency.valueOf(parts[0]), parts[1].toInt(), parts[2].toInt(),
                parts[3].takeIf { it.isNotEmpty() }?.toLong(), parts[4], parts[5].toLong())
        }
    }
}
