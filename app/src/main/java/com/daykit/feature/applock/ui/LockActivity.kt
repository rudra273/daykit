package com.daykit.feature.applock.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.fragment.app.FragmentActivity
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.extendedColors
import kotlinx.coroutines.delay
import com.daykit.DayKitApplication
import com.daykit.core.data.SecureSettingRepository
import com.daykit.core.designsystem.DayKitTheme
import com.daykit.core.designsystem.components.FrostedLockBackground
import com.daykit.core.security.BiometricAuthenticator
import com.daykit.core.security.BiometricUnlockManager
import com.daykit.core.security.CredentialKind
import com.daykit.core.security.CredentialRepository
import com.daykit.core.security.HideOverlayWindows
import com.daykit.core.security.errorMessageOrNull
import com.daykit.core.session.AppLockSessionManager
import com.daykit.feature.applock.domain.AntiTheftProtection
import com.daykit.feature.applock.domain.SettingsPackageResolver
import com.daykit.feature.focus.ui.formatFocusRemaining
import com.daykit.feature.lock.ui.LockChallengeContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class LockActivity : FragmentActivity() {
    private val container
        get() = (application as DayKitApplication).container

    private var screenOffReceiverRegistered = false
    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action == Intent.ACTION_SCREEN_OFF) {
                finish()
            }
        }
    }

    private val lockedPackageName: String
        get() = intent.getStringExtra(EXTRA_PACKAGE_NAME).orEmpty()

    private val focusBlockUntil: Long
        get() = intent.getLongExtra(EXTRA_FOCUS_BLOCK_UNTIL, 0L)

    private val isDailyLimit: Boolean
        get() = intent.getBooleanExtra(EXTRA_IS_DAILY_LIMIT, false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        runCatching {
            ContextCompat.registerReceiver(
                this,
                screenOffReceiver,
                IntentFilter(Intent.ACTION_SCREEN_OFF),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            screenOffReceiverRegistered = true
        }
        render()
    }

    override fun onDestroy() {
        if (screenOffReceiverRegistered) {
            runCatching { unregisterReceiver(screenOffReceiver) }
            screenOffReceiverRegistered = false
        }
        super.onDestroy()
    }

    /**
     * singleTop: the monitor re-launching for a different app lands here rather than
     * in a new instance. Without re-rendering, the screen kept the previous package,
     * so the PIN granted that app instead of the one now in front.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        render()
    }

    private fun render() {
        val packageName = lockedPackageName
        val blockUntil = focusBlockUntil
        setContent {
            // Keyed so a half-typed PIN or a running countdown never carries over
            // to a different target.
            key(packageName, blockUntil) {
                LockContent()
            }
        }
    }

    @Composable
    private fun LockContent() {
        DayKitTheme {
            // A strict focus block shows a countdown with no way out — no PIN,
            // no biometric — until the timer expires.
            if (focusBlockUntil > System.currentTimeMillis()) {
                FocusBlockScreen(
                    appLabel = resolveLabel(lockedPackageName),
                    appIcon = resolveIcon(lockedPackageName),
                    lockUntilMillis = focusBlockUntil,
                    isDailyLimit = isDailyLimit,
                    onExpired = { finish() },
                )
            } else {
                HideOverlayWindows()
                LockChallengeScreen(
                    activity = this,
                    packageName = lockedPackageName,
                    appLabel = resolveLabel(lockedPackageName),
                    appIcon = resolveIcon(lockedPackageName),
                    credentialRepository = container.credentialRepository,
                    biometricUnlockManager = container.biometricUnlockManager,
                    readBiometricEnabled = {
                        runCatching {
                            withContext(Dispatchers.IO) {
                                container.secureSettingRepository.getBoolean(SecureSettingRepository.KEY_BIOMETRIC_ENABLED)
                            }
                        }.getOrNull() ?: container.settingFlagCache.get(SecureSettingRepository.KEY_BIOMETRIC_ENABLED)
                    },
                    // Forgot-PIN escape for anti-theft only: without it a forgotten PIN
                    // would leave the owner unable to reach Settings or uninstall DayKit.
                    onTurnOffAntiTheft = if (
                        lockedPackageName == SettingsPackageResolver.resolve(this) &&
                        AntiTheftProtection.isActive(this)
                    ) {
                        {
                            withContext(Dispatchers.IO) {
                                AntiTheftProtection.disable(applicationContext, container.appLockRepository)
                            }
                            Toast.makeText(this, "Anti-theft protection turned off", Toast.LENGTH_LONG).show()
                            AppLockSessionManager.allow(lockedPackageName)
                            finish()
                        }
                    } else {
                        null
                    },
                    onUnlocked = {
                        // Belt-and-suspenders: never let a PIN grant open an app
                        // held by a manual block, a scheduled session, or a daily usage limit.
                        val allow = withContext(Dispatchers.IO) {
                            val sessionBlocked = container.focusScheduleCache
                                .activeWindows()
                                .containsKey(lockedPackageName)
                            val limitMinutes = container.focusAppLimitCache.getEnabledLimits()[lockedPackageName]
                            val limitBlocked = limitMinutes != null &&
                                com.daykit.feature.focus.data.FocusUsageTracker
                                    .queryTodayUsageStats(applicationContext)[lockedPackageName]?.let {
                                        it >= limitMinutes * 60_000L
                                    } == true
                            val manualBlocked = container.focusBlockStore.lockUntil(lockedPackageName) != null
                            !sessionBlocked && !limitBlocked && !manualBlocked
                        }
                        if (allow) {
                            AppLockSessionManager.allow(lockedPackageName)
                        }
                        finish()
                    },
                )
            }
        }
    }

    private fun resolveLabel(packageName: String): String {
        return runCatching {
            val info = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(packageName)
    }

    private fun resolveIcon(packageName: String): Drawable? {
        return runCatching { packageManager.getApplicationIcon(packageName) }.getOrNull()
    }

    companion object {
        private const val EXTRA_PACKAGE_NAME = "package_name"
        private const val EXTRA_FOCUS_BLOCK_UNTIL = "focus_block_until"
        private const val EXTRA_IS_DAILY_LIMIT = "is_daily_limit"

        fun intent(
            context: Context,
            packageName: String,
            focusBlockUntil: Long? = null,
            isDailyLimit: Boolean = false,
        ): Intent {
            return Intent(context, LockActivity::class.java)
                .putExtra(EXTRA_PACKAGE_NAME, packageName)
                .putExtra(EXTRA_FOCUS_BLOCK_UNTIL, focusBlockUntil ?: 0L)
                .putExtra(EXTRA_IS_DAILY_LIMIT, isDailyLimit)
        }
    }
}

@Composable
private fun LockChallengeScreen(
    activity: FragmentActivity,
    packageName: String,
    appLabel: String,
    appIcon: Drawable?,
    credentialRepository: CredentialRepository,
    biometricUnlockManager: BiometricUnlockManager,
    readBiometricEnabled: suspend () -> Boolean?,
    onTurnOffAntiTheft: (suspend () -> Unit)?,
    onUnlocked: suspend () -> Unit,
) {
    // Swallow back — the locked app must not be reachable without unlocking.
    BackHandler(enabled = true) {}

    val scope = rememberCoroutineScope()
    val biometricAuthenticator = remember(activity) { BiometricAuthenticator(activity) }
    val pinLength = remember { credentialRepository.pinLength() }
    val credentialKind = remember { credentialRepository.credentialKind() }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var biometricEnabled by remember { mutableStateOf(false) }
    var verifying by remember { mutableStateOf(false) }

    val iconPainter: Painter? = remember(appIcon) {
        appIcon?.let { BitmapPainter(it.toBitmap().asImageBitmap()) }
    }

    fun tryBiometric(enabled: Boolean = biometricEnabled) {
        if (!enabled || !biometricAuthenticator.canAuthenticate()) return
        val lockout = credentialRepository.lockoutRemainingMillis()
        if (lockout > 0L) {
            error = com.daykit.core.security.PinVerifyResult.LockedOut(lockout).errorMessageOrNull(credentialKind)
            return
        }
        val cipher = biometricUnlockManager.unlockCipher()
        if (cipher == null) {
            val credLabel = if (credentialKind == com.daykit.core.security.CredentialKind.Password) "password" else "PIN"
            error = "Biometric unlock needs to be re-enabled in DayKit Settings. Use your $credLabel."
            biometricEnabled = false
            return
        }
        biometricAuthenticator.authenticate(
            cipher = cipher,
            title = "Unlock $appLabel",
            subtitle = "DayKit App Lock",
            onSuccess = { authenticatedCipher ->
                scope.launch {
                    val ok = withContext(Dispatchers.Default) {
                        biometricUnlockManager.verifyAuthenticatedCipher(authenticatedCipher)
                    }
                    if (ok) {
                        onUnlocked()
                    } else {
                        val credLabel = if (credentialKind == com.daykit.core.security.CredentialKind.Password) "password" else "PIN"
                        error = "Biometric verification failed. Use your $credLabel."
                    }
                }
            },
            onError = { error = it },
        )
    }

    LaunchedEffect(Unit) {
        val enabled = readBiometricEnabled() == true && biometricUnlockManager.isEnrolled()
        biometricEnabled = enabled
        if (enabled) {
            tryBiometric(enabled)
        }
    }

    // Gated on the phone's own screen lock, never on nothing: the owner knows it,
    // whoever grabbed the unlocked phone usually doesn't.
    fun forgotCredential(turnOff: suspend () -> Unit) {
        if (!AntiTheftProtection.isDeviceSecure(activity)) {
            error = "No screen lock is set. Restart in safe mode to remove DayKit."
            return
        }
        biometricAuthenticator.authenticateDeviceCredential(
            title = "Turn off anti-theft protection",
            subtitle = "Confirm your phone's screen lock",
            onSuccess = { scope.launch { turnOff() } },
            onError = { error = it },
        )
    }

    fun submit() {
        if (verifying) return
        val complete = when (credentialKind) {
            CredentialKind.Pin -> pin.length >= pinLength
            CredentialKind.Password -> pin.isNotEmpty()
        }
        if (!complete) return
        verifying = true
        scope.launch {
            try {
                val candidate = pin
                val result = withContext(Dispatchers.Default) {
                    credentialRepository.verify(candidate.toCharArray())
                }
                if (result is com.daykit.core.security.PinVerifyResult.Success) {
                    onUnlocked()
                } else {
                    error = result.errorMessageOrNull(credentialKind)
                    pin = ""
                }
            } finally {
                verifying = false
            }
        }
    }

    FrostedLockBackground {
        Box(Modifier.fillMaxSize()) {
            LockChallengeContent(
                title = "Unlock",
                subtitle = appLabel,
                pin = pin,
                error = error,
                pinLength = pinLength,
                appIconPainter = iconPainter,
                onDigit = { d ->
                    pin = CredentialRepository.sanitize(pin + d, credentialKind)
                    error = null
                },
                onBackspace = {
                    pin = pin.dropLast(1)
                    error = null
                },
                onSubmit = { submit() },
                onBiometric = if (biometricEnabled) { { tryBiometric() } } else null,
                credentialKind = credentialKind,
                onTextChange = {
                    pin = CredentialRepository.sanitize(it, credentialKind)
                    error = null
                },
                onForgotCredential = onTurnOffAntiTheft?.let { turnOff -> { forgotCredential(turnOff) } },
            )
        }
    }
}

/**
 * Full-screen, non-dismissible countdown shown while an app is under a strict
 * focus block. There is deliberately no PIN pad or biometric — the only way out
 * is for the timer to expire, at which point [onExpired] fires and the host
 * finishes so the app underneath becomes reachable again.
 */
@Composable
private fun FocusBlockScreen(
    appLabel: String,
    appIcon: Drawable?,
    lockUntilMillis: Long,
    isDailyLimit: Boolean = false,
    onExpired: () -> Unit,
) {
    // Swallow back — the app must stay unreachable until the timer ends.
    BackHandler(enabled = true) {}

    val iconPainter: Painter? = remember(appIcon) {
        appIcon?.let { BitmapPainter(it.toBitmap().asImageBitmap()) }
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val remaining = (lockUntilMillis - now).coerceAtLeast(0L)

    LaunchedEffect(lockUntilMillis) {
        while (System.currentTimeMillis() < lockUntilMillis) {
            now = System.currentTimeMillis()
            delay(1000L)
        }
        onExpired()
    }

    FrostedLockBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = Spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.extendedColors.card),
                contentAlignment = Alignment.Center,
            ) {
                if (iconPainter != null) {
                    Icon(
                        painter = iconPainter,
                        contentDescription = null,
                        tint = androidx.compose.ui.graphics.Color.Unspecified,
                        modifier = Modifier.size(40.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(34.dp),
                    )
                }
            }
            Spacer(Modifier.height(Spacing.lg))
            Text(
                text = appLabel,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = if (isDailyLimit) "Daily usage limit reached" else "Locked with a focus block",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.extendedColors.textMuted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Spacing.xl))
            Text(
                text = formatFocusRemaining(remaining),
                style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Spacing.sm))
            Text(
                text = if (isDailyLimit) {
                    "You reached your daily limit for this app. It will unlock when it resets at midnight."
                } else {
                    "You chose to block this app. It will unlock when the timer ends."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.extendedColors.textMuted,
                textAlign = TextAlign.Center,
            )
        }
    }
}
