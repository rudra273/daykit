package com.daykit.feature.notifications.data

import android.content.Context
import android.util.Log
import com.daykit.DayKitApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Process-scoped logger bridging system notification publishers (workers,
 * receivers, services, and backup runner) into DayKit's in-app Notification Center.
 *
 * Failures are logged rather than rethrown so recording history can never
 * break an alarm, reminder, or background worker.
 */
object DayKitNotificationCenter {
    private const val TAG = "DayKitNotifCenter"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun recordAsync(
        context: Context,
        source: NotificationSource,
        title: String,
        body: String,
        targetRoute: String,
        dedupeKey: String? = null,
        createdAtMillis: Long = System.currentTimeMillis(),
    ) {
        val app = context.applicationContext as? DayKitApplication ?: return
        scope.launch {
            runCatching {
                app.container.notificationRepository.record(
                    source = source,
                    title = title,
                    body = body,
                    targetRoute = targetRoute,
                    dedupeKey = dedupeKey,
                    createdAtMillis = createdAtMillis,
                )
            }.onFailure { error ->
                Log.w(TAG, "Could not record notification ($source)", error)
            }
        }
    }

    suspend fun recordNow(
        context: Context,
        source: NotificationSource,
        title: String,
        body: String,
        targetRoute: String,
        dedupeKey: String? = null,
        createdAtMillis: Long = System.currentTimeMillis(),
    ) {
        val app = context.applicationContext as? DayKitApplication ?: return
        runCatching {
            app.container.notificationRepository.record(
                source = source,
                title = title,
                body = body,
                targetRoute = targetRoute,
                dedupeKey = dedupeKey,
                createdAtMillis = createdAtMillis,
            )
        }.onFailure { error ->
            Log.w(TAG, "Could not record notification ($source)", error)
        }
    }
}
