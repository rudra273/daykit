@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.daykit.feature.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.EnhancedEncryption
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.NoEncryption
import androidx.compose.material.icons.rounded.PhonelinkLock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daykit.AppContainer
import com.daykit.core.data.SecureSettingRepository
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.components.AccentIconTile
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.PrimaryButton
import com.daykit.core.designsystem.components.RowDivider
import com.daykit.core.designsystem.components.SecondaryButton
import com.daykit.core.designsystem.components.SectionHeader
import com.daykit.core.designsystem.extendedColors
import com.daykit.core.security.CredentialEnvelopeStore
import com.daykit.core.security.CredentialKind
import com.daykit.core.security.LockGracePeriod
import kotlinx.coroutines.flow.catch

@Composable
fun HowSecureScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenSecuritySettings: () -> Unit,
    onOpenBackupRestore: () -> Unit,
) {
    val accents = MaterialTheme.extendedColors.accents
    val credentialKind = remember { container.credentialRepository.credentialKind() }
    val pinLength = remember { container.credentialRepository.pinLength() }
    val migration by container.envelopes.migrationStatus.collectAsStateWithLifecycle()
    val protection = remember(migration) {
        if (!container.envelopes.exists() && !container.sensitiveKeyManager.legacyBound()) "Legacy"
        else container.credentialRepository.protection()
    }
    val hardwareBound = protection == "StrongBox" || protection == "TEE"
    val verifiedAt by remember(container) {
        container.secureSettingRepository.observeString("verified_backup_at").catch { emit(null) }
    }.collectAsStateWithLifecycle(initialValue = null)

    val screenshotProtection by remember(container) {
        container.secureSettingRepository
            .observeBoolean(SecureSettingRepository.KEY_SCREENSHOT_PROTECTION)
            .catch { emit(true) }
    }.collectAsStateWithLifecycle(initialValue = true)

    val lockGraceSeconds by remember(container) {
        container.secureSettingRepository
            .observeInt(SecureSettingRepository.KEY_LOCK_GRACE_SECONDS)
            .catch { emit(LockGracePeriod.DEFAULT_SECONDS) }
    }.collectAsStateWithLifecycle(initialValue = LockGracePeriod.DEFAULT_SECONDS)

    val backupPasswordSet by remember(container) {
        container.backupPasswordStore
            .observeIsSet()
            .catch { emit(false) }
    }.collectAsStateWithLifecycle(initialValue = false)

    val effectiveGrace = LockGracePeriod.sanitize(lockGraceSeconds)
    val screenshotsBlocked = screenshotProtection != false
    val isPassword = credentialKind == CredentialKind.Password

    SettingsSubPage(title = "How Secure Is DayKit?", onBack = onBack) {
        // 1. Hero summary
        item(key = "hero") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AccentIconTile(
                        icon = Icons.Rounded.VerifiedUser,
                        accent = accents.green,
                        size = 44.dp,
                        iconSize = 24.dp,
                    )
                    Spacer(Modifier.width(Spacing.md))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Encrypted on this device",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Multi-layer encryption on your device",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.extendedColors.textMuted,
                        )
                    }
                }
                Spacer(Modifier.height(Spacing.md))
                Text(
                    text = "DayKit has no cloud servers, no accounts, and no trackers. Your Key Store, " +
                        "Secure Notes, and File Vault are encrypted directly on your phone using proven, " +
                        "authenticated encryption tied to your master credential.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.extendedColors.textMuted,
                )
            }
        }

        // 2. Live posture on this device
        item(key = "posture-header") { SectionHeader("Your current protection") }
        item(key = "posture-card") {
            AppCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                PostureRow(
                    title = "Master credential",
                    detail = if (isPassword) {
                        "Master password"
                    } else {
                        "$pinLength-digit PIN — switch to a password in Security for max strength"
                    },
                    pillText = if (isPassword) "Password" else "PIN",
                    ok = isPassword || pinLength >= 6,
                )
                RowDivider(startIndent = Spacing.lg)
                PostureRow(
                    title = "Hardware key binding",
                    detail = if (hardwareBound) {
                        "Verified Android Keystore protection · $protection"
                    } else {
                        "Hardware protection unverified. Use a long master password."
                    },
                    pillText = protection,
                    ok = hardwareBound,
                )
                RowDivider(startIndent = Spacing.lg)
                PostureRow(
                    title = "Credential migration",
                    detail = migration,
                    pillText = when (migration) {
                        "Verified" -> "Verified"
                        CredentialEnvelopeStore.PROTECTED -> "Protected"
                        else -> "Pending"
                    },
                    ok = migration == "Verified",
                )
                RowDivider(startIndent = Spacing.lg)
                PostureRow(
                    title = "Sensitive screens",
                    detail = "Capture blocked and immediate background lock for Key Store, File Vault and Secure Notes",
                    pillText = "On", ok = true,
                )
                RowDivider(startIndent = Spacing.lg)
                PostureRow(
                    title = "General screenshot protection",
                    detail = if (screenshotsBlocked) {
                        "FLAG_SECURE blocks screenshots and screen recording"
                    } else {
                        "Screenshots are currently allowed — turn on in Security & Privacy"
                    },
                    pillText = if (screenshotsBlocked) "Protected" else "Off",
                    ok = screenshotsBlocked,
                )
                RowDivider(startIndent = Spacing.lg)
                PostureRow(
                    title = "Auto-Lock window",
                    detail = "Master key is wiped from memory on screen-off and ${LockGracePeriod.label(effectiveGrace).lowercase()}",
                    pillText = if (effectiveGrace <= 10) "Tight" else "Relaxed",
                    ok = effectiveGrace <= 10,
                )
                RowDivider(startIndent = Spacing.lg)
                PostureRow(
                    title = "Encrypted backup",
                    detail = if (backupPasswordSet) {
                        "${verifiedAt?.toLongOrNull()?.let { "Last verified export · " + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it)) } ?: "Password set. No verified export yet."}"
                    } else {
                        "Not set up yet — losing your phone or forgetting your key means data loss"
                    },
                    pillText = if (backupPasswordSet) "Set" else "Not set",
                    ok = backupPasswordSet && verifiedAt != null,
                )
            }
        }

        // 3. What DayKit uses under the hood
        item(key = "stack-header") { SectionHeader("What DayKit uses") }
        item(key = "stack-card") {
            AppCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                SecurityFeatureRow(
                    icon = Icons.Rounded.EnhancedEncryption,
                    accent = accents.indigo,
                    title = "AES-256-GCM authenticated encryption",
                    body = "Key Store secrets, Secure Notes, and wrapped keys use 256-bit AES-GCM with 128-bit authentication tags and per-field context binding so tampering is immediately detected.",
                )
                RowDivider()
                SecurityFeatureRow(
                    icon = Icons.Rounded.PhonelinkLock,
                    accent = accents.blue,
                    title = "Argon2id + Hardware Binding",
                    body = "Argon2id uses 64 MiB and three iterations. New credentials also use an Android Keystore key. See the verified security level above.",
                )
                RowDivider()
                SecurityFeatureRow(
                    icon = Icons.Rounded.Memory,
                    accent = accents.teal,
                    title = "Memory-only Master Sensitive Key",
                    body = "A random 256-bit key protects your vault. DayKit clears its cached key on lock. Operations already running may briefly hold copies.",
                )
                RowDivider()
                SecurityFeatureRow(
                    icon = Icons.Rounded.Storage,
                    accent = accents.cyan,
                    title = "SQLCipher encrypted database",
                    body = "The entire local Room database is encrypted at rest with SQLCipher using a randomly generated 256-bit passphrase wrapped inside Android Keystore.",
                )
                RowDivider()
                SecurityFeatureRow(
                    icon = Icons.Rounded.FolderSpecial,
                    accent = accents.purple,
                    title = "Streaming AES-256-GCM-HKDF (Google Tink)",
                    body = "File Vault encrypts every photo and video in 1 MiB authenticated chunks, each file with its own unique 256-bit data key protected by your MSK.",
                )
                RowDivider()
                SecurityFeatureRow(
                    icon = Icons.Rounded.Fingerprint,
                    accent = accents.green,
                    title = "Strong Biometric Guard (optional)",
                    body = "When enabled, Fingerprint unlock uses an Android Keystore key that requires a fresh strong biometric per unlock and permanently invalidates if a new fingerprint is enrolled.",
                )
                RowDivider()
                SecurityFeatureRow(
                    icon = Icons.Rounded.CloudDone,
                    accent = accents.blue,
                    title = "Zero-knowledge encrypted backups",
                    body = "Backups are encrypted on your device with Argon2id + AES-256-GCM using your separate backup password before saving or uploading. DayKit uses the drive.file permission for files it creates or you explicitly share with it.",
                )
                RowDivider()
                SecurityFeatureRow(
                    icon = Icons.Rounded.VisibilityOff,
                    accent = accents.orange,
                    title = "Active attack defenses",
                    body = "Includes escalating wrong-PIN lockouts (up to 30 min using a tamper-resistant boot clock), failed attempt log, overlay-hijack blocking, screenshot blocking, and best-effort clipboard clearing.",
                )
            }
        }

        // 4. Our stance: Forgotten master key
        item(key = "forgot-header") { SectionHeader("If you forget your master key") }
        item(key = "forgot-card") {
            val warning = MaterialTheme.extendedColors.warning
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.Top) {
                    AccentIconTile(icon = Icons.Rounded.WarningAmber, accent = warning)
                    Spacer(Modifier.width(Spacing.md))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Text(
                            text = "If you forget your master credential",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "DayKit cannot retrieve your PIN or password. If biometric unlock still works, use it to make and verify an encrypted backup before resetting.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.extendedColors.textMuted,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "• Reset is possible: You can reset DayKit in Settings → Security & Privacy → Reset DayKit (or Android Settings → Apps → DayKit → Clear data). Resetting permanently deletes all local data so you can start over.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "• Recovery via backup: If you turned on encrypted backups and still remember your backup password, you can restore your data after resetting.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        // 5. Honest transparency: Can DayKit be hacked? / Weak points
        item(key = "hackable-header") { SectionHeader("Can DayKit be hacked? Honest limits") }
        item(key = "hackable-card") {
            AppCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                Column(
                    modifier = Modifier.padding(Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.GppMaybe,
                            contentDescription = null,
                            tint = MaterialTheme.extendedColors.warning,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(Spacing.sm))
                        Text(
                            text = "No software is 100% unhackable",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Text(
                        text = "Modern AES-256-GCM and Argon2id have no known cryptographic shortcut, but real-world security always has weak points outside the math. Here is where you should stay alert:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.extendedColors.textMuted,
                    )
                }
                RowDivider(startIndent = Spacing.lg)
                RiskPointRow(
                    title = "Weak or predictable master key",
                    body = "A simple PIN (like 123456 or a birthday), reusing your phone unlock PIN, or someone watching you type it can open everything.",
                )
                RowDivider(startIndent = Spacing.lg)
                RiskPointRow(
                    title = "Malware, spyware, or rooted phones",
                    body = "If your phone is infected with spyware, a malicious keyboard, or root-level malware while DayKit is unlocked, an attacker could record keystrokes or read active memory.",
                )
                RowDivider(startIndent = Spacing.lg)
                RiskPointRow(
                    title = "Compromised Google account + weak backup password",
                    body = "Google Drive backups are encrypted before upload, but unlike your on-device PIN, a cloud backup file isn't tied to your phone's hardware chip. If someone breaks into your Google account AND your backup password is weak, they could try guessing it offline.",
                )
                RowDivider(startIndent = Spacing.lg)
                RiskPointRow(
                    title = "Unlocked device & long Auto-Lock",
                    body = "Handing someone your unlocked phone while DayKit is open (or with Screenshot Protection turned off) exposes whatever is on screen until Auto-Lock runs.",
                )
                RowDivider(startIndent = Spacing.lg)
                RiskPointRow(
                    title = "App Lock is a deterrent, not encryption",
                    body = "Android limits what one app can do to another. Someone with physical access may bypass App Lock via Safe Mode or revoking permissions, and App Lock does not encrypt the locked apps' own data.",
                )
            }
        }

        // 6. User best practices
        item(key = "best-practices-header") { SectionHeader("How to keep your vault safe") }
        item(key = "best-practices-card") {
            AppCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                SecurityFeatureRow(
                    icon = Icons.Rounded.NoEncryption,
                    accent = accents.red,
                    title = "Never share your master key or backup password",
                    body = "Do not share your master PIN, master password, or backup password with anyone — including anyone claiming to be support. DayKit will never ask for them.",
                )
                RowDivider()
                SecurityFeatureRow(
                    icon = Icons.Rounded.AccountCircle,
                    accent = accents.blue,
                    title = "Use a secure Google account",
                    body = "If you enable Google Drive backup, use a Google account protected with a strong unique password and 2-Step Verification (2FA), and avoid leaving it signed in on shared devices.",
                )
                RowDivider()
                SecurityFeatureRow(
                    icon = Icons.Rounded.Key,
                    accent = accents.indigo,
                    title = "Pick strong, separate secrets",
                    body = "Use a long master passphrase or an unpredictable PIN. Eight digits are recommended. Use a separate backup passphrase of at least 15 characters. Write your backup password on paper in a safe physical place.",
                )
                RowDivider()
                SecurityFeatureRow(
                    icon = Icons.Rounded.Security,
                    accent = accents.green,
                    title = "Keep your device & settings tight",
                    body = "Keep Android security patches up to date, avoid untrusted keyboards or unknown APKs, keep Screenshot Protection ON, and keep Auto-Lock at 10 seconds or Immediate.",
                )
            }
        }

        // 7. Quick action buttons
        item(key = "actions") {
            Spacer(Modifier.height(Spacing.xs))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                PrimaryButton(
                    text = "Security Settings",
                    modifier = Modifier.weight(1f),
                    leadingIcon = { Icon(Icons.Rounded.Shield, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = onOpenSecuritySettings,
                )
                SecondaryButton(
                    text = "Backup & Restore",
                    modifier = Modifier.weight(1f),
                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    onClick = onOpenBackupRestore,
                )
            }
        }
    }
}

@Composable
private fun PostureRow(
    title: String,
    detail: String,
    pillText: String,
    ok: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.extendedColors.textMuted,
            )
        }
        Spacer(Modifier.width(Spacing.sm))
        StatusPill(text = pillText, ok = ok)
    }
}

@Composable
private fun SecurityFeatureRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    body: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(Spacing.lg),
        verticalAlignment = Alignment.Top,
    ) {
        AccentIconTile(icon = icon, accent = accent)
        Spacer(Modifier.width(Spacing.md))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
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
private fun RiskPointRow(
    title: String,
    body: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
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
