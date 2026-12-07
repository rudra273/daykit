package com.daykit.feature.reminder.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.daykit.DayKitApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Fires when an exact alarm scheduled by [ReminderScheduler] triggers. Loads the
 * reminder and posts its notification if it is still pending.
 */
class ReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FIRE && intent.action != ACTION_SNOOZE_FIRE) return
        val reminderId = intent.getStringExtra(EXTRA_REMINDER_ID).orEmpty()
        if (reminderId.isBlank()) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val repository = (context.applicationContext as DayKitApplication)
                    .container.reminderRepository
                var fired: com.daykit.feature.reminder.data.Reminder? = null
                val show: (com.daykit.feature.reminder.data.Reminder) -> Unit = { reminder ->
                    fired = reminder
                }
                if (intent.action == ACTION_SNOOZE_FIRE) {
                    val snoozedUntil = intent.getLongExtra(EXTRA_SNOOZED_UNTIL, Long.MIN_VALUE)
                    if (snoozedUntil != Long.MIN_VALUE) repository.fireSnoozed(reminderId, snoozedUntil, show)
                } else {
                    repository.fireDue(reminderId, show)
                }
                fired?.let { reminder ->
                    ReminderNotifier.showAndRecord(
                        context = context,
                        reminderId = reminder.reminderId,
                        title = reminder.title,
                        occurrenceMillis = reminder.scheduledAtMillis,
                    )
                }
            } catch (error: Exception) {
                Log.w("ReminderAlarm", "Could not fire reminder $reminderId", error)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "com.daykit.reminder.FIRE"
        const val ACTION_SNOOZE_FIRE = "com.daykit.reminder.SNOOZE_FIRE"
        const val EXTRA_REMINDER_ID = "reminder_id"
        const val EXTRA_SNOOZED_UNTIL = "snoozed_until"
    }
}
