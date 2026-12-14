package com.daykit.feature.devicemanager.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.Settings
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.InsertDriveFile
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderZip
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storage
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.daykit.core.data.AppPreferences
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.asAccentContainer
import com.daykit.core.designsystem.components.AccentIconTile
import com.daykit.core.designsystem.components.AppAlertDialog
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.AppListRow
import com.daykit.core.designsystem.components.AppTopBar
import com.daykit.core.designsystem.components.EmptyState
import com.daykit.core.designsystem.components.FilterChipButton
import com.daykit.core.designsystem.components.LoadingIndicator
import com.daykit.core.designsystem.components.PrimaryButton
import com.daykit.core.designsystem.components.RowDivider
import com.daykit.core.designsystem.components.SecondaryButton
import com.daykit.core.designsystem.components.SectionHeader
import com.daykit.core.designsystem.components.SegmentedControl
import com.daykit.core.designsystem.extendedColors
import com.daykit.core.designsystem.tabularNums
import com.daykit.feature.devicemanager.data.AppInsight
import com.daykit.feature.devicemanager.data.DeviceMetrics
import com.daykit.feature.devicemanager.data.DeviceReader
import com.daykit.feature.devicemanager.data.DeviceSnapshot
import com.daykit.feature.devicemanager.data.FileCategory
import com.daykit.feature.devicemanager.data.FileInsight
import com.daykit.feature.devicemanager.data.FolderScanResult
import com.daykit.feature.devicemanager.data.MetricLevel
import com.daykit.feature.devicemanager.data.UsageWindow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private enum class DeviceSection(val label: String) {
    Overview("Overview"),
    Apps("Apps"),
    Files("Files"),
}

private enum class AppListMode(val label: String) {
    MostUsed("Most used"),
    Largest("Largest"),
    LeastUsed("Least used"),
}

private enum class LimitOption(val label: String, val limit: Int?) {
    Top10("Top 10", 10),
    Top25("Top 25", 25),
    All("All", null),
}

private enum class FileLimitOption(val label: String, val limit: Int) {
    Top10("Top 10", 10),
    Top25("Top 25", 25),
    Top50("Top 50", 50),
}

@Composable
fun DeviceManagerScreen(
    onBack: (() -> Unit)?,
    // Keeps this screen composed behind the unlock gate so picker/settings results land.
    onExpectActivityResult: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var selectedSection by rememberSaveable { mutableStateOf(DeviceSection.Overview) }
    var appMode by rememberSaveable { mutableStateOf(AppListMode.MostUsed) }
    var usageWindow by rememberSaveable { mutableStateOf(UsageWindow.Week) }
    var appLimit by rememberSaveable { mutableStateOf(LimitOption.Top10) }
    var fileLimit by rememberSaveable { mutableStateOf(FileLimitOption.Top10) }
    var selectedFileCategory by rememberSaveable { mutableStateOf<FileCategory?>(null) }

    var snapshot by remember { mutableStateOf<DeviceSnapshot?>(null) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }

    var savedFolderUri by remember { mutableStateOf(AppPreferences.deviceManagerFolderUri) }
    var savedFolderName by remember { mutableStateOf(AppPreferences.deviceManagerFolderName) }
    var scanResult by remember { mutableStateOf<FolderScanResult?>(null) }
    var loadingFiles by remember { mutableStateOf(false) }
    var folderScanJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var fileToDelete by remember { mutableStateOf<FileInsight?>(null) }

    fun showMessage(text: String) {
        scope.launch { snackbar.showSnackbar(text) }
    }

    fun scanFolder(treeUri: Uri, silentOnFailure: Boolean = false) {
        folderScanJob?.cancel()
        loadingFiles = true
        lateinit var job: kotlinx.coroutines.Job
        job = scope.launch {
            try {
                runCatching { DeviceReader.largestFiles(context, treeUri) }
                    .onSuccess { result ->
                        scanResult = result
                        savedFolderName = result.folderName
                        AppPreferences.deviceManagerFolderName = result.folderName
                        selectedFileCategory = null
                    }
                    .onFailure { error ->
                        if (error is kotlinx.coroutines.CancellationException) throw error
                        if (!silentOnFailure) showMessage("Could not scan that folder.")
                    }
            } finally {
                if (folderScanJob === job) {
                    loadingFiles = false
                }
            }
        }
        folderScanJob = job
    }

    // Refresh metrics when returning from Android Settings (e.g., after granting Usage Access).
    DisposableEffect(lifecycleOwner) {
        var sawPause = false
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> sawPause = true
                Lifecycle.Event.ON_RESUME -> if (sawPause) {
                    sawPause = false
                    refreshTrigger++
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(refreshTrigger) {
        refreshing = true
        runCatching { DeviceReader.load(context) }
            .onSuccess { snapshot = it }
            .onFailure { showMessage("Could not load device information.") }
        refreshing = false
    }

    // Auto-scan the remembered folder once when the user opens the Files tab.
    LaunchedEffect(selectedSection, savedFolderUri) {
        if (selectedSection == DeviceSection.Files && scanResult == null && !loadingFiles) {
            val raw = savedFolderUri ?: return@LaunchedEffect
            val parsed = runCatching { Uri.parse(raw) }.getOrNull() ?: return@LaunchedEffect
            if (DeviceReader.hasPersistedReadAccess(context, parsed)) {
                scanFolder(parsed, silentOnFailure = true)
            } else {
                AppPreferences.clearDeviceManagerFolder()
                savedFolderUri = null
                savedFolderName = null
            }
        }
    }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
            .recoverCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        AppPreferences.deviceManagerFolderUri = uri.toString()
        savedFolderUri = uri.toString()
        scanFolder(uri)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(
                title = "Device Manager",
                onBack = onBack,
                actions = {
                    IconButton(
                        enabled = !refreshing,
                        onClick = {
                            refreshTrigger++
                            if (selectedSection == DeviceSection.Files) {
                                savedFolderUri?.let { raw ->
                                    runCatching { Uri.parse(raw) }.getOrNull()?.let { scanFolder(it) }
                                }
                            }
                        },
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Refresh")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding),
        ) {
            SegmentedControl(
                items = DeviceSection.entries.map { it.label },
                selectedIndex = DeviceSection.entries.indexOf(selectedSection),
                onSelect = { selectedSection = DeviceSection.entries[it] },
                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            )

            val data = snapshot
            if (data == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LoadingIndicator()
                }
            } else {
                when (selectedSection) {
                    DeviceSection.Overview -> OverviewTab(
                        data = data,
                        onOpenAppsTab = { mode ->
                            appMode = mode
                            selectedSection = DeviceSection.Apps
                        },
                        onOpenBatteryUsage = {
                            onExpectActivityResult()
                            val intent = Intent("android.intent.action.POWER_USAGE_SUMMARY")
                            runCatching { context.startActivity(intent) }
                                .onFailure { showMessage("Couldn't open battery usage on this device.") }
                        },
                    )

                    DeviceSection.Apps -> AppsTab(
                        data = data,
                        mode = appMode,
                        onModeChange = { appMode = it },
                        window = usageWindow,
                        onWindowChange = { usageWindow = it },
                        limit = appLimit,
                        onLimitChange = { appLimit = it },
                        onGrantUsageAccess = {
                            onExpectActivityResult()
                            runCatching { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
                                .onFailure { showMessage("Couldn't open Usage Access settings.") }
                        },
                        onManageApp = { app ->
                            onExpectActivityResult()
                            if (!openAppInfo(context, app.packageName)) {
                                showMessage("Couldn't open settings for ${app.name}.")
                            }
                        },
                    )

                    DeviceSection.Files -> FilesTab(
                        savedFolderUri = savedFolderUri,
                        savedFolderName = savedFolderName,
                        scanResult = scanResult,
                        loadingFiles = loadingFiles,
                        fileLimit = fileLimit,
                        onFileLimitChange = { fileLimit = it },
                        selectedCategory = selectedFileCategory,
                        onSelectCategory = { selectedFileCategory = it },
                        onChooseFolder = {
                            onExpectActivityResult()
                            runCatching { folderPicker.launch(null) }
                                .onFailure { showMessage("Could not open folder picker.") }
                        },
                        onRescan = {
                            savedFolderUri?.let { raw ->
                                runCatching { Uri.parse(raw) }.getOrNull()?.let { scanFolder(it) }
                            }
                        },
                        onClearFolder = {
                            AppPreferences.clearDeviceManagerFolder()
                            savedFolderUri = null
                            savedFolderName = null
                            scanResult = null
                            selectedFileCategory = null
                        },
                        onOpenFile = { file ->
                            onExpectActivityResult()
                            runCatching { openFile(context, file) }
                                .onFailure { showMessage("Couldn't open ${file.name}.") }
                        },
                        onShareFile = { file ->
                            onExpectActivityResult()
                            runCatching { shareFile(context, file) }
                                .onFailure { showMessage("Couldn't share ${file.name}.") }
                        },
                        onDeleteFile = { fileToDelete = it },
                    )
                }
            }
        }
    }

    fileToDelete?.let { file ->
        AppAlertDialog(
            onDismissRequest = { fileToDelete = null },
            title = "Delete file",
            text = "Remove \"${file.name}\" from the selected folder?",
            confirmText = "Delete",
            destructiveConfirm = true,
            onConfirm = {
                fileToDelete = null
                scope.launch {
                    val outcome = withContext(Dispatchers.IO) {
                        runCatching { DocumentsContract.deleteDocument(context.contentResolver, file.uri) }
                    }
                    outcome
                        .onSuccess { deleted ->
                            if (deleted) {
                                val updated = scanResult?.let { current ->
                                    current.copy(
                                        files = current.files.filterNot { it.uri == file.uri },
                                        totalFilesScanned = (current.totalFilesScanned - 1).coerceAtLeast(0),
                                        totalBytesScanned = (current.totalBytesScanned - file.bytes).coerceAtLeast(0L),
                                    )
                                }
                                scanResult = updated
                                val activeCategory = selectedFileCategory
                                if (activeCategory != null && updated?.files?.none { it.category == activeCategory } == true) {
                                    selectedFileCategory = null
                                }
                                showMessage("Deleted ${file.name}")
                            } else {
                                showMessage("Android couldn't delete ${file.name}.")
                            }
                        }
                        .onFailure { showMessage("Couldn't delete ${file.name}.") }
                }
            },
        )
    }
}

// ── Overview Tab ──

@Composable
private fun OverviewTab(
    data: DeviceSnapshot,
    onOpenAppsTab: (AppListMode) -> Unit,
    onOpenBatteryUsage: () -> Unit,
) {
    val context = LocalContext.current
    val ext = MaterialTheme.extendedColors
    val batteryLevel = DeviceMetrics.batteryLevel(data.batteryLevel, data.charging, data.batteryHealthLevel)
    val storageLevel = DeviceMetrics.storageLevel(data.storageUsedFraction)
    val ramLevel = DeviceMetrics.ramLevel(data.ramUsedFraction, data.ramLowMemory)

    val batteryAccent = levelColor(batteryLevel, defaultAccent = ext.success)
    val storageAccent = levelColor(storageLevel, defaultAccent = ext.accents.blue)
    val ramAccent = levelColor(ramLevel, defaultAccent = ext.accents.purple)
    val canOpenBatteryUsage = remember {
        Intent("android.intent.action.POWER_USAGE_SUMMARY").resolveActivity(context.packageManager) != null
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = Spacing.lg,
            end = Spacing.lg,
            top = Spacing.xs,
            bottom = Spacing.xxl,
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        // 2-column hero Bento row: Battery + Storage
        item(key = "hero-bento") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                val batteryIcon = when {
                    data.charging -> Icons.Rounded.BatteryChargingFull
                    batteryLevel == MetricLevel.Critical -> Icons.Rounded.BatteryAlert
                    else -> Icons.Rounded.BatteryStd
                }
                MetricBentoCard(
                    modifier = Modifier.weight(1f),
                    icon = batteryIcon,
                    accent = batteryAccent,
                    title = "Battery",
                    value = data.batteryLevel?.let { "$it%" } ?: "—",
                    subtitle = if (data.charging) data.plugged.label else "On battery",
                    progress = (data.batteryLevel ?: 0) / 100f,
                )

                MetricBentoCard(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.Storage,
                    accent = storageAccent,
                    title = "Storage",
                    value = Formatter.formatShortFileSize(context, data.storageFree),
                    subtitle = "free of ${Formatter.formatShortFileSize(context, data.storageTotal)}",
                    progress = data.storageUsedFraction,
                )
            }
        }

        // Memory (RAM) card
        if (data.ramTotal > 0L) {
            item(key = "ram-card") {
                val pct = (data.ramUsedFraction * 100f).roundToInt()
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AccentIconTile(
                            icon = Icons.Rounded.Memory,
                            accent = ramAccent,
                            size = 36.dp,
                            iconSize = 20.dp,
                        )
                        Spacer(Modifier.width(Spacing.md))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Memory (RAM)",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${Formatter.formatShortFileSize(context, data.ramUsed)} used · " +
                                    "${Formatter.formatShortFileSize(context, data.ramAvailable)} free",
                                style = MaterialTheme.typography.bodySmall.tabularNums,
                                color = ext.textMuted,
                            )
                        }
                        MetricBadge(
                            text = if (data.ramLowMemory) "Low" else "$pct%",
                            accent = ramAccent,
                        )
                    }
                    Spacer(Modifier.height(Spacing.md))
                    MetricProgressBar(
                        fraction = data.ramUsedFraction,
                        color = ramAccent,
                        height = 8.dp,
                    )
                }
            }
        }

        // Internal storage breakdown
        item(key = "storage-details") {
            val usedPct = (data.storageUsedFraction * 100f).roundToInt()
            Column {
                SectionHeader("Storage")
                AppCard(contentPadding = PaddingValues(0.dp)) {
                    AppListRow(
                        headline = "Used",
                        trailingValue = "${Formatter.formatFileSize(context, data.storageUsed)} ($usedPct%)",
                    )
                    RowDivider(startIndent = Spacing.lg)
                    AppListRow(
                        headline = "Available",
                        trailingValue = Formatter.formatFileSize(context, data.storageFree),
                    )
                    RowDivider(startIndent = Spacing.lg)
                    AppListRow(
                        headline = "Total capacity",
                        trailingValue = Formatter.formatFileSize(context, data.storageTotal),
                    )
                }
            }
        }

        // Battery telemetry + Android battery usage link
        item(key = "battery-details") {
            val tempText = DeviceMetrics.formatTemperature(data.batteryTempTenthsC)
            val voltageText = DeviceMetrics.formatVoltage(data.batteryVoltageMv)
            Column {
                SectionHeader("Battery details")
                AppCard(contentPadding = PaddingValues(0.dp)) {
                    AppListRow(
                        headline = "Power status",
                        trailingValue = if (data.charging) "Charging · ${data.plugged.label}" else "Not charging",
                    )
                    RowDivider(startIndent = Spacing.lg)
                    AppListRow(
                        headline = "Reported health",
                        supporting = "Status reported by Android, not battery wear %",
                        trailing = {
                            MetricBadge(text = data.batteryHealth, accent = batteryAccent)
                        },
                    )
                    if (tempText != null) {
                        RowDivider(startIndent = Spacing.lg)
                        AppListRow(headline = "Temperature", trailingValue = tempText)
                    }
                    if (voltageText != null) {
                        RowDivider(startIndent = Spacing.lg)
                        AppListRow(headline = "Voltage", trailingValue = voltageText)
                    }
                    RowDivider(startIndent = Spacing.lg)
                    AppListRow(
                        headline = "Battery use by app",
                        supporting = if (canOpenBatteryUsage) {
                            "Opens Android's measured per-app battery screen"
                        } else {
                            "Open Settings → Battery → Battery usage"
                        },
                        trailing = if (canOpenBatteryUsage) {
                            {
                                Icon(
                                    Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    tint = ext.textMuted,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        } else {
                            null
                        },
                        onClick = if (canOpenBatteryUsage) onOpenBatteryUsage else null,
                    )
                }
            }
        }

        // Quick jump to App insights
        item(key = "app-summary") {
            Column {
                SectionHeader("Apps")
                AppCard(contentPadding = PaddingValues(0.dp)) {
                    AppListRow(
                        headline = "Installed apps",
                        leadingIcon = Icons.Rounded.Apps,
                        leadingAccent = ext.accents.cyan,
                        trailingValue = "${data.installedAppCount}",
                        onClick = { onOpenAppsTab(AppListMode.MostUsed) },
                    )
                    if (data.usageAccess) {
                        val topUsed = data.mostUsed7d.firstOrNull()
                        if (topUsed != null) {
                            RowDivider()
                            AppListRow(
                                headline = "Most used (7 days)",
                                supporting = topUsed.name,
                                leadingIcon = Icons.Rounded.QueryStats,
                                leadingAccent = ext.accents.blue,
                                trailingValue = DeviceMetrics.formatDuration(topUsed.foregroundMillis7d),
                                onClick = { onOpenAppsTab(AppListMode.MostUsed) },
                            )
                        }
                        val biggest = data.largestApps.firstOrNull()
                        if (biggest != null && biggest.bytes != null) {
                            RowDivider()
                            AppListRow(
                                headline = "Largest app",
                                supporting = biggest.name,
                                leadingIcon = Icons.Rounded.Storage,
                                leadingAccent = ext.accents.orange,
                                trailingValue = Formatter.formatShortFileSize(context, biggest.bytes),
                                onClick = { onOpenAppsTab(AppListMode.Largest) },
                            )
                        }
                    }
                }
            }
        }
    }
}

// ── Apps Tab ──

@Composable
private fun AppsTab(
    data: DeviceSnapshot,
    mode: AppListMode,
    onModeChange: (AppListMode) -> Unit,
    window: UsageWindow,
    onWindowChange: (UsageWindow) -> Unit,
    limit: LimitOption,
    onLimitChange: (LimitOption) -> Unit,
    onGrantUsageAccess: () -> Unit,
    onManageApp: (AppInsight) -> Unit,
) {
    val context = LocalContext.current
    val ext = MaterialTheme.extendedColors
    val listState = rememberLazyListState()

    if (!data.usageAccess) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            EmptyState(
                icon = Icons.Rounded.QueryStats,
                title = "Usage Access needed",
                description = "Allow Usage Access to see your most used apps, least recently used apps, and app storage sizes.",
                actionText = "Grant Usage Access",
                accent = ext.accents.cyan,
                onAction = onGrantUsageAccess,
                modifier = Modifier.padding(top = Spacing.xxl),
            )
        }
        return
    }

    val fullList = remember(data, mode, window) {
        when (mode) {
            AppListMode.MostUsed -> data.mostUsedFor(window)
            AppListMode.Largest -> data.largestApps
            AppListMode.LeastUsed -> data.leastUsed
        }
    }
    val visibleList = remember(fullList, limit) {
        limit.limit?.let { fullList.take(it) } ?: fullList
    }
    val maxMetric = remember(fullList, mode, window) {
        when (mode) {
            AppListMode.MostUsed -> (fullList.firstOrNull()?.foregroundMillis(window) ?: 1L).coerceAtLeast(1L)
            AppListMode.Largest -> (fullList.firstOrNull()?.bytes ?: 1L).coerceAtLeast(1L)
            AppListMode.LeastUsed -> 1L
        }
    }

    Column(Modifier.fillMaxSize()) {
        // Mode chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            AppListMode.entries.forEach { option ->
                FilterChipButton(
                    text = option.label,
                    selected = mode == option,
                    onClick = { onModeChange(option) },
                )
            }
        }

        // Secondary chips: timeframe (Most Used) + list size limit
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (mode == AppListMode.MostUsed) {
                UsageWindow.entries.forEach { w ->
                    FilterChipButton(
                        text = w.label,
                        selected = window == w,
                        onClick = { onWindowChange(w) },
                    )
                }
            }
            LimitOption.entries.forEach { option ->
                val text = if (option == LimitOption.All) "All (${fullList.size})" else option.label
                FilterChipButton(
                    text = text,
                    selected = limit == option,
                    onClick = { onLimitChange(option) },
                )
            }
        }

        if (visibleList.isEmpty()) {
            val emptyTitle = when (mode) {
                AppListMode.MostUsed -> "No usage recorded"
                AppListMode.Largest -> "App sizes unavailable"
                AppListMode.LeastUsed -> "No usage history yet"
            }
            val emptyDesc = when (mode) {
                AppListMode.MostUsed -> "Android hasn't recorded foreground time for ${window.label.lowercase()} yet."
                AppListMode.Largest -> "Storage sizes aren't exposed on this device."
                AppListMode.LeastUsed -> "Check back once Android collects app usage history."
            }
            EmptyState(
                icon = Icons.Rounded.Apps,
                title = emptyTitle,
                description = emptyDesc,
                accent = ext.accents.cyan,
                modifier = Modifier.padding(top = Spacing.xl),
            )
            return
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = Spacing.lg,
                end = Spacing.lg,
                top = Spacing.xs,
                bottom = Spacing.xxl,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            item(key = "apps-hint") {
                val hint = when (mode) {
                    AppListMode.MostUsed -> "Tap an app to open its Android settings."
                    AppListMode.Largest -> "Includes app binary, user data, and cache. Tap to manage."
                    AppListMode.LeastUsed -> "Based on up to 90 days of history. \"No recent use\" may mean no retained data."
                }
                Text(
                    text = hint,
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textMuted,
                    modifier = Modifier.padding(bottom = Spacing.xs),
                )
            }

            itemsIndexed(visibleList, key = { _, app -> "${mode.name}-${app.packageName}" }) { index, app ->
                val detail = when (mode) {
                    AppListMode.MostUsed -> DeviceMetrics.formatDuration(app.foregroundMillis(window))
                    AppListMode.Largest -> Formatter.formatFileSize(context, app.bytes ?: 0L)
                    AppListMode.LeastUsed -> if (app.lastUsed == 0L) {
                        "No recent use"
                    } else {
                        DateUtils.getRelativeTimeSpanString(app.lastUsed).toString()
                    }
                }
                val fraction = when (mode) {
                    AppListMode.MostUsed -> app.foregroundMillis(window).toFloat() / maxMetric
                    AppListMode.Largest -> (app.bytes ?: 0L).toFloat() / maxMetric
                    AppListMode.LeastUsed -> null
                }
                val barAccent = when (mode) {
                    AppListMode.MostUsed -> ext.accents.blue
                    AppListMode.Largest -> ext.accents.orange
                    AppListMode.LeastUsed -> ext.accents.cyan
                }
                AppInsightCard(
                    rank = index + 1,
                    app = app,
                    detail = detail,
                    fraction = fraction,
                    barColor = barAccent,
                    onClick = { onManageApp(app) },
                )
            }
        }
    }
}

// ── Files Tab ──

@Composable
private fun FilesTab(
    savedFolderUri: String?,
    savedFolderName: String?,
    scanResult: FolderScanResult?,
    loadingFiles: Boolean,
    fileLimit: FileLimitOption,
    onFileLimitChange: (FileLimitOption) -> Unit,
    selectedCategory: FileCategory?,
    onSelectCategory: (FileCategory?) -> Unit,
    onChooseFolder: () -> Unit,
    onRescan: () -> Unit,
    onClearFolder: () -> Unit,
    onOpenFile: (FileInsight) -> Unit,
    onShareFile: (FileInsight) -> Unit,
    onDeleteFile: (FileInsight) -> Unit,
) {
    val context = LocalContext.current
    val ext = MaterialTheme.extendedColors

    if (savedFolderUri == null && scanResult == null && !loadingFiles) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            EmptyState(
                icon = Icons.Rounded.FolderOpen,
                title = "Find your largest files",
                description = "Choose a folder to scan for large files. Android does not allow an automatic search of every folder.",
                actionText = "Choose folder",
                accent = ext.accents.orange,
                onAction = onChooseFolder,
                modifier = Modifier.padding(top = Spacing.xxl),
            )
        }
        return
    }

    val allFiles = scanResult?.files.orEmpty()
    val availableCategories = remember(allFiles) {
        allFiles.map { it.category }.distinct()
    }
    val filteredFiles = remember(allFiles, selectedCategory, fileLimit) {
        val byCategory = if (selectedCategory == null) allFiles else allFiles.filter { it.category == selectedCategory }
        byCategory.take(fileLimit.limit)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = Spacing.lg,
            end = Spacing.lg,
            top = Spacing.xs,
            bottom = Spacing.xxl,
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        // Folder control card
        item(key = "folder-header") {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AccentIconTile(
                        icon = Icons.Rounded.FolderOpen,
                        accent = ext.accents.orange,
                        size = 40.dp,
                        iconSize = 22.dp,
                    )
                    Spacer(Modifier.width(Spacing.md))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = scanResult?.folderName ?: savedFolderName ?: "Selected folder",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        val summary = when {
                            loadingFiles -> "Scanning folder…"
                            scanResult != null -> {
                                val sizeStr = Formatter.formatShortFileSize(context, scanResult.totalBytesScanned)
                                val suffix = if (scanResult.truncated) " (capped at 10,000)" else ""
                                "${scanResult.totalFilesScanned} files · $sizeStr$suffix"
                            }
                            else -> "Ready to scan"
                        }
                        Text(
                            text = summary,
                            style = MaterialTheme.typography.bodySmall.tabularNums,
                            color = ext.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onClearFolder, enabled = !loadingFiles) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Forget folder",
                            tint = ext.textMuted,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Spacer(Modifier.height(Spacing.md))
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    SecondaryButton(
                        text = "Rescan",
                        enabled = !loadingFiles && savedFolderUri != null,
                        modifier = Modifier.weight(1f),
                        leadingIcon = { Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp)) },
                        onClick = onRescan,
                    )
                    PrimaryButton(
                        text = "Change folder",
                        enabled = !loadingFiles,
                        modifier = Modifier.weight(1f),
                        leadingIcon = { Icon(Icons.Rounded.FolderOpen, null, Modifier.size(16.dp)) },
                        onClick = onChooseFolder,
                    )
                }
            }
        }

        if (loadingFiles) {
            item(key = "files-loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Spacing.xl),
                    contentAlignment = Alignment.Center,
                ) {
                    LoadingIndicator(delayMillis = 0L)
                }
            }
        } else if (scanResult != null && allFiles.isEmpty()) {
            item(key = "files-empty") {
                EmptyState(
                    icon = Icons.Rounded.FolderOpen,
                    title = "No files found",
                    description = "That folder doesn't contain any readable files.",
                    accent = ext.accents.orange,
                )
            }
        } else if (scanResult != null) {
            // Limit & category filter chips
            item(key = "file-filters") {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        FileLimitOption.entries.forEach { opt ->
                            FilterChipButton(
                                text = opt.label,
                                selected = fileLimit == opt,
                                onClick = { onFileLimitChange(opt) },
                            )
                        }
                    }
                    if (availableCategories.size > 1) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        ) {
                            FilterChipButton(
                                text = "All",
                                selected = selectedCategory == null,
                                onClick = { onSelectCategory(null) },
                            )
                            availableCategories.forEach { category ->
                                FilterChipButton(
                                    text = category.label,
                                    selected = selectedCategory == category,
                                    onClick = { onSelectCategory(category) },
                                )
                            }
                        }
                    }
                }
            }

            itemsIndexed(filteredFiles, key = { _, file -> file.uri.toString() }) { index, file ->
                FileInsightCard(
                    rank = index + 1,
                    file = file,
                    size = Formatter.formatFileSize(context, file.bytes),
                    onOpen = { onOpenFile(file) },
                    onShare = { onShareFile(file) },
                    onDelete = { onDeleteFile(file) },
                )
            }
        }
    }
}

// ── Reusable Visual Primitives ──

@Composable
private fun MetricBentoCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    value: String,
    subtitle: String,
    progress: Float,
    modifier: Modifier = Modifier,
) {
    AppCard(modifier = modifier, contentPadding = PaddingValues(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            AccentIconTile(icon = icon, accent = accent, size = 34.dp, iconSize = 19.dp)
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.extendedColors.textMuted,
            )
        }
        Spacer(Modifier.height(Spacing.md))
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.tabularNums,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.extendedColors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(Spacing.sm))
        MetricProgressBar(fraction = progress, color = accent, height = 6.dp)
    }
}

@Composable
private fun MetricProgressBar(
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp = 6.dp,
) {
    val clamped = fraction.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(MaterialTheme.extendedColors.inputField),
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}

@Composable
private fun MetricBadge(text: String, accent: Color) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(accent.asAccentContainer())
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.tabularNums,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            maxLines = 1,
        )
    }
}

@Composable
private fun AppInsightCard(
    rank: Int,
    app: AppInsight,
    detail: String,
    fraction: Float?,
    barColor: Color,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val icon by produceState<ImageBitmap?>(initialValue = null, key1 = app.packageName) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                context.packageManager.getApplicationIcon(app.packageName).toBitmap(72, 72).asImageBitmap()
            }.getOrNull()
        }
    }

    AppCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = Spacing.md, vertical = 12.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$rank",
                style = MaterialTheme.typography.labelMedium.tabularNums,
                color = MaterialTheme.extendedColors.textMuted,
                modifier = Modifier.width(26.dp),
            )
            val bmp = icon
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = null,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp)),
                )
            } else {
                AccentIconTile(
                    icon = Icons.Rounded.Apps,
                    accent = barColor,
                    size = 38.dp,
                    iconSize = 20.dp,
                )
            }
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = app.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(Spacing.sm))
                    Text(
                        text = detail,
                        style = MaterialTheme.typography.labelLarge.tabularNums,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
                if (fraction != null) {
                    Spacer(Modifier.height(6.dp))
                    MetricProgressBar(fraction = fraction, color = barColor, height = 5.dp)
                }
            }
            Spacer(Modifier.width(Spacing.sm))
            Icon(
                Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = "Open ${app.name} settings",
                tint = MaterialTheme.extendedColors.textTertiary,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun FileInsightCard(
    rank: Int,
    file: FileInsight,
    size: String,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val ext = MaterialTheme.extendedColors
    val (icon, accent) = fileCategoryVisual(file.category)

    AppCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = Spacing.md, end = Spacing.xs, top = 10.dp, bottom = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "$rank",
                style = MaterialTheme.typography.labelMedium.tabularNums,
                color = ext.textMuted,
                modifier = Modifier.width(24.dp),
            )
            AccentIconTile(
                icon = icon,
                accent = accent,
                size = 36.dp,
                iconSize = 19.dp,
            )
            Spacer(Modifier.width(Spacing.md))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clickable(onClick = onOpen),
            ) {
                Text(
                    text = file.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$size · ${file.path}",
                    style = MaterialTheme.typography.bodySmall.tabularNums,
                    color = ext.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onShare) {
                Icon(
                    Icons.Rounded.Share,
                    contentDescription = "Share ${file.name}",
                    tint = ext.textMuted,
                    modifier = Modifier.size(19.dp),
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = "Delete ${file.name}",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
    }
}

@Composable
private fun levelColor(level: MetricLevel, defaultAccent: Color): Color = when (level) {
    MetricLevel.Healthy -> defaultAccent
    MetricLevel.Warning -> MaterialTheme.extendedColors.warning
    MetricLevel.Critical -> MaterialTheme.colorScheme.error
}

@Composable
private fun fileCategoryVisual(category: FileCategory): Pair<ImageVector, Color> {
    val accents = MaterialTheme.extendedColors.accents
    return when (category) {
        FileCategory.Video -> Icons.Rounded.Movie to accents.pink
        FileCategory.Image -> Icons.Rounded.Image to accents.mint
        FileCategory.Audio -> Icons.Rounded.AudioFile to accents.purple
        FileCategory.Document -> Icons.Rounded.Description to accents.blue
        FileCategory.Archive -> Icons.Rounded.FolderZip to accents.orange
        FileCategory.App -> Icons.Rounded.Android to accents.green
        FileCategory.Other -> Icons.AutoMirrored.Rounded.InsertDriveFile to accents.cyan
    }
}

private fun openAppInfo(context: Context, packageName: String): Boolean =
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
            },
        )
    }.isSuccess

private fun openFile(context: Context, file: FileInsight) {
    val mimeType = file.mimeType ?: context.contentResolver.getType(file.uri) ?: "*/*"
    context.startActivity(
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(file.uri, mimeType)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
    )
}

private fun shareFile(context: Context, file: FileInsight) {
    val mimeType = file.mimeType ?: context.contentResolver.getType(file.uri) ?: "*/*"
    context.startActivity(
        Intent.createChooser(
            Intent(Intent.ACTION_SEND)
                .setType(mimeType)
                .putExtra(Intent.EXTRA_STREAM, file.uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
            "Share ${file.name}",
        ),
    )
}
