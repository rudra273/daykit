package com.daykit.feature.focus.service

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
import com.daykit.core.data.AppPreferences
import com.daykit.feature.notifications.data.DayKitNotificationCenter
import com.daykit.feature.notifications.data.NotificationSource
import com.daykit.navigation.Routes

/**
 * Posts system notifications (when enabled in settings) and records every Focus
 * alert into DayKit's in-app Notification Center.
 */
object FocusNotifier {
    const val CHANNEL_ID = "focus_alerts"

    fun notifySessionCompleted(
        context: Context,
        sessionId: String,
        minutes: Long,
        minimalMode: Boolean,
        label: String = "",
    ) {
        if (!AppPreferences.notifyFocusSession) return
        val modePrefix = if (minimalMode) "Minimal Focus" else "Focus session"
        val title = if (label.isNotBlank()) "$label complete" else "$modePrefix complete"
        val body = if (minutes > 0L) {
            "You stayed focused for $minutes min. Great work!"
        } else {
            "Your focus session wrapped up."
        }
        DayKitNotificationCenter.recordAsync(
            context = context,
            source = NotificationSource.Focus,
            title = title,
            body = body,
            targetRoute = Routes.TOOL_FOCUS_TIMER,
            dedupeKey = "focus_session_done:$sessionId",
        )
        postSystemNotification(
            context = context,
            notificationId = "focus_session:$sessionId".hashCode(),
            title = title,
            body = body,
        )
    }

    fun notifyRoutineState(
        context: Context,
        scheduleId: String,
        label: String,
        started: Boolean,
        startMillis: Long,
    ) {
        if (!AppPreferences.notifyFocusLimits) return
        val name = label.ifBlank { "Focus routine" }
        val title = if (started) "$name started" else "$name ended"
        val body = if (started) {
            "Scheduled app blocking is now active."
        } else {
            "Your scheduled focus window has finished."
        }
        val edge = if (started) "start" else "end"
        DayKitNotificationCenter.recordAsync(
            context = context,
            source = NotificationSource.Focus,
            title = title,
            body = body,
            targetRoute = Routes.TOOL_FOCUS,
            dedupeKey = "focus_routine:$scheduleId:$startMillis:$edge",
        )
        postSystemNotification(
            context = context,
            notificationId = "focus_routine:$scheduleId:$edge".hashCode(),
            title = title,
            body = body,
        )
    }

    fun notifyDailyLimitReached(
        context: Context,
        packageName: String,
        appLabel: String,
        limitMinutes: Int,
        dayKey: String,
    ) {
        if (!AppPreferences.notifyFocusLimits) return
        val title = "$appLabel daily limit reached"
        val body = "Used $limitMinutes min today. Locked until midnight."
        DayKitNotificationCenter.recordAsync(
            context = context,
            source = NotificationSource.Focus,
            title = title,
            body = body,
            targetRoute = Routes.TOOL_FOCUS,
            dedupeKey = "focus_limit:$packageName:$dayKey",
        )
        postSystemNotification(
            context = context,
            notificationId = "focus_limit:$packageName:$dayKey".hashCode(),
            title = title,
            body = body,
        )
    }

    fun ensureChannel(context: Context) {
        val manager = context.applicationContext.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Focus alerts",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Focus session completions, routines, and daily app limits."
        }
        manager.createNotificationChannel(channel)
    }

    private fun postSystemNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
    ) {
        val appContext = context.applicationContext
        ensureChannel(appContext)
        if (
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val openIntent = PendingIntent.getActivity(
            appContext,
            notificationId,
            Intent(appContext, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching {
            NotificationManagerCompat.from(appContext).notify(notificationId, notification)
        }
    }
}
