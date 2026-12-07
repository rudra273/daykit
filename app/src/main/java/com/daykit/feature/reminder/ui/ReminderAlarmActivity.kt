package com.daykit.feature.reminder.ui

import com.daykit.core.data.AppPreferences
import com.daykit.core.data.SecureSettingRepository
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.daykit.DayKitApplication
import com.daykit.core.designsystem.DayKitTheme
import com.daykit.core.designsystem.components.PrimaryButton
import com.daykit.core.designsystem.components.SecondaryButton
import com.daykit.feature.reminder.notification.ReminderActionReceiver
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Full-screen reminder page shown when a reminder fires, modelled on the App Lock
 * [com.daykit.feature.applock.ui.LockActivity]. Launched via a full-screen intent so
 * it wakes and shows over the lock screen like an alarm, rather than sitting as a
 * silent notification.
 */
class ReminderAlarmActivity : ComponentActivity() {
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var deviceLocked by mutableStateOf(false)
    private var unlockReceiverRegistered = false

    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_USER_PRESENT) {
                deviceLocked = isDeviceKeyguardLocked()
            }
        }
    }

    private val reminderId: String
        get() = intent.getStringExtra(EXTRA_REMINDER_ID).orEmpty()

    private val reminderTitle: String
        get() = intent.getStringExtra(EXTRA_TITLE).orEmpty()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        applyScreenshotProtection()
        showWhenLockedAndTurnScreenOn()
        deviceLocked = isDeviceKeyguardLocked()
        runCatching {
            ContextCompat.registerReceiver(
                this,
                unlockReceiver,
                IntentFilter(Intent.ACTION_USER_PRESENT),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            unlockReceiverRegistered = true
        }
        enableEdgeToEdge()
        setContent {
            DayKitTheme {
                ReminderAlarmScreen(
                    title = reminderTitle,
                    locked = deviceLocked,
                    onRequestUnlock = { requestUnlock {} },
                    onComplete = { runAfterUnlock { complete() } },
                    onSnooze = { duration -> runAfterUnlock { snooze(duration) } },
                    onDismiss = { snoozeToNotification() },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        deviceLocked = isDeviceKeyguardLocked()
    }

    override fun onDestroy() {
        if (unlockReceiverRegistered) {
            runCatching { unregisterReceiver(unlockReceiver) }
            unlockReceiverRegistered = false
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recreate()
    }

    private fun applyScreenshotProtection() {
        val protected = runCatching {
            (application as DayKitApplication).container.settingFlagCache
                .get(SecureSettingRepository.KEY_SCREENSHOT_PROTECTION) != false
        }.getOrDefault(true)
        if (protected) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    private fun isDeviceKeyguardLocked(): Boolean =
        getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

    private fun requestUnlock(onUnlocked: () -> Unit) {
        val km = getSystemService(KeyguardManager::class.java)
        if (km == null || !km.isKeyguardLocked) {
            deviceLocked = false
            onUnlocked()
            return
        }
        km.requestDismissKeyguard(
            this,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    deviceLocked = false
                    onUnlocked()
                }
            },
        )
    }

    private fun runAfterUnlock(action: () -> Unit) {
        if (isDeviceKeyguardLocked()) {
            requestUnlock(action)
        } else {
            action()
        }
    }

    private fun showWhenLockedAndTurnScreenOn() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
            )
        }
    }

    private fun complete() {
        val id = reminderId
        val occurrence = intent.getLongExtra(ReminderActionReceiver.EXTRA_OCCURRENCE, Long.MIN_VALUE)
        val appContext = applicationContext
        ioScope.launch {
            runCatching {
                val repository = (appContext as DayKitApplication).container.reminderRepository
                if (occurrence != Long.MIN_VALUE) repository.markComplete(id, occurrence)
            }.onFailure { error ->
                Log.w("ReminderAlarm", "Could not complete reminder", error)
            }
        }
        finish()
    }

    private fun snooze(durationMillis: Long) {
        val id = reminderId
        val occurrence = intent.getLongExtra(ReminderActionReceiver.EXTRA_OCCURRENCE, Long.MIN_VALUE)
        val appContext = applicationContext
        ioScope.launch {
            runCatching {
                val repository = (appContext as DayKitApplication).container.reminderRepository
                if (occurrence != Long.MIN_VALUE) repository.snooze(id, occurrence, durationMillis)
            }.onFailure { error ->
                Log.w("ReminderAlarm", "Could not snooze reminder", error)
            }
        }
        finish()
    }

    /**
     * Closing the full-screen page without completing falls back to the persistent
     * notification so the reminder is not lost.
     */
    private fun snoozeToNotification() {
        finish()
    }

    companion object {
        private const val EXTRA_REMINDER_ID = "reminder_id"
        private const val EXTRA_TITLE = "reminder_title"

        fun intent(context: Context, reminderId: String, title: String, occurrenceMillis: Long): Intent {
            return Intent(context, ReminderAlarmActivity::class.java)
                .putExtra(EXTRA_REMINDER_ID, reminderId)
                .putExtra(EXTRA_TITLE, title)
                .putExtra(ReminderActionReceiver.EXTRA_OCCURRENCE, occurrenceMillis)
        }
    }
}

@Composable
private fun ReminderAlarmScreen(
    title: String,
    locked: Boolean,
    onRequestUnlock: () -> Unit,
    onComplete: () -> Unit,
    onSnooze: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    // Swallow back so the reminder is acknowledged deliberately, matching the lock screen.
    BackHandler(enabled = true) {}

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "Reminder",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = if (locked) "Unlock device to view details" else title,
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(48.dp))
            if (locked) {
                PrimaryButton(
                    text = "Unlock to view",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onRequestUnlock,
                )
            } else {
                PrimaryButton(
                    text = "Complete",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = onComplete,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Snooze",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
            androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Always offer the user's default snooze length alongside the presets.
                (listOf(5, 10, 30) + AppPreferences.snoozeMinutes).distinct().sorted().forEach { minutes ->
                    SecondaryButton(
                        text = "$minutes min",
                        modifier = Modifier.weight(1f),
                        onClick = { onSnooze(minutes * 60_000L) },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            SecondaryButton(
                text = "Dismiss",
                modifier = Modifier.fillMaxWidth(),
                onClick = onDismiss,
            )
        }
    }
}
