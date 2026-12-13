package com.daykit.core.util

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PersistableBundle
import android.os.SystemClock
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.daykit.core.data.AppPreferences
import java.util.concurrent.TimeUnit

/**
 * Copies a secret so it is flagged sensitive (hidden from the Android 13+
 * clipboard preview and keyboard suggestions) with a generic non-identifying
 * clipboard label, and clears it after [AppPreferences.clipboardClearSeconds].
 *
 * Combines three layers because Android 10–16 restricts background clipboard
 * access and Doze defers short WorkManager jobs:
 * 1. In-process main-looper timer while DayKit is active.
 * 2. [clearIfExpired] called from `MainActivity` on `ON_RESUME` so an elapsed
 *    deadline clears immediately when focus returns.
 * 3. WorkManager fallback for devices where background clearing succeeds.
 */
object SensitiveClipboard {
    private const val WORK_NAME = "sensitive-clipboard-clear"
    private const val MARKER = "daykit.copy.id"
    private const val GENERIC_LABEL = "DayKit"
    private val mainHandler = Handler(Looper.getMainLooper())
    private var scheduledClear: Runnable? = null

    @Volatile
    private var clearAtElapsedMillis: Long = 0L

    @Suppress("UNUSED_PARAMETER")
    fun copy(context: Context, label: String, value: String, highRisk: Boolean = false) {
        val appContext = context.applicationContext
        val id = java.util.UUID.randomUUID().toString()
        val clip = ClipData.newPlainText(GENERIC_LABEL, value).apply {
            description.extras = PersistableBundle().apply {
                putString(MARKER, id)
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        appContext.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(clip)

        scheduledClear?.let(mainHandler::removeCallbacks)
        scheduledClear = null

        val workManager = WorkManager.getInstance(appContext)
        val selected = AppPreferences.clipboardClearSeconds
        val seconds = if (highRisk && selected !in 1..15) 15 else selected
        val state = appContext.getSharedPreferences(WORK_NAME, Context.MODE_PRIVATE)
        state.edit().clear().apply()
        if (seconds <= 0) {
            clearAtElapsedMillis = 0L
            workManager.cancelUniqueWork(WORK_NAME)
            return
        }
        val delayMillis = seconds * 1000L
        val deadline = SystemClock.elapsedRealtime() + delayMillis
        state.edit().putString(MARKER, id).putLong("deadline", deadline).apply()
        clearAtElapsedMillis = deadline
        val clearRunnable = Runnable {
            if (clearAtElapsedMillis == deadline) {
                clearNow(appContext, id)
            }
        }
        scheduledClear = clearRunnable
        mainHandler.postDelayed(clearRunnable, delayMillis)

        workManager.enqueueUniqueWork(
            WORK_NAME,
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<ClearWorker>()
                .setInputData(androidx.work.workDataOf(MARKER to id))
                .setInitialDelay(seconds.toLong(), TimeUnit.SECONDS)
                .build(),
        )
    }

    /** Clears the clipboard when DayKit regains focus if a pending clear deadline already elapsed. */
    fun clearIfExpired(context: Context) {
        clearNow(context.applicationContext, null)
    }

    private fun clearNow(context: Context, expected: String?) {
        val state = context.getSharedPreferences(WORK_NAME, Context.MODE_PRIVATE)
        val id = state.getString(MARKER, null) ?: return
        if (expected != null && id != expected) return
        if (SystemClock.elapsedRealtime() < state.getLong("deadline", 0)) return
        val manager = context.getSystemService(ClipboardManager::class.java) ?: return
        runCatching {
            val description = manager.primaryClipDescription ?: return
            if (description.extras?.getString(MARKER) == id) {
                manager.clearPrimaryClip()
                if (manager.primaryClipDescription?.extras?.getString(MARKER) == id) return
            }
            state.edit().clear().apply()
            clearAtElapsedMillis = 0L
            scheduledClear?.let(mainHandler::removeCallbacks)
            scheduledClear = null
        }
    }

    class ClearWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
        override suspend fun doWork(): Result {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { clearNow(applicationContext, inputData.getString(MARKER)) }
            return Result.success()
        }
    }
}
