package com.daykit.feature.settings.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daykit.AppContainer
import com.daykit.core.data.SecureSettingRepository
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.components.AccentIconTile
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.RowDivider
import com.daykit.core.designsystem.components.SectionHeader
import com.daykit.core.designsystem.extendedColors
import com.daykit.core.security.CredentialEnvelopeStore
import com.daykit.core.security.CredentialKind
import com.daykit.core.security.LockGracePeriod
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

@Composable
fun HowSecureScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenSecuritySettings: () -> Unit,
    onOpenBackupRestore: () -> Unit,
) {
    val settings = container.secureSettingRepository
    val migration by container.envelopes.migrationStatus.collectAsStateWithLifecycle()
    val credential by produceState<Pair<String, String>?>(null, container, migration) {
        value = withContext(Dispatchers.IO) {
            val repository = container.credentialRepository
            val kind = if (repository.credentialKind() == CredentialKind.Password) "Password"
                else "${repository.pinLength()}-digit PIN"
            val hardware = if (!container.envelopes.exists() && !container.sensitiveKeyManager.legacyBound()) "Legacy"
                else repository.protection()
            kind to hardware
        }
    }
    val screenshots by remember(settings) {
        settings.observeBoolean(SecureSettingRepository.KEY_SCREENSHOT_PROTECTION)
            .map<Boolean?, Boolean?> { it != false }.catch { emit(null) }
    }.collectAsStateWithLifecycle(initialValue = null)
    val keyStore by remember(settings) {
        settings.observeKeyStoreLock().catch { emit(true) }
    }.collectAsStateWithLifecycle(initialValue = null)
    val biometric by remember(container) {
        settings.observeBoolean(SecureSettingRepository.KEY_BIOMETRIC_ENABLED)
            .map<Boolean?, Boolean?> { it == true && container.biometricUnlockManager.isEnrolled() }
            .flowOn(Dispatchers.IO).catch { emit(null) }
    }.collectAsStateWithLifecycle(initialValue = null)
    val grace by remember(settings) {
        settings.observeInt(SecureSettingRepository.KEY_LOCK_GRACE_SECONDS)
            .map<Int?, Int?> { LockGracePeriod.sanitize(it) }.catch { emit(null) }
    }.collectAsStateWithLifecycle(initialValue = null)
    val export by remember(settings) {
        settings.observeString("verified_backup_at").catch { emit(null) }
    }.collectAsStateWithLifecycle(initialValue = null)
    val passwordSet by remember(container) {
        container.backupPasswordStore.observeIsSet().map<Boolean, Boolean?> { it }.catch { emit(null) }
    }.collectAsStateWithLifecycle(initialValue = null)

    SecurityOverview(
        credential = credential?.first, hardware = credential?.second, migration = migration,
        screenshots = screenshots, keyStore = keyStore, biometric = biometric, grace = grace,
        lastExport = export?.toLongOrNull(), passwordSet = passwordSet,
        onBack = onBack, onSettings = onOpenSecuritySettings, onBackups = onOpenBackupRestore,
    )
}

@Composable
internal fun SecurityOverview(
    credential: String?, hardware: String?, migration: String,
    screenshots: Boolean?, keyStore: Boolean?, biometric: Boolean?, grace: Int?,
    lastExport: Long?, passwordSet: Boolean?,
    onBack: () -> Unit, onSettings: () -> Unit, onBackups: () -> Unit,
) {
    val accents = MaterialTheme.extendedColors.accents
    val largeText = LocalDensity.current.fontScale > 1.3f
    val hardwareVerified = hardware == "StrongBox" || hardware == "TEE" || hardware == "Hardware"
    val migrationLabel = when (migration) {
        "Verified" -> "Credential verified"
        CredentialEnvelopeStore.PROTECTED -> "Protection active"
        "Recovery required" -> "Recovery required"
        "Legacy storage" -> "Legacy protection"
        "Upgrading credential protection…" -> "Upgrading protection…"
        else -> "Verification pending"
    }
    val guidance = when (migration) {
        "Verified" -> null
        CredentialEnvelopeStore.PROTECTED -> "DayKit will finish verification during normal use."
        "Recovery required" -> "Keep your app data. If you can still unlock, make and verify a backup before resetting."
        "Legacy storage" -> "Your current credential still works. Automatic upgrades are not enabled in this version."
        "Upgrading credential protection…" -> null
        else -> migration
    }
    SettingsSubPage(title = "How Secure Is DayKit?", onBack = onBack) {
        item("device") {
            Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
                .background(Brush.linearGradient(listOf(Color(0xFF102640), Color(0xFF0B4655), Color(0xFF08645F))))) {
                Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 8.dp, top = 14.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("ON THIS DEVICE", style = MaterialTheme.typography.labelSmall,
                            letterSpacing = 1.6.sp, color = Color(0xFF8FEAD9))
                        Text("Encrypted", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                        Text(listOfNotNull(credential, hardware.takeIf { hardwareVerified }).joinToString("  ·  "),
                            style = MaterialTheme.typography.bodyMedium, color = Color(0xFFE1F5F6))
                    }
                    ShieldArtwork(compact = largeText)
                }
                HorizontalDivider(color = Color.White.copy(alpha = .16f))
                val ready = migration == "Verified" || migration == CredentialEnvelopeStore.PROTECTED
                Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(if (ready) Icons.Rounded.CheckCircle else Icons.Rounded.Info, null,
                            tint = if (ready) Color(0xFF83F1C4) else Color(0xFFFFD38B), modifier = Modifier.size(18.dp))
                        Text(migrationLabel, style = MaterialTheme.typography.labelLarge, color = Color.White)
                    }
                    guidance?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color.White) }
                    if (hardware != null && !hardwareVerified && !migration.startsWith("PIN migration paused")) {
                        Text("Hardware protection unverified. Use a long master password.",
                            style = MaterialTheme.typography.bodySmall, color = Color(0xFFFFDFAD))
                    }
                }
            }
        }
        item("controls") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SectionHeader("Your protection", modifier = Modifier.weight(1f), topPadding = 0.dp)
                TextButton(onClick = onSettings) { Text("Manage") }
            }
            AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                val controls = listOf(
                    Control(Icons.Rounded.Key, accents.indigo, "Key Store lock", keyStore.onOff()),
                    Control(Icons.Rounded.Fingerprint, accents.teal, "Fingerprint", biometric.onOff()),
                    Control(Icons.Rounded.VisibilityOff, accents.blue, "Block screenshots", screenshots.onOff()),
                    Control(Icons.Rounded.Timer, accents.orange, "Auto-lock", when (grace) {
                        null -> "Checking…"
                        0 -> "Immediate"
                        60 -> "1 min"
                        else -> "$grace sec"
                    }),
                )
                controls.chunked(if (largeText) 1 else 2).forEachIndexed { index, pair ->
                    if (index > 0) RowDivider(startIndent = 0.dp)
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        pair.forEachIndexed { column, control ->
                            if (column > 0) VerticalDivider(thickness = 0.5.dp, color = MaterialTheme.extendedColors.divider)
                            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AccentIconTile(control.icon, control.color, size = 30.dp, iconSize = 18.dp)
                                    Text(control.value, style = MaterialTheme.typography.titleMedium)
                                }
                                Text(control.label, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.extendedColors.textMuted)
                            }
                        }
                    }
                }
            }
        }
        item("backup") {
            AppCard(Modifier.fillMaxWidth(), onClick = onBackups, contentPadding = PaddingValues(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AccentIconTile(Icons.Rounded.Backup, accents.blue, size = 42.dp, iconSize = 24.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Encrypted backups", style = MaterialTheme.typography.titleMedium)
                        Text(when {
                            passwordSet == false -> "Set up a backup password"
                            lastExport != null -> "Last export · " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(lastExport))
                            passwordSet == true -> "Password set · Create a backup"
                            else -> "Open Backup & Restore"
                        }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.extendedColors.textMuted)
                    }
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.extendedColors.textMuted)
                }
            }
        }
        item("learn") { SectionHeader("How it works") }
        item("guide") {
            AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(0.dp)) {
                GuideRow(Icons.Rounded.EnhancedEncryption, accents.teal, "What’s encrypted?") {
                    Diagram(Icons.Rounded.Key, "Key Store", Icons.Rounded.Description, "Notes", Icons.Rounded.FolderSpecial, "Vault")
                    Detail("SQLCipher encrypts the local database. AES-256-GCM protects saved secrets and notes. Each vault file has its own key.")
                    Detail("Argon2id strengthens your PIN or password. StrongBox and TEE are hardware protections for keys on supported phones.")
                }
                RowDivider(startIndent = 50.dp)
                GuideRow(Icons.Rounded.PhonelinkLock, accents.indigo, "When does DayKit lock?") {
                    Detail("Turning off the screen locks DayKit. Key Store, Secure Notes and File Vault lock immediately in the background and block capture even when general screenshots are allowed.")
                    Detail("With Key Store lock on, confirm your identity once each time you open it. Repeated wrong attempts trigger longer waits.")
                    Detail("In Security & Privacy, choose when copied secrets clear from the clipboard and review failed unlock attempts.")
                }
                RowDivider(startIndent = 50.dp)
                GuideRow(Icons.Rounded.CloudDone, accents.blue, "Can I test a backup safely?") {
                    Diagram(Icons.Rounded.Lock, "Decrypt", Icons.Rounded.FactCheck, "Trial restore", Icons.Rounded.Done, "Review")
                    Detail("DayKit encrypts backups before saving them locally or uploading them to Drive. Scheduled backups need an unlocked session.")
                    Detail("Choose Verify & restore for a local or Drive backup. Enter its separate password and tap Done after the trial to keep your data unchanged.")
                    Detail("Restoring requires confirmation. DayKit checks storage, keeps existing and trashed records, and rolls back interrupted changes. Replacing preferences is optional.")
                    TextButton(onClick = onBackups) { Text("Open Backup & Restore") }
                }
                RowDivider(startIndent = 50.dp)
                GuideRow(Icons.Rounded.Key, accents.orange, "Forgot your PIN or password?") {
                    Detail("DayKit can’t recover your master PIN or password. If fingerprint unlock still works, create and verify a backup first.")
                    Detail("Resetting deletes local data. You’ll need your backup file and its separate password to restore it.")
                }
                RowDivider(startIndent = 50.dp)
                GuideRow(Icons.Rounded.GppMaybe, accents.purple, "What are the limits?") {
                    Detail("Someone using an unlocked phone or a malicious keyboard could see private information. App Lock doesn’t encrypt other apps.")
                    Detail("Use a unique backup password and protect your Google account with two-step verification. Keep both passwords private.")
                }
            }
        }
    }
}

private fun Boolean?.onOff() = when (this) {
    true -> "On"
    false -> "Off"
    null -> "Checking…"
}

private data class Control(val icon: ImageVector, val color: Color, val label: String, val value: String)

@Composable
private fun ShieldArtwork(compact: Boolean) {
    Box(Modifier.size(if (compact) 64.dp else 108.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val u = size.minDimension / 100f
            val mint = Color(0xFF87F6DB)
            drawCircle(Brush.radialGradient(listOf(mint.copy(alpha = .24f), Color.Transparent)))
            for (radius in listOf(36f, 46f)) drawCircle(mint.copy(alpha = .22f), radius * u, style = Stroke(u * .7f))
            for ((x, y) in listOf(12f to 24f, 86f to 79f, 80f to 30f)) {
                drawCircle(mint, 1.8f * u, Offset(x * u, y * u))
            }
            val shield = Path().apply {
                moveTo(50*u, 16*u)
                quadraticTo(65*u, 25*u, 78*u, 26*u)
                lineTo(78*u, 46*u)
                cubicTo(78*u, 64*u, 66*u, 77*u, 50*u, 84*u)
                cubicTo(34*u, 77*u, 22*u, 64*u, 22*u, 46*u)
                lineTo(22*u, 26*u)
                quadraticTo(35*u, 25*u, 50*u, 16*u)
                close()
            }
            drawPath(shield, Brush.linearGradient(listOf(Color(0xFFB0FFEB), Color(0xFF33DCB1), Color(0xFF018B85))))
            drawPath(shield, Color.White.copy(alpha = .63f), style = Stroke(1.4f*u))
        }
        Icon(Icons.Rounded.Lock, null, tint = Color(0xFF07454C), modifier = Modifier.size(if (compact) 18.dp else 29.dp))
    }
}

@Composable
private fun GuideRow(icon: ImageVector, accent: Color, title: String, content: @Composable ColumnScope.() -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().semantics { stateDescription = if (expanded) "Expanded" else "Collapsed" }
        .clickable(role = Role.Button) { expanded = !expanded }.padding(horizontal = Spacing.lg, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = accent, modifier = Modifier.size(22.dp))
        Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null,
            tint = MaterialTheme.extendedColors.textMuted)
    }
    AnimatedVisibility(visible = expanded) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

@Composable
private fun Detail(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun Diagram(first: ImageVector, a: String, second: ImageVector, b: String, third: ImageVector, c: String) {
    val accent = MaterialTheme.extendedColors.accents.teal
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        listOf(first to a, second to b, third to c).forEach { (icon, label) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(42.dp).background(accent.copy(alpha = .13f), CircleShape), contentAlignment = Alignment.Center) {
                    Icon(icon, null, tint = accent, modifier = Modifier.size(22.dp))
                }
                Text(label, style = MaterialTheme.typography.labelMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
    }
}
