package com.daykit.feature.onboarding.ui

import com.daykit.core.security.HideOverlayWindows
import android.content.ActivityNotFoundException
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.components.AccentIconTile
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.FrostedLockBackground
import com.daykit.core.designsystem.components.PinDots
import com.daykit.core.designsystem.components.PinPad
import com.daykit.core.designsystem.components.PrimaryButton
import com.daykit.core.designsystem.components.SecondaryButton
import com.daykit.core.designsystem.extendedColors
import com.daykit.core.designsystem.components.AppTextButton
import com.daykit.core.designsystem.components.AppTextField
import com.daykit.core.permissions.AppLockPermissionState
import com.daykit.core.security.CredentialKind
import com.daykit.core.security.CredentialRepository
import com.daykit.core.security.label
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.daykit.core.permissions.PermissionIntents

/** Shared onboarding scaffold: step dots, icon, headline + copy, and a body slot. */
@Composable
private fun OnboardingScaffold(
    stepIndex: Int,
    stepCount: Int,
    icon: ImageVector,
    headline: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.xl, vertical = Spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Step dots
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                repeat(stepCount) { i ->
                    Box(
                        modifier = Modifier
                            .size(if (i == stepIndex) 22.dp else 8.dp, 8.dp)
                            .clip(CircleShape)
                            .background(
                                if (i == stepIndex) MaterialTheme.colorScheme.primary
                                else MaterialTheme.extendedColors.divider,
                            ),
                    )
                }
            }
            Spacer(Modifier.height(Spacing.xxl))
            AccentIconTile(
                icon = icon,
                accent = MaterialTheme.colorScheme.primary,
                size = 64.dp,
                iconSize = 34.dp,
            )
            Spacer(Modifier.height(Spacing.lg))
            Text(
                text = headline,
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Spacing.sm))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.extendedColors.textMuted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(Spacing.xl))
            content()
        }
    }
}

@Composable
fun SetupCredentialScreen(
    onCredentialReady: (secret: String, kind: CredentialKind) -> Unit,
) {
    HideOverlayWindows()
    // Two-phase flow: enter, then confirm.
    var kind by remember { mutableStateOf(CredentialKind.Pin) }
    var firstPin by remember { mutableStateOf<String?>(null) }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var declarationAccepted by remember { mutableStateOf(false) }

    val confirming = firstPin != null
    val label = kind.label
    val subtitle = when {
        error != null -> error!!
        confirming -> "Re-enter your $label to confirm"
        kind == CredentialKind.Pin ->
            "Choose a ${CredentialRepository.MIN_PIN_LENGTH}–${CredentialRepository.MAX_PIN_LENGTH} digit PIN to secure DayKit"
        else -> "Choose a password of at least ${CredentialRepository.MIN_PASSWORD_LENGTH} characters, " +
            "mixing letters with numbers or symbols. It is much harder to guess than a PIN."
    }
    val validationError = CredentialRepository.newCredentialError(pin, kind)

    fun submit() {
        if (saving) return
        if (!confirming) {
            if (validationError != null) {
                error = validationError
                return
            }
            firstPin = pin
            pin = ""
        } else if (!declarationAccepted) {
            error = "Please confirm you understand the master key warning below"
        } else if (pin == firstPin) {
            saving = true
            onCredentialReady(pin, kind)
        } else {
            error = if (kind == CredentialKind.Pin) "PINs do not match" else "Passwords do not match"
            pin = ""
            firstPin = null
            declarationAccepted = false
        }
    }

    FrostedLockBackground {
        OnboardingScaffold(
            stepIndex = 0,
            stepCount = 3,
            icon = Icons.Rounded.Security,
            headline = when {
                confirming && kind == CredentialKind.Pin -> "Confirm PIN"
                confirming -> "Confirm password"
                kind == CredentialKind.Pin -> "Create master PIN"
                else -> "Create master password"
            },
            subtitle = subtitle,
        ) {
            if (!confirming) {
                MasterKeyDeclarationCard(credentialLabel = label)
                Spacer(Modifier.height(Spacing.lg))
            } else {
                Spacer(Modifier.height(Spacing.sm))
            }
            if (kind == CredentialKind.Pin) {
                val targetDots = if (confirming) {
                    (firstPin?.length ?: CredentialRepository.MIN_PIN_LENGTH)
                        .coerceIn(CredentialRepository.MIN_PIN_LENGTH, CredentialRepository.MAX_PIN_LENGTH)
                } else {
                    pin.length.coerceIn(CredentialRepository.MIN_PIN_LENGTH, CredentialRepository.MAX_PIN_LENGTH)
                }
                PinDots(
                    length = targetDots,
                    filledCount = pin.length.coerceAtMost(targetDots),
                    error = error != null,
                )
                if (!confirming && pin.length >= CredentialRepository.MIN_PIN_LENGTH) {
                    Spacer(Modifier.height(Spacing.xs))
                    Text(
                        text = "${pin.length} of ${CredentialRepository.MAX_PIN_LENGTH} digits",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.extendedColors.textMuted,
                    )
                }
                Spacer(Modifier.height(Spacing.xl))
                PinPad(
                    onDigit = { d ->
                        if (!saving) {
                            pin = CredentialRepository.sanitize(pin + d, kind)
                            error = null
                        }
                    },
                    onBackspace = { if (!saving) { pin = pin.dropLast(1); error = null } },
                )
            } else {
                AppTextField(
                    value = pin,
                    onValueChange = {
                        pin = CredentialRepository.sanitize(it, kind)
                        error = null
                    },
                    label = if (confirming) "Confirm password" else "Master password",
                    isError = error != null,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done,
                        autoCorrectEnabled = false,
                    ),
                    keyboardActions = KeyboardActions(onDone = {
                        if (pin.isNotEmpty() && (!confirming || declarationAccepted)) submit()
                    }),
                )
            }
            if (confirming) {
                Spacer(Modifier.height(Spacing.lg))
                MasterKeyAcknowledgeCard(
                    credentialLabel = label,
                    checked = declarationAccepted,
                    onCheckedChange = {
                        declarationAccepted = it
                        error = null
                    },
                )
            }
            Spacer(Modifier.height(Spacing.lg))
            PrimaryButton(
                text = when {
                    saving -> "Setting up…"
                    confirming -> "Confirm & create key"
                    else -> "Continue"
                },
                enabled = !saving && if (confirming) pin.isNotEmpty() && declarationAccepted else validationError == null,
                modifier = Modifier.fillMaxWidth(),
                onClick = ::submit,
            )
            Spacer(Modifier.height(Spacing.sm))
            if (confirming) {
                SecondaryButton(
                    text = "Start over",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        firstPin = null
                        pin = ""
                        error = null
                        declarationAccepted = false
                    },
                )
            } else {
                AppTextButton(
                    text = if (kind == CredentialKind.Pin) "Use a password instead" else "Use a PIN instead",
                    onClick = {
                        kind = if (kind == CredentialKind.Pin) CredentialKind.Password else CredentialKind.Pin
                        pin = ""
                        error = null
                    },
                )
            }
        }
    }
}

@Composable
private fun MasterKeyDeclarationCard(credentialLabel: String) {
    val warning = MaterialTheme.extendedColors.warning
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(Spacing.md),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = warning,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(20.dp),
            )
            Spacer(Modifier.width(Spacing.sm))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Important: Cannot be recovered if forgotten",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "DayKit encrypts your vault locally and never stores your master $credentialLabel. " +
                        "If you forget it, no one can recover it. You can reset DayKit in Settings to start over, " +
                        "which permanently erases local data.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.extendedColors.textMuted,
                )
            }
        }
    }
}

@Composable
private fun MasterKeyAcknowledgeCard(
    credentialLabel: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    AppCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = Spacing.sm, vertical = Spacing.sm),
        onClick = { onCheckedChange(!checked) },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(
                checked = checked,
                onCheckedChange = onCheckedChange,
                colors = CheckboxDefaults.colors(
                    checkedColor = MaterialTheme.colorScheme.primary,
                ),
            )
            Spacer(Modifier.width(Spacing.xs))
            Text(
                text = "I understand I cannot recover a forgotten master $credentialLabel. " +
                    "Resetting DayKit is possible in Settings (clears local data).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f).padding(end = Spacing.xs),
            )
        }
    }
}

@Composable
fun BiometricSetupScreen(
    canUseBiometric: Boolean,
    message: String?,
    onEnable: () -> Unit,
    onSkip: () -> Unit,
) {
    OnboardingScaffold(
        stepIndex = 1,
        stepCount = 3,
        icon = Icons.Rounded.Fingerprint,
        headline = "Biometric unlock",
        subtitle = if (canUseBiometric) {
            "Use your fingerprint or face to unlock DayKit tools quickly."
        } else {
            "Biometrics are unavailable on this device. You'll use your master PIN."
        },
    ) {
        AppCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Security,
                    contentDescription = null,
                    tint = if (canUseBiometric) MaterialTheme.extendedColors.success else MaterialTheme.extendedColors.textMuted,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.width(Spacing.md))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (canUseBiometric) "Ready" else "Unavailable",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (canUseBiometric) "Strong biometric detected" else "Use the master PIN on this device",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.extendedColors.textMuted,
                    )
                }
            }
        }
        message?.let {
            Spacer(Modifier.height(Spacing.sm))
            Text(it, color = MaterialTheme.extendedColors.warning, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(Spacing.xl))
        if (canUseBiometric) {
            PrimaryButton(
                text = "Enable biometric",
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = { Icon(Icons.Rounded.Fingerprint, contentDescription = null, modifier = Modifier.size(18.dp)) },
                onClick = onEnable,
            )
            Spacer(Modifier.height(Spacing.sm))
        }
        SecondaryButton(
            text = if (canUseBiometric) "Skip for now" else "Continue",
            modifier = Modifier.fillMaxWidth(),
            onClick = onSkip,
        )
    }
}

@Composable
fun PermissionGrantScreen(
    permissions: AppLockPermissionState,
    onRefresh: () -> Unit,
    onExpectActivityResult: () -> Unit = {},
    onContinue: () -> Unit = onRefresh,
) {
    val context = LocalContext.current

    fun openSettings(block: () -> android.content.Intent) {
        try {
            onExpectActivityResult()
            context.startActivity(block())
        } catch (_: ActivityNotFoundException) {
            onRefresh()
        }
    }

    OnboardingScaffold(
        stepIndex = 2,
        stepCount = 3,
        icon = Icons.Rounded.Settings,
        headline = "Optional permissions",
        subtitle = "App Lock and Focus use these to detect and cover locked apps. Everything stays on your device, and you can grant them later.",
    ) {
        AppCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
            PermissionRow(
                icon = Icons.Rounded.Apps,
                title = "Usage access",
                description = "Detect which app is in the foreground.",
                granted = permissions.usageAccess,
                onClick = { openSettings { PermissionIntents.usageAccessSettings() } },
            )
            PermissionRow(
                icon = Icons.Rounded.VisibilityOff,
                title = "Display over other apps",
                description = "Show the lock screen over a protected app.",
                granted = permissions.overlay,
                onClick = { openSettings { PermissionIntents.overlaySettings(context) } },
            )
        }
        Spacer(Modifier.height(Spacing.xl))
        PrimaryButton(
            text = if (permissions.allGranted) "Continue" else "Skip for now",
            modifier = Modifier.fillMaxWidth(),
            leadingIcon = if (permissions.allGranted) {
                { Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp)) }
            } else {
                null
            },
            onClick = {
                onRefresh()
                onContinue()
            },
        )
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    description: String,
    granted: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (granted) Modifier else Modifier.clickable(onClick = onClick))
            .padding(Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AccentIconTile(
            icon = icon,
            accent = if (granted) MaterialTheme.extendedColors.success else MaterialTheme.colorScheme.primary,
        )
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.extendedColors.textMuted)
        }
        if (granted) {
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = "Granted",
                tint = MaterialTheme.extendedColors.success,
                modifier = Modifier.size(24.dp),
            )
        } else {
            SecondaryButton(text = "Grant", onClick = onClick)
        }
    }
}
