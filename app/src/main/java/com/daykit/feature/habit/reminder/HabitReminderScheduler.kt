package com.daykit.feature.habit.reminder

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.daykit.feature.habit.data.Habit
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

class HabitReminderScheduler(
    context: Context,
) {
    private val appContext = context.applicationContext
    private val workManager = WorkManager.getInstance(appContext)

    fun schedule(habit: Habit) {
        if (!habit.reminderEnabled || !habit.active) {
            cancel(habit.habitId)
            return
        }
        schedule(
            habitId = habit.habitId,
            hour = habit.reminderHour,
            minute = habit.reminderMinute,
        )
    }

    fun schedule(habitId: String, hour: Int, minute: Int, forceNextDay: Boolean = false) {
        val delayMinutes = minutesUntil(hour, minute, forceNextDay)
        // Privacy: never store plaintext habit names in WorkManager's unencrypted inputData.
        val request = OneTimeWorkRequestBuilder<HabitReminderWorker>()
            .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
            .setInputData(
                workDataOf(
                    HabitReminderWorker.KEY_HABIT_ID to habitId,
                    HabitReminderWorker.KEY_HOUR to hour,
                    HabitReminderWorker.KEY_MINUTE to minute,
                ),
            )
            .build()
        workManager.enqueueUniqueWork(workName(habitId), ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel(habitId: String) {
        workManager.cancelUniqueWork(workName(habitId))
    }

    private fun minutesUntil(hour: Int, minute: Int, forceNextDay: Boolean): Long {
        val now = LocalDateTime.now()
        var target = now.withHour(hour.coerceIn(0, 23)).withMinute(minute.coerceIn(0, 59)).withSecond(0).withNano(0)
        // Advance to tomorrow if target has passed or is within 2 minutes (avoids duplicate same-day firing).
        if (forceNextDay || !target.isAfter(now.plusMinutes(2))) {
            target = target.plusDays(1)
        }
        return Duration.between(now, target).toMinutes().coerceAtLeast(1)
    }

    private fun workName(habitId: String): String = "habit_reminder_$habitId"
}
