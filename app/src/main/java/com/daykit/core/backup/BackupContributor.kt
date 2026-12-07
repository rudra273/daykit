package com.daykit.core.backup

import org.json.JSONObject

interface BackupContributor {
    val toolKey: String
    val schemaVersion: Int

    suspend fun exportJson(): JSONObject

    suspend fun importJson(payload: JSONObject)
}

/** Contributor [BackupContributor.toolKey] values, shared by every backup caller. */
object BackupToolKeys {
    const val KEY_STORE = "key_store"
    const val NOTES = "secure_notes"
    const val EXPENSES = "expenses"
    const val HABITS = "habits"
    const val VAULT = "vault_files"
    const val FOCUS = "focus_blocks"
    const val DAYFLOW = "dayflow"
    const val REMINDERS = "reminders"
    const val APP_LOCK = "app_lock"
    const val EVENT_LIGHT = "event_light"
    const val APP_PREFERENCES = "app_preferences"
}

/**
 * The single definition of what a backup contains, so the manual path and the
 * scheduled path cannot disagree.
 *
 * Every backup runs with the PIN-derived key held in memory, so Key Store and
 * Secure Notes (with note images) are always included — they are the encrypted
 * vault data a user is least able to reconstruct, and guarantee a backup is
 * never empty. All other tools (Dayflow, Focus, Expenses, Habits, Reminders,
 * App Lock selections, Event Light, App preferences, and Vault files) are
 * explicit opt-in toggles controlled by the user in Backup & Restore.
 */
fun includedBackupToolKeys(
    includeExpenses: Boolean,
    includeHabits: Boolean,
    includeVault: Boolean,
    includeReminders: Boolean = false,
    includeAppLock: Boolean = false,
    includeEventLight: Boolean = false,
    includeAppPreferences: Boolean = false,
    includeDayflow: Boolean = false,
    includeFocus: Boolean = false,
): Set<String> = buildSet {
    add(BackupToolKeys.KEY_STORE)
    add(BackupToolKeys.NOTES)
    if (includeDayflow) add(BackupToolKeys.DAYFLOW)
    if (includeFocus) add(BackupToolKeys.FOCUS)
    if (includeVault) add(BackupToolKeys.VAULT)
    if (includeExpenses) add(BackupToolKeys.EXPENSES)
    if (includeHabits) add(BackupToolKeys.HABITS)
    if (includeReminders) add(BackupToolKeys.REMINDERS)
    if (includeAppLock) add(BackupToolKeys.APP_LOCK)
    if (includeEventLight) add(BackupToolKeys.EVENT_LIGHT)
    if (includeAppPreferences) add(BackupToolKeys.APP_PREFERENCES)
}
