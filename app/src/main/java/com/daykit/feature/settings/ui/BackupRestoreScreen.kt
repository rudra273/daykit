@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.daykit.feature.settings.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.selectable
import com.daykit.core.security.HideOverlayWindows
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import android.app.Activity
import android.accounts.Account
import com.daykit.core.security.CredentialRepository
import android.accounts.AccountManager
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import com.google.android.gms.common.AccountPicker
import com.daykit.AppContainer
import com.daykit.core.backup.AutoBackupNextStep
import com.daykit.core.backup.BackupFileNames
import com.daykit.core.backup.BackupSetupState
import com.daykit.core.backup.BackupToolKeys
import com.daykit.core.backup.includedBackupToolKeys
import com.daykit.core.backup.DriveBackupFile
import com.daykit.core.backup.DriveBackupSchedule
import com.daykit.core.backup.DriveBackupSource
import com.daykit.core.backup.DayKitBackupService
import com.daykit.core.data.SecureSettingRepository
import com.daykit.core.designsystem.MinTouchTarget
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.components.AccentIconTile
import com.daykit.core.designsystem.components.AppBottomSheet
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.AppListRow
import com.daykit.core.designsystem.components.AppRadioButton
import com.daykit.core.designsystem.components.AppSwitch
import com.daykit.core.designsystem.components.AppTextButton
import com.daykit.core.designsystem.components.AppTextField
import com.daykit.core.designsystem.components.AppTopBar
import com.daykit.core.designsystem.components.FilterChipButton
import com.daykit.core.designsystem.components.LoadingIndicator
import com.daykit.core.designsystem.components.PrimaryButton
import com.daykit.core.designsystem.components.RowDivider
import com.daykit.core.designsystem.components.SecondaryButton
import com.daykit.core.designsystem.components.SectionHeader
import com.daykit.core.designsystem.extendedColors
import com.daykit.core.security.SensitiveDataLockedException
import com.daykit.core.security.label
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
private const val GOOGLE_ACCOUNT_TYPE = "com.google"
private const val LOCAL_BACKUP_MIME_TYPE = "application/vnd.daykit.backup+json"

private enum class BackupSheet {
    Password,
    BackupList,
    ExistingBackup,
    RestorePassword,
    LocalRestorePassword,
    Schedule,
    Guide,
}

private enum class BackupDriveAuthorizationAction {
    Connect,
    Refresh,
    BackupNow,
    BackupNowConfirmed,
    Restore,
}

private data class DriveMetaSnapshot(
    val schedule: DriveBackupSchedule,
    val selectedAccount: String?,
    val lastBackupAt: String?,
    val lastBackupSizeBytes: String?,
    val lastError: String?,
)

private data class BackupSettingsSnapshot(
    val passwordSet: Boolean,
    val weakBackup: Boolean,
    val driveSchedule: DriveBackupSchedule,
    val selectedDriveAccount: String?,
    val driveLastBackupAt: String?,
    val driveLastBackupSizeBytes: String?,
    val driveLastError: String?,
    val driveNeedsAuthorization: Boolean?,
    val includeDayflow: Boolean,
    val includeFocus: Boolean,
    val includeExpenses: Boolean,
    val includeHabits: Boolean,
    val includeVault: Boolean,
    val includeReminders: Boolean,
    val includeAppLock: Boolean,
    val includeAppPreferences: Boolean,
)

/**
 * Combines all persisted backup settings into a single emission so the screen
 * never renders placeholder defaults and then jumps once Room flows decrypt.
 */
private fun observeBackupSettings(container: AppContainer): Flow<BackupSettingsSnapshot> {
    val settings = container.secureSettingRepository
    val passwordFlow = combine(
        container.backupPasswordStore.observeIsSet(),
        container.sensitiveKeyManager.unlockedFlow,
    ) { isSet, isUnlocked ->
        val isWeak = if (isSet && isUnlocked) {
            runCatching {
                container.backupPasswordStore.get()?.let { CredentialRepository.passwordError(it) != null }
            }.getOrNull() == true
        } else {
            false
        }
        isSet to isWeak
    }
    val driveMetaFlow = combine(
        settings.observeString(SecureSettingRepository.KEY_DRIVE_BACKUP_SCHEDULE),
        settings.observeString(SecureSettingRepository.KEY_DRIVE_ACCOUNT_EMAIL),
        settings.observeString(SecureSettingRepository.KEY_DRIVE_LAST_BACKUP_AT),
        settings.observeString(SecureSettingRepository.KEY_DRIVE_LAST_BACKUP_SIZE_BYTES),
        settings.observeString(SecureSettingRepository.KEY_DRIVE_LAST_ERROR),
    ) { schedule, account, lastAt, lastSize, lastError ->
        DriveMetaSnapshot(
            schedule = DriveBackupSchedule.fromValue(schedule),
            selectedAccount = account,
            lastBackupAt = lastAt,
            lastBackupSizeBytes = lastSize,
            lastError = lastError,
        )
    }
    val includeFlow = combine(
        listOf(
            settings.observeBoolean(SecureSettingRepository.KEY_BACKUP_INCLUDE_DAYFLOW),
            settings.observeBoolean(SecureSettingRepository.KEY_BACKUP_INCLUDE_FOCUS),
            settings.observeBoolean(SecureSettingRepository.KEY_BACKUP_INCLUDE_EXPENSES),
            settings.observeBoolean(SecureSettingRepository.KEY_BACKUP_INCLUDE_HABITS),
            settings.observeBoolean(SecureSettingRepository.KEY_BACKUP_INCLUDE_VAULT),
            settings.observeBoolean(SecureSettingRepository.KEY_BACKUP_INCLUDE_REMINDERS),
            settings.observeBoolean(SecureSettingRepository.KEY_BACKUP_INCLUDE_APP_LOCK),
            settings.observeBoolean(SecureSettingRepository.KEY_BACKUP_INCLUDE_APP_PREFERENCES),
        ),
    ) { flags -> flags.map { it == true } }

    return combine(
        passwordFlow,
        driveMetaFlow,
        settings.observeBoolean(SecureSettingRepository.KEY_DRIVE_NEEDS_AUTHORIZATION),
        includeFlow,
    ) { (passwordSet, weakBackup), drive, needsAuth, includes ->
        BackupSettingsSnapshot(
            passwordSet = passwordSet,
            weakBackup = weakBackup,
            driveSchedule = drive.schedule,
            selectedDriveAccount = drive.selectedAccount,
            driveLastBackupAt = drive.lastBackupAt,
            driveLastBackupSizeBytes = drive.lastBackupSizeBytes,
            driveLastError = drive.lastError,
            driveNeedsAuthorization = needsAuth,
            includeDayflow = includes[0],
            includeFocus = includes[1],
            includeExpenses = includes[2],
            includeHabits = includes[3],
            includeVault = includes[4],
            includeReminders = includes[5],
            includeAppLock = includes[6],
            includeAppPreferences = includes[7],
        )
    }.distinctUntilChanged()
}

@Composable
fun BackupRestoreScreen(
    container: AppContainer,
    onBack: () -> Unit,
) {
    BackHandler { onBack() }

    com.daykit.core.security.SensitiveScreen(container.sensitiveKeyManager)
    val unlocked by container.sensitiveKeyManager.unlockedFlow.collectAsState()
    val authorize = com.daykit.feature.settings.ui.rememberSensitiveActions(container)
    val context = LocalContext.current
    val activity = context as FragmentActivity
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val googleDriveBackupClient = container.googleDriveBackupClient

    // Collect all persisted backup settings together so the initial frame renders
    // once with real decrypted values instead of shifting as individual flows emit.
    val settingsSnapshot by remember(container) {
        observeBackupSettings(container)
    }.collectAsStateWithLifecycle(initialValue = null)
    val passwordSet = settingsSnapshot?.passwordSet == true
    val weakBackup = settingsSnapshot?.weakBackup == true
    val driveSchedule = settingsSnapshot?.driveSchedule ?: DriveBackupSchedule.Weekly
    val selectedDriveAccount = settingsSnapshot?.selectedDriveAccount
    val driveLastBackupAt = settingsSnapshot?.driveLastBackupAt
    val driveLastBackupSizeBytes = settingsSnapshot?.driveLastBackupSizeBytes
    val driveLastError = settingsSnapshot?.driveLastError
    val driveNeedsAuthorization = settingsSnapshot?.driveNeedsAuthorization
    // Expenses, Habits and Vault files all default OFF — only backed up when
    // the user explicitly turns them on.
    val includeDayflow = settingsSnapshot?.includeDayflow == true
    val includeFocus = settingsSnapshot?.includeFocus == true
    val includeExpenses = settingsSnapshot?.includeExpenses == true
    val includeHabits = settingsSnapshot?.includeHabits == true
    val includeVault = settingsSnapshot?.includeVault == true
    val includeReminders = settingsSnapshot?.includeReminders == true
    val includeAppLock = settingsSnapshot?.includeAppLock == true
    val includeAppPreferences = settingsSnapshot?.includeAppPreferences == true
    val backupToolKeys = includedBackupToolKeys(
        includeExpenses = includeExpenses,
        includeHabits = includeHabits,
        includeVault = includeVault,
        includeReminders = includeReminders,
        includeAppLock = includeAppLock,
        includeAppPreferences = includeAppPreferences,
        includeDayflow = includeDayflow,
        includeFocus = includeFocus,
    )
    var activeSheet by remember { mutableStateOf<BackupSheet?>(null) }
    var driveBackups by remember { mutableStateOf<List<DriveBackupFile>>(emptyList()) }
    var driveBusy by remember { mutableStateOf(false) }
    var localBusy by remember { mutableStateOf(false) }
    var pendingDriveAction by remember { mutableStateOf<BackupDriveAuthorizationAction?>(null) }
    var pendingDriveRestore by remember { mutableStateOf<DriveBackupFile?>(null) }
    var pendingLocalRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var restorePassword by remember { mutableStateOf("") }
    var restoreError by remember { mutableStateOf<String?>(null) }
    var passwordDraft by remember { mutableStateOf("") }
    var passwordConfirmDraft by remember { mutableStateOf("") }
    var oldPasswordDraft by remember { mutableStateOf("") }
    var passwordSheetError by remember { mutableStateOf<String?>(null) }
    var passwordSheetMode by remember { mutableStateOf(if (!passwordSet) "set" else "options") }
    var showRemovePasswordWarning by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<com.daykit.core.backup.RestorePreview?>(null) }
    var applying by remember { mutableStateOf(false) }
    androidx.compose.runtime.DisposableEffect(preview) {
        val current = preview
        onDispose { current?.close() }
    }
    LaunchedEffect(unlocked) { if (!unlocked) preview = null }

    val latestBackup = driveBackups.firstOrNull()
    val effectiveLastBackupMillis = latestBackup?.createdAtMillis ?: driveLastBackupAt?.toLongOrNull()
    val lastBackupText = latestBackup?.createdAtDisplay
        ?: driveLastBackupAt?.toLongOrNull()?.let(BackupFileNames::displayDate)
        ?: "Never"
    val lastBackupSizeText = (latestBackup?.sizeBytes ?: driveLastBackupSizeBytes?.toLongOrNull()).displaySize()
    val accountSubtitle = selectedDriveAccount ?: "Select Google account"
    val setupState = BackupSetupState.evaluate(
        passwordSet = passwordSet,
        selectedAccountEmail = selectedDriveAccount,
        needsAuthorization = driveNeedsAuthorization,
        schedule = driveSchedule,
        lastBackupAtMillis = effectiveLastBackupMillis,
    )
    var preferredAutoSchedule by remember(driveSchedule) {
        mutableStateOf(
            if (driveSchedule == DriveBackupSchedule.Daily) DriveBackupSchedule.Daily else DriveBackupSchedule.Weekly,
        )
    }
    var pendingAutoConnectEmail by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(passwordSet) {
        if (!passwordSet) {
            passwordSheetMode = "set"
        }
    }

    fun showSnackbar(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    fun clearPasswordDrafts() {
        passwordDraft = ""
        passwordConfirmDraft = ""
        oldPasswordDraft = ""
        passwordSheetError = null
        showRemovePasswordWarning = false
    }

    LaunchedEffect(unlocked) {
        if (!unlocked) {
            clearPasswordDrafts()
            restorePassword = ""
            if (activeSheet == BackupSheet.Password) activeSheet = null
        }
    }

    fun restartApp() {
        val restartIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK,
            )
        if (restartIntent != null) {
            activity.finishAffinity()
            context.startActivity(restartIntent)
        }
    }

    suspend fun loadCurrentBackupToolKeys(): Set<String> {
        val settings = container.secureSettingRepository
        return includedBackupToolKeys(
            includeExpenses = settings.getBoolean(SecureSettingRepository.KEY_BACKUP_INCLUDE_EXPENSES) == true,
            includeHabits = settings.getBoolean(SecureSettingRepository.KEY_BACKUP_INCLUDE_HABITS) == true,
            includeVault = settings.getBoolean(SecureSettingRepository.KEY_BACKUP_INCLUDE_VAULT) == true,
            includeReminders = settings.getBoolean(SecureSettingRepository.KEY_BACKUP_INCLUDE_REMINDERS) == true,
            includeAppLock = settings.getBoolean(SecureSettingRepository.KEY_BACKUP_INCLUDE_APP_LOCK) == true,
            includeAppPreferences = settings.getBoolean(SecureSettingRepository.KEY_BACKUP_INCLUDE_APP_PREFERENCES) == true,
            includeDayflow = settings.getBoolean(SecureSettingRepository.KEY_BACKUP_INCLUDE_DAYFLOW) == true,
            includeFocus = settings.getBoolean(SecureSettingRepository.KEY_BACKUP_INCLUDE_FOCUS) == true,
        )
    }

    val accountPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val accountName = result.data?.getStringExtra(AccountManager.KEY_ACCOUNT_NAME)
            if (accountName.isNullOrBlank()) {
                showSnackbar("No Google account selected")
            } else {
                container.sensitiveKeyManager.runWhenUnlocked {
                    authorize("Connect backups to $accountName") {
                        scope.launch {
                            container.secureSettingRepository.putString(
                                SecureSettingRepository.KEY_DRIVE_ACCOUNT_EMAIL,
                                accountName,
                            )
                            pendingAutoConnectEmail = accountName
                        }
                    }
                }
            }
        }
    }

    fun chooseGoogleAccount() {
        val selectedAccount = selectedDriveAccount
            ?.takeIf(String::isNotBlank)
            ?.let { Account(it, GOOGLE_ACCOUNT_TYPE) }
        val intent = AccountPicker.newChooseAccountIntent(
            selectedAccount,
            null,
            arrayOf(GOOGLE_ACCOUNT_TYPE),
            false,
            null,
            null,
            null,
            null,
        )
        container.sensitiveKeyManager.expectingActivityResult = true
        runCatching { accountPickerLauncher.launch(intent) }.onFailure {
            container.sensitiveKeyManager.expectingActivityResult = false
            showSnackbar("Could not open Google account picker")
        }
    }

    fun performLocalBackup(uri: Uri) {
        scope.launch {
            val password = runCatching { container.backupPasswordStore.get() }.getOrNull()
            if (password.isNullOrBlank()) {
                showSnackbar("Set a backup password first")
                return@launch
            }
            localBusy = true
            val passwordChars = password.toCharArray()
            try {
                runCatching {
                    val toolKeys = loadCurrentBackupToolKeys()
                    val encryptedBackup = withContext(Dispatchers.Default) {
                        container.backupService.exportEncrypted(passwordChars, toolKeys)
                    }
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
                            writer.write(encryptedBackup)
                        } ?: error("Could not open backup file")
                        check(context.contentResolver.openInputStream(uri)?.use {
                            com.daykit.core.backup.BackupLimits.readEnvelope(it)
                        } == encryptedBackup) { "Could not verify the saved file" }
                        withContext(NonCancellable) {
                            container.secureSettingRepository.putString("verified_backup_at", System.currentTimeMillis().toString())
                        }
                    }
                }.onSuccess {
                    showSnackbar("Local backup saved")
                }.onFailure { error ->
                    if (error is CancellationException) throw error
                    showSnackbar("Local backup failed: ${error.message ?: "unknown error"}")
                }
            } finally {
                passwordChars.fill('\u0000')
                localBusy = false
            }
        }
    }

    val localBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(LOCAL_BACKUP_MIME_TYPE),
    ) { uri ->
        if (uri != null) {
            container.sensitiveKeyManager.runWhenUnlocked { authorize("Save encrypted backup to the selected file") { performLocalBackup(uri) } }
        }
    }

    val localRestoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            container.sensitiveKeyManager.runWhenUnlocked {
                pendingLocalRestoreUri = uri
                restorePassword = ""
                restoreError = null
                activeSheet = BackupSheet.LocalRestorePassword
            }
        }
    }

    fun startLocalBackup() {
        if (!passwordSet) {
            showSnackbar("Set a backup password first")
            return
        }
        container.sensitiveKeyManager.expectingActivityResult = true
        runCatching {
            localBackupLauncher.launch(BackupFileNames.backupName(source = DriveBackupSource.Manual))
        }.onFailure {
            container.sensitiveKeyManager.expectingActivityResult = false
            showSnackbar("Could not open file saver")
        }
    }

    fun startLocalRestore() {
        container.sensitiveKeyManager.expectingActivityResult = true
        runCatching {
            localRestoreLauncher.launch(arrayOf(LOCAL_BACKUP_MIME_TYPE, "application/json", "*/*"))
        }.onFailure {
            container.sensitiveKeyManager.expectingActivityResult = false
            showSnackbar("Could not open file picker")
        }
    }

    suspend fun persistLatestBackupMetadata(latest: DriveBackupFile?) {
        if (latest == null) {
            container.secureSettingRepository.delete(SecureSettingRepository.KEY_DRIVE_LAST_BACKUP_AT)
            container.secureSettingRepository.delete(SecureSettingRepository.KEY_DRIVE_LAST_BACKUP_SIZE_BYTES)
        } else {
            container.secureSettingRepository.putString(
                SecureSettingRepository.KEY_DRIVE_LAST_BACKUP_AT,
                latest.createdAtMillis.toString(),
            )
            latest.sizeBytes?.let { sizeBytes ->
                container.secureSettingRepository.putString(
                    SecureSettingRepository.KEY_DRIVE_LAST_BACKUP_SIZE_BYTES,
                    sizeBytes.toString(),
                )
            }
        }
    }

    fun connectDriveAccount(accessToken: String) {
        scope.launch {
            driveBusy = true
            runCatching {
                withContext(Dispatchers.IO) {
                    googleDriveBackupClient.listBackups(accessToken)
                }
            }.onSuccess { backups ->
                driveBackups = backups
                persistLatestBackupMetadata(backups.firstOrNull())
                container.secureSettingRepository.putBoolean(SecureSettingRepository.KEY_DRIVE_NEEDS_AUTHORIZATION, false)
                container.secureSettingRepository.delete(SecureSettingRepository.KEY_DRIVE_LAST_ERROR)
                val hasUploadedFromThisInstall = !container.secureSettingRepository
                    .getString(SecureSettingRepository.KEY_DRIVE_LAST_UPLOAD_AT)
                    .isNullOrBlank()
                val latest = backups.firstOrNull()
                if (!hasUploadedFromThisInstall && latest != null) {
                    pendingDriveRestore = latest
                    restorePassword = ""
                    restoreError = null
                    activeSheet = BackupSheet.ExistingBackup
                } else {
                    showSnackbar("Google Drive connected")
                }
            }.onFailure { error ->
                showSnackbar("Could not connect Google Drive: ${driveErrorReason(error)}")
            }
            driveBusy = false
        }
    }

    fun refreshDriveBackups(accessToken: String) {
        scope.launch {
            driveBusy = true
            runCatching {
                withContext(Dispatchers.IO) {
                    googleDriveBackupClient.listBackups(accessToken)
                }
            }.onSuccess { backups ->
                driveBackups = backups
                persistLatestBackupMetadata(backups.firstOrNull())
                container.secureSettingRepository.putBoolean(SecureSettingRepository.KEY_DRIVE_NEEDS_AUTHORIZATION, false)
                container.secureSettingRepository.delete(SecureSettingRepository.KEY_DRIVE_LAST_ERROR)
            }.onFailure { error ->
                showSnackbar("Could not load backups: ${driveErrorReason(error)}")
            }
            driveBusy = false
        }
    }

    fun performDriveBackup(accessToken: String) = authorize("Upload encrypted backup to $selectedDriveAccount") {
        scope.launch {
            val password = runCatching { container.backupPasswordStore.get() }.getOrNull()
            if (password.isNullOrBlank()) {
                showSnackbar("Set a backup password first")
                return@launch
            }
            driveBusy = true
            val passwordChars = password.toCharArray()
            try {
                runCatching {
                    val toolKeys = loadCurrentBackupToolKeys()
                    val encryptedBackup = withContext(Dispatchers.Default) {
                        container.backupService.exportEncrypted(passwordChars, toolKeys)
                    }
                    val upload = withContext(Dispatchers.IO) {
                        googleDriveBackupClient.uploadBackup(
                            accessToken = accessToken,
                            encryptedBackup = encryptedBackup,
                            source = DriveBackupSource.Manual,
                        )
                    }
                    val fallbackSizeBytes = encryptedBackup.toByteArray(Charsets.UTF_8).size.toLong()
                    withContext(NonCancellable) {
                        container.secureSettingRepository.putString("verified_backup_at", System.currentTimeMillis().toString())
                        container.secureSettingRepository.putBoolean(SecureSettingRepository.KEY_DRIVE_NEEDS_AUTHORIZATION, false)
                        container.secureSettingRepository.putString(
                            SecureSettingRepository.KEY_DRIVE_LAST_BACKUP_AT,
                            upload.file.createdAtMillis.toString(),
                        )
                        container.secureSettingRepository.putString(
                            SecureSettingRepository.KEY_DRIVE_LAST_UPLOAD_AT,
                            upload.file.createdAtMillis.toString(),
                        )
                        container.secureSettingRepository.putString(
                            SecureSettingRepository.KEY_DRIVE_LAST_BACKUP_SIZE_BYTES,
                            (upload.file.sizeBytes ?: fallbackSizeBytes).toString(),
                        )
                        container.secureSettingRepository.delete(SecureSettingRepository.KEY_DRIVE_LAST_ERROR)
                    }
                    upload
                }.onSuccess {
                    runCatching {
                        withContext(Dispatchers.IO) {
                            googleDriveBackupClient.listBackups(accessToken)
                        }
                    }.onSuccess { refreshed ->
                        driveBackups = refreshed
                    }
                    showSnackbar("Backup complete")
                }.onFailure { error ->
                    if (error is CancellationException) throw error
                    showSnackbar("Backup failed: ${driveErrorReason(error)}")
                }
            } finally {
                passwordChars.fill('\u0000')
                driveBusy = false
            }
        }
    }

    fun prepareManualDriveBackup(accessToken: String) {
        scope.launch {
            driveBusy = true
            val hasUploadedFromThisInstall = !container.secureSettingRepository
                .getString(SecureSettingRepository.KEY_DRIVE_LAST_UPLOAD_AT)
                .isNullOrBlank()
            if (!hasUploadedFromThisInstall) {
                runCatching {
                    withContext(Dispatchers.IO) {
                        googleDriveBackupClient.listBackups(accessToken)
                    }
                }.onSuccess { backups ->
                    driveBackups = backups
                    persistLatestBackupMetadata(backups.firstOrNull())
                    val latest = backups.firstOrNull()
                    if (latest != null) {
                        pendingDriveRestore = latest
                        restorePassword = ""
                        restoreError = null
                        activeSheet = BackupSheet.ExistingBackup
                        container.secureSettingRepository.putBoolean(SecureSettingRepository.KEY_DRIVE_NEEDS_AUTHORIZATION, false)
                        container.secureSettingRepository.delete(SecureSettingRepository.KEY_DRIVE_LAST_ERROR)
                        driveBusy = false
                        return@launch
                    }
                }.onFailure { error ->
                    driveBusy = false
                    showSnackbar("Could not check existing backups: ${driveErrorReason(error)}")
                    return@launch
                }
            }
            driveBusy = false
            performDriveBackup(accessToken)
        }
    }

    fun verifyBackup(drive: Boolean, read: suspend () -> String) {
        if (driveBusy || localBusy || applying) return
        if (restorePassword.length < 8) {
            restoreError = "Incorrect password"
            return
        }
        val password = restorePassword.toCharArray()
        val version = container.sensitiveKeyManager.unlockGeneration()
        restorePassword = ""
        if (drive) driveBusy = true else localBusy = true
        restoreError = null
        scope.launch {
            try {
                val encrypted = withContext(Dispatchers.IO) { read() }
                if (version != container.sensitiveKeyManager.unlockGeneration()) throw SensitiveDataLockedException()
                val verified = container.restoreCoordinator.verify(encrypted, password)
                if (activeSheet == (if (drive) BackupSheet.RestorePassword else BackupSheet.LocalRestorePassword) &&
                    container.sensitiveKeyManager.isUnlocked() && version == container.sensitiveKeyManager.unlockGeneration()) {
                    pendingLocalRestoreUri = null
                    activeSheet = null
                    preview = verified
                } else verified.close()
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                restoreError = restoreErrorMessage(error)
            } finally {
                password.fill(0.toChar())
                if (drive) driveBusy = false else localBusy = false
            }
        }
    }

    fun restoreDriveBackup(accessToken: String) {
        val selected = pendingDriveRestore ?: return
        verifyBackup(true) { googleDriveBackupClient.downloadBackup(accessToken, selected.id) }
    }

    fun restoreLocalBackup() {
        val uri = pendingLocalRestoreUri ?: return
        verifyBackup(false) {
            context.contentResolver.openInputStream(uri)?.use(com.daykit.core.backup.BackupLimits::readEnvelope)
                ?: throw java.io.IOException()
        }
    }

    fun handleDriveAuthorization(authorizationResult: AuthorizationResult) {
        val action = pendingDriveAction ?: BackupDriveAuthorizationAction.Refresh
        val accessToken = authorizationResult.accessToken
        pendingDriveAction = null
        if (accessToken.isNullOrBlank()) {
            showSnackbar("Google did not return an access token")
            return
        }
        when (action) {
            BackupDriveAuthorizationAction.Connect -> connectDriveAccount(accessToken)
            BackupDriveAuthorizationAction.Refresh -> refreshDriveBackups(accessToken)
            BackupDriveAuthorizationAction.BackupNow -> prepareManualDriveBackup(accessToken)
            BackupDriveAuthorizationAction.BackupNowConfirmed -> performDriveBackup(accessToken)
            BackupDriveAuthorizationAction.Restore -> if (activeSheet != BackupSheet.RestorePassword) {
                return
            } else if (restorePassword.isNotEmpty()) {
                restoreDriveBackup(accessToken)
            } else {
                activeSheet = BackupSheet.RestorePassword
                restoreError = "DayKit locked during authorization. Enter the backup password again."
            }
        }
    }

    val driveAuthorizationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        val data = result.data
        if (data == null) {
            pendingDriveAction = null
            showSnackbar("Google Drive action canceled")
            return@rememberLauncherForActivityResult
        }
        container.sensitiveKeyManager.runWhenUnlocked {
            runCatching {
                Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(data)
            }.onSuccess(::handleDriveAuthorization)
                .onFailure { error ->
                    pendingDriveAction = null
                    val message = (error as? ApiException)?.statusCode?.let { "Google authorization failed ($it)" }
                        ?: "Google authorization failed: ${error.message ?: "unknown error"}"
                    showSnackbar(message)
                }
        }
    }

    fun requestDriveAuthorization(
        action: BackupDriveAuthorizationAction,
        accountEmailOverride: String? = selectedDriveAccount,
    ) {
        if (driveBusy) return
        driveBusy = true
        pendingDriveAction = action
        val builder = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))
        accountEmailOverride?.takeIf(String::isNotBlank)?.let { email ->
            builder.setAccount(Account(email, GOOGLE_ACCOUNT_TYPE))
        }
        Identity.getAuthorizationClient(activity)
            .authorize(builder.build())
            .addOnSuccessListener { authorizationResult ->
                driveBusy = false
                if (authorizationResult.hasResolution()) {
                    val pendingIntent = authorizationResult.pendingIntent
                    if (pendingIntent == null) {
                        pendingDriveAction = null
                        showSnackbar("Google authorization failed")
                        return@addOnSuccessListener
                    }
                    container.sensitiveKeyManager.expectingActivityResult = true
                    driveAuthorizationLauncher.launch(
                        IntentSenderRequest.Builder(pendingIntent.intentSender).build(),
                    )
                } else {
                    container.sensitiveKeyManager.runWhenUnlocked {
                        handleDriveAuthorization(authorizationResult)
                    }
                }
            }
            .addOnFailureListener { error ->
                driveBusy = false
                pendingDriveAction = null
                showSnackbar("Google authorization failed: ${error.message ?: "unknown error"}")
            }
    }

    val credentialKindLabel = container.credentialRepository.credentialKind().label
    val removePasswordPinGate = rememberPinGatedChange<Unit>(
        container = container,
        title = "Remove backup password",
        message = {
            "Enter your master $credentialKindLabel to remove your backup password and disable backups."
        },
        apply = {
            scope.launch {
                container.backupPasswordStore.clear()
                container.secureSettingRepository.putString(
                    SecureSettingRepository.KEY_DRIVE_BACKUP_SCHEDULE,
                    DriveBackupSchedule.Off.value,
                )
                clearPasswordDrafts()
                activeSheet = null
                showSnackbar("Backup password removed")
            }
        },
    )
    fun setSchedule(schedule: DriveBackupSchedule) = authorize("Change schedule to ${schedule.label}") {
        scope.launch {
            container.secureSettingRepository.putString(SecureSettingRepository.KEY_DRIVE_BACKUP_SCHEDULE, schedule.value)
            activeSheet = null
        }
    }

    LaunchedEffect(pendingAutoConnectEmail) {
        val email = pendingAutoConnectEmail ?: return@LaunchedEffect
        pendingAutoConnectEmail = null
        requestDriveAuthorization(BackupDriveAuthorizationAction.Connect, accountEmailOverride = email)
    }

    fun runGuidedNextStep() {
        when (setupState.nextStep) {
            AutoBackupNextStep.SetPassword -> {
                clearPasswordDrafts()
                passwordSheetMode = "set"
                activeSheet = BackupSheet.Password
            }
            AutoBackupNextStep.ConnectDrive -> {
                if (selectedDriveAccount.isNullOrBlank()) {
                    chooseGoogleAccount()
                } else {
                    requestDriveAuthorization(BackupDriveAuthorizationAction.Connect)
                }
            }
            AutoBackupNextStep.ReconnectDrive -> {
                requestDriveAuthorization(BackupDriveAuthorizationAction.Connect)
            }
            AutoBackupNextStep.EnableAndBackup -> authorize("Enable ${preferredAutoSchedule.label} backups") {
                scope.launch {
                    container.secureSettingRepository.putString(
                        SecureSettingRepository.KEY_DRIVE_BACKUP_SCHEDULE,
                        preferredAutoSchedule.value,
                    )
                    requestDriveAuthorization(BackupDriveAuthorizationAction.BackupNow)
                }
            }
            AutoBackupNextStep.Ready -> Unit
        }
    }

    val scrollState = rememberScrollState()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            AppTopBar(
                title = "Backup & Restore",
                onBack = onBack,
                actions = {
                    IconButton(onClick = { activeSheet = BackupSheet.Guide }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                            contentDescription = "Automatic backup guide",
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                },
            )
        },
    ) { padding ->
        if (settingsSnapshot == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                LoadingIndicator()
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(horizontal = Spacing.lg)
                    .padding(bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding())
                    .verticalScroll(scrollState),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Text(
                    "Back up app data encrypted to your Google account and restore it on a new device. Keep your backup password safe.",
                    color = MaterialTheme.extendedColors.textMuted,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = Spacing.sm),
                )

                if (setupState.isAutoBackupActive) {
                    AutoBackupActiveCard(
                        scheduleLabel = driveSchedule.shortLabel(),
                        onOpenGuide = { activeSheet = BackupSheet.Guide },
                    )
                } else {
                    AutoBackupSetupCard(
                        state = setupState,
                        accountEmail = selectedDriveAccount,
                        selectedSchedule = preferredAutoSchedule,
                        busy = driveBusy,
                        onSelectSchedule = { chosen ->
                            preferredAutoSchedule = chosen
                        },
                        onStepPassword = {
                            clearPasswordDrafts()
                            passwordSheetMode = if (passwordSet) "options" else "set"
                            activeSheet = BackupSheet.Password
                        },
                        onStepConnectDrive = {
                            if (selectedDriveAccount.isNullOrBlank()) {
                                chooseGoogleAccount()
                            } else {
                                requestDriveAuthorization(BackupDriveAuthorizationAction.Connect)
                            }
                        },
                        onPrimaryAction = ::runGuidedNextStep,
                        onOpenGuide = { activeSheet = BackupSheet.Guide },
                    )
                }

                BackupStatusCard(
                    lastBackup = lastBackupText,
                    size = lastBackupSizeText,
                    account = accountSubtitle,
                    schedule = driveSchedule.rowSubtitle(),
                    lastError = driveLastError?.takeIf(String::isNotBlank),
                    backingUp = driveBusy,
                    onBackupNow = {
                        if (!passwordSet) {
                            clearPasswordDrafts()
                            passwordSheetMode = "set"
                            activeSheet = BackupSheet.Password
                        } else if (selectedDriveAccount.isNullOrBlank()) {
                            chooseGoogleAccount()
                        } else {
                            requestDriveAuthorization(BackupDriveAuthorizationAction.BackupNow)
                        }
                    },
                    onShowAll = {
                        activeSheet = BackupSheet.BackupList
                        requestDriveAuthorization(BackupDriveAuthorizationAction.Refresh)
                    },
                )

                SectionHeader(text = "Backup password")
                if (weakBackup && passwordSet) Text(
                    "Your existing backup password still works. Upgrade to a longer passphrase to protect future copies.",
                    modifier = Modifier.padding(horizontal = Spacing.lg),
                )
                AppCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValuesZero) {
                    AppListRow(
                        headline = "Backup password",
                        supporting = if (passwordSet) "Password set" else "Not set",
                        leadingIcon = Icons.Rounded.Key,
                        leadingAccent = MaterialTheme.extendedColors.accents.teal,
                        onClick = {
                            clearPasswordDrafts()
                            passwordSheetMode = if (passwordSet) "options" else "set"
                            activeSheet = BackupSheet.Password
                        },
                    )
                }

                SectionHeader(text = "Google Drive")
                AppCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValuesZero) {
                    AppListRow(
                        headline = "Google account",
                        supporting = accountSubtitle,
                        leadingIcon = Icons.Rounded.CloudUpload,
                        leadingAccent = MaterialTheme.extendedColors.accents.blue,
                        onClick = ::chooseGoogleAccount,
                    )
                    RowDivider()
                    AppListRow(
                        headline = "Automatic backups",
                        supporting = driveSchedule.rowSubtitle(),
                        leadingIcon = Icons.Rounded.Schedule,
                        leadingAccent = MaterialTheme.extendedColors.accents.indigo,
                        onClick = { activeSheet = BackupSheet.Schedule },
                    )
                }

                val accents = MaterialTheme.extendedColors.accents
                SectionHeader(text = "What's included")
                Text(
                    "All Key Store details, including PINs, wallet phrases and recovery codes, and Secure Notes with images are always included. Pick which other tools to back up; this applies to both Drive and local backups.",
                    color = MaterialTheme.extendedColors.textMuted,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(
                        start = Spacing.lg,
                        end = Spacing.lg,
                        bottom = Spacing.xs,
                    ),
                )
                BackupContentOptions(
                    options = listOf(
                        BackupOption("Dayflow", Icons.Rounded.AutoAwesome, accents.pink, includeDayflow, SecureSettingRepository.KEY_BACKUP_INCLUDE_DAYFLOW),
                        BackupOption("Focus", Icons.Rounded.HourglassTop, accents.orange, includeFocus, SecureSettingRepository.KEY_BACKUP_INCLUDE_FOCUS),
                        BackupOption("Expenses", Icons.Rounded.Payments, accents.pink, includeExpenses, SecureSettingRepository.KEY_BACKUP_INCLUDE_EXPENSES),
                        BackupOption("Habits", Icons.Rounded.TrackChanges, accents.green, includeHabits, SecureSettingRepository.KEY_BACKUP_INCLUDE_HABITS),
                        BackupOption("Reminders", Icons.Rounded.NotificationsActive, accents.orange, includeReminders, SecureSettingRepository.KEY_BACKUP_INCLUDE_REMINDERS),
                        BackupOption("App Lock selections", Icons.Rounded.Lock, accents.indigo, includeAppLock, SecureSettingRepository.KEY_BACKUP_INCLUDE_APP_LOCK),
                        BackupOption("App preferences", Icons.Rounded.Tune, accents.blue, includeAppPreferences, SecureSettingRepository.KEY_BACKUP_INCLUDE_APP_PREFERENCES),
                        BackupOption("Vault files", Icons.Rounded.Folder, accents.purple, includeVault, SecureSettingRepository.KEY_BACKUP_INCLUDE_VAULT),
                    ),
                    onChange = { key, enabled ->
                        authorize("Change the tools included in encrypted backups") {
                            scope.launch { container.secureSettingRepository.putBoolean(key, enabled) }
                        }
                    },
                )
                Text(
                    "App Lock restores only which apps are locked; set up your PIN and permissions on the new phone. " +
                        "App preferences never include security settings. DNS stays with Android, and editor files stay where you saved them.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.extendedColors.textMuted,
                    modifier = Modifier.padding(horizontal = Spacing.lg),
                )

                SectionHeader(text = "Local file")
                ManualBackupCard(
                    busy = localBusy,
                    onBackup = ::startLocalBackup,
                    onRestore = ::startLocalRestore,
                )

                WarningCallout()

                Spacer(Modifier.height(Spacing.lg))
            }
        }
    }

    activeSheet?.let { sheet ->
        AppBottomSheet(
            onDismissRequest = {
                activeSheet = null
                restorePassword = ""
                restoreError = null
                pendingLocalRestoreUri = null
                clearPasswordDrafts()
            },
        ) {
            Column(
                modifier = Modifier.padding(
                    start = Spacing.lg,
                    end = Spacing.lg,
                    bottom = Spacing.lg,
                ),
            ) {
                when (sheet) {
                    BackupSheet.Password -> PasswordSheet(
                        passwordSet = passwordSet,
                        mode = passwordSheetMode,
                        oldPassword = oldPasswordDraft,
                        password = passwordDraft,
                        confirmPassword = passwordConfirmDraft,
                        error = passwordSheetError,
                        showRemoveWarning = showRemovePasswordWarning,
                        onModeChange = {
                            passwordSheetMode = it
                            clearPasswordDrafts()
                        },
                        onOldPasswordChange = {
                            oldPasswordDraft = it
                            passwordSheetError = null
                        },
                        onPasswordChange = {
                            passwordDraft = it
                            passwordSheetError = null
                        },
                        onConfirmPasswordChange = {
                            passwordConfirmDraft = it
                            passwordSheetError = null
                        },
                        onRemoveClick = { showRemovePasswordWarning = true },
                        onCancel = { activeSheet = null },
                        onSave = {
                            when {
                                CredentialRepository.passwordError(passwordDraft) != null -> passwordSheetError = CredentialRepository.passwordError(passwordDraft)
                                passwordDraft != passwordConfirmDraft -> passwordSheetError = "Passwords do not match"
                                else -> authorize("Save this backup password") { scope.launch {
                                    passwordSheetError = null
                                    runCatching {
                                        if (passwordSheetMode == "change" &&
                                            !container.backupPasswordStore.matches(oldPasswordDraft)
                                        ) {
                                            passwordSheetError = "Old password is incorrect"
                                            return@runCatching
                                        }
                                        container.backupPasswordStore.set(passwordDraft)
                                        clearPasswordDrafts()
                                        activeSheet = null
                                        if (selectedDriveAccount.isNullOrBlank()) {
                                            showSnackbar("Backup password saved — next, connect Google Drive")
                                        } else {
                                            showSnackbar("Backup password saved")
                                        }
                                    }.onFailure {
                                        passwordSheetError = "Could not save the password. Unlock and try again."
                                    }
                                } }
                            }
                        },
                        onConfirmRemove = {
                            activeSheet = null
                            removePasswordPinGate.request(Unit, true)
                        },
                    )
                    BackupSheet.BackupList -> BackupListSheet(
                        backups = driveBackups.take(3),
                        loading = driveBusy,
                        onRestore = { backup ->
                            pendingDriveRestore = backup
                            restorePassword = ""
                            restoreError = null
                            activeSheet = BackupSheet.RestorePassword
                        },
                    )
                    BackupSheet.ExistingBackup -> ExistingBackupPrompt(
                        backup = pendingDriveRestore,
                        onRestore = {
                            restorePassword = ""
                            restoreError = null
                            activeSheet = BackupSheet.RestorePassword
                        },
                        onCreateBackup = {
                            activeSheet = null
                            requestDriveAuthorization(BackupDriveAuthorizationAction.BackupNowConfirmed)
                        },
                        onLater = { activeSheet = null },
                    )
                    BackupSheet.RestorePassword -> RestorePasswordSheet(
                        backup = pendingDriveRestore,
                        password = restorePassword,
                        error = restoreError,
                        restoring = driveBusy,
                        onPasswordChange = {
                            restorePassword = it
                            restoreError = null
                        },
                        onRestore = {
                            if (restorePassword.length < 8) {
                                restoreError = "Incorrect password"
                            } else {
                                requestDriveAuthorization(BackupDriveAuthorizationAction.Restore)
                            }
                        },
                    )
                    BackupSheet.LocalRestorePassword -> LocalRestorePasswordSheet(
                        password = restorePassword,
                        error = restoreError,
                        restoring = localBusy,
                        onPasswordChange = {
                            restorePassword = it
                            restoreError = null
                        },
                        onRestore = {
                            if (restorePassword.length < 8) {
                                restoreError = "Incorrect password"
                            } else {
                                restoreLocalBackup()
                            }
                        },
                    )
                    BackupSheet.Schedule -> ScheduleSheet(
                        selected = driveSchedule,
                        onSelect = ::setSchedule,
                    )
                    BackupSheet.Guide -> AutomaticBackupGuideSheet(
                        isAutoBackupActive = setupState.isAutoBackupActive,
                        onStartSetup = {
                            activeSheet = null
                            runGuidedNextStep()
                        },
                        onClose = { activeSheet = null },
                    )
                }
            }
        }
    }

    preview?.takeIf { unlocked }?.let { verified ->
        var includeSettings by remember(verified) { mutableStateOf(false) }
        val added = verified.counts.sumOf { it.added }
        val optional = verified.counts.filter { it.tool in com.daykit.core.backup.optionalSettings }
        AlertDialog(
            onDismissRequest = { if (!applying) preview = null },
            title = { Text(if (applying) "Restoring…" else "Backup verified") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Text("Trial restore passed. Your data is unchanged. Tap Done to finish without restoring.")
                    Text("Restore adds missing records only. Existing and recently deleted records stay as they are.")
                    verified.counts.filterNot { it in optional }.forEach { row ->
                        Text(toolDisplayName(row.tool) + " · " + row.total + " checked, " + row.added +
                            " to add, " + (row.total - row.added) + " skipped" +
                            if (row.images > 0) " (includes " + row.images + " images)" else "")
                    }
                    if (verified.counts.any { it.tool == BackupToolKeys.FOCUS && it.added > 0 }) {
                        Text("Restored Focus limits and blocks can restrict app access.")
                    }
                    if (optional.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Checkbox(checked = includeSettings,
                                onCheckedChange = { includeSettings = it }, enabled = !applying)
                            Text("Replace local settings for " + optional.joinToString { toolDisplayName(it.tool) })
                        }
                    }
                    if (added > 0 || includeSettings) Text("Restore requires confirmation and restarts DayKit.")
                }
            },
            confirmButton = {
                if (added > 0 || includeSettings) TextButton(enabled = !applying, onClick = {
                    val settings = includeSettings
                    authorize("Restore $added missing records" + if (settings) " and replace selected settings" else "") {
                        if (preview === verified && !applying) {
                            applying = true
                            scope.launch {
                                try {
                                    val refreshed = container.restoreCoordinator.restore(verified, settings)
                                    if (refreshed) restartApp()
                                    else showSnackbar("Data restored. Restart DayKit and check reminders and settings.")
                                } catch (error: Exception) {
                                    if (error is kotlinx.coroutines.CancellationException) throw error
                                    showSnackbar(when (error) {
                                        is com.daykit.core.backup.RestoreChanged -> "Local data changed. Verify again to review the new counts."
                                        is com.daykit.core.backup.BackupSizeException, is SensitiveDataLockedException -> restoreErrorMessage(error)
                                        else -> "Restore interrupted. Reopen DayKit and verify again."
                                    })
                                } finally {
                                    applying = false
                                    preview = null
                                }
                            }
                        }
                    }
                }) { Text(if (includeSettings) "Apply restore" else "Restore missing") }
            },
            dismissButton = { TextButton(enabled = !applying, onClick = { preview = null }) { Text("Done") } },
        )
    }
}

private val PaddingValuesZero = androidx.compose.foundation.layout.PaddingValues(0.dp)

/** Human label for a contributor's toolKey, for restore messages. */
private fun toolDisplayName(toolKey: String): String = when (toolKey) {
    BackupToolKeys.KEY_STORE -> "Key Store"
    BackupToolKeys.NOTES -> "Secure Notes"
    BackupToolKeys.EXPENSES -> "Expenses"
    BackupToolKeys.HABITS -> "Habits"
    BackupToolKeys.VAULT -> "File Vault"
    BackupToolKeys.FOCUS -> "Focus"
    BackupToolKeys.DAYFLOW -> "Dayflow"
    BackupToolKeys.REMINDERS -> "Reminders"
    BackupToolKeys.APP_LOCK -> "App Lock selections"
    BackupToolKeys.EVENT_LIGHT -> "Event Light"
    BackupToolKeys.APP_PREFERENCES -> "App preferences"
    else -> toolKey
}

private fun restoreErrorMessage(error: Throwable): String = when (error) {
    is com.daykit.core.backup.BackupSizeException -> error.message.orEmpty()
    is DayKitBackupService.NewerBackupException -> error.message ?: "Update the app to restore this backup."
    is SensitiveDataLockedException -> "DayKit locked before restore finished. Unlock and try again."
    is javax.crypto.AEADBadTagException -> "Incorrect password"
    is java.net.UnknownHostException,
    is java.net.SocketTimeoutException,
    is java.io.InterruptedIOException,
    -> "No internet connection"
    is java.io.IOException -> "Could not read backup file or reach Google Drive"
    is org.json.JSONException -> "This file is not a valid DayKit backup"
    is com.daykit.core.backup.RestoreIncompatible -> "Unsupported backup section. Update DayKit and try again."
    else -> "Verification failed. Check the password and backup file."
}

/**
 * Reason text for a failed Drive call. A Drive failure's [Throwable.message] embeds
 * the raw Google API response body, which does not belong in a snackbar the user may
 * screenshot for support, so it is mapped to something meaningful instead.
 */
private fun driveErrorReason(error: Throwable): String = when (error) {
    is com.daykit.core.backup.DriveRequestException -> error.message.orEmpty()
    is com.daykit.core.backup.BackupSizeException -> error.message.orEmpty()
    is java.net.UnknownHostException,
    is java.net.SocketTimeoutException,
    is java.io.InterruptedIOException,
    -> "no internet connection"
    is java.io.IOException -> "could not reach Google Drive"
    else -> "please try again"
}

private data class BackupOption(
    val title: String,
    val icon: ImageVector,
    val accent: Color,
    val checked: Boolean,
    val settingKey: String,
)

@Composable
private fun BackupContentOptions(
    options: List<BackupOption>,
    onChange: (settingKey: String, enabled: Boolean) -> Unit,
) {
    AppCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValuesZero) {
        options.forEachIndexed { index, option ->
            AppListRow(
                headline = option.title,
                leadingIcon = option.icon,
                leadingAccent = option.accent,
                trailing = { AppSwitch(checked = option.checked, onCheckedChange = { onChange(option.settingKey, it) }) },
            )
            if (option.settingKey == SecureSettingRepository.KEY_BACKUP_INCLUDE_VAULT && option.checked) {
                Text(
                    "Vault files are encrypted with your backup. Up to 4 MiB of vault files in total; larger collections must be exported separately.",
                    color = MaterialTheme.extendedColors.warning,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(
                        start = Spacing.lg,
                        end = Spacing.lg,
                        bottom = Spacing.md,
                    ),
                )
            }
            if (index < options.lastIndex) RowDivider()
        }
    }
}

/**
 * Easy 3-step guided setup for Automatic Google Drive backups:
 * 1) Set backup password  2) Connect & authorize Google Drive  3) Pick Daily/Weekly & run first backup.
 */
@Composable
private fun AutoBackupSetupCard(
    state: BackupSetupState,
    accountEmail: String?,
    selectedSchedule: DriveBackupSchedule,
    busy: Boolean,
    onSelectSchedule: (DriveBackupSchedule) -> Unit,
    onStepPassword: () -> Unit,
    onStepConnectDrive: () -> Unit,
    onPrimaryAction: () -> Unit,
    onOpenGuide: () -> Unit,
) {
    val accents = MaterialTheme.extendedColors.accents
    val primaryLabel = when (state.nextStep) {
        AutoBackupNextStep.SetPassword -> "Step 1: Set backup password"
        AutoBackupNextStep.ConnectDrive -> "Step 2: Connect Google Drive"
        AutoBackupNextStep.ReconnectDrive -> "Reconnect Google Drive"
        AutoBackupNextStep.EnableAndBackup -> if (busy) "Backing up…" else "Back up now & activate"
        AutoBackupNextStep.Ready -> "Automatic backup active"
    }

    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.xs),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AccentIconTile(icon = Icons.Rounded.CloudUpload, accent = accents.blue)
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Easy automatic backup setup",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "${state.completedStepCount} of 3 steps done",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.extendedColors.textMuted,
                )
            }
            AppTextButton(text = "Guide", onClick = onOpenGuide)
        }

        Spacer(Modifier.height(Spacing.md))

        SetupStepRow(
            stepNumber = 1,
            title = "Set a backup password",
            subtitle = if (state.passwordReady) {
                "Password set — encrypts your backup on-device"
            } else {
                "Protects your backup before it leaves your phone"
            },
            done = state.passwordReady,
            onClick = onStepPassword,
        )
        Spacer(Modifier.height(Spacing.sm))
        SetupStepRow(
            stepNumber = 2,
            title = "Connect Google Drive",
            subtitle = when {
                state.driveAuthorized -> accountEmail ?: "Google Drive connected"
                state.needsReconnect -> "Authorization expired — tap to reconnect"
                !accountEmail.isNullOrBlank() -> "$accountEmail · tap to grant Drive folder access"
                else -> "Pick a secure Google account (2FA recommended)"
            },
            done = state.driveAuthorized,
            onClick = onStepConnectDrive,
        )
        Spacer(Modifier.height(Spacing.sm))
        SetupStepRow(
            stepNumber = 3,
            title = "Choose schedule & run first backup",
            subtitle = "Runs automatically when you unlock DayKit",
            done = state.scheduleAutomatic && state.hasCompletedBackup,
            onClick = null,
        )

        Spacer(Modifier.height(Spacing.sm))
        Row(
            modifier = Modifier.padding(start = 34.dp),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            FilterChipButton(
                text = "Daily",
                selected = selectedSchedule == DriveBackupSchedule.Daily,
                onClick = { onSelectSchedule(DriveBackupSchedule.Daily) },
            )
            FilterChipButton(
                text = "Weekly",
                selected = selectedSchedule == DriveBackupSchedule.Weekly,
                onClick = { onSelectSchedule(DriveBackupSchedule.Weekly) },
            )
        }

        Spacer(Modifier.height(Spacing.md))
        PrimaryButton(
            text = primaryLabel,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
            onClick = onPrimaryAction,
        )
    }
}

@Composable
private fun SetupStepRow(
    stepNumber: Int,
    title: String,
    subtitle: String,
    done: Boolean,
    onClick: (() -> Unit)?,
) {
    val ext = MaterialTheme.extendedColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.Top,
    ) {
        if (done) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = "Done",
                tint = ext.success,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(22.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stepNumber.toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        Spacer(Modifier.width(Spacing.sm))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = ext.textMuted,
            )
        }
        if (onClick != null && !done) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = ext.textMuted,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun AutoBackupActiveCard(
    scheduleLabel: String,
    onOpenGuide: () -> Unit,
) {
    val ext = MaterialTheme.extendedColors
    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.xs),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AccentIconTile(icon = Icons.Rounded.CloudDone, accent = ext.accents.green)
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Automatic backup is active",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "$scheduleLabel when you unlock DayKit · Keeps latest 3 encrypted copies",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textMuted,
                )
            }
            AppTextButton(text = "Guide", onClick = onOpenGuide)
        }
    }
}

@Composable
private fun AutomaticBackupGuideSheet(
    isAutoBackupActive: Boolean,
    onStartSetup: () -> Unit,
    onClose: () -> Unit,
) {
    val accents = MaterialTheme.extendedColors.accents
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AccentIconTile(icon = Icons.Rounded.CloudUpload, accent = accents.blue, size = 40.dp, iconSize = 22.dp)
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Automatic Backup Guide",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "How encrypted Drive backups work",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.extendedColors.textMuted,
                )
            }
        }

        GuideItem(
            icon = Icons.Rounded.Schedule,
            accent = accents.indigo,
            title = "Why it runs when you unlock DayKit",
            body = "Your Key Store and Secure Notes stay mathematically locked whenever DayKit is closed. " +
                "So DayKit checks your Daily or Weekly schedule automatically each time you unlock the app, " +
                "encrypts everything on-device, and uploads silently — never in the background without your key.",
        )
        GuideItem(
            icon = Icons.Rounded.Shield,
            accent = accents.green,
            title = "Encrypted before reaching Google Drive",
            body = "Backups are locked with Argon2id + AES-256-GCM using your separate Backup Password before upload. " +
                "DayKit only accesses its own \"DayKit Backups\" folder and automatically keeps your 3 newest copies.",
        )
        GuideItem(
            icon = Icons.Rounded.Restore,
            accent = accents.teal,
            title = "Restoring on a new device",
            body = "Install DayKit, create a master PIN/password, open Backup & Restore, pick the same Google account, " +
                "tap \"Show all\", choose Verify & restore and enter your backup password. Review the counts and confirm Restore missing.",
        )
        GuideItem(
            icon = Icons.Rounded.WarningAmber,
            accent = accents.orange,
            title = "Keep your backup password & Google account safe",
            body = "Use a Google account with 2-Step Verification (2FA), and keep a written copy of your backup password " +
                "somewhere safe. Forgotten backup passwords can never be recovered.",
        )

        if (!isAutoBackupActive) {
            PrimaryButton(
                text = "Continue setup",
                modifier = Modifier.fillMaxWidth(),
                onClick = onStartSetup,
            )
            SecondaryButton(
                text = "Close",
                modifier = Modifier.fillMaxWidth(),
                onClick = onClose,
            )
        } else {
            PrimaryButton(
                text = "Got it",
                modifier = Modifier.fillMaxWidth(),
                onClick = onClose,
            )
        }
    }
}

@Composable
private fun GuideItem(
    icon: ImageVector,
    accent: Color,
    title: String,
    body: String,
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        AccentIconTile(icon = icon, accent = accent, size = 30.dp, iconSize = 17.dp)
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.extendedColors.textMuted,
            )
        }
    }
}

@Composable
private fun BackupStatusCard(
    lastBackup: String,
    size: String,
    account: String,
    schedule: String,
    lastError: String?,
    backingUp: Boolean,
    onBackupNow: () -> Unit,
    onShowAll: () -> Unit,
) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            "Google Drive backup",
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(Spacing.md))
        StatusLine("Last backup", lastBackup)
        Spacer(Modifier.height(Spacing.xs))
        StatusLine("Size", size)
        Spacer(Modifier.height(Spacing.xs))
        StatusLine("Account", account)
        Spacer(Modifier.height(Spacing.xs))
        StatusLine("Schedule", schedule)
        if (lastError != null) {
            // A backup that quietly stopped working looks identical to one that is
            // working, so the last failure is always shown until a backup succeeds
            // (every success path deletes this key).
            Spacer(Modifier.height(Spacing.md))
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.extendedColors.danger,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(Spacing.sm))
                Column {
                    Text(
                        "Last backup attempt failed",
                        color = MaterialTheme.extendedColors.danger,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        lastError,
                        color = MaterialTheme.extendedColors.textMuted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        Spacer(Modifier.height(Spacing.md))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            PrimaryButton(
                text = if (backingUp) "Backing up..." else "Back up now",
                modifier = Modifier.weight(1f),
                enabled = !backingUp,
                leadingIcon = {
                    Icon(Icons.Rounded.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                onClick = onBackupNow,
            )
            SecondaryButton(
                text = "Show all",
                modifier = Modifier.weight(1f),
                enabled = !backingUp,
                onClick = onShowAll,
            )
        }
    }
}

@Composable
private fun StatusLine(
    label: String,
    value: String,
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            color = MaterialTheme.extendedColors.textMuted,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        Text(
            value,
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun ManualBackupCard(
    busy: Boolean,
    onBackup: () -> Unit,
    onRestore: () -> Unit,
) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            "Manual backup",
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            "Save or restore an encrypted local file.",
            color = MaterialTheme.extendedColors.textMuted,
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(Spacing.md))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            SecondaryButton(
                text = if (busy) "Working..." else "Backup",
                modifier = Modifier.weight(1f),
                enabled = !busy,
                leadingIcon = {
                    Icon(Icons.Rounded.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
                },
                onClick = onBackup,
            )
            SecondaryButton(
                text = "Verify & restore",
                modifier = Modifier.weight(1f),
                enabled = !busy,
                onClick = onRestore,
            )
        }
    }
}

@Composable
private fun WarningCallout() {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.Top) {
            Icon(
                Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.extendedColors.warning,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(Spacing.sm))
            Text(
                "All backups are fully encrypted. If you forget your backup password, there is no way to restore your data - keep it safe.",
                color = MaterialTheme.extendedColors.textMuted,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun LoadingPanel() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(96.dp),
        contentAlignment = Alignment.Center,
    ) {
        LoadingIndicator()
    }
}

@Composable
private fun PasswordSheet(
    passwordSet: Boolean,
    mode: String,
    oldPassword: String,
    password: String,
    confirmPassword: String,
    error: String?,
    showRemoveWarning: Boolean,
    onModeChange: (String) -> Unit,
    onOldPasswordChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onConfirmPasswordChange: (String) -> Unit,
    onRemoveClick: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    onConfirmRemove: () -> Unit,
) {
    val mismatch = confirmPassword.isNotEmpty() && password != confirmPassword
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            "Backup password",
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleLarge,
        )
        if (!passwordSet || mode == "set" || mode == "change") {
            Text("Use at least 15 characters. Store a separate copy safely. Older backups still require their original password.")
            SecondaryButton(text = "Generate 24 characters", onClick = {
                onPasswordChange(com.daykit.feature.keystore.data.PasswordGenerator.generate(
                    com.daykit.feature.keystore.data.PasswordGeneratorOptions(length = 24)))
                onConfirmPasswordChange("")
            })
            if (password.isNotEmpty()) CredentialRepository.passwordError(password)?.let { Text(it) }
        }
        if (!passwordSet || mode == "set") {
            BackupPasswordField(password, onPasswordChange, "Password", isError = mismatch || error != null)
            BackupPasswordField(confirmPassword, onConfirmPasswordChange, "Confirm password", isError = mismatch)
            if (mismatch) Text(
                "Passwords do not match",
                color = MaterialTheme.extendedColors.danger,
                style = MaterialTheme.typography.bodySmall,
            )
            error?.let {
                Text(it, color = MaterialTheme.extendedColors.danger, style = MaterialTheme.typography.bodySmall)
            }
            PrimaryButton(
                text = "Set password",
                modifier = Modifier.fillMaxWidth(),
                enabled = CredentialRepository.passwordError(password) == null && password == confirmPassword,
                onClick = onSave,
            )
        } else if (mode == "change") {
            BackupPasswordField(oldPassword, onOldPasswordChange, "Old password", isError = error != null)
            BackupPasswordField(password, onPasswordChange, "New password", isError = mismatch)
            BackupPasswordField(confirmPassword, onConfirmPasswordChange, "Confirm new password", isError = mismatch)
            if (mismatch) Text(
                "Passwords do not match",
                color = MaterialTheme.extendedColors.danger,
                style = MaterialTheme.typography.bodySmall,
            )
            error?.let {
                Text(it, color = MaterialTheme.extendedColors.danger, style = MaterialTheme.typography.bodySmall)
            }
            PrimaryButton(
                text = "Save password",
                modifier = Modifier.fillMaxWidth(),
                enabled = CredentialRepository.passwordError(password) == null && password == confirmPassword,
                onClick = onSave,
            )
        } else {
            PrimaryButton(text = "Change password", modifier = Modifier.fillMaxWidth()) { onModeChange("change") }
            SecondaryButton(text = "Remove password", modifier = Modifier.fillMaxWidth(), onClick = onRemoveClick)
            SecondaryButton(text = "Cancel", modifier = Modifier.fillMaxWidth(), onClick = onCancel)
        }
        if (showRemoveWarning) {
            Text(
                "Removing the password disables all backups. Existing encrypted backups still require the old password.",
                color = MaterialTheme.extendedColors.warning,
                style = MaterialTheme.typography.bodySmall,
            )
            PrimaryButton(text = "Confirm remove password", modifier = Modifier.fillMaxWidth(), onClick = onConfirmRemove)
        }
    }
}

@Composable
private fun BackupListSheet(
    backups: List<DriveBackupFile>,
    loading: Boolean,
    onRestore: (DriveBackupFile) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            "Recent backups",
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleLarge,
        )
        if (loading) {
            LoadingPanel()
        } else if (backups.isEmpty()) {
            Text("No backups found", color = MaterialTheme.extendedColors.textMuted)
        } else {
            backups.forEach { backup ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            backup.createdAtDisplay,
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            backup.sizeBytes.displaySize(),
                            color = MaterialTheme.extendedColors.textMuted,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    AppTextButton(text = "Verify & restore", onClick = { onRestore(backup) })
                }
                RowDivider(startIndent = 0.dp)
            }
        }
    }
}

@Composable
private fun ExistingBackupPrompt(
    backup: DriveBackupFile?,
    onRestore: () -> Unit,
    onCreateBackup: () -> Unit,
    onLater: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            "Previous backup found",
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            "A Google Drive backup already exists. Restore it first if this is a fresh install, so you do not replace your old data with a new empty backup.",
            color = MaterialTheme.extendedColors.textMuted,
            style = MaterialTheme.typography.bodyMedium,
        )
        backup?.let {
            Text(
                "${it.createdAtDisplay} - ${it.sizeBytes.displaySize()}",
                color = MaterialTheme.extendedColors.textMuted,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        PrimaryButton(text = "Verify first", modifier = Modifier.fillMaxWidth(), enabled = backup != null, onClick = onRestore)
        SecondaryButton(text = "Create new backup", modifier = Modifier.fillMaxWidth(), onClick = onCreateBackup)
        SecondaryButton(text = "Later", modifier = Modifier.fillMaxWidth(), onClick = onLater)
    }
}

@Composable
private fun RestorePasswordSheet(
    backup: DriveBackupFile?,
    password: String,
    error: String?,
    restoring: Boolean,
    onPasswordChange: (String) -> Unit,
    onRestore: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            "Verify backup",
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            backup?.createdAtDisplay.orEmpty(),
            color = MaterialTheme.extendedColors.textMuted,
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            "Test the backup in temporary storage. You can review the results before choosing whether to restore.",
            color = MaterialTheme.extendedColors.warning,
            style = MaterialTheme.typography.bodySmall,
        )
        BackupPasswordField(password, onPasswordChange, "Backup password", isError = error != null)
        error?.let {
            Text(it, color = MaterialTheme.extendedColors.danger, style = MaterialTheme.typography.bodySmall)
        }
        PrimaryButton(
            text = if (restoring) "Verifying…" else "Verify backup",
            modifier = Modifier.fillMaxWidth(),
            enabled = !restoring && password.length >= 8,
            onClick = onRestore,
        )
    }
}

@Composable
private fun LocalRestorePasswordSheet(
    password: String,
    error: String?,
    restoring: Boolean,
    onPasswordChange: (String) -> Unit,
    onRestore: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(
            "Verify local backup",
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            "Enter the password used for this backup file.",
            color = MaterialTheme.extendedColors.textMuted,
            style = MaterialTheme.typography.bodyMedium,
        )
        Text(
            "Test the backup in temporary storage. You can review the results before choosing whether to restore.",
            color = MaterialTheme.extendedColors.warning,
            style = MaterialTheme.typography.bodySmall,
        )
        BackupPasswordField(password, onPasswordChange, "Backup password", isError = error != null)
        error?.let {
            Text(it, color = MaterialTheme.extendedColors.danger, style = MaterialTheme.typography.bodySmall)
        }
        PrimaryButton(
            text = if (restoring) "Verifying…" else "Verify backup",
            modifier = Modifier.fillMaxWidth(),
            enabled = !restoring && password.length >= 8,
            onClick = onRestore,
        )
    }
}

@Composable
private fun ScheduleSheet(
    selected: DriveBackupSchedule,
    onSelect: (DriveBackupSchedule) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(
            "Automatic backups",
            color = MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.titleLarge,
        )
        Text(
            "DayKit checks when you open the app and backs up if this much time has " +
                "passed. Backups can't run in the background, because your Key Store " +
                "and Secure Notes can only be read after you enter your PIN.",
            color = MaterialTheme.extendedColors.textMuted,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(bottom = Spacing.xs),
        )
        listOf(
            DriveBackupSchedule.Daily,
            DriveBackupSchedule.Weekly,
            DriveBackupSchedule.Manual,
            DriveBackupSchedule.Off,
        ).forEach { schedule ->
            RadioRow(schedule.shortLabel(), selected == schedule) { onSelect(schedule) }
        }
    }
}

@Composable
private fun RadioRow(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppRadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(Spacing.sm))
        Text(text, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun BackupPasswordField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isError: Boolean = false,
) {
    HideOverlayWindows()
    var visible by remember { mutableStateOf(false) }
    AppTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = label,
        singleLine = true,
        isError = isError,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }, modifier = Modifier.size(MinTouchTarget)) {
                Icon(
                    if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (visible) "Hide" else "Show",
                    tint = MaterialTheme.extendedColors.textMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
        },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
    )
}

private fun DriveBackupSchedule.shortLabel(): String = when (this) {
    DriveBackupSchedule.Daily -> "Daily"
    DriveBackupSchedule.Weekly -> "Weekly"
    DriveBackupSchedule.Manual -> "Only when I tap 'Back up now'"
    DriveBackupSchedule.Off -> "Off"
}

/**
 * The settings row and status card say when a backup happens, not just how often.
 * "Daily" on its own reads as "while you sleep", which is not what this does — the
 * backup needs the PIN-derived key, so it runs when the app is opened and unlocked.
 */
private fun DriveBackupSchedule.rowSubtitle(): String = when (this) {
    DriveBackupSchedule.Daily -> "Daily, when you open the app"
    DriveBackupSchedule.Weekly -> "Weekly, when you open the app"
    DriveBackupSchedule.Manual -> "Only when I tap 'Back up now'"
    DriveBackupSchedule.Off -> "Off"
}

private fun Long?.displaySize(): String {
    val bytes = this ?: return "-"
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return "${kb.formatOne()} KB"
    val mb = kb / 1024.0
    if (mb < 1024.0) return "${mb.formatOne()} MB"
    return "${(mb / 1024.0).formatOne()} GB"
}

private fun Double.formatOne(): String {
    val rounded = kotlin.math.round(this * 10.0) / 10.0
    return if (rounded % 1.0 == 0.0) rounded.toInt().toString() else rounded.toString()
}
