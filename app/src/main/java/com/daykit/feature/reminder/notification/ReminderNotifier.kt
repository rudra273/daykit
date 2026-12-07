package com.daykit.feature.reminder.notification

import com.daykit.core.data.AppPreferences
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
import com.daykit.MainActivity
import com.daykit.R
import com.daykit.feature.notifications.data.DayKitNotificationCenter
import com.daykit.feature.notifications.data.NotificationSource
import com.daykit.feature.reminder.ui.ReminderAlarmActivity
import com.daykit.navigation.Routes

object ReminderNotifier {
    const val CHANNEL_ID = "reminders"

    suspend fun showAndRecord(
        context: Context,
        reminderId: String,
        title: String,
        occurrenceMillis: Long,
        alert: Boolean = true,
    ) {
        val appContext = context.applicationContext
        if (alert) {
            DayKitNotificationCenter.recordNow(
                context = appContext,
                source = NotificationSource.Reminder,
                title = title,
                body = timeRemainingText(occurrenceMillis),
                targetRoute = Routes.TOOL_REMINDERS,
                dedupeKey = "reminder:$reminderId:$occurrenceMillis",
            )
        }
        show(appContext, reminderId, title, occurrenceMillis, alert = alert, recordToCenter = false)
    }

    fun show(
        context: Context,
        reminderId: String,
        title: String,
        occurrenceMillis: Long,
        alert: Boolean = true,
        recordToCenter: Boolean = true,
    ) {
        val appContext = context.applicationContext
        ensureChannel(appContext)
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val openPendingIntent = PendingIntent.getActivity(
            appContext,
            reminderId.hashCode(),
            Intent(appContext, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // Full-screen intent launches the alarm-style page over the lock screen when the
        // device is idle; otherwise it surfaces as a heads-up notification the user taps.
        val fullScreenPendingIntent = PendingIntent.getActivity(
            appContext,
            reminderId.hashCode() * 17,
            ReminderAlarmActivity.intent(appContext, reminderId, title, occurrenceMillis)
                .setData(android.net.Uri.parse("daykit://reminder/$reminderId/$occurrenceMillis"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val completePendingIntent = PendingIntent.getBroadcast(
            appContext,
            reminderId.hashCode(),
            Intent(appContext, ReminderActionReceiver::class.java)
                .setAction(ReminderActionReceiver.ACTION_COMPLETE)
                .setData(android.net.Uri.parse("daykit://reminder/$reminderId/$occurrenceMillis"))
                .putExtra(ReminderActionReceiver.EXTRA_OCCURRENCE, occurrenceMillis)
                .putExtra(ReminderActionReceiver.EXTRA_REMINDER_ID, reminderId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val snoozeMinutes = AppPreferences.snoozeMinutes
        val snoozePendingIntent = PendingIntent.getBroadcast(
            appContext,
            reminderId.hashCode() xor 0x51_00_2E,
            Intent(appContext, ReminderActionReceiver::class.java)
                .setAction(ReminderActionReceiver.ACTION_SNOOZE)
                .setData(android.net.Uri.parse("daykit://reminder/$reminderId/$occurrenceMillis/snooze"))
                .putExtra(ReminderActionReceiver.EXTRA_OCCURRENCE, occurrenceMillis)
                .putExtra(ReminderActionReceiver.EXTRA_REMINDER_ID, reminderId)
                .putExtra(ReminderActionReceiver.EXTRA_SNOOZE_DURATION, snoozeMinutes * MILLIS_PER_MINUTE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val dismissedPendingIntent = PendingIntent.getBroadcast(
            appContext,
            reminderId.hashCode() xor 0x34_00_7A,
            Intent(appContext, ReminderActionReceiver::class.java)
                .setAction(ReminderActionReceiver.ACTION_DISMISSED)
                .setData(android.net.Uri.parse("daykit://reminder/$reminderId/$occurrenceMillis/dismissed"))
                .putExtra(ReminderActionReceiver.EXTRA_OCCURRENCE, occurrenceMillis)
                .putExtra(ReminderActionReceiver.EXTRA_REMINDER_ID, reminderId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val body = timeRemainingText(occurrenceMillis)
        if (alert && recordToCenter) {
            DayKitNotificationCenter.recordAsync(
                context = appContext,
                source = NotificationSource.Reminder,
                title = title,
                body = body,
                targetRoute = Routes.TOOL_REMINDERS,
                dedupeKey = "reminder:$reminderId:$occurrenceMillis",
            )
        }
        val publicNotification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_reminder)
            .setContentTitle("DayKit")
            .setContentText("Reminder due")
            .build()
        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_reminder)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(openPendingIntent)
            .setDeleteIntent(dismissedPendingIntent)
            // The user can choose a plain heads-up notification over the alarm page.
            .apply { if (alert && AppPreferences.reminderFullScreen) setFullScreenIntent(fullScreenPendingIntent, true) }
            .setSilent(!alert)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicNotification)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setAutoCancel(false)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .addAction(R.drawable.ic_todo_tracker, "Snooze $snoozeMinutes min", snoozePendingIntent)
            .addAction(R.drawable.ic_todo_tracker, "Complete", completePendingIntent)
            .build()
        NotificationManagerCompat.from(appContext).notify(notificationId(reminderId), notification)
    }

    fun notificationId(reminderId: String): Int = reminderId.hashCode()

    internal fun timeRemainingText(occurrenceMillis: Long, nowMillis: Long = System.currentTimeMillis()): String {
        val remainingMillis = occurrenceMillis - nowMillis
        if (remainingMillis > 0) {
            val minutes = (remainingMillis + MILLIS_PER_MINUTE - 1) / MILLIS_PER_MINUTE
            return "In $minutes ${if (minutes == 1L) "minute" else "minutes"}"
        }
        if (remainingMillis > -MILLIS_PER_MINUTE) return "Due now"

        val overdueMinutes = ((-remainingMillis) + MILLIS_PER_MINUTE - 1) / MILLIS_PER_MINUTE
        return "Overdue by $overdueMinutes ${if (overdueMinutes == 1L) "minute" else "minutes"}"
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Reminders",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Reminder notifications that stay until completed."
        }
        manager.createNotificationChannel(channel)
    }

    private const val MILLIS_PER_MINUTE = 60_000L
}
