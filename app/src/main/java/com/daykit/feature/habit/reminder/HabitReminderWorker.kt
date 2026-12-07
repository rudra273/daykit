package com.daykit.feature.habit.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.daykit.DayKitApplication
import com.daykit.MainActivity
import com.daykit.R
import com.daykit.feature.notifications.data.DayKitNotificationCenter
import com.daykit.feature.notifications.data.NotificationSource
import com.daykit.navigation.Routes
import java.time.LocalDate

class HabitReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val habitId = inputData.getString(KEY_HABIT_ID).orEmpty()
        if (habitId.isBlank()) return Result.success()

        val app = applicationContext as? DayKitApplication ?: return Result.success()
        val repository = app.container.habitRepository
        val habit = runCatching { repository.getHabit(habitId) }.getOrNull()
        val scheduler = HabitReminderScheduler(applicationContext)
        if (habit == null || !habit.active || !habit.reminderEnabled) {
            scheduler.cancel(habitId)
            return Result.success()
        }

        val completedToday = runCatching {
            repository.isCompletedOn(habitId, LocalDate.now())
        }.getOrDefault(false)

        if (!completedToday) {
            showNotification(habit.habitId, habit.name)
        }
        scheduler.schedule(
            habitId = habit.habitId,
            hour = habit.reminderHour,
            minute = habit.reminderMinute,
            forceNextDay = true,
        )
        return Result.success()
    }

    private suspend fun showNotification(habitId: String, habitName: String) {
        ensureChannel()
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val intent = Intent(applicationContext, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            habitId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = "Time for $habitName"
        val body = "Check in today and keep the chain alive."
        DayKitNotificationCenter.recordNow(
            context = applicationContext,
            source = NotificationSource.Habit,
            title = title,
            body = body,
            targetRoute = Routes.TOOL_HABITS,
            dedupeKey = "habit:$habitId:${LocalDate.now()}",
        )
        val publicNotification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_todo_tracker)
            .setContentTitle("DayKit")
            .setContentText("Habit reminder")
            .build()
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_todo_tracker)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicNotification)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(habitId.hashCode(), notification)
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Habit reminders",
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val CHANNEL_ID = "habit_reminders"
        const val KEY_HABIT_ID = "habit_id"
        const val KEY_HABIT_NAME = "habit_name"
        const val KEY_HOUR = "hour"
        const val KEY_MINUTE = "minute"
    }
}
