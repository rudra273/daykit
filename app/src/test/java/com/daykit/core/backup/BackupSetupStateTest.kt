package com.daykit.core.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupSetupStateTest {
    @Test
    fun freshInstall_requiresPasswordFirst() {
        val state = BackupSetupState.evaluate(
            passwordSet = false,
            selectedAccountEmail = null,
            needsAuthorization = null,
            schedule = DriveBackupSchedule.Weekly,
            lastBackupAtMillis = null,
        )

        assertFalse(state.isAutoBackupActive)
        assertEquals(0, state.completedStepCount)
        assertEquals(AutoBackupNextStep.SetPassword, state.nextStep)
    }

    @Test
    fun passwordSetWithoutAccount_promptsConnectDrive() {
        val state = BackupSetupState.evaluate(
            passwordSet = true,
            selectedAccountEmail = null,
            needsAuthorization = null,
            schedule = DriveBackupSchedule.Weekly,
            lastBackupAtMillis = null,
        )

        assertFalse(state.isAutoBackupActive)
        assertEquals(1, state.completedStepCount)
        assertEquals(AutoBackupNextStep.ConnectDrive, state.nextStep)
    }

    @Test
    fun accountSelectedButAuthorizationExpired_promptsReconnect() {
        val state = BackupSetupState.evaluate(
            passwordSet = true,
            selectedAccountEmail = "user@example.com",
            needsAuthorization = true,
            schedule = DriveBackupSchedule.Daily,
            lastBackupAtMillis = 1_700_000_000_000L,
        )

        assertFalse(state.driveAuthorized)
        assertTrue(state.needsReconnect)
        assertFalse(state.isAutoBackupActive)
        assertEquals(AutoBackupNextStep.ReconnectDrive, state.nextStep)
    }

    @Test
    fun driveAuthorizedWithoutBackupYet_promptsEnableAndBackup() {
        val state = BackupSetupState.evaluate(
            passwordSet = true,
            selectedAccountEmail = "user@example.com",
            needsAuthorization = false,
            schedule = DriveBackupSchedule.Weekly,
            lastBackupAtMillis = null,
        )

        assertTrue(state.driveAuthorized)
        assertFalse(state.isAutoBackupActive)
        assertEquals(2, state.completedStepCount)
        assertEquals(AutoBackupNextStep.EnableAndBackup, state.nextStep)
    }

    @Test
    fun manualOrOffSchedule_notActiveEvenWithBackup() {
        val state = BackupSetupState.evaluate(
            passwordSet = true,
            selectedAccountEmail = "user@example.com",
            needsAuthorization = false,
            schedule = DriveBackupSchedule.Manual,
            lastBackupAtMillis = 1_700_000_000_000L,
        )

        assertFalse(state.isAutoBackupActive)
        assertEquals(2, state.completedStepCount)
        assertEquals(AutoBackupNextStep.EnableAndBackup, state.nextStep)
    }

    @Test
    fun allStepsComplete_isAutoBackupActive() {
        val state = BackupSetupState.evaluate(
            passwordSet = true,
            selectedAccountEmail = "user@example.com",
            needsAuthorization = false,
            schedule = DriveBackupSchedule.Daily,
            lastBackupAtMillis = 1_700_000_000_000L,
        )

        assertTrue(state.isAutoBackupActive)
        assertEquals(3, state.completedStepCount)
        assertEquals(AutoBackupNextStep.Ready, state.nextStep)
    }
}
