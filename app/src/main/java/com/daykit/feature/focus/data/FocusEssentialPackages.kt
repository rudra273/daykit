package com.daykit.feature.focus.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.provider.AlarmClock
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager

/**
 * Safety allowlist for Minimal Focus Mode: emergency dialers, telecom/in-call UIs,
 * system UI, keyboards, and launchers are never trapped so the user can always
 * answer calls, call emergency services, or switch cleanly to an allowed app.
 */
object FocusEssentialPackages {
    private val STATIC_SAFETY_PACKAGES: Set<String> = setOf(
        "android",
        "com.android.systemui",
        "com.android.phone",
        "com.android.server.telecom",
        "com.android.emergency",
        "com.android.incallui",
        "com.samsung.android.incallui",
        "com.samsung.android.app.telephonyui",
        "com.google.android.dialer",
        "com.google.android.apps.safetyhub",
        "com.samsung.android.dialer",
        "com.android.dialer",
        "com.oplus.dialer",
        "com.oneplus.dialer",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.google.android.gms",
    )

    /**
     * Returns true while a cellular/emergency call is ringing or active.
     * Uses AudioManager.mode rather than TelecomManager.isInCall so DayKit
     * never needs READ_PHONE_STATE.
     */
    fun isInCall(context: Context): Boolean = runCatching {
        val mode = context.getSystemService(AudioManager::class.java)?.mode
        mode == AudioManager.MODE_IN_CALL ||
            mode == AudioManager.MODE_RINGTONE ||
            mode == AudioManager.MODE_CALL_SCREENING
    }.getOrDefault(false)

    /** Resolves device-specific dialer, emergency, and keyboard packages. */
    fun resolveEssentialPackages(context: Context): Set<String> {
        val out = LinkedHashSet<String>(STATIC_SAFETY_PACKAGES)
        out.add(context.packageName)

        runCatching {
            val telecom = context.getSystemService(TelecomManager::class.java)
            telecom?.defaultDialerPackage?.takeIf { it.isNotBlank() }?.let(out::add)
            telecom?.systemDialerPackage?.takeIf { it.isNotBlank() }?.let(out::add)
        }
        runCatching {
            val pm = context.packageManager
            val dialIntent = Intent(Intent.ACTION_DIAL)
            pm.queryIntentActivities(dialIntent, PackageManager.MATCH_DEFAULT_ONLY)
                .mapNotNull { it.activityInfo?.packageName }
                .forEach(out::add)
            val emergencyIntent = Intent("com.android.phone.EmergencyDialer.DIAL")
            pm.queryIntentActivities(emergencyIntent, PackageManager.MATCH_DEFAULT_ONLY)
                .mapNotNull { it.activityInfo?.packageName }
                .forEach(out::add)
        }
        runCatching {
            val imm = context.getSystemService(InputMethodManager::class.java)
            imm?.enabledInputMethodList
                ?.mapNotNull { it.packageName }
                ?.forEach(out::add)
        }
        return out
    }

    /** Home launchers so pressing Home doesn't fight system navigation gestures or notification shade. */
    fun resolveLauncherPackages(context: Context): Set<String> =
        FocusSuggestionFilter.homeScreenPackages(context)

    /**
     * Starter allowed apps seeded once before the user customizes their Minimal
     * Screen list: the device's default Phone dialer and Clock app.
     */
    fun defaultStarterAllowedPackages(context: Context): Set<String> {
        val out = LinkedHashSet<String>()
        runCatching {
            val telecom = context.getSystemService(TelecomManager::class.java)
            telecom?.defaultDialerPackage?.takeIf { it.isNotBlank() }?.let(out::add)
        }
        runCatching {
            val pm = context.packageManager
            val dialPkg = pm.resolveActivity(Intent(Intent.ACTION_DIAL), PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName
            if (!dialPkg.isNullOrBlank() && dialPkg != "android") out.add(dialPkg)
            val clockPkg = pm.resolveActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS), PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName
            if (!clockPkg.isNullOrBlank() && clockPkg != "android") out.add(clockPkg)
        }
        out.remove(context.packageName)
        return out
    }

    /**
     * Pure enforcement decision used by `AppMonitorService` and unit tests.
     *
     * Note: strict `Lock now`, `Daily limit`, and `Routine` blocks are evaluated
     * BEFORE this function so Minimal Mode can never weaken a strict block.
     */
    fun shouldRedirectToMinimalScreen(
        foregroundPackage: String,
        daykitPackage: String,
        allowedPackages: Set<String>,
        essentialPackages: Set<String>,
        launcherPackages: Set<String>,
        isFocusModeEnforcing: Boolean,
    ): Boolean {
        if (!isFocusModeEnforcing) return false
        if (foregroundPackage.isBlank()) return false
        if (foregroundPackage == daykitPackage) return false
        if (foregroundPackage in allowedPackages) return false
        if (foregroundPackage in essentialPackages) return false
        if (foregroundPackage in launcherPackages) return false
        return true
    }
}
