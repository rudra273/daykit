package com.daykit

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.core.content.IntentCompat
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.fragment.app.FragmentActivity
import com.daykit.core.data.AppPreferences
import com.daykit.core.data.SecureSettingRepository
import com.daykit.core.permissions.AppLockPermissionChecker
import com.daykit.core.permissions.AppLockPermissionState
import com.daykit.core.security.KeyUnavailableException
import com.daykit.core.security.LockGracePeriod
import com.daykit.core.security.BiometricAuthenticator
import com.daykit.core.security.PinVerifyResult
import com.daykit.core.security.errorMessageOrNull
import com.daykit.core.security.label
import com.daykit.core.security.unlockWithMasterPin
import com.daykit.core.util.SensitiveClipboard
import com.daykit.core.designsystem.DayKitTheme
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.components.AppAlertDialog
import com.daykit.core.designsystem.components.LoadingIndicator
import com.daykit.core.designsystem.components.PrimaryButton
import com.daykit.feature.applock.data.LockedApp
import com.daykit.feature.applock.service.AppMonitorService
import com.daykit.feature.lock.ui.ToolUnlockScreen
import com.daykit.feature.onboarding.ui.BiometricSetupScreen
import com.daykit.feature.onboarding.ui.PermissionGrantScreen
import com.daykit.feature.onboarding.ui.SetupCredentialScreen
import com.daykit.navigation.RootScaffold
import com.daykit.navigation.QuickAction
import com.daykit.navigation.QuickActionRequest
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : FragmentActivity() {
    private val container: AppContainer
        get() = (application as DayKitApplication).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        if (container.credentialRepository.isHardwareKeyMissing() && container.storageFailure.value == null) {
            container.storageFailure.value = KeyUnavailableException(
                "The device hardware key protecting your PIN is no longer available.",
                null,
            )
        }
        if (savedInstanceState == null) {
            handleShareIntent(intent)
        }
        val pendingAction = if (savedInstanceState == null) intent?.action
            else savedInstanceState.getString("pending_quick_action")
        handleQuickAction(pendingAction)
        setContentView()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
        handleQuickAction(intent.action)
    }

    private fun handleQuickAction(action: String?) {
        QuickAction.fromIntentAction(action)?.let {
            container.pendingQuickAction.value = QuickActionRequest(it)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("pending_quick_action", container.pendingQuickAction.value?.action?.intentAction)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        // A finished activity must never leave the decrypted master key alive in
        // the application process. Configuration changes keep the same session.
        if (!isChangingConfigurations) {
            container.sensitiveKeyManager.lock()
            container.sensitiveKeyManager.discardPendingUnlockActions()
        }
        super.onDestroy()
    }

    /**
     * "Share to DayKit" from Gallery/other apps: stash ONLY `content://` media URIs
     * so the file vault prompts the user before importing once past the unlock gate.
     * Rejects `file://` and other schemes to prevent app-private file theft (CWE-610).
     */
    private fun handleShareIntent(intent: Intent?) {
        val uris = when (intent?.action) {
            Intent.ACTION_SEND ->
                listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE ->
                IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                    .orEmpty()
                    .filterNotNull()
            else -> return
        }.filter { it.scheme == "content" }
        if (uris.isNotEmpty()) container.pendingVaultShares.value = uris
    }

    private fun setContentView() {
        setContent {
            DayKitTheme {
                val storageFailure by container.storageFailure.collectAsStateWithLifecycle()
                val failure = storageFailure
                if (failure != null) {
                    // The DB can't be opened at all, so no normal screen can render.
                    StorageRecoveryScreen(
                        message = failure.message.orEmpty(),
                        onReset = {
                            container.resetAllLocalData()
                            // Restart into a clean first-run state.
                            finishAffinity()
                            startActivity(
                                packageManager.getLaunchIntentForPackage(packageName)
                                    ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                            Runtime.getRuntime().exit(0)
                        },
                    )
                } else {
                    DayKitApp(
                        activity = this,
                        container = container,
                    )
                }
            }
        }
    }
}

/**
 * Shown when the Android Keystore key protecting the database is gone, which makes
 * every stored byte permanently unreadable. There is no way back to the old data,
 * so the only meaningful action is a full reset — but the user gets an explanation
 * and an explicit choice instead of an app that crashes on every launch.
 */
@Composable
private fun StorageRecoveryScreen(
    message: String,
    onReset: () -> Unit,
) {
    var confirming by remember { mutableStateOf(false) }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(Spacing.lg),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Secure storage unavailable",
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Spacing.md))
            Text(
                text = "$message\n\nDayKit's encryption key is no longer available on this " +
                    "device, so your saved data can't be decrypted. This can happen after a " +
                    "system update or a device security change.\n\nResetting clears all local " +
                    "DayKit data and lets you start again. If you have a backup, you can " +
                    "restore it afterwards.",
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Spacing.xl))
            if (confirming) {
                Text(
                    text = "This permanently deletes all local DayKit data. Continue?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(Spacing.md))
                PrimaryButton(text = "Reset all data", onClick = onReset)
                Spacer(Modifier.height(Spacing.sm))
                TextButton(onClick = { confirming = false }) { Text("Cancel") }
            } else {
                PrimaryButton(text = "Reset DayKit", onClick = { confirming = true })
            }
        }
    }
}

@Composable
private fun DayKitApp(
    activity: FragmentActivity,
    container: AppContainer,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val biometricAuthenticator = remember(activity) { BiometricAuthenticator(activity) }

    var credentialReady by remember { mutableStateOf(container.credentialRepository.hasCredential()) }
    // Observe reactive unlock state from SensitiveKeyManager so screen-off and grace-timer
    // wipes immediately raise the lock gate without waiting for ON_RESUME.
    val sensitiveUnlocked by container.sensitiveKeyManager.unlockedFlow.collectAsStateWithLifecycle()
    var unlockPin by remember { mutableStateOf("") }
    var unlockError by remember { mutableStateOf<String?>(null) }
    var verifyingPin by remember { mutableStateOf(false) }
    var showForgotMasterKeyDialog by remember { mutableStateOf(false) }
    var permissions by remember { mutableStateOf(AppLockPermissionChecker.check(context)) }
    var permissionsOnboardingDone by remember {
        mutableStateOf(AppPreferences.permissionsOnboardingDone || permissions.allGranted)
    }
    var biometricMessage by remember { mutableStateOf<String?>(null) }
    var biometricPreferenceLoaded by remember { mutableStateOf(false) }
    var biometricEnabled by remember { mutableStateOf<Boolean?>(null) }
    var biometricAttemptedForLock by remember { mutableStateOf(false) }
    var activityResumed by remember { mutableStateOf(false) }
    var screenshotProtection by remember { mutableStateOf(true) }
    var lockedApps by remember { mutableStateOf(emptyList<LockedApp>()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    container.sensitiveKeyManager.onForegrounded()
                }
                Lifecycle.Event.ON_RESUME -> {
                    activityResumed = true
                    container.sensitiveKeyManager.expectingActivityResult = false
                    SensitiveClipboard.clearIfExpired(context)
                    permissions = AppLockPermissionChecker.check(context)
                    if (permissions.allGranted && !permissionsOnboardingDone) {
                        AppPreferences.permissionsOnboardingDone = true
                        permissionsOnboardingDone = true
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    activityResumed = false
                }
                Lifecycle.Event.ON_STOP -> {
                    activityResumed = false
                    if (activity.isChangingConfigurations) return@LifecycleEventObserver
                    val graceSeconds = LockGracePeriod.sanitize(
                        container.settingFlagCache.getInt(SecureSettingRepository.KEY_LOCK_GRACE_SECONDS),
                    )
                    container.sensitiveKeyManager.onBackgrounded(graceSeconds)
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (!activity.isChangingConfigurations) {
                container.sensitiveKeyManager.lock()
            }
        }
    }

    // Independent of FLAG_SECURE: blanks only the Recents thumbnail, so it is
    // useful when screenshots are allowed. Android 13+ only.
    val hideInRecents by AppPreferences.rememberPreference(AppPreferences.KEY_HIDE_IN_RECENTS) {
        AppPreferences.hideInRecents
    }
    LaunchedEffect(hideInRecents) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activity.setRecentsScreenshotEnabled(!hideInRecents)
        }
    }

    DisposableEffect(screenshotProtection) {
        if (screenshotProtection) {
            activity.window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        onDispose { }
    }

    LaunchedEffect(Unit) {
        val repository = withContext(Dispatchers.IO) {
            runCatching { container.secureSettingRepository }.getOrNull()
        }
        if (repository == null) {
            biometricEnabled = false
            biometricPreferenceLoaded = true
            return@LaunchedEffect
        }
        repository
            .observeBoolean(SecureSettingRepository.KEY_BIOMETRIC_ENABLED)
            .catch {
                biometricEnabled = false
                biometricPreferenceLoaded = true
            }
            .collect { enabled ->
                biometricEnabled = enabled
                biometricPreferenceLoaded = true
            }
    }

    LaunchedEffect(Unit) {
        val repository = withContext(Dispatchers.IO) {
            runCatching { container.secureSettingRepository }.getOrNull()
        } ?: return@LaunchedEffect
        repository
            .observeBoolean(SecureSettingRepository.KEY_SCREENSHOT_PROTECTION)
            .catch { screenshotProtection = true }
            .collect { enabled -> screenshotProtection = enabled != false }
    }

    LaunchedEffect(Unit) {
        val repository = withContext(Dispatchers.IO) {
            runCatching { container.appLockRepository }.getOrNull()
        } ?: return@LaunchedEffect
        repository
            .observeLockedApps()
            .catch { lockedApps = emptyList() }
            .collect { apps -> lockedApps = apps }
    }

    LaunchedEffect(permissions.usageAccess, credentialReady, lockedApps.size) {
        if (permissions.usageAccess && credentialReady) {
            AppMonitorService.start(context)
        }
    }

    // The automatic Drive backup is triggered here — on unlock — and nowhere else. Key
    // Store and Secure Notes are encrypted with the MSK, which only exists while
    // unlocked, so there is no background equivalent. launchIfDue() is a cheap
    // no-op unless the Daily/Weekly interval has actually elapsed.
    //
    // It runs on the runner's own process-lifetime scope, NOT this coroutine: the MSK
    // is wiped after backgrounding, which flips `sensitiveUnlocked` and would
    // cancel a composition-scoped upload mid-write, leaving a truncated file in Drive
    // that still counts as a backup for retention purposes.
    LaunchedEffect(sensitiveUnlocked) {
        if (sensitiveUnlocked) container.driveBackupRunner.launchIfDue()
    }

    // Card / ID expiry reminders can only be computed while the MSK exists, so rebuild
    // them on each unlock. The read can be cancelled by a re-lock, but the scheduling
    // after it is synchronous, so it never stops half-way through.
    LaunchedEffect(sensitiveUnlocked) {
        if (!sensitiveUnlocked) return@LaunchedEffect
        val entries = withContext(Dispatchers.IO) {
            runCatching { container.keyStoreRepository.liveEntriesOrNull() }.getOrNull()
        }
        if (entries != null) container.keyExpiryReminders.sync(entries)
    }

    fun tryBiometricUnlock() {
        if (biometricEnabled != true || !biometricAuthenticator.canAuthenticate()) return
        val cipher = container.biometricUnlockManager.unlockCipher()
        if (cipher == null) {
            unlockError = "Fingerprint changed or is unavailable. Unlock with your PIN to enable it again."
            scope.launch {
                container.secureSettingRepository.putBoolean(
                    SecureSettingRepository.KEY_BIOMETRIC_ENABLED,
                    false,
                )
            }
            return
        }
        val unlockGeneration = container.sensitiveKeyManager.unlockGeneration()
        biometricAuthenticator.authenticate(
            cipher = cipher,
            title = "Unlock DayKit",
            subtitle = "Touch the fingerprint sensor",
            onSuccess = { authenticatedCipher ->
                if (container.biometricUnlockManager.completeUnlock(
                        authenticatedCipher,
                        container.sensitiveKeyManager,
                        unlockGeneration,
                    )
                ) {
                    unlockPin = ""
                    unlockError = null
                    container.sensitiveKeyManager.resumePendingUnlockActions()
                } else {
                    unlockError = "Fingerprint unlock failed. Use your master PIN."
                }
            },
            onError = { unlockError = it },
        )
    }

    LaunchedEffect(sensitiveUnlocked, biometricEnabled, activityResumed, permissionsOnboardingDone) {
        if (sensitiveUnlocked) {
            biometricAttemptedForLock = false
        } else if (activityResumed && credentialReady && permissionsOnboardingDone &&
            biometricEnabled == true && !biometricAttemptedForLock
        ) {
            biometricAttemptedForLock = true
            tryBiometricUnlock()
        }
    }

    val unlockGate: @Composable () -> Unit = {
        // Re-read each composition: a credential change in Settings switches it.
        val credentialKind = container.credentialRepository.credentialKind()
        ToolUnlockScreen(
            title = "Unlock DayKit",
            subtitle = if (biometricEnabled == true) {
                "Use fingerprint or enter your master ${credentialKind.label}"
            } else {
                "Enter your master ${credentialKind.label}"
            },
            pin = unlockPin,
            error = unlockError,
            pinLength = container.credentialRepository.pinLength(),
            credentialKind = credentialKind,
            biometricEnabled = biometricEnabled == true &&
                container.biometricUnlockManager.isEnrolled() &&
                biometricAuthenticator.canAuthenticate(),
            icon = Icons.Rounded.Lock,
            onBack = { activity.finish() },
            onPinChange = {
                unlockPin = it
                unlockError = null
            },
            onUnlock = {
                val pin = unlockPin
                if (pin.isNotEmpty() && !verifyingPin) {
                    verifyingPin = true
                    scope.launch {
                        val result = withContext(Dispatchers.Default) {
                            unlockWithMasterPin(
                                container.credentialRepository,
                                container.sensitiveKeyManager,
                                pin,
                            )
                        }
                        verifyingPin = false
                        if (result is PinVerifyResult.Success && container.sensitiveKeyManager.isUnlocked()) {
                            unlockPin = ""
                            unlockError = null
                            container.sensitiveKeyManager.resumePendingUnlockActions()
                        } else {
                            unlockPin = ""
                            unlockError = result.errorMessageOrNull(credentialKind)
                                ?: "Wrong ${credentialKind.label}"
                        }
                    }
                }
            },
            onBiometric = {
                unlockError = null
                tryBiometricUnlock()
            },
            onForgotCredential = { showForgotMasterKeyDialog = true },
        )
        if (showForgotMasterKeyDialog) {
            val kindLabel = credentialKind.label
            val biometricHint = if (biometricEnabled == true && container.biometricUnlockManager.isEnrolled()) {
                "\n\nIf fingerprint unlock still works, unlock with your fingerprint first to create an encrypted backup or reset from Settings."
            } else {
                ""
            }
            AppAlertDialog(
                onDismissRequest = { showForgotMasterKeyDialog = false },
                title = "Forgot your master $kindLabel?",
                text = "DayKit encrypts everything locally and never stores your master $kindLabel, so it cannot be recovered." +
                    biometricHint +
                    "\n\nTo start over, open Android App Info → Storage → Clear data (or reinstall DayKit). " +
                    "This permanently erases local data. If you have an encrypted backup and remember your backup password, you can restore it afterwards.",
                confirmText = "Open App Info",
                dismissText = "Got it",
                onConfirm = {
                    showForgotMasterKeyDialog = false
                    runCatching {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", context.packageName, null)
                            },
                        )
                    }
                },
            )
        }
    }

    when {
        !credentialReady -> SetupCredentialScreen(
            onCredentialReady = { pin, kind ->
                scope.launch {
                    withContext(Dispatchers.Default) {
                        // Initialize the wrapped MSK BEFORE persisting the verifier so an
                        // interrupted first run can never leave credentialReady == true with
                        // an uninitialized MSK.
                        container.sensitiveKeyManager.initialize(pin.toCharArray())
                        container.credentialRepository.saveCredential(pin.toCharArray(), kind)
                    }
                    credentialReady = true
                }
            },
        )

        !biometricPreferenceLoaded -> StartupLoadingScreen()

        // During onboarding (before biometric choice is stored), restore the MSK first.
        !sensitiveUnlocked && biometricEnabled == null -> unlockGate()

        biometricEnabled == null -> BiometricSetupScreen(
            canUseBiometric = biometricAuthenticator.canAuthenticate(),
            message = biometricMessage,
            onEnable = {
                runCatching { container.biometricUnlockManager.enrollmentCipher() }
                    .onSuccess { cipher ->
                        biometricAuthenticator.authenticate(
                            cipher = cipher,
                            title = "Enable biometric",
                            subtitle = "Confirm to protect your DayKit master key",
                            onSuccess = { authenticatedCipher ->
                                runCatching {
                                    container.biometricUnlockManager.completeEnrollment(
                                        authenticatedCipher,
                                        container.sensitiveKeyManager,
                                    )
                                }.onSuccess {
                                    scope.launch {
                                        container.secureSettingRepository.putBoolean(
                                            SecureSettingRepository.KEY_BIOMETRIC_ENABLED,
                                            true,
                                        )
                                    }
                                }.onFailure {
                                    biometricMessage = "Could not protect the biometric key. Use your PIN."
                                }
                            },
                            onError = { biometricMessage = it },
                        )
                    }
                    .onFailure {
                        biometricMessage = "Could not create a biometric key on this device"
                    }
            },
            onSkip = {
                scope.launch {
                    container.secureSettingRepository.putBoolean(
                        SecureSettingRepository.KEY_BIOMETRIC_ENABLED,
                        false,
                    )
                }
            },
        )

        !permissionsOnboardingDone && !permissions.allGranted -> PermissionGrantScreen(
            permissions = permissions,
            onRefresh = { permissions = AppLockPermissionChecker.check(context) },
            onExpectActivityResult = { container.sensitiveKeyManager.expectingActivityResult = true },
            onContinue = {
                AppPreferences.permissionsOnboardingDone = true
                permissionsOnboardingDone = true
            },
        )

        else -> Box {
            // Keep RootScaffold mounted across auto-lock so the nav stack, unsaved drafts,
            // and pending ActivityResultLauncher callbacks survive backgrounding.
            RootScaffold(
                activity = activity,
                container = container,
                lockedCount = lockedApps.size,
                onAppLockSelectionChanged = {
                    permissions = AppLockPermissionChecker.check(context)
                    if (permissions.usageAccess) {
                        AppMonitorService.start(context)
                    }
                },
            )
            if (!sensitiveUnlocked) {
                // Host the unlock gate in a top-most full-screen Dialog window so no open
                // ModalBottomSheet or secondary Dialog can ever render above the lock screen,
                // and pointer/focus/back events cannot reach RootScaffold underneath.
                Dialog(
                    onDismissRequest = {},
                    properties = DialogProperties(
                        usePlatformDefaultWidth = false,
                        dismissOnBackPress = false,
                        dismissOnClickOutside = false,
                        decorFitsSystemWindows = false,
                    ),
                ) {
                    Surface(modifier = Modifier.fillMaxSize()) {
                        unlockGate()
                    }
                }
            }
        }
    }
}

@Composable
private fun StartupLoadingScreen() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        LoadingIndicator()
    }
}
