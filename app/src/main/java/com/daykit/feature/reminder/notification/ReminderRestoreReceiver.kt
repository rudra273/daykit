package com.daykit.feature.reminder.notification

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.daykit.DayKitApplication
import com.daykit.feature.focus.service.FocusScheduleScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Re-arm reminder and focus schedule alarms after exact-alarm grant or clock/timezone changes. */
class ReminderRestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED &&
            intent.action != Intent.ACTION_TIME_CHANGED &&
            intent.action != Intent.ACTION_TIMEZONE_CHANGED
        ) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val container = (context.applicationContext as DayKitApplication).container
                runCatching {
                    container.reminderRepository.restoreAlarms {
                        ReminderNotifier.show(context, it.reminderId, it.title, it.scheduledAtMillis, alert = false)
                    }
                }.onFailure { error ->
                    Log.w("ReminderRestore", "Could not restore reminder alarms", error)
                }
                runCatching {
                    val armed = container.focusScheduleRepository.reproject()
                    FocusScheduleScheduler(context).arm(armed)
                }.onFailure { error ->
                    Log.w("ReminderRestore", "Could not restore focus schedule alarms", error)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
