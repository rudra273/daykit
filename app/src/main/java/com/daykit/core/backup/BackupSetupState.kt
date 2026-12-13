package com.daykit.core.backup

/** Next actionable step for getting automatic encrypted Drive backups active. */
enum class AutoBackupNextStep {
    SetPassword,
    ConnectDrive,
    ReconnectDrive,
    EnableAndBackup,
    Ready,
}

/**
 * Pure summary of how ready automatic Google Drive backup is on this device.
 * Keeps the guided checklist in Backup & Restore deterministic and unit-testable.
 */
data class BackupSetupState(
    val passwordReady: Boolean,
    val accountSelected: Boolean,
    val driveAuthorized: Boolean,
    val needsReconnect: Boolean,
    val scheduleAutomatic: Boolean,
    val hasCompletedBackup: Boolean,
) {
    val completedStepCount: Int
        get() = (if (passwordReady) 1 else 0) +
            (if (driveAuthorized) 1 else 0) +
            (if (scheduleAutomatic && hasCompletedBackup) 1 else 0)

    val isAutoBackupActive: Boolean
        get() = passwordReady && driveAuthorized && scheduleAutomatic && hasCompletedBackup

    val nextStep: AutoBackupNextStep
        get() = when {
            !passwordReady -> AutoBackupNextStep.SetPassword
            needsReconnect -> AutoBackupNextStep.ReconnectDrive
            !driveAuthorized -> AutoBackupNextStep.ConnectDrive
            !scheduleAutomatic || !hasCompletedBackup -> AutoBackupNextStep.EnableAndBackup
            else -> AutoBackupNextStep.Ready
        }

    companion object {
        fun evaluate(
            passwordSet: Boolean,
            selectedAccountEmail: String?,
            needsAuthorization: Boolean?,
            schedule: DriveBackupSchedule,
            lastBackupAtMillis: Long?,
        ): BackupSetupState {
            val hasAccount = !selectedAccountEmail.isNullOrBlank()
            val needsReconnect = hasAccount && needsAuthorization == true
            val authorized = hasAccount && needsAuthorization == false
            val automatic = schedule == DriveBackupSchedule.Daily || schedule == DriveBackupSchedule.Weekly
            val hasBackup = lastBackupAtMillis != null && lastBackupAtMillis > 0L
            return BackupSetupState(
                passwordReady = passwordSet,
                accountSelected = hasAccount,
                driveAuthorized = authorized,
                needsReconnect = needsReconnect,
                scheduleAutomatic = automatic,
                hasCompletedBackup = hasBackup,
            )
        }
    }
}
