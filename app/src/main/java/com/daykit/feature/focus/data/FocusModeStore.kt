package com.daykit.feature.focus.data

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Mindful friction unlock mechanics available for exiting Minimal Focus Mode.
 * Deliberately non-punitive: breaks autopilot without trapping the user.
 */
enum class FocusUnlockStyle(
    val label: String,
    val shortLabel: String,
    val description: String,
) {
    Dial(
        label = "Safe Dial",
        shortLabel = "Safe Dial",
        description = "Rotate the haptic ring to align 3 glowing target notches",
    ),
    BreatheSlide(
        label = "Breathe & Slide",
        shortLabel = "Breathe & Slide",
        description = "Calm 4-second breathing hold, then slide to exit",
    ),
    Constellation(
        label = "Constellation",
        shortLabel = "Constellation",
        description = "Trace 5 softly glowing stars in numbered order",
    ),
    ;

    companion object {
        fun fromName(raw: String?): FocusUnlockStyle =
            entries.firstOrNull { it.name == raw } ?: Dial
    }
}

/**
 * Immutable snapshot of Minimal Focus Mode configuration and live session state.
 * Pure time helpers make enforcement and UI state straightforward to unit-test.
 */
data class FocusModeSnapshot(
    val active: Boolean = false,
    val sessionId: String = "",
    val label: String = "",
    val startedAtMillis: Long = 0L,
    /** Planned end timestamp in epoch millis; 0 means open-ended ("Until I unlock"). */
    val endAtMillis: Long = 0L,
    /** Planned session length in millis; 0 means open-ended. */
    val durationMillis: Long = 0L,
    /** Epoch millis until which enforcement is temporarily paused for a 5m Quick Peek. */
    val quickPeekUntilMillis: Long = 0L,
    val allowedPackages: Set<String> = emptySet(),
    val unlockStyle: FocusUnlockStyle = FocusUnlockStyle.Dial,
    val quickPeekEnabled: Boolean = true,
) {
    val isOpenEnded: Boolean get() = endAtMillis <= 0L

    fun isRunning(nowMillis: Long): Boolean =
        active && (endAtMillis <= 0L || endAtMillis > nowMillis)

    fun isExpired(nowMillis: Long): Boolean =
        active && endAtMillis > 0L && nowMillis >= endAtMillis

    fun isQuickPeeking(nowMillis: Long): Boolean =
        isRunning(nowMillis) && quickPeekUntilMillis > nowMillis

    fun isEnforcing(nowMillis: Long): Boolean =
        isRunning(nowMillis) && !isQuickPeeking(nowMillis)

    fun remainingMillis(nowMillis: Long): Long =
        if (!active || endAtMillis <= 0L) 0L else (endAtMillis - nowMillis).coerceAtLeast(0L)

    fun elapsedMillis(nowMillis: Long): Long =
        if (!active || startedAtMillis <= 0L) 0L else (nowMillis - startedAtMillis).coerceAtLeast(0L)

    fun quickPeekRemainingMillis(nowMillis: Long): Long =
        if (!isRunning(nowMillis)) 0L else (quickPeekUntilMillis - nowMillis).coerceAtLeast(0L)

    fun progressFraction(nowMillis: Long): Float {
        if (!active || durationMillis <= 0L || endAtMillis <= 0L) return 1f
        return (remainingMillis(nowMillis).toFloat() / durationMillis.toFloat()).coerceIn(0f, 1f)
    }
}

/**
 * Plain-SharedPreferences source of truth for Minimal Focus Mode.
 *
 * Stored in plain prefs (same pattern as [FocusBlockStore] and [FocusScheduleCache])
 * so `AppMonitorService` and `AppLockBootReceiver` read it synchronously on cold
 * start even while SQLCipher / MSK are locked.
 */
class FocusModeStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(readSnapshot())
    val state: StateFlow<FocusModeSnapshot> = _state.asStateFlow()

    private fun currentBootCount(): Int = runCatching {
        Settings.Global.getInt(appContext.contentResolver, Settings.Global.BOOT_COUNT, -1)
    }.getOrDefault(-1)

    private fun elapsedNow(): Long = runCatching { SystemClock.elapsedRealtime() }.getOrDefault(0L)

    fun snapshot(): FocusModeSnapshot {
        val fresh = readSnapshot()
        if (_state.value != fresh) _state.value = fresh
        return fresh
    }

    fun start(
        sessionId: String,
        label: String,
        durationMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
    ): FocusModeSnapshot {
        val cleanDuration = durationMillis.coerceAtLeast(0L)
        val endAt = if (cleanDuration > 0L) nowMillis + cleanDuration else 0L
        val boot = currentBootCount()
        val elapsed = elapsedNow()
        val endElapsed = if (cleanDuration > 0L && boot >= 0 && elapsed > 0L) elapsed + cleanDuration else 0L
        prefs.edit(commit = true) {
            putBoolean(KEY_ACTIVE, true)
            putString(KEY_SESSION_ID, sessionId)
            putString(KEY_LABEL, label.trim())
            putLong(KEY_STARTED_AT, nowMillis)
            putLong(KEY_END_AT, endAt)
            putLong(KEY_END_ELAPSED, endElapsed)
            putLong(KEY_DURATION, cleanDuration)
            putLong(KEY_QUICK_PEEK_UNTIL, 0L)
            putLong(KEY_QUICK_PEEK_ELAPSED, 0L)
            putInt(KEY_BOOT_COUNT, boot)
        }
        return publish()
    }

    fun startQuickPeek(
        durationMillis: Long = QUICK_PEEK_MILLIS,
        nowMillis: Long = System.currentTimeMillis(),
    ): FocusModeSnapshot {
        val current = snapshot()
        if (!current.isRunning(nowMillis)) return current
        val cleanPeek = durationMillis.coerceAtLeast(0L)
        val peekUntil = if (current.endAtMillis > 0L) {
            minOf(nowMillis + cleanPeek, current.endAtMillis)
        } else {
            nowMillis + cleanPeek
        }
        val boot = currentBootCount()
        val elapsed = elapsedNow()
        val peekSpan = (peekUntil - nowMillis).coerceAtLeast(0L)
        val peekElapsed = if (boot >= 0 && elapsed > 0L && peekSpan > 0L) elapsed + peekSpan else 0L
        prefs.edit(commit = true) {
            putLong(KEY_QUICK_PEEK_UNTIL, peekUntil)
            putLong(KEY_QUICK_PEEK_ELAPSED, peekElapsed)
            putInt(KEY_BOOT_COUNT, boot)
        }
        return publish()
    }

    fun resumeFromQuickPeek(): FocusModeSnapshot {
        prefs.edit(commit = true) {
            putLong(KEY_QUICK_PEEK_UNTIL, 0L)
            putLong(KEY_QUICK_PEEK_ELAPSED, 0L)
        }
        return publish()
    }

    fun stop(): FocusModeSnapshot {
        prefs.edit(commit = true) {
            putBoolean(KEY_ACTIVE, false)
            putString(KEY_SESSION_ID, "")
            putString(KEY_LABEL, "")
            putLong(KEY_STARTED_AT, 0L)
            putLong(KEY_END_AT, 0L)
            putLong(KEY_END_ELAPSED, 0L)
            putLong(KEY_DURATION, 0L)
            putLong(KEY_QUICK_PEEK_UNTIL, 0L)
            putLong(KEY_QUICK_PEEK_ELAPSED, 0L)
            putInt(KEY_BOOT_COUNT, -1)
        }
        return publish()
    }

    fun setAllowedPackages(packages: Set<String>): FocusModeSnapshot {
        prefs.edit(commit = true) {
            putBoolean(KEY_ALLOWED_CONFIGURED, true)
            putStringSet(KEY_ALLOWED_PACKAGES, packages.filter { it.isNotBlank() }.toSet())
        }
        return publish()
    }

    /** Seeds sensible starter apps (e.g., Phone & Clock) once if the user hasn't customized yet. */
    fun ensureDefaultAllowedPackages(defaults: Set<String>): FocusModeSnapshot {
        if (prefs.getBoolean(KEY_ALLOWED_CONFIGURED, false)) return snapshot()
        val clean = defaults.filter { it.isNotBlank() }.toSet()
        if (clean.isEmpty()) return snapshot()
        prefs.edit(commit = true) {
            putBoolean(KEY_ALLOWED_CONFIGURED, true)
            putStringSet(KEY_ALLOWED_PACKAGES, clean)
        }
        return publish()
    }

    fun setUnlockStyle(style: FocusUnlockStyle): FocusModeSnapshot {
        prefs.edit(commit = true) {
            putString(KEY_UNLOCK_STYLE, style.name)
        }
        return publish()
    }

    fun setQuickPeekEnabled(enabled: Boolean): FocusModeSnapshot {
        prefs.edit(commit = true) {
            putBoolean(KEY_QUICK_PEEK_ENABLED, enabled)
        }
        return publish()
    }

    fun clear() {
        prefs.edit(commit = true) { clear() }
        publish()
    }

    private fun publish(): FocusModeSnapshot {
        val next = readSnapshot()
        _state.value = next
        return next
    }

    private fun readSnapshot(): FocusModeSnapshot {
        val active = prefs.getBoolean(KEY_ACTIVE, false)
        val storedEndAt = prefs.getLong(KEY_END_AT, 0L)
        val storedPeekUntil = prefs.getLong(KEY_QUICK_PEEK_UNTIL, 0L)
        val storedBoot = prefs.getInt(KEY_BOOT_COUNT, -1)
        val endElapsed = prefs.getLong(KEY_END_ELAPSED, 0L)
        val peekElapsed = prefs.getLong(KEY_QUICK_PEEK_ELAPSED, 0L)
        val boot = currentBootCount()
        val elapsed = elapsedNow()
        val now = System.currentTimeMillis()
        val sameBoot = active && boot >= 0 && storedBoot == boot && elapsed > 0L

        val effectiveEndAt = if (sameBoot && endElapsed > 0L) {
            val remaining = (endElapsed - elapsed).coerceAtLeast(0L)
            if (remaining > 0L) now + remaining else now
        } else {
            storedEndAt
        }
        val effectivePeekUntil = if (sameBoot && peekElapsed > 0L) {
            val remaining = (peekElapsed - elapsed).coerceAtLeast(0L)
            if (remaining > 0L) now + remaining else 0L
        } else {
            storedPeekUntil
        }

        return FocusModeSnapshot(
            active = active,
            sessionId = prefs.getString(KEY_SESSION_ID, "").orEmpty(),
            label = prefs.getString(KEY_LABEL, "").orEmpty(),
            startedAtMillis = prefs.getLong(KEY_STARTED_AT, 0L),
            endAtMillis = effectiveEndAt,
            durationMillis = prefs.getLong(KEY_DURATION, 0L),
            quickPeekUntilMillis = effectivePeekUntil,
            allowedPackages = prefs.getStringSet(KEY_ALLOWED_PACKAGES, emptySet())?.toSet() ?: emptySet(),
            unlockStyle = FocusUnlockStyle.fromName(prefs.getString(KEY_UNLOCK_STYLE, null)),
            quickPeekEnabled = prefs.getBoolean(KEY_QUICK_PEEK_ENABLED, true),
        )
    }

    companion object {
        const val QUICK_PEEK_MILLIS = 5 * 60_000L

        private const val PREFS_NAME = "daykit_focus_mode"
        private const val KEY_ACTIVE = "active"
        private const val KEY_SESSION_ID = "session_id"
        private const val KEY_LABEL = "label"
        private const val KEY_STARTED_AT = "started_at"
        private const val KEY_END_AT = "end_at"
        private const val KEY_END_ELAPSED = "end_elapsed"
        private const val KEY_DURATION = "duration"
        private const val KEY_QUICK_PEEK_UNTIL = "quick_peek_until"
        private const val KEY_QUICK_PEEK_ELAPSED = "quick_peek_elapsed"
        private const val KEY_BOOT_COUNT = "boot_count"
        private const val KEY_ALLOWED_PACKAGES = "allowed_packages"
        private const val KEY_ALLOWED_CONFIGURED = "allowed_configured"
        private const val KEY_UNLOCK_STYLE = "unlock_style"
        private const val KEY_QUICK_PEEK_ENABLED = "quick_peek_enabled"
    }
}
