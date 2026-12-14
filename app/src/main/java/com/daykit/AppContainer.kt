package com.daykit

import android.content.Context
import com.daykit.core.backup.BackupToolKeys
import com.daykit.core.backup.RestoreJournal
import com.daykit.core.backup.RestoreCoordinator
import android.net.Uri
import androidx.core.content.edit
import androidx.work.WorkManager
import com.daykit.core.data.AppPreferences
import com.daykit.core.designsystem.background.CustomWallpaper
import com.daykit.feature.habit.reminder.HabitReminderScheduler
import com.daykit.navigation.QuickActionRequest
import kotlinx.coroutines.flow.MutableStateFlow
import com.daykit.core.backup.BackupCrypto
import com.daykit.core.backup.BackupPasswordStore
import com.daykit.core.backup.DriveBackupRunner
import com.daykit.core.backup.DayKitBackupService
import com.daykit.core.backup.GoogleDriveBackupClient
import com.daykit.core.data.DatabasePassphraseProvider
import com.daykit.core.data.DayKitDatabase
import com.daykit.core.data.SecureSettingRepository
import com.daykit.core.data.SettingFlagCache
import com.daykit.core.security.AndroidKeyStoreCrypto
import com.daykit.core.security.BiometricUnlockManager
import com.daykit.core.security.CredentialRepository
import com.daykit.core.security.KeyUnavailableException
import com.daykit.core.security.PasswordHasher
import com.daykit.core.security.PinHardwareBinding
import com.daykit.core.security.SensitiveKeyManager
import com.daykit.core.security.SensitiveValueCipher
import com.daykit.core.security.SessionValueCipher
import com.daykit.feature.applock.data.AppLockRepository
import com.daykit.feature.focus.data.FocusAppLimitCache
import com.daykit.feature.focus.data.FocusAppLimitRepository
import com.daykit.feature.focus.data.FocusBackupContributor
import com.daykit.feature.focus.data.FocusBlockStore
import com.daykit.feature.focus.data.FocusGroupRepository
import com.daykit.feature.focus.data.FocusModeStore
import com.daykit.feature.focus.data.FocusRepository
import com.daykit.feature.focus.data.FocusScheduleCache
import com.daykit.feature.focus.data.FocusScheduleRepository
import com.daykit.feature.focus.service.FocusScheduleScheduler
import com.daykit.feature.applock.data.LockedPackageCache
import com.daykit.feature.applock.domain.InstalledAppProvider
import com.daykit.feature.expense.data.ExpenseBackupContributor
import com.daykit.feature.filelocker.data.VaultBackupContributor
import com.daykit.feature.expense.data.ExpenseRepository
import com.daykit.feature.filelocker.data.VaultFileRepository
import com.daykit.feature.filelocker.data.VaultStreamingCrypto
import com.daykit.feature.habit.data.HabitBackupContributor
import com.daykit.feature.habit.data.HabitRepository
import com.daykit.feature.keystore.data.KeyStoreBackupContributor
import com.daykit.feature.keystore.data.KeyStoreRepository
import com.daykit.feature.keystore.notification.KeyExpiryReminders
import com.daykit.feature.notes.data.SecureNoteBackupContributor
import com.daykit.feature.notes.data.SecureNoteRepository
import com.daykit.feature.reminder.data.ReminderRepository
import com.daykit.feature.dayflow.data.DayflowRepository
import com.daykit.feature.dayflow.data.DayflowBackupContributor
import com.daykit.feature.notifications.data.NotificationRepository
import java.io.File

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    // Media URIs shared into the app ("share to DayKit" from Gallery), waiting
    // to be imported into the file vault once the user has unlocked.
    val pendingVaultShares = MutableStateFlow<List<Uri>>(emptyList())
    val pendingQuickAction = MutableStateFlow<QuickActionRequest?>(null)
    val keyStoreCrypto = AndroidKeyStoreCrypto()
    val sensitiveValueCipher = SensitiveValueCipher(keyStoreCrypto)
    // Ties PIN derivations to this device so they can't be brute-forced elsewhere.
    private val pinHardwareBinding = PinHardwareBinding()
    val envelopes = com.daykit.core.security.CredentialEnvelopeStore(appContext)
    val credentialRepository = CredentialRepository(appContext, PasswordHasher(), pinHardwareBinding, envelope = envelopes)

    // Master key for the sensitive tools (vault, key store, secure notes). Its
    // primary wrapping key is PIN-derived; biometric unlock is an optional second
    // wrapper. The MSK is only in memory while unlocked.
    val sensitiveKeyManager = SensitiveKeyManager(appContext, PasswordHasher(), pinHardwareBinding, envelope = envelopes)
    val biometricUnlockManager = BiometricUnlockManager(appContext)
    val sessionValueCipher = SessionValueCipher(sensitiveKeyManager)
    val lockedPackageCache = LockedPackageCache(appContext)
    val focusBlockStore = FocusBlockStore(appContext)
    val focusModeStore = FocusModeStore(appContext)
    val focusScheduleCache = FocusScheduleCache(appContext)
    val focusAppLimitCache = FocusAppLimitCache(appContext)
    val settingFlagCache = SettingFlagCache(appContext)

    /**
     * Set when the encrypted database could not be opened at all — the Keystore key
     * that wraps the SQLCipher passphrase is gone, so no stored data is readable.
     *
     * The UI observes this to show a recovery screen instead of crash-looping: a
     * bare throw out of the [database] lazy re-throws on every access, which turns
     * one Keystore failure into an app that can never launch again.
     */
    val storageFailure = MutableStateFlow<KeyUnavailableException?>(null)

    val database: DayKitDatabase by lazy {
        val passphraseProvider = DatabasePassphraseProvider(appContext, keyStoreCrypto)
        try {
            DayKitDatabase.create(appContext, passphraseProvider).also { db ->
                val journal = RestoreJournal(appContext, sensitiveValueCipher)
                if (journal.pending()) {
                    // Keep the database accessible even if storage is temporarily full.
                    // The coordinator retries pending cleanup before any further restore.
                    runCatching {
                        kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) { journal.recover(db) }
                        appLockRepository.reloadSelections()
                    }.onFailure { android.util.Log.w("DayKit", "Restore recovery pending") }
                }
                java.io.File(appContext.cacheDir, "restore-trial").deleteRecursively()
            }
        } catch (e: KeyUnavailableException) {
            storageFailure.value = e
            throw e
        }
    }

    /**
     * Destroys all local data and the keys protecting it, so a device whose Keystore
     * entry was lost can be used again. Irreversible — only call from an explicit,
     * user-confirmed reset.
     */
    fun resetAllLocalData() {
        runCatching { WorkManager.getInstance(appContext).cancelAllWork() }
        runCatching { if (database.isOpen) database.close() }
        RestoreJournal(appContext, sensitiveValueCipher).discard()
        appContext.deleteDatabase("daykit_secure.db")
        runCatching { DatabasePassphraseProvider(appContext, keyStoreCrypto).clear() }
        runCatching { keyStoreCrypto.deleteKey() }
        runCatching { sensitiveKeyManager.clearAll() }
        runCatching { biometricUnlockManager.clear() }
        runCatching { credentialRepository.clear() }
        runCatching { pinHardwareBinding.clear() }
        envelopes.clear()
        runCatching { lockedPackageCache.clear() }
        runCatching { focusBlockStore.clear() }
        runCatching { focusModeStore.clear() }
        runCatching { focusScheduleCache.clear() }
        runCatching { focusAppLimitCache.clear() }
        runCatching { settingFlagCache.clear() }
        runCatching { AppPreferences.clearAll() }
        runCatching { appContext.getSharedPreferences("focus_short_video", Context.MODE_PRIVATE).edit(commit = true) { clear() } }
        runCatching { appContext.getSharedPreferences("event_light_prefs", Context.MODE_PRIVATE).edit(commit = true) { clear() } }
        runCatching { appContext.getSharedPreferences("sensitive-clipboard-clear", Context.MODE_PRIVATE).edit(commit = true) { clear() } }
        runCatching { com.daykit.feature.weather.WeatherPrefs.clearAll(appContext) }
        runCatching { com.daykit.feature.dailywidgets.DeviceStepCounter.clearAll(appContext) }
        runCatching { com.daykit.feature.dailywidgets.DailyWidgetDataProvider.clearCache() }
        runCatching { CustomWallpaper.delete(appContext) }
        runCatching { com.daykit.feature.scanner.data.ScanHistoryStore.clearAll(appContext) }
        runCatching { File(appContext.filesDir, "scans").deleteRecursively() }
        runCatching { File(appContext.filesDir, "editor-draft").deleteRecursively() }
        runCatching { File(appContext.filesDir, "vault").deleteRecursively() }
        runCatching { File(appContext.filesDir, "wallpaper").deleteRecursively() }
        runCatching { File(appContext.cacheDir, "editor-share").deleteRecursively() }
        runCatching { File(appContext.cacheDir, "image-share").deleteRecursively() }
        runCatching { File(appContext.cacheDir, "scanner-share").deleteRecursively() }
        runCatching { File(appContext.cacheDir, "restore-trial").deleteRecursively() }
    }

    val secureSettingRepository: SecureSettingRepository by lazy {
        SecureSettingRepository(database.secureSettingDao(), sensitiveValueCipher, settingFlagCache)
    }

    val appLockRepository: AppLockRepository by lazy {
        AppLockRepository(lockedPackageCache)
    }

    val focusRepository: FocusRepository by lazy {
        FocusRepository(focusBlockStore)
    }

    val focusGroupRepository: FocusGroupRepository by lazy {
        FocusGroupRepository(database.focusGroupDao())
    }

    val focusScheduleRepository: FocusScheduleRepository by lazy {
        FocusScheduleRepository(
            dao = database.focusScheduleDao(),
            groupDao = database.focusGroupDao(),
            cache = focusScheduleCache,
        )
    }

    val focusAppLimitRepository: FocusAppLimitRepository by lazy {
        FocusAppLimitRepository(
            dao = database.focusAppLimitDao(),
            cache = focusAppLimitCache,
            context = appContext,
        )
    }

    val keyExpiryReminders = KeyExpiryReminders(appContext)

    val keyStoreRepository: KeyStoreRepository by lazy {
        KeyStoreRepository(
            dao = database.keyStoreEntryDao(),
            cipher = sessionValueCipher,
            onSaved = keyExpiryReminders::onSaved,
            onRemoved = keyExpiryReminders::onRemoved,
            unlockedFlow = sensitiveKeyManager.unlockedFlow,
        )
    }

    val expenseRepository: ExpenseRepository by lazy {
        ExpenseRepository(
            dao = database.expenseDao(),
            isBillDismissed = AppPreferences::isBillOccurrenceDismissed,
            markBillDismissed = AppPreferences::markBillOccurrenceDismissed,
        )
    }

    val secureNoteRepository: SecureNoteRepository by lazy {
        SecureNoteRepository(
            dao = database.secureNoteDao(),
            cipher = sessionValueCipher,
            unlockedFlow = sensitiveKeyManager.unlockedFlow,
        )
    }

    val habitRepository: HabitRepository by lazy {
        HabitRepository(database.habitDao())
    }

    val reminderRepository: ReminderRepository by lazy {
        ReminderRepository(database.reminderDao(), onChanged = { id, reminder ->
            val scheduler = com.daykit.feature.reminder.notification.ReminderScheduler(appContext)
            androidx.core.app.NotificationManagerCompat.from(appContext).cancel(
                com.daykit.feature.reminder.notification.ReminderNotifier.notificationId(id))
            if (reminder == null) scheduler.cancel(id) else scheduler.schedule(reminder)
        })
    }

    val dayflowRepository: DayflowRepository by lazy {
        DayflowRepository(database.dayflowDao())
    }

    val notificationRepository: NotificationRepository by lazy {
        NotificationRepository(database.dayKitNotificationDao())
    }

    val vaultFileRepository: VaultFileRepository by lazy {
        VaultFileRepository(
            context = appContext,
            dao = database.vaultFileDao(),
            streamingCrypto = VaultStreamingCrypto(),
            sessionGeneration = sensitiveKeyManager::unlockGeneration,
            cipher = sessionValueCipher,
            unlockedFlow = sensitiveKeyManager.unlockedFlow,
        )
    }

    val backupService: DayKitBackupService by lazy {
        DayKitBackupService(
            database = database,
            crypto = BackupCrypto(PasswordHasher()),
            contributors = listOf(
                KeyStoreBackupContributor(keyStoreRepository),
                ExpenseBackupContributor(expenseRepository),
                SecureNoteBackupContributor(secureNoteRepository),
                HabitBackupContributor(habitRepository),
                DayflowBackupContributor(dayflowRepository),
                VaultBackupContributor(vaultFileRepository),
                com.daykit.feature.reminder.data.ReminderBackupContributor(reminderRepository),
                com.daykit.feature.applock.data.AppLockBackupContributor(appLockRepository, appContext.packageName) {},
                com.daykit.feature.eventlight.data.EventLightBackupContributor(appContext),
                com.daykit.core.backup.AppPreferencesBackupContributor(appContext, secureSettingRepository),
                FocusBackupContributor(
                    focusBlockStore = focusBlockStore,
                    groupDao = database.focusGroupDao(),
                    scheduleDao = database.focusScheduleDao(),
                    appLimitDao = database.focusAppLimitDao(),
                    appLimitCache = focusAppLimitCache,
                ),
            ),
        )
    }

    internal val restoreCoordinator by lazy {
        RestoreCoordinator(appContext, database, backupService, sessionValueCipher, sensitiveValueCipher,
            generation = {
                if (!sensitiveKeyManager.isUnlocked()) throw com.daykit.core.security.SensitiveDataLockedException()
                sensitiveKeyManager.unlockGeneration()
            },
            afterCommit = { tool ->
                when (tool) {
                    BackupToolKeys.KEY_STORE -> keyStoreRepository.liveEntriesOrNull()?.let(keyExpiryReminders::sync)
                    BackupToolKeys.HABITS -> habitRepository.exportRecords().habits.forEach(HabitReminderScheduler(appContext)::schedule)
                    BackupToolKeys.DAYFLOW -> com.daykit.feature.widget.updateDayflowWidgets(appContext)
                    BackupToolKeys.REMINDERS -> reminderRepository.restoreAlarms { reminder ->
                        com.daykit.feature.reminder.notification.ReminderNotifier.show(
                            appContext, reminder.reminderId, reminder.title, reminder.scheduledAtMillis, alert = false)
                    }
                    BackupToolKeys.APP_LOCK -> {
                        appLockRepository.reloadSelections()
                        if (credentialRepository.hasCredential() &&
                            com.daykit.core.permissions.AppLockPermissionChecker.hasUsageAccess(appContext)) {
                            com.daykit.feature.applock.service.AppMonitorService.start(appContext)
                        }
                    }
                    BackupToolKeys.FOCUS -> FocusScheduleScheduler(appContext).arm(focusScheduleRepository.reproject())
                }
            },
        )
    }

    val backupPasswordStore: BackupPasswordStore by lazy {
        BackupPasswordStore(database.secureSettingDao(), sessionValueCipher, secureSettingRepository)
    }

    val googleDriveBackupClient: GoogleDriveBackupClient by lazy {
        GoogleDriveBackupClient()
    }

    /**
     * The automatic Drive backup. Runs on unlock, in the foreground, where the
     * PIN-derived MSK exists — the only place Key Store and Secure Notes can
     * actually be exported. There is deliberately no background worker.
     *
     * It carries its own process-lifetime scope so an in-flight upload is not
     * cancelled when the unlock gate recomposes or the activity goes away.
     */
    val driveBackupRunner: DriveBackupRunner by lazy {
        DriveBackupRunner(
            context = appContext,
            settings = secureSettingRepository,
            backupPasswordStore = backupPasswordStore,
            backupService = backupService,
            sensitiveKeyManager = sensitiveKeyManager,
            driveClient = googleDriveBackupClient,
        )
    }

    val installedAppProvider = InstalledAppProvider(appContext)
}
