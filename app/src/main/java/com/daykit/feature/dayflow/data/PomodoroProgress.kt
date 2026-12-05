package com.daykit.feature.dayflow.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Elapsed active milliseconds for a single Pomodoro or Minimal Focus session.
 * Handles legacy 25m/5m rows, custom-duration timers, and open-ended sessions
 * (`durationMillis == 0L`, where `endAtMillis` acts as the live resume anchor
 * and `remainingMillis` stores accumulated elapsed time when paused/finished).
 */
fun sessionElapsedMillis(
    session: PomodoroSessionEntity,
    nowMillis: Long,
): Long {
    if (session.durationMillis <= 0L) {
        return when (session.state) {
            "running" -> {
                val anchor = if (session.endAtMillis > 0L) session.endAtMillis else session.startedAtMillis
                (nowMillis - anchor).coerceAtLeast(0L)
            }
            else -> session.remainingMillis.coerceAtLeast(0L)
        }
    }
    val total = session.durationMillis
    val remaining = when (session.state) {
        "completed" -> 0L
        "running" -> (session.endAtMillis - nowMillis).coerceAtLeast(0L)
        else -> session.remainingMillis
    }
    return (total - remaining).coerceIn(0L, total)
}

/** Focus time spent on work sessions started on [date], including an active session. */
fun focusedMinutesOn(
    sessions: List<PomodoroSessionEntity>,
    date: LocalDate,
    nowMillis: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): Long = sessions.asSequence()
    .filter { it.kind == "work" }
    .filter { Instant.ofEpochMilli(it.startedAtMillis).atZone(zone).toLocalDate() == date }
    .sumOf { session -> sessionElapsedMillis(session, nowMillis) } / 60_000L

