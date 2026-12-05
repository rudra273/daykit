# DayKit — Production Release Security & Bug Audit (`v1.2.0` / `versionCode 13`)

Comprehensive pre-production security, data-integrity, Play Store compliance, and functional bug report.

---

## P0 — Critical Data Loss & Play Store Release Blockers

### 1. Silent Empty Backup Overwrite on Google Drive When Vault Locks Mid-Export
- **Files:**
  - `app/src/main/java/com/daykit/feature/keystore/data/KeyStoreRepository.kt` (lines 124–137)
  - `app/src/main/java/com/daykit/feature/notes/data/SecureNoteRepository.kt` (lines 145–158)
  - `app/src/main/java/com/daykit/core/backup/DriveBackupRunner.kt` (lines 87–138)
- **Root Cause:**
  - `DriveBackupRunner.runIfDueInternal` checks `sensitiveKeyManager.isUnlocked()` once at line 87, then executes an asynchronous Google Play Services authorization call (`authorize()`, line 128) before invoking `backupService.exportEncrypted(...)` on a process-lifetime scope.
  - If the user backgrounds DayKit or turns off the screen while `authorize()` or `exportEncrypted()` is running, the Master Sensitive Key (MSK) is wiped and `SessionValueCipher.decryptString` throws `SensitiveDataLockedException`.
  - Both `KeyStoreRepository.exportRecords()` and `SecureNoteRepository.exportRecords()` call `dao.getAll().mapNotNull { entity -> entity.toDomainOrNull() }`, where `toDomainOrNull()` uses `runCatching { ... }.getOrNull()`.
  - Instead of propagating `SensitiveDataLockedException` to abort the backup (as `liveEntriesOrNull()` does at `KeyStoreRepository.kt:85–89`), `toDomainOrNull()` swallows the exception and returns `null`.
- **Impact:**
  - `exportEncrypted()` succeeds with `0` Key Store entries and `0` Secure Notes, uploads the empty backup to Google Drive, updates `KEY_DRIVE_LAST_BACKUP_AT`, and `pruneBackups()` deletes the user's oldest real backup (retaining only 3 backups). After 3 such runs, all valid Drive backups are permanently replaced by empty ones.
- **Fix:**
  - In `KeyStoreRepository.exportRecords()` and `SecureNoteRepository.exportRecords()`, do not swallow `SensitiveDataLockedException` (unwrap via `toDomainResult().getOrThrow()` or rethrow `SensitiveDataLockedException`), and verify `sensitiveKeyManager.isUnlocked()` after `exportEncrypted` completes.

---

### 2. Secure Note Images (`secure_note_images`) Are Never Backed Up
- **Files:**
  - `app/src/main/java/com/daykit/feature/notes/data/SecureNoteRepository.kt` (lines 145–178)
  - `app/src/main/java/com/daykit/feature/notes/data/SecureNoteBackupContributor.kt` (lines 13–49)
- **Root Cause:**
  - Secure Notes supports encrypted image attachments (`SecureNoteImageEntity` in `secure_note_images`).
  - `SecureNoteRepository.exportRecords()` and `SecureNoteBackupContributor` only export/import note text fields (`noteId`, `title`, `content`, `labels`, `version`, `createdAtMillis`, `updatedAtMillis`) and completely omit `secure_note_images`.
- **Impact:**
  - Every image attached to a Secure Note is permanently lost when restoring from a local or Google Drive backup on a new device or after a reset.
- **Fix:**
  - Export and import `secure_note_images` (with size bounds via `BackupLimits`) in `SecureNoteBackupContributor` / `SecureNoteRepository` while remaining backward-compatible with backups that lack the `images` array.

---

### 3. Restoring a Backup Fails to Restore Items Currently in "Recently Deleted"
- **Files:**
  - `app/src/main/java/com/daykit/feature/keystore/data/KeyStoreRepository.kt` (lines 139–158)
  - `app/src/main/java/com/daykit/feature/notes/data/SecureNoteRepository.kt` (lines 160–178)
  - `app/src/main/java/com/daykit/feature/filelocker/data/VaultFileRepository.kt` (lines 226–233)
- **Root Cause:**
  - Soft-deleting a note, key, or vault file stamps `deletedAtMillis` (`dao.setDeletedAt(...)`) without incrementing `updatedAtMillis`.
  - On restore, `dao.getByEntryId` / `dao.getByNoteId` / `dao.getByFileId` returns the row even when `deletedAtMillis != null` (in the trash).
  - In `KeyStoreRepository.importRecords` and `SecureNoteRepository.importRecords`, `if (existing == null || record.updatedAtMillis > existing.updatedAtMillis)` evaluates to `false` because `record.updatedAtMillis == existing.updatedAtMillis`.
  - In `VaultFileRepository.importFromBackup`, `if (dao.getByFileId(record.fileId) != null) return@forEach` skips the file even if the existing row is in the trash.
- **Impact:**
  - If a user deletes an item (moving it to Recently Deleted) and restores a backup expecting it back, the restore reports complete success and restarts the app, but the item stays in Recently Deleted.
- **Fix:**
  - During backup import, treat `existing.deletedAtMillis != null` as restorable (`existing == null || existing.deletedAtMillis != null || record.updatedAtMillis > existing.updatedAtMillis`), clearing `deletedAtMillis = null`. For `VaultFileRepository.importFromBackup`, if the existing row is trashed and its blob still exists, clear `deletedAtMillis = null` (or re-import if the blob is missing).

---

### 4. Undeclared `AccessibilityService` & Permissions — High Play Store Rejection Risk
- **Files:**
  - `app/src/main/AndroidManifest.xml` (lines 6–8, 95–106)
  - `app/src/main/java/com/daykit/feature/settings/ui/PrivacyPolicyScreen.kt`
  - `PLAY_CONSOLE_PERMISSIONS.md`
  - `app/src/main/java/com/daykit/MainActivity.kt` (lines 537–540)
  - `app/src/main/java/com/daykit/feature/onboarding/ui/OnboardingScreens.kt` (lines 311–356)
  - `app/src/main/java/com/daykit/feature/widget/DailyCanvasWidgetProviders.kt` (lines 111–125, 431–442)
- **Issues:**
  1. **`BIND_ACCESSIBILITY_SERVICE` (`ShortVideoBlockerService`) with `canRetrieveWindowContent="true"`:**
     - Google Play's Accessibility API policy strictly requires disclosing AccessibilityService usage in the **Privacy Policy** (`PrivacyPolicyScreen.kt` and the live URL `https://rosmox.com/products/daykit/privacy-policy`) and in the Play Console Accessibility declaration. Neither `PrivacyPolicyScreen.kt` nor `PLAY_CONSOLE_PERMISSIONS.md` mentions AccessibilityService or the Short Video Blocker.
  2. **`ACTIVITY_RECOGNITION` permission:**
     - Declared in `AndroidManifest.xml` line 7 (used by `DeviceStepCounter` / Run & Walk widget), but undocumented in `PrivacyPolicyScreen.kt` and `PLAY_CONSOLE_PERMISSIONS.md`.
  3. **Mandatory Non-Skippable `PermissionGrantScreen` Wall on Startup:**
     - `MainActivity.kt` line 537 gates the entire app behind `!permissions.allGranted -> PermissionGrantScreen(...)`, requiring **both** `PACKAGE_USAGE_STATS` and `SYSTEM_ALERT_WINDOW` before any feature can be accessed.
     - In `PermissionGrantScreen`, tapping `"Continue"` only calls `onRefresh` (a dead button when permissions are not granted) and there is no `"Skip for now"` button.
     - This contradicts `PrivacyPolicyScreen.kt` (*"Users can choose whether to enable Usage Access, Overlay permission"*) and `PLAY_CONSOLE_PERMISSIONS.md` (*"Requested only when the user enables one of these features"*), and locks users out of Key Store, Secure Notes, and File Vault if Android auto-revokes or the user revokes either permission.
  4. **60-Second `setExactAndAllowWhileIdle` Loops in Home-Screen Widgets:**
     - `RadialClockWidgetProvider`, `GlassClockWidgetProvider`, and `StepsChartWidgetProvider` schedule `AlarmManager.setExactAndAllowWhileIdle` every **60 seconds 24/7** (even while the device is in Doze / screen off) to render full bitmaps.
     - This contradicts the `SCHEDULE_EXACT_ALARM` declaration in `PLAY_CONSOLE_PERMISSIONS.md` (*"Alarms are scheduled only for reminders and routines the user creates"*) and triggers excessive Doze wakeups and battery drain.

---

## P1 — High-Severity Security & Enforcement Vulnerabilities

### 5. App-Private File Theft / Unconfirmed File Import via Exported `ACTION_SEND` (`CWE-610`)
- **Files:**
  - `app/src/main/java/com/daykit/MainActivity.kt` (lines 77, 116–127)
  - `app/src/main/java/com/daykit/feature/filelocker/ui/FileLockerScreen.kt` (lines 210–217)
  - `app/src/main/java/com/daykit/feature/filelocker/data/VaultFileRepository.kt` (lines 73–119)
- **Root Cause:**
  - `MainActivity` is `android:exported="true"` and handles `ACTION_SEND` and `ACTION_SEND_MULTIPLE`.
  - `handleShareIntent` accepts arbitrary `Uri`s from `Intent.EXTRA_STREAM` without validating the URI scheme or canonical file path.
  - Once unlocked, `RootScaffold` navigates directly to `FileLockerScreen`, which immediately imports `pendingVaultShares` without user confirmation and without `sensitiveKeyManager.runWhenUnlocked`.
  - A malicious third-party app can send `ACTION_SEND` with a `file://` URI (or symlink) pointing to DayKit's own internal files (e.g., `file:///data/data/com.daykit/shared_prefs/daykit_sensitive_key.xml`, `daykit_credential_store.xml`, `daykit_sqlcipher_passphrase.xml`, or `databases/daykit_secure.db`). `contentResolver.openInputStream(uri)` opens `file://` URIs with DayKit's own UID and imports DayKit's internal secrets into the File Vault, where the user can view/export them.
  - Additionally, `MainActivity.onCreate` calls `handleShareIntent(intent)` even when `savedInstanceState != null`, re-processing the share intent on configuration changes.
- **Fix:**
  - Only accept `content://` URIs in `handleShareIntent`, and only when `savedInstanceState == null` in `onCreate`.
  - In `VaultFileRepository.importFile`, open via `contentResolver.openAssetFileDescriptor` / `ParcelFileDescriptor`, verify via `Os.fstat` / `/proc/self/fd` canonical path that the file does not reside inside `applicationInfo.dataDir` or `deviceProtectedDataDir`.
  - Wrap share consumption in `runWhenUnlocked` and prompt the user before importing (and before calling `deleteOriginal(uri)`).

---

### 6. Focus Daily Limits & Scheduled Routines Fail to Block Apps Used Continuously for > 20 Seconds
- **Files:**
  - `app/src/main/java/com/daykit/feature/applock/service/AppMonitorService.kt` (lines 280–296)
  - `app/src/main/java/com/daykit/feature/applock/service/ForegroundAppDetector.kt` (lines 56–90)
- **Root Cause:**
  1. `ForegroundAppDetector.currentResumedApp()` queries only the last `20_000L` ms (20 seconds) of `UsageEvents`. When a user stays in a single-Activity app (YouTube, Instagram, TikTok, Chrome, Netflix, Reddit) for more than 20 seconds, Android emits no new `ACTIVITY_RESUMED` events, so `currentResumedApp()` returns `null`.
  2. In `AppMonitorService.monitorForegroundApps()`, lines 289–295 immediately `continue` when `foregroundPackage == null` instead of falling back to `lastForegroundPackage` for time-based checks:
     ```kotlin
     if (foregroundPackage == null) {
         val fastPoll = System.currentTimeMillis() < fastPollUntilMillis
         delay(if (fastPoll) FAST_POLL_INTERVAL_MILLIS else IDLE_POLL_INTERVAL_MILLIS)
         continue
     }
     ```
     As a result, lines 338–395 (`focusScheduleCache.activeWindows()`, `isDailyLimitExceeded()`, and `AppLockSessionManager.isAllowed()` 5-minute TTL) **never execute** after the first 20 seconds in an activity.
  3. In `ForegroundAppDetector.currentResumedApp()` (lines 74–81), `ACTIVITY_STOPPED` / `ACTIVITY_PAUSED` checks `if (foregroundApp?.packageName == event.packageName) foregroundApp = null` without checking `foregroundApp?.className == event.className`. During any intra-app activity transition (e.g., `SplashActivity` -> `MainActivity`), `SplashActivity.onStop()` fires *after* `MainActivity.onResume()`, wiping `foregroundApp` to `null`.
- **Fix:**
  - When `detector.currentResumedApp()` returns `null`, fall back to `lastForegroundPackage` (and last class name) so ongoing Daily Limit, Focus Routine, Focus Block, and TTL checks continue running on every poll tick.
  - In `ForegroundAppDetector.currentResumedApp()`, only clear `foregroundApp` on `ACTIVITY_PAUSED` / `ACTIVITY_STOPPED` when both `packageName` and `className` match (or on `MOVE_TO_BACKGROUND`).

---

### 7. Exported Widget Providers Allow Any Third-Party App to Trigger Internal Actions
- **Files:**
  - `app/src/main/AndroidManifest.xml` (lines 193–327)
  - `app/src/main/java/com/daykit/feature/widget/EventLightWidgetProvider.kt` (lines 57–83)
  - `app/src/main/java/com/daykit/feature/widget/ReminderWidgetProvider.kt` (lines 21–46)
  - `app/src/main/java/com/daykit/feature/widget/DayflowWidgetProvider.kt` (lines 31–54)
  - `app/src/main/java/com/daykit/feature/widget/DailyCanvasWidgetProviders.kt` (lines 251–319)
- **Root Cause:**
  - `HabitCheckInWidgetProvider` routes widget clicks to a non-exported `HabitToggleReceiver` (`android:exported="false"`).
  - However, `ReminderWidgetProvider`, `DayflowWidgetProvider`, `EventLightWidgetProvider`, and `StepsChartWidgetProvider` are exported (`android:exported="true"`) and handle state-mutating actions directly in their `onReceive` methods:
    - Any third-party app can broadcast `com.daykit.widget.REMINDER_ACTION` to `ReminderWidgetProvider` to complete or snooze reminders.
    - Any third-party app can broadcast `com.daykit.widget.DAYFLOW_*` to `DayflowWidgetProvider` to start/pause/resume/stop Pomodoro sessions.
    - Any third-party app can broadcast `com.daykit.feature.widget.ACTION_TURN_ON_EVENT_LIGHT` to `EventLightWidgetProvider` to start `EventLightService` and draw the screen-border overlay over the user's screen.
    - Any third-party app can broadcast `com.daykit.feature.widget.ACTION_STEPS_TOGGLE_SESSION` to `StepsChartWidgetProvider` to toggle step sessions or launch `MainActivity`.
- **Fix:**
  - Remove custom action `<intent-filter>` entries from exported `AppWidgetProvider`s in `AndroidManifest.xml`, and route widget `PendingIntent`s to non-exported `BroadcastReceiver`s (`android:exported="false"`).

---

### 8. Missing PIN Gates on Backup Restore, Backup Password Removal, and Focus Routine "End Early"
- **Files:**
  - `app/src/main/java/com/daykit/feature/settings/ui/BackupRestoreScreen.kt` (lines 326–335, 472–542, 819–830)
  - `app/src/main/java/com/daykit/feature/focus/ui/FocusScreen.kt` (lines 411–420, 569–605)
  - `app/src/main/java/com/daykit/feature/focus/ui/FocusScheduleEditorPage.kt` (lines 220–238)
- **Bugs:**
  1. **Backup Restore Not PIN-Gated:** `PrivacyPolicyScreen.kt` line 84 states: *"Restoring a backup requires the master PIN or password, because it replaces the data currently on the device."* Neither Drive restore nor Local restore verifies the master PIN/password.
  2. **Backup Password Removal Not Gated:** Changing the backup password requires the old backup password, but removing the backup password (`onConfirmRemove`) requires neither the old backup password nor the master PIN — allowing anyone to remove and overwrite the backup password.
  3. **Local Restore Bottom Sheet Renders Above Unlock Gate:** `localRestoreLauncher` does not wrap its callback in `container.sensitiveKeyManager.runWhenUnlocked`. If the file picker stays open past the auto-lock grace window, `LocalRestorePasswordSheet` (`AppBottomSheet`) opens in a dialog window *on top of* the `MainActivity` unlock screen while the MSK is locked.
  4. **Focus Routine "End Early" & Active Strict Routine Editing Not Gated:** `FocusScheduleEditorPage` states `"Flexible — PIN ends early"` (and `CLAUDE.md` line 106 specifies `"a Normal scheduled session can be ended early with the PIN"`), but tapping `"End early"` in `FocusScreen.kt` (line 411) immediately ends the session without a PIN prompt. Additionally, while a **Strict** routine is actively running (`isLive`), the UI still allows toggling the routine switch off, editing the routine in `FocusScheduleEditorPage` (e.g., switching `strict` to `false`), or removing apps from its App Set in `FocusGroupEditorSheet`.

---

## P2 — Crash Risks, Lifecycle Bugs & Functional Defects

### 9. Auto-Lock Unmounts `RootScaffold`, Wiping Navigation Backstack and Unsaved Form State
- **File:** `app/src/main/java/com/daykit/MainActivity.kt` (lines 240–283, 489–560)
- **Root Cause:**
  - Line 491 checks `!sensitiveUnlocked && !preserveContentForActivityResult -> unlockGate()` *before* `biometricEnabled == null` and *before* the `else -> Box { RootScaffold(...); if (!sensitiveUnlocked) Surface { unlockGate() } }` branch.
  - During normal backgrounding or screen-off (when no external picker was launched), `preserveContentForActivityResult` is `false`.
  - When the grace window expires or the screen turns off, `sensitiveUnlocked` becomes `false`, matching line 491 and **disposing the `else` branch (`RootScaffold` and its `rememberNavController()`)**.
  - On unlock, `RootScaffold` is recreated from scratch on the home tab, wiping the navigation stack and any unsaved draft in Key Store, Expenses, Habits, Reminders, Dayflow, or Focus.
  - Conversely, when `preserveContentForActivityResult` is set to `true` on `ON_STOP`, it is never reset to `false` on `ON_RESUME`.
- **Fix:**
  - Scope line 491 to onboarding (`!sensitiveUnlocked && biometricEnabled == null -> unlockGate()`), reset `preserveContentForActivityResult = false` on `ON_RESUME` / unlock, and ensure the `unlockGate()` overlay in the `else` branch blocks pointer events, keyboard focus, accessibility tree traversal, and back presses while locked.

---

### 10. Chained ActivityResult Launchers Lose Results When First Picker Exceeds Auto-Lock Grace Period
- **Files:**
  - `app/src/main/java/com/daykit/feature/scanner/ui/DocumentScannerScreen.kt` (lines 102–116)
  - `app/src/main/java/com/daykit/feature/editor/ui/EditorScreen.kt` (lines 207–215)
- **Root Cause:**
  - `DocumentScannerScreen` (`scanLauncher` -> `savePdfLauncher`) and `EditorScreen` (`pickImagesLauncher` -> `createDocumentLauncher`) launch a second `ActivityResultLauncher` inside the first launcher's callback without `runWhenUnlocked`.
  - Android delivers activity results between `ON_START` and `ON_RESUME`. The callback sets `expectingActivityResult = true` and launches the save picker, and then `MainActivity`'s `ON_RESUME` observer immediately resets `expectingActivityResult = false`.
  - When the save picker stops `MainActivity` (`ON_STOP`), `preserveContentForActivityResult` is set to `false`; if the first activity took longer than `LockGracePeriod` (10s), `MainActivity` disposes `RootScaffold` while the save dialog is open, discarding `pendingPdf` / `pendingImageUris` and unregistering the save launcher.
- **Fix:**
  - Wrap the chained launch in `container.sensitiveKeyManager.runWhenUnlocked { ... }`.

---

### 11. Cold-Start Race Condition on Keystore Failure (`KeyUnavailableException` Crash Instead of `StorageRecoveryScreen`)
- **File:** `app/src/main/java/com/daykit/MainActivity.kt` (lines 305–336)
- **Root Cause:**
  - `DayKitApplication.warmUp()` opens the SQLCipher database asynchronously on `Dispatchers.IO`.
  - If `MainActivity` composes `DayKitApp` before `warmUp()` finishes, `DayKitApp` evaluates `container.secureSettingRepository` at line 307 (inside `withContext(Dispatchers.IO)` without `try/catch`) and at line 322 (synchronously on `Dispatchers.Main` before `.observeBoolean(...).catch`).
  - If `container.database` throws `KeyUnavailableException`, `.catch` on the Flow cannot catch an exception thrown before the Flow is constructed, crashing the process with an uncaught exception before `StorageRecoveryScreen` can recompose.
- **Fix:**
  - Wrap repository access inside `runCatching` on `Dispatchers.IO` before collecting flows in `DayKitApp`.

---

### 12. `ReminderRestoreReceiver` Has `android:exported="false"` and Never Receives System Broadcasts
- **Files:**
  - `app/src/main/AndroidManifest.xml` (lines 160–166)
  - `app/src/main/java/com/daykit/feature/reminder/notification/ReminderRestoreReceiver.kt` (lines 14–30)
- **Root Cause:**
  - `ReminderRestoreReceiver` registers `<intent-filter>` for `android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` and `android.intent.action.TIME_SET`, plus should also handle `android.intent.action.TIMEZONE_CHANGED`, but is declared with `android:exported="false"`.
  - Android's `system_server` (UID 1000) skips delivering manifest broadcasts to non-exported receivers (`Skipping delivery: receiver is not exported from uid 1000`).
- **Impact:**
  - Reminders (and Focus schedules) are never re-armed when the user grants exact-alarm permission or changes the device clock/timezone.
- **Fix:**
  - Set `android:exported="true"` on `ReminderRestoreReceiver` (keep the strict `intent.action` whitelist inside `onReceive`), add `ACTION_TIMEZONE_CHANGED`, and also re-project/re-arm `FocusScheduleRepository` inside the receiver.

---

### 13. "Day Agenda" Home-Screen & Live-Wallpaper Widget Displays Hardcoded Fake Events
- **Files:**
  - `app/src/main/java/com/daykit/feature/dailywidgets/DailyWidgetModels.kt` (lines 316–340)
  - `app/src/main/java/com/daykit/feature/widget/DailyCanvasWidgetProviders.kt` (lines 164–167)
  - `app/src/main/AndroidManifest.xml` (lines 340–351)
- **Root Cause:**
  - `AgendaBentoWidgetProvider` ("Day Agenda") is an exported home-screen widget, but `DailyWidgetDataProvider.loadAgendaState()` returns 3 hardcoded placeholder items (`"Deep focus block"`, `"Daily habits check"`, `"Evening wrap-up"` at `hour + 1`, `hour + 3`, `hour + 5`) instead of reading the user's real Reminders, Focus Routines, or Habits.

---

### 14. Additional Functional, Lifecycle & Resource Bugs
1. **No UI to Delete Focus Routines or App Sets:**
   - `FocusScheduleRepository.deleteSchedule` and `FocusGroupRepository.deleteGroup` exist in the data layer (`FocusScheduleRepository.kt:70–72`, `FocusGroupRepository.kt:68`), but are never called anywhere in `FocusScreen`, `FocusScheduleEditorPage`, or `FocusGroupEditorSheet`. Users cannot delete any Routine or App Set they create.
2. **Focus Routine Created or Toggled Mid-Window Waits Until Next Occurrence / Ignores Disabling:**
   - `FocusRecurrence.nextStart()` (`FocusRecurrence.kt:42–57`) requires `candidate.isAfter(now)`. Creating or enabling a 9:00 AM – 5:00 PM routine at 9:05 AM skips today's active window and arms it for tomorrow/next week.
   - Conversely, `FocusScheduleRepository.reproject()` (`FocusScheduleRepository.kt:85–86`) preserves any currently-live window from `cache.getArmed()` without checking if that schedule is still enabled or still exists in Room, so disabling a live Normal routine in the UI leaves its apps blocked until the window expires.
3. **`FocusScreen` Main-Thread `UsageStats` Polling & Lifecycle Observer Leak:**
   - `FocusScreen.kt` (lines 255–277) registers a `LifecycleEventObserver` inside `LaunchedEffect(lifecycleOwner)` instead of `DisposableEffect`, leaking an observer on every recomposition/navigation.
   - Lines 260 and 274 call `container.focusAppLimitRepository.getTodayUsageMap()` (`UsageStatsManager.queryEvents`) synchronously on `Dispatchers.Main` every 1 second while `FocusScreen` is open.
4. **Restore Skipped-Sections Snackbar Killed by Immediate `restartApp()`:**
   - In `BackupRestoreScreen.kt` (lines 498–502 and 532–535), `showSnackbar(skippedSectionMessage(report))` is immediately followed by `restartApp()` (`activity.finishAffinity()`), destroying the activity in the same frame before the user can see which sections failed to restore.
5. **`GoogleDriveBackupClient` Missing HTTP Timeouts & `SecurityException` Catch on Alarms:**
   - `GoogleDriveBackupClient.openDriveConnection()` (`GoogleDriveBackupClient.kt:182–193`) does not set `connectTimeout` or `readTimeout` (defaulting to `0` = infinite), which can permanently hang `DayKitBackupService.operationMutex` and `DriveBackupRunner.running`.
   - `FocusScheduleScheduler.schedule()` (`FocusScheduleScheduler.kt:46–51`) and `DayflowWidgetProvider.render()` (`DayflowWidgetProvider.kt:92–95`) call `alarmManager.setExactAndAllowWhileIdle` without catching `SecurityException` (unlike `ReminderScheduler.kt:37–42`).
6. **`LockOverlayController` Always Shows Biometric Button & Never Dismisses on Screen-Off:**
   - `LockOverlayController.kt` (lines 77–80, 164) always passes a non-null `onBiometric` lambda to `LockChallengeContent`, even though `AppMonitorService` only uses the overlay when `biometricEnabled == false`.
   - `AppMonitorService.resetLockSession()` (`AppMonitorService.kt:179–188`) does not call `mainHandler.post { overlayController.dismiss() }` when `ACTION_SCREEN_OFF` fires.
7. **Onboarding PIN Creation Hardcodes 6 Dots for 6–12 Digit PINs:**
   - `SetupCredentialScreen` (`OnboardingScreens.kt:188–192`) passes `length = CredentialRepository.MIN_PIN_LENGTH` (6) to `PinDots`, giving zero visual feedback when a user enters digits 7–12 of a 6–12 digit PIN.
8. **`FrontCameraMonitor` Always-On Notification With No User Toggle:**
   - `FrontCameraMonitor.register(this)` (`DayKitApplication.kt:40`, `FrontCameraMonitor.kt:33–63`) runs unconditionally and posts a notification (`"Front camera is on — Tap to turn on Edge Light"`) every time any app (Camera, Snapchat, Instagram, Face Unlock) activates the front camera whenever overlay permission is granted, with no user toggle in Event Light or Notification Settings.
9. **`AppContainer.resetAllLocalData()` Leaves Multiple Stores Behind:**
   - `AppContainer.resetAllLocalData()` (`AppContainer.kt:104–118`) does not clear `AppPreferences` (`daykit_preferences`), `focus_short_video`, `event_light_prefs`, `daykit_weather_glass_widget`, `daykit_step_sessions_v1`, or `filesDir/wallpaper` and `filesDir/weather_live_wallpaper_bg.jpg`.
