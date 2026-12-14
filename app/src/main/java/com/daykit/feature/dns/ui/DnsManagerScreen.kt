package com.daykit.feature.dns.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.GppMaybe
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.daykit.core.data.AppPreferences
import com.daykit.core.designsystem.MinTouchTarget
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.asAccentContainer
import com.daykit.core.designsystem.components.AccentIconTile
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.AppTextField
import com.daykit.core.designsystem.components.AppTopBar
import com.daykit.core.designsystem.components.FilterChipButton
import com.daykit.core.designsystem.components.PrimaryButton
import com.daykit.core.designsystem.components.SecondaryButton
import com.daykit.core.designsystem.components.SectionHeader
import com.daykit.core.designsystem.extendedColors
import com.daykit.feature.dns.data.DnsAccentKey
import com.daykit.feature.dns.data.DnsCatalog
import com.daykit.feature.dns.data.DnsCategory
import com.daykit.feature.dns.data.DnsProviderEntry
import com.daykit.feature.dns.data.PrivateDnsMode
import com.daykit.feature.dns.data.PrivateDnsStatus
import com.daykit.feature.dns.data.PrivateDnsStatusReader
import com.daykit.feature.dns.data.SavedCustomDns
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val PRIVATE_DNS_SETTINGS_ACTION = "android.settings.PRIVATE_DNS_SETTINGS"

@Composable
fun DnsManagerScreen(
    onBack: (() -> Unit)?,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var status by remember { mutableStateOf(PrivateDnsStatusReader.read(context)) }
    var selectedCategory by rememberSaveable { mutableStateOf(DnsCategory.All) }
    var customLabel by rememberSaveable { mutableStateOf("") }
    var customDns by rememberSaveable { mutableStateOf("") }

    val customHostsJson by AppPreferences.rememberPreference(AppPreferences.KEY_DNS_CUSTOM_HOSTS) {
        AppPreferences.dnsCustomHostsJson
    }
    val savedCustomHosts = remember(customHostsJson) {
        DnsCatalog.parseCustomHosts(customHostsJson)
    }
    val filteredProviders = remember(selectedCategory) {
        DnsCatalog.filter(selectedCategory)
    }

    // Refresh live Private DNS status whenever the user returns from Android Settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                status = PrivateDnsStatusReader.read(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun snack(text: String) {
        scope.launch { snackbarHostState.showSnackbar(text) }
    }

    fun copyDns(hostname: String, label: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        if (clipboard == null) {
            snack("Clipboard unavailable on this device.")
            return
        }
        clipboard.setPrimaryClip(ClipData.newPlainText("DayKit DNS", hostname))
        snack("$label copied — paste it into Private DNS.")
    }

    fun openPrivateDnsSettings() {
        (context.applicationContext as? com.daykit.DayKitApplication)
            ?.container?.sensitiveKeyManager?.expectingActivityResult = true
        val text = if (context.openSettings(PRIVATE_DNS_SETTINGS_ACTION)) {
            "Private DNS settings opened."
        } else if (context.openSettings(Settings.ACTION_WIRELESS_SETTINGS)) {
            "Network settings opened. Look for Private DNS."
        } else if (context.openSettings(Settings.ACTION_SETTINGS)) {
            "Settings opened. Search for Private DNS."
        } else {
            "Couldn't open Android Settings on this device."
        }
        snack(text)
    }

    fun saveCustomHost(label: String, hostname: String) {
        val cleanHost = hostname.trim().lowercase(java.util.Locale.ROOT)
        if (!isValidPrivateDnsHost(cleanHost)) return
        val cleanLabel = label.trim().ifBlank { cleanHost }
        val updated = listOf(SavedCustomDns(cleanLabel, cleanHost)) +
            savedCustomHosts.filterNot { it.hostname.equals(cleanHost, ignoreCase = true) }
        AppPreferences.dnsCustomHostsJson = DnsCatalog.serializeCustomHosts(updated.take(12))
        customLabel = ""
        customDns = ""
        snack("Saved $cleanLabel")
    }

    fun deleteCustomHost(hostname: String) {
        val updated = savedCustomHosts.filterNot { it.hostname.equals(hostname, ignoreCase = true) }
        AppPreferences.dnsCustomHostsJson = DnsCatalog.serializeCustomHosts(updated)
    }

    val activeHostname = status.hostname
    val matchedActiveProvider = remember(activeHostname) { DnsCatalog.findByHostname(activeHostname) }
    val matchedCustomHost = remember(activeHostname, savedCustomHosts) {
        activeHostname?.let { host -> savedCustomHosts.firstOrNull { it.hostname.equals(host, ignoreCase = true) } }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { AppTopBar(title = "DNS Manager", onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = Spacing.lg,
                    end = Spacing.lg,
                    top = Spacing.md,
                    bottom = Spacing.xxl,
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                // Live Private DNS Status + Setup Hero
                item(key = "dns-status-hero") {
                    DnsStatusHeroCard(
                        status = status,
                        activeProviderLabel = matchedActiveProvider?.name ?: matchedCustomHost?.label,
                        onOpenSettings = ::openPrivateDnsSettings,
                    )
                }

                // Providers section + category filter bar
                item(key = "providers-header") {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        SectionHeader("Providers")
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            DnsCategory.entries.forEach { category ->
                                val count = DnsCatalog.filter(category).size
                                FilterChipButton(
                                    text = "${category.label} ($count)",
                                    selected = selectedCategory == category,
                                    onClick = { selectedCategory = category },
                                )
                            }
                        }
                    }
                }

                items(filteredProviders, key = { it.id }) { provider ->
                    val isActive = status.mode == PrivateDnsMode.Custom &&
                        activeHostname != null &&
                        (
                            provider.hostname.equals(activeHostname, ignoreCase = true) ||
                                provider.aliases.any { it.equals(activeHostname, ignoreCase = true) }
                            )
                    ProviderCard(
                        provider = provider,
                        isActive = isActive,
                        onCopy = { copyDns(provider.hostname, provider.name) },
                    )
                }

                // Saved Custom Hosts (if any)
                if (savedCustomHosts.isNotEmpty()) {
                    item(key = "saved-custom-header") {
                        SectionHeader("Saved custom DNS")
                    }
                    items(savedCustomHosts, key = { "saved-${it.hostname}" }) { saved ->
                        val isActive = status.mode == PrivateDnsMode.Custom &&
                            saved.hostname.equals(activeHostname, ignoreCase = true)
                        SavedCustomHostCard(
                            item = saved,
                            isActive = isActive,
                            onCopy = { copyDns(saved.hostname, saved.label) },
                            onDelete = { deleteCustomHost(saved.hostname) },
                        )
                    }
                }

                // Add / Copy Custom DNS card
                item(key = "custom-dns-form") {
                    AppCard {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AccentIconTile(
                                icon = Icons.Rounded.Dns,
                                accent = MaterialTheme.extendedColors.accents.purple,
                                size = 40.dp,
                                iconSize = 22.dp,
                            )
                            Spacer(Modifier.width(Spacing.md))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "Custom DNS",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Save personal NextDNS, Control D, or any DoT hostname.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.extendedColors.textMuted,
                                )
                            }
                        }
                        Spacer(Modifier.height(Spacing.md))
                        AppTextField(
                            value = customLabel,
                            onValueChange = { customLabel = it.take(40) },
                            placeholder = "e.g. NextDNS Personal (optional)",
                            label = "Label",
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        val customDnsValid = isValidPrivateDnsHost(customDns)
                        val customDnsError = customDns.isNotBlank() && !customDnsValid
                        AppTextField(
                            value = customDns,
                            onValueChange = { customDns = it.trim().lowercase(java.util.Locale.ROOT) },
                            placeholder = "abc123.dns.nextdns.io",
                            label = "Provider hostname",
                            isError = customDnsError,
                            supportingText = if (customDnsError) {
                                "Enter a valid hostname (e.g. dns.example.com), not a URL or IP address."
                            } else {
                                null
                            },
                        )
                        Spacer(Modifier.height(Spacing.md))
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            SecondaryButton(
                                text = "Copy",
                                enabled = customDnsValid,
                                modifier = Modifier.weight(1f),
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.ContentCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                onClick = { copyDns(customDns, customLabel.ifBlank { "Custom DNS" }) },
                            )
                            PrimaryButton(
                                text = "Save",
                                enabled = customDnsValid,
                                modifier = Modifier.weight(1f),
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.BookmarkAdd,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                onClick = { saveCustomHost(customLabel, customDns) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DnsStatusHeroCard(
    status: PrivateDnsStatus,
    activeProviderLabel: String?,
    onOpenSettings: () -> Unit,
) {
    val ext = MaterialTheme.extendedColors
    val (icon, accent, title, subtitle) = when (status.mode) {
        PrivateDnsMode.Custom -> Quad(
            Icons.Rounded.VerifiedUser,
            ext.success,
            activeProviderLabel?.let { "Protected · $it" } ?: "Private DNS active",
            "Encrypted DNS-over-TLS is active in Android Settings.",
        )
        PrivateDnsMode.Automatic -> Quad(
            Icons.Rounded.Security,
            MaterialTheme.colorScheme.primary,
            "Private DNS: Automatic",
            "Uses encrypted DNS when supported. Pick a provider below for ad blocking or strict privacy.",
        )
        PrivateDnsMode.Off -> Quad(
            Icons.Rounded.GppMaybe,
            ext.warning,
            "Private DNS is off",
            "Copy a provider below and paste it into Private DNS to encrypt lookups.",
        )
        PrivateDnsMode.Unknown -> Quad(
            Icons.Rounded.Security,
            MaterialTheme.colorScheme.primary,
            "Private DNS",
            "Encrypted DNS applied natively in Android Settings.",
        )
    }

    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AccentIconTile(
                icon = icon,
                accent = accent,
                size = 44.dp,
                iconSize = 24.dp,
            )
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textMuted,
                )
            }
        }

        if (status.mode == PrivateDnsMode.Custom && !status.hostname.isNullOrBlank()) {
            Spacer(Modifier.height(Spacing.sm))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .background(ext.success.asAccentContainer())
                    .padding(horizontal = Spacing.md, vertical = Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = ext.success,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = status.hostname,
                    style = MaterialTheme.typography.labelMedium,
                    fontFamily = FontFamily.Monospace,
                    color = ext.success,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.height(Spacing.md))
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            modifier = Modifier.fillMaxWidth(),
        ) {
            DnsBadgePill(
                icon = Icons.Rounded.VerifiedUser,
                label = "No VPN",
                accent = ext.accents.green,
            )
            DnsBadgePill(
                icon = Icons.Rounded.Security,
                label = "System Native",
                accent = MaterialTheme.colorScheme.primary,
            )
            DnsBadgePill(
                icon = Icons.Rounded.Lock,
                label = "DoT Encrypted",
                accent = ext.accents.teal,
            )
        }
        Spacer(Modifier.height(Spacing.md))
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            modifier = Modifier
                .fillMaxWidth()
                .background(ext.inputField, MaterialTheme.shapes.small)
                .padding(horizontal = Spacing.sm, vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StepPill(number = 1, text = "Copy host", modifier = Modifier.weight(1f))
            StepPill(number = 2, text = "Open DNS", modifier = Modifier.weight(1f))
            StepPill(number = 3, text = "Paste & save", modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.height(Spacing.md))
        PrimaryButton(
            text = "Open Private DNS settings",
            modifier = Modifier.fillMaxWidth(),
            leadingIcon = {
                Icon(
                    Icons.AutoMirrored.Rounded.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            },
            onClick = onOpenSettings,
        )
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

@Composable
private fun DnsBadgePill(
    icon: ImageVector,
    label: String,
    accent: Color,
) {
    Row(
        modifier = Modifier
            .background(accent.asAccentContainer(), RoundedCornerShape(999.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(12.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            maxLines = 1,
        )
    }
}

@Composable
private fun StepPill(
    number: Int,
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .background(MaterialTheme.colorScheme.primary.asAccentContainer(), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "$number",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ActivePill() {
    val success = MaterialTheme.extendedColors.success
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(success.asAccentContainer())
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = "Active",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = success,
            maxLines = 1,
        )
    }
}

@Composable
private fun ProviderCard(
    provider: DnsProviderEntry,
    isActive: Boolean,
    onCopy: () -> Unit,
) {
    val accent = providerAccentColor(provider.accent)
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AccentIconTile(icon = Icons.Rounded.Dns, accent = accent, size = 40.dp, iconSize = 22.dp)
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    Text(
                        text = provider.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isActive) ActivePill()
                }
                Text(
                    text = provider.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.extendedColors.textMuted,
                )
            }
        }
        Spacer(Modifier.height(Spacing.md))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.extendedColors.inputField, MaterialTheme.shapes.small)
                .padding(start = Spacing.md, end = Spacing.xs, top = Spacing.xs, bottom = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = provider.hostname,
                style = MaterialTheme.typography.bodyMedium,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = {
                    copied = true
                    onCopy()
                },
                modifier = Modifier.size(MinTouchTarget),
            ) {
                Icon(
                    imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                    contentDescription = "Copy ${provider.hostname}",
                    tint = if (copied) MaterialTheme.extendedColors.success else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

@Composable
private fun SavedCustomHostCard(
    item: SavedCustomDns,
    isActive: Boolean,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
) {
    val ext = MaterialTheme.extendedColors
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }
    AppCard(contentPadding = PaddingValues(start = Spacing.md, end = Spacing.xs, top = 12.dp, bottom = 12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AccentIconTile(
                icon = Icons.Rounded.Dns,
                accent = ext.accents.purple,
                size = 38.dp,
                iconSize = 20.dp,
            )
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isActive) ActivePill()
                }
                Text(
                    text = item.hostname,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = ext.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = {
                    copied = true
                    onCopy()
                },
            ) {
                Icon(
                    imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                    contentDescription = "Copy ${item.hostname}",
                    tint = if (copied) ext.success else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp),
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Remove ${item.label}",
                    tint = ext.textMuted,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

@Composable
private fun providerAccentColor(key: DnsAccentKey): Color {
    val accents = MaterialTheme.extendedColors.accents
    return when (key) {
        DnsAccentKey.Green -> accents.green
        DnsAccentKey.Teal -> accents.teal
        DnsAccentKey.Blue -> accents.blue
        DnsAccentKey.Orange -> accents.orange
        DnsAccentKey.Purple -> accents.purple
        DnsAccentKey.Cyan -> accents.cyan
        DnsAccentKey.Pink -> accents.pink
        DnsAccentKey.Indigo -> accents.indigo
    }
}

private val DNS_LABEL_REGEX = Regex("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$")
private val IPV4_REGEX = Regex("^\\d{1,3}(?:\\.\\d{1,3}){3}$")

/** Validates an RFC-1123 Private DNS (DoT) hostname — Android requires a domain name, not an IP or URL. */
internal fun isValidPrivateDnsHost(host: String): Boolean {
    val trimmed = host.trim().lowercase(java.util.Locale.ROOT)
    if (trimmed.isEmpty() || trimmed.length > 253 || '.' !in trimmed || IPV4_REGEX.matches(trimmed)) {
        return false
    }
    val labels = trimmed.split('.')
    if (labels.size < 2) return false
    if (labels.last().length < 2 || labels.last().all { it.isDigit() }) return false
    return labels.all { DNS_LABEL_REGEX.matches(it) }
}

private fun Context.openSettings(action: String): Boolean {
    return runCatching {
        startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.fold(
        onSuccess = { true },
        onFailure = { false },
    )
}
