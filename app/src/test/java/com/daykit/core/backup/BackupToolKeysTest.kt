package com.daykit.core.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupToolKeysTest {
    @Test
    fun optionalTogglesAreIndependentAndDefaultOff() {
        val defaults = includedBackupToolKeys(false, false, false)
        val additions = listOf(
            BackupToolKeys.REMINDERS,
            BackupToolKeys.APP_LOCK,
            BackupToolKeys.APP_PREFERENCES,
            BackupToolKeys.DAYFLOW,
            BackupToolKeys.FOCUS,
        )
        for (mask in 0 until (1 shl additions.size)) {
            val flags = additions.indices.map { mask and (1 shl it) != 0 }
            val actual = includedBackupToolKeys(
                includeExpenses = false,
                includeHabits = false,
                includeVault = false,
                includeReminders = flags[0],
                includeAppLock = flags[1],
                includeAppPreferences = flags[2],
                includeDayflow = flags[3],
                includeFocus = flags[4],
            )
            assertFalse(BackupToolKeys.EVENT_LIGHT in actual)
            assertEquals(defaults + additions.filterIndexed { index, _ -> flags[index] }, actual)
        }
        additions.forEach { assertFalse(it in defaults) }
    }

    @Test
    fun coreEncryptedToolsAreAlwaysIncluded() {
        val keys = includedBackupToolKeys(
            includeExpenses = false,
            includeHabits = false,
            includeVault = false,
        )

        assertEquals(
            setOf(BackupToolKeys.KEY_STORE, BackupToolKeys.NOTES),
            keys,
        )
    }

    @Test
    fun vaultIsOptInIndependentOfKeyStoreAndNotes() {
        val without = includedBackupToolKeys(
            includeExpenses = false,
            includeHabits = false,
            includeVault = false,
        )
        val with = includedBackupToolKeys(
            includeExpenses = false,
            includeHabits = false,
            includeVault = true,
        )

        assertFalse(BackupToolKeys.VAULT in without)
        assertTrue(BackupToolKeys.VAULT in with)
        // Turning the vault toggle on must not change anything else.
        assertEquals(without + BackupToolKeys.VAULT, with)
    }

    @Test
    fun corePlusOptionalTogglesIncludeSelectedTools() {
        val keys = includedBackupToolKeys(
            includeExpenses = true,
            includeHabits = true,
            includeVault = true,
            includeDayflow = true,
            includeFocus = true,
        )

        assertEquals(
            setOf(
                BackupToolKeys.KEY_STORE,
                BackupToolKeys.NOTES,
                BackupToolKeys.FOCUS,
                BackupToolKeys.DAYFLOW,
                BackupToolKeys.VAULT,
                BackupToolKeys.EXPENSES,
                BackupToolKeys.HABITS,
            ),
            keys,
        )
    }

    @Test
    fun aBackupIsNeverEmpty() {
        // With no background worker there is no longer a path that produces an empty
        // set, so no caller needs an "is there anything to upload?" guard.
        assertTrue(
            includedBackupToolKeys(
                includeExpenses = false,
                includeHabits = false,
                includeVault = false,
            ).isNotEmpty(),
        )
    }

    @Test
    fun onlyRecurringSchedulesHaveAnInterval() {
        assertEquals(24L * 60 * 60 * 1000, DriveBackupSchedule.Daily.intervalMillis())
        assertEquals(7L * 24 * 60 * 60 * 1000, DriveBackupSchedule.Weekly.intervalMillis())
        // Manual and Off must have no interval, or DriveBackupRunner would treat
        // them as due and back up against the user's choice.
        assertEquals(null, DriveBackupSchedule.Manual.intervalMillis())
        assertEquals(null, DriveBackupSchedule.Off.intervalMillis())
    }

    @Test
    fun unknownSourceFallsBackToManual() {
        assertEquals(DriveBackupSource.Manual, DriveBackupSource.fromValue(null))
        assertEquals(DriveBackupSource.Manual, DriveBackupSource.fromValue("nonsense"))
        // Backups uploaded by the old background worker carried this value; it must
        // still parse to something sane rather than crash the backup list.
        assertEquals(DriveBackupSource.Manual, DriveBackupSource.fromValue("automatic_partial"))
        assertEquals(DriveBackupSource.Automatic, DriveBackupSource.fromValue("automatic"))
    }
}
