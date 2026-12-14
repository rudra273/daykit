@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.daykit.feature.scanner.ui

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.daykit.AppContainer
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.asAccentContainer
import com.daykit.core.designsystem.components.AccentIconTile
import com.daykit.core.designsystem.components.AppAlertDialog
import com.daykit.core.designsystem.components.AppBottomSheet
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.AppSwitch
import com.daykit.core.designsystem.components.AppTextField
import com.daykit.core.designsystem.components.AppTopBar
import com.daykit.core.designsystem.components.DestructiveButton
import com.daykit.core.designsystem.components.FilterChipButton
import com.daykit.core.designsystem.components.LoadingIndicator
import com.daykit.core.designsystem.components.PrimaryButton
import com.daykit.core.designsystem.components.SecondaryButton
import com.daykit.core.designsystem.components.SectionHeader
import com.daykit.core.designsystem.components.SegmentedControl
import com.daykit.core.designsystem.extendedColors
import com.daykit.core.designsystem.tabularNums
import com.daykit.feature.scanner.data.ScanFormatting
import com.daykit.feature.scanner.data.ScanHistoryStore
import com.daykit.feature.scanner.data.ScannedDocument
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.google.android.gms.common.moduleinstall.InstallStatusListener
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallClient
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.android.gms.common.moduleinstall.ModuleInstallStatusUpdate
import com.google.mlkit.common.MlKitException
import com.google.mlkit.vision.documentscanner.GmsDocumentScanner
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class ScanOutputFormat(val label: String) {
    Pdf("PDF"),
    JpegGallery("JPEG to Gallery"),
}

private enum class ScanQualityMode(val label: String, val shortLabel: String, val mlKitMode: Int) {
    Full("Full (Auto-clean)", "Full", GmsDocumentScannerOptions.SCANNER_MODE_FULL),
    Base("Base (Crop & rotate)", "Base", GmsDocumentScannerOptions.SCANNER_MODE_BASE),
}

private val PageLimitOptions = listOf(5, 20, 50)

private sealed interface PdfPageRenderState {
    data object Loading : PdfPageRenderState
    data class Loaded(val bitmap: ImageBitmap, val totalPages: Int) : PdfPageRenderState
    data object Error : PdfPageRenderState
}

@Composable
fun DocumentScannerScreen(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var outputFormat by rememberSaveable { mutableStateOf(ScanOutputFormat.Pdf) }
    var qualityMode by rememberSaveable { mutableStateOf(ScanQualityMode.Full) }
    var pageLimit by rememberSaveable { mutableIntStateOf(20) }
    var allowGalleryImport by rememberSaveable { mutableStateOf(true) }
    var optionsExpanded by rememberSaveable { mutableStateOf(false) }

    var scannerStarting by remember { mutableStateOf(false) }
    var downloadingModule by remember { mutableStateOf(false) }
    var importing by remember { mutableStateOf(false) }
    var recentScans by remember { mutableStateOf<List<ScannedDocument>>(emptyList()) }
    var scansLoaded by remember { mutableStateOf(false) }

    var activeDoc by remember { mutableStateOf<ScannedDocument?>(null) }
    var previewDoc by remember { mutableStateOf<ScannedDocument?>(null) }
    var docToDelete by remember { mutableStateOf<ScannedDocument?>(null) }
    var confirmClearAll by remember { mutableStateOf(false) }
    var pendingSaveDocId by rememberSaveable { mutableStateOf<String?>(null) }

    var isScreenActive by remember { mutableStateOf(true) }
    var activeModuleClient by remember { mutableStateOf<ModuleInstallClient?>(null) }
    var activeModuleListener by remember { mutableStateOf<InstallStatusListener?>(null) }

    DisposableEffect(Unit) {
        isScreenActive = true
        onDispose {
            isScreenActive = false
            val client = activeModuleClient
            val listener = activeModuleListener
            if (client != null && listener != null) {
                runCatching { client.unregisterListener(listener) }
            }
            activeModuleClient = null
            activeModuleListener = null
        }
    }

    fun message(text: String) {
        scope.launch { snackbar.showSnackbar(text) }
    }

    fun runWhenUnlockedInScope(action: () -> Unit) {
        container.sensitiveKeyManager.runWhenUnlocked {
            scope.launch { action() }
        }
    }

    fun reloadScans() {
        scope.launch {
            recentScans = withContext(Dispatchers.IO) { ScanHistoryStore.list(context) }
            scansLoaded = true
        }
    }

    LaunchedEffect(Unit) {
        reloadScans()
    }

    fun cleanupTempUri(source: Uri) {
        runCatching {
            if (source.scheme == "file") {
                source.path?.let { File(it).delete() }
            } else {
                context.contentResolver.delete(source, null, null)
            }
        }
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf"),
    ) { destination ->
        val targetId = pendingSaveDocId
        pendingSaveDocId = null
        if (destination == null || targetId == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val doc = ScanHistoryStore.list(context).firstOrNull { it.id == targetId }
                        ?: error("Scan not found")
                    ScanHistoryStore.copyToDestination(context, doc, destination)
                }
            }
            val feedback = if (saved.isSuccess) "PDF saved to device" else "Couldn't save scanned PDF"
            runWhenUnlockedInScope { message(feedback) }
        }
    }

    val scanLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult(),
    ) { activityResult ->
        scannerStarting = false
        downloadingModule = false
        if (activityResult.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        val result = GmsDocumentScanningResult.fromActivityResultIntent(activityResult.data)
        if (result == null) {
            runWhenUnlockedInScope { message("No scanned document returned") }
            return@rememberLauncherForActivityResult
        }

        val pdfResult = result.pdf
        val pages = result.pages.orEmpty()

        if (pdfResult != null) {
            importing = true
            scope.launch {
                val imported = withContext(Dispatchers.IO) {
                    try {
                        runCatching {
                            ScanHistoryStore.importPdf(
                                context = context,
                                sourceUri = pdfResult.uri,
                                reportedPageCount = pdfResult.pageCount,
                            )
                        }
                    } finally {
                        cleanupTempUri(pdfResult.uri)
                        pages.forEach { cleanupTempUri(it.imageUri) }
                    }
                }
                importing = false
                imported.onSuccess { doc ->
                    recentScans = withContext(Dispatchers.IO) { ScanHistoryStore.list(context) }
                    runWhenUnlockedInScope { activeDoc = doc }
                }.onFailure {
                    runWhenUnlockedInScope { message("Couldn't import scanned PDF") }
                }
            }
        } else if (pages.isNotEmpty()) {
            importing = true
            scope.launch {
                val savedCount = withContext(Dispatchers.IO) {
                    try {
                        runCatching {
                            ScanHistoryStore.saveJpegPagesToGallery(context, pages.map { it.imageUri })
                        }.getOrDefault(0)
                    } finally {
                        pages.forEach { cleanupTempUri(it.imageUri) }
                    }
                }
                importing = false
                if (savedCount > 0) {
                    val label = if (savedCount == 1) "1 page" else "$savedCount pages"
                    runWhenUnlockedInScope { message("Saved $label to Pictures/DayKit") }
                } else {
                    runWhenUnlockedInScope { message("Couldn't save scanned pages") }
                }
            }
        } else {
            runWhenUnlockedInScope { message("No scanned document returned") }
        }
    }

    fun launchScannerIntent(activity: Activity, scanner: GmsDocumentScanner) {
        if (!isScreenActive || activity.isFinishing || activity.isDestroyed ||
            !lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        ) {
            scannerStarting = false
            downloadingModule = false
            return
        }
        scanner.getStartScanIntent(activity)
            .addOnSuccessListener { intentSender ->
                scannerStarting = false
                downloadingModule = false
                if (!isScreenActive || activity.isFinishing || activity.isDestroyed ||
                    !lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
                ) {
                    return@addOnSuccessListener
                }
                container.sensitiveKeyManager.expectingActivityResult = true
                runCatching {
                    scanLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                }.onFailure { error ->
                    container.sensitiveKeyManager.expectingActivityResult = false
                    message(scannerErrorMessage(error))
                }
            }
            .addOnFailureListener { error ->
                scannerStarting = false
                downloadingModule = false
                if (!isScreenActive) return@addOnFailureListener
                message(scannerErrorMessage(error))
            }
    }

    fun startScan() {
        val activity = context.findActivity()
        if (activity == null || activity.isFinishing || activity.isDestroyed ||
            scannerStarting || downloadingModule || importing
        ) {
            return
        }
        scannerStarting = true
        val formatFlag = when (outputFormat) {
            ScanOutputFormat.Pdf -> GmsDocumentScannerOptions.RESULT_FORMAT_PDF
            ScanOutputFormat.JpegGallery -> GmsDocumentScannerOptions.RESULT_FORMAT_JPEG
        }
        val options = GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(allowGalleryImport)
            .setPageLimit(pageLimit)
            .setResultFormats(formatFlag)
            .setScannerMode(qualityMode.mlKitMode)
            .build()
        val scanner = runCatching { GmsDocumentScanning.getClient(options) }.getOrElse { error ->
            scannerStarting = false
            message(scannerErrorMessage(error))
            return
        }
        val moduleClient = runCatching { ModuleInstall.getClient(activity) }.getOrNull()
        if (moduleClient == null) {
            launchScannerIntent(activity, scanner)
            return
        }
        moduleClient.areModulesAvailable(scanner)
            .addOnSuccessListener { availability ->
                if (!isScreenActive) {
                    scannerStarting = false
                    downloadingModule = false
                    return@addOnSuccessListener
                }
                if (availability.areModulesAvailable()) {
                    launchScannerIntent(activity, scanner)
                    return@addOnSuccessListener
                }
                downloadingModule = true
                var handled = false
                lateinit var listener: InstallStatusListener
                fun cleanupListener() {
                    runCatching { moduleClient.unregisterListener(listener) }
                    if (activeModuleListener === listener) {
                        activeModuleListener = null
                        activeModuleClient = null
                    }
                }
                listener = InstallStatusListener { update ->
                    when (update.installState) {
                        ModuleInstallStatusUpdate.InstallState.STATE_COMPLETED -> {
                            cleanupListener()
                            if (handled || !isScreenActive) return@InstallStatusListener
                            handled = true
                            downloadingModule = false
                            launchScannerIntent(activity, scanner)
                        }
                        ModuleInstallStatusUpdate.InstallState.STATE_FAILED,
                        ModuleInstallStatusUpdate.InstallState.STATE_CANCELED,
                        -> {
                            cleanupListener()
                            if (handled || !isScreenActive) return@InstallStatusListener
                            handled = true
                            scannerStarting = false
                            downloadingModule = false
                            message("Couldn't download the scanner module. Check your connection and try again.")
                        }
                    }
                }
                activeModuleClient = moduleClient
                activeModuleListener = listener
                val installRequest = ModuleInstallRequest.newBuilder()
                    .addApi(scanner)
                    .setListener(listener)
                    .build()
                moduleClient.installModules(installRequest)
                    .addOnSuccessListener { response ->
                        if (handled || !isScreenActive) return@addOnSuccessListener
                        if (response.areModulesAlreadyInstalled()) {
                            handled = true
                            cleanupListener()
                            downloadingModule = false
                            launchScannerIntent(activity, scanner)
                        }
                    }
                    .addOnFailureListener {
                        cleanupListener()
                        if (handled || !isScreenActive) return@addOnFailureListener
                        handled = true
                        downloadingModule = false
                        // Fall back to getStartScanIntent so GMS either opens directly
                        // or returns the exact unavailability reason.
                        launchScannerIntent(activity, scanner)
                    }
            }
            .addOnFailureListener {
                if (!isScreenActive) {
                    scannerStarting = false
                    downloadingModule = false
                    return@addOnFailureListener
                }
                launchScannerIntent(activity, scanner)
            }
    }

    fun shareDocument(doc: ScannedDocument) {
        scope.launch {
            val uri = withContext(Dispatchers.IO) {
                runCatching { ScanHistoryStore.shareUri(context, doc) }.getOrNull()
            }
            if (uri == null) {
                message("Couldn't share scanned PDF")
            } else {
                container.sensitiveKeyManager.expectingActivityResult = true
                if (!context.sharePdf(uri, doc.displayName)) {
                    container.sensitiveKeyManager.expectingActivityResult = false
                    message("No app available to share PDF")
                }
            }
        }
    }

    fun saveDocumentToDevice(doc: ScannedDocument) {
        pendingSaveDocId = doc.id
        container.sensitiveKeyManager.expectingActivityResult = true
        runCatching {
            savePdfLauncher.launch(doc.displayName)
        }.onFailure {
            pendingSaveDocId = null
            container.sensitiveKeyManager.expectingActivityResult = false
            message("Couldn't open file saver")
        }
    }

    val accent = MaterialTheme.extendedColors.accents.blue
    val busy = scannerStarting || downloadingModule || importing

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(
                title = "Document Scanner",
                onBack = onBack,
                actions = {
                    if (recentScans.isNotEmpty()) {
                        IconButton(onClick = { confirmClearAll = true }) {
                            Icon(
                                Icons.Rounded.DeleteSweep,
                                contentDescription = "Clear recent scans",
                                tint = MaterialTheme.extendedColors.textMuted,
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        if (!scansLoaded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                LoadingIndicator()
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .consumeWindowInsets(padding),
                contentPadding = PaddingValues(
                    start = Spacing.lg,
                    end = Spacing.lg,
                    top = Spacing.md,
                    bottom = Spacing.xxl,
                ),
                verticalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                if (recentScans.isEmpty()) {
                    // Uncluttered empty-state hero directly on the page (matching UI_UX_CHANGES.md)
                    item(key = "scanner-hero") {
                        ScannerHeroHeader(
                            accent = accent,
                            pageLimit = pageLimit,
                            outputFormat = outputFormat,
                        )
                    }
                    item(key = "scanner-cta-empty") {
                        PrimaryButton(
                            text = when {
                                importing -> "Saving scan…"
                                downloadingModule -> "Downloading scanner…"
                                scannerStarting -> "Opening scanner…"
                                else -> "Scan document"
                            },
                            enabled = !busy,
                            loading = busy,
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = {
                                Icon(
                                    if (outputFormat == ScanOutputFormat.Pdf) Icons.Rounded.PictureAsPdf else Icons.Rounded.Image,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            onClick = ::startScan,
                        )
                    }
                    item(key = "scanner-options-empty") {
                        ScanOptionsCard(
                            outputFormat = outputFormat,
                            onOutputFormatChange = { outputFormat = it },
                            qualityMode = qualityMode,
                            onQualityModeChange = { qualityMode = it },
                            pageLimit = pageLimit,
                            onPageLimitChange = { pageLimit = it },
                            allowGalleryImport = allowGalleryImport,
                            onAllowGalleryImportChange = { allowGalleryImport = it },
                        )
                    }
                } else {
                    // Compact action header + expandable options when recent scans exist
                    item(key = "scanner-compact-card") {
                        AppCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AccentIconTile(
                                    icon = Icons.Rounded.DocumentScanner,
                                    accent = accent,
                                    size = 42.dp,
                                    iconSize = 22.dp,
                                )
                                Spacer(Modifier.width(Spacing.md))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "New scan",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${outputFormat.label} · ${qualityMode.shortLabel} · Max $pageLimit pages",
                                        style = MaterialTheme.typography.bodySmall.tabularNums,
                                        color = MaterialTheme.extendedColors.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                IconButton(onClick = { optionsExpanded = !optionsExpanded }) {
                                    Icon(
                                        imageVector = if (optionsExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.Tune,
                                        contentDescription = if (optionsExpanded) "Hide scan options" else "Scan options",
                                        tint = MaterialTheme.extendedColors.textMuted,
                                    )
                                }
                            }
                            Spacer(Modifier.height(Spacing.md))
                            PrimaryButton(
                                text = when {
                                    importing -> "Saving scan…"
                                    downloadingModule -> "Downloading scanner…"
                                    scannerStarting -> "Opening scanner…"
                                    else -> "Scan document"
                                },
                                enabled = !busy,
                                loading = busy,
                                modifier = Modifier.fillMaxWidth(),
                                leadingIcon = {
                                    Icon(
                                        if (outputFormat == ScanOutputFormat.Pdf) Icons.Rounded.PictureAsPdf else Icons.Rounded.Image,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                onClick = ::startScan,
                            )
                        }
                    }

                    if (optionsExpanded) {
                        item(key = "scanner-options-expanded") {
                            ScanOptionsCard(
                                outputFormat = outputFormat,
                                onOutputFormatChange = { outputFormat = it },
                                qualityMode = qualityMode,
                                onQualityModeChange = { qualityMode = it },
                                pageLimit = pageLimit,
                                onPageLimitChange = { pageLimit = it },
                                allowGalleryImport = allowGalleryImport,
                                onAllowGalleryImportChange = { allowGalleryImport = it },
                            )
                        }
                    }

                    item(key = "recent-scans-header") {
                        SectionHeader("Recent scans (${recentScans.size})")
                    }

                    items(recentScans, key = { it.id }) { doc ->
                        ScannedDocumentCard(
                            doc = doc,
                            onClick = { activeDoc = doc },
                            onShare = { shareDocument(doc) },
                        )
                    }
                }
            }
        }
    }

    // Post-scan & Recent Scan workspace sheet
    activeDoc?.let { doc ->
        ScanDetailSheet(
            doc = doc,
            onDismiss = { activeDoc = null },
            onRename = { newName ->
                scope.launch {
                    val renamed = withContext(Dispatchers.IO) { ScanHistoryStore.rename(context, doc.id, newName) }
                    if (renamed != null) {
                        activeDoc = renamed
                        recentScans = withContext(Dispatchers.IO) { ScanHistoryStore.list(context) }
                        message("Renamed to ${renamed.displayName}")
                    }
                }
            },
            onPreview = {
                previewDoc = doc
            },
            onSaveToDevice = { saveDocumentToDevice(doc) },
            onShare = { shareDocument(doc) },
            onDelete = { docToDelete = doc },
        )
    }

    // Full-screen PDF page viewer
    previewDoc?.let { doc ->
        PdfPreviewDialog(
            doc = doc,
            onDismiss = { previewDoc = null },
        )
    }

    // Delete single scan confirmation
    docToDelete?.let { doc ->
        AppAlertDialog(
            onDismissRequest = { docToDelete = null },
            title = "Delete scan",
            text = "Remove \"${doc.displayName}\" from recent scans?",
            confirmText = "Delete",
            destructiveConfirm = true,
            onConfirm = {
                docToDelete = null
                if (activeDoc?.id == doc.id) activeDoc = null
                scope.launch {
                    withContext(Dispatchers.IO) { ScanHistoryStore.delete(context, doc.id) }
                    recentScans = withContext(Dispatchers.IO) { ScanHistoryStore.list(context) }
                    message("Scan deleted")
                }
            },
        )
    }

    // Clear all scans confirmation
    if (confirmClearAll) {
        AppAlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = "Clear recent scans",
            text = "Delete all ${recentScans.size} locally saved scans from DayKit? Copies you exported to your device are unaffected.",
            confirmText = "Clear all",
            destructiveConfirm = true,
            onConfirm = {
                confirmClearAll = false
                activeDoc = null
                scope.launch {
                    withContext(Dispatchers.IO) { ScanHistoryStore.clearAll(context) }
                    recentScans = emptyList()
                    message("Recent scans cleared")
                }
            },
        )
    }
}

@Composable
private fun ScannerHeroHeader(
    accent: Color,
    pageLimit: Int,
    outputFormat: ScanOutputFormat,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.md, bottom = Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(88.dp)
                .background(accent.copy(alpha = 0.09f), CircleShape)
                .border(0.5.dp, accent.copy(alpha = 0.20f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            AccentIconTile(
                icon = Icons.Rounded.DocumentScanner,
                accent = accent,
                size = 54.dp,
                iconSize = 28.dp,
            )
        }
        Spacer(Modifier.height(Spacing.md))
        Text(
            text = "Scan documents",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(Spacing.xs))
        Text(
            text = "Capture with camera or import from gallery into a clean PDF or gallery images.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.extendedColors.textMuted,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(Spacing.md))
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ScannerFeaturePill(
                icon = Icons.Rounded.Collections,
                label = "Up to $pageLimit pages",
                accent = accent,
            )
            ScannerFeaturePill(
                icon = Icons.Rounded.AutoFixHigh,
                label = "Auto-crop",
                accent = MaterialTheme.extendedColors.accents.teal,
            )
            ScannerFeaturePill(
                icon = if (outputFormat == ScanOutputFormat.Pdf) Icons.Rounded.PictureAsPdf else Icons.Rounded.Image,
                label = if (outputFormat == ScanOutputFormat.Pdf) "PDF" else "JPEG",
                accent = MaterialTheme.extendedColors.accents.orange,
            )
        }
    }
}

@Composable
private fun ScanOptionsCard(
    outputFormat: ScanOutputFormat,
    onOutputFormatChange: (ScanOutputFormat) -> Unit,
    qualityMode: ScanQualityMode,
    onQualityModeChange: (ScanQualityMode) -> Unit,
    pageLimit: Int,
    onPageLimitChange: (Int) -> Unit,
    allowGalleryImport: Boolean,
    onAllowGalleryImportChange: (Boolean) -> Unit,
) {
    val ext = MaterialTheme.extendedColors
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Output format",
            style = MaterialTheme.typography.labelLarge,
            color = ext.textMuted,
        )
        Spacer(Modifier.height(Spacing.sm))
        SegmentedControl(
            items = ScanOutputFormat.entries.map { it.label },
            selectedIndex = ScanOutputFormat.entries.indexOf(outputFormat),
            onSelect = { onOutputFormatChange(ScanOutputFormat.entries[it]) },
        )

        Spacer(Modifier.height(Spacing.md))
        Text(
            text = "Enhancement",
            style = MaterialTheme.typography.labelLarge,
            color = ext.textMuted,
        )
        Spacer(Modifier.height(Spacing.sm))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            ScanQualityMode.entries.forEach { mode ->
                FilterChipButton(
                    text = mode.label,
                    selected = qualityMode == mode,
                    onClick = { onQualityModeChange(mode) },
                )
            }
        }

        Spacer(Modifier.height(Spacing.md))
        Text(
            text = "Page limit",
            style = MaterialTheme.typography.labelLarge,
            color = ext.textMuted,
        )
        Spacer(Modifier.height(Spacing.sm))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            PageLimitOptions.forEach { limit ->
                FilterChipButton(
                    text = "$limit pages",
                    selected = pageLimit == limit,
                    onClick = { onPageLimitChange(limit) },
                )
            }
        }

        Spacer(Modifier.height(Spacing.sm))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Allow gallery import",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Import existing photos into a scan",
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textMuted,
                )
            }
            Spacer(Modifier.width(Spacing.md))
            AppSwitch(
                checked = allowGalleryImport,
                onCheckedChange = onAllowGalleryImportChange,
            )
        }
    }
}

@Composable
private fun ScannedDocumentCard(
    doc: ScannedDocument,
    onClick: () -> Unit,
    onShare: () -> Unit,
) {
    val context = LocalContext.current
    val ext = MaterialTheme.extendedColors
    val thumbnail by produceState<ImageBitmap?>(initialValue = null, key1 = doc.id) {
        value = withContext(Dispatchers.IO) {
            val file = runCatching { ScanHistoryStore.fileFor(context, doc) }.getOrNull() ?: return@withContext null
            ScanHistoryStore.renderPage(file, pageIndex = 0, maxEdgePx = 240)?.first?.asImageBitmap()
        }
    }
    val locale = Locale.getDefault()
    val dateLabel = remember(doc.createdAtMillis, locale) {
        val formatter = DateTimeFormatter.ofPattern("d MMM", locale)
        Instant.ofEpochMilli(doc.createdAtMillis)
            .atZone(ZoneId.systemDefault())
            .format(formatter)
    }

    AppCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = Spacing.md, end = Spacing.xs, top = 10.dp, bottom = 10.dp),
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(width = 44.dp, height = 56.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.White)
                    .border(0.5.dp, ext.divider, RoundedCornerShape(8.dp)),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = thumbnail
                if (bmp != null) {
                    Image(
                        bitmap = bmp,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Icon(
                        Icons.Rounded.PictureAsPdf,
                        contentDescription = null,
                        tint = ext.accents.blue,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    text = doc.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${ScanFormatting.formatPageCount(doc.pageCount)} · ${ScanFormatting.formatFileSize(doc.sizeBytes)} · $dateLabel",
                    style = MaterialTheme.typography.bodySmall.tabularNums,
                    color = ext.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onShare) {
                Icon(
                    Icons.Rounded.Share,
                    contentDescription = "Share ${doc.displayName}",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun ScanDetailSheet(
    doc: ScannedDocument,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit,
    onPreview: () -> Unit,
    onSaveToDevice: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val ext = MaterialTheme.extendedColors
    var draftName by remember(doc.id, doc.displayName) { mutableStateOf(doc.displayName.removeSuffix(".pdf")) }
    val normalizedDraft = ScanFormatting.sanitizeFileName(draftName, fallbackBase = "Scan", requiredExtension = "pdf")
    val nameChanged = draftName.isNotBlank() && normalizedDraft != doc.displayName

    val thumbnail by produceState<ImageBitmap?>(initialValue = null, key1 = doc.id) {
        value = withContext(Dispatchers.IO) {
            val file = runCatching { ScanHistoryStore.fileFor(context, doc) }.getOrNull() ?: return@withContext null
            ScanHistoryStore.renderPage(file, pageIndex = 0, maxEdgePx = 720)?.first?.asImageBitmap()
        }
    }

    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg)
                .padding(bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 64.dp, height = 84.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White)
                        .border(0.5.dp, ext.divider, RoundedCornerShape(10.dp))
                        .clickable(onClick = onPreview),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = thumbnail
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = "Preview page 1",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        Icon(
                            Icons.Rounded.PictureAsPdf,
                            contentDescription = null,
                            tint = ext.accents.blue,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        text = doc.displayName,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${ScanFormatting.formatPageCount(doc.pageCount)} · ${ScanFormatting.formatFileSize(doc.sizeBytes)}",
                        style = MaterialTheme.typography.bodyMedium.tabularNums,
                        color = ext.textMuted,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                AppTextField(
                    value = draftName,
                    onValueChange = { draftName = it.take(80) },
                    label = "File name (.pdf)",
                    placeholder = "Scan",
                    modifier = Modifier.weight(1f),
                )
                if (nameChanged) {
                    SecondaryButton(
                        text = "Rename",
                        onClick = { onRename(draftName) },
                    )
                }
            }

            PrimaryButton(
                text = "Save to device",
                modifier = Modifier.fillMaxWidth(),
                leadingIcon = { Icon(Icons.Rounded.Save, null, Modifier.size(18.dp)) },
                onClick = onSaveToDevice,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                SecondaryButton(
                    text = "Share",
                    modifier = Modifier.weight(1f),
                    leadingIcon = { Icon(Icons.Rounded.Share, null, Modifier.size(16.dp)) },
                    onClick = onShare,
                )
                SecondaryButton(
                    text = "Preview",
                    modifier = Modifier.weight(1f),
                    leadingIcon = { Icon(Icons.Rounded.Visibility, null, Modifier.size(16.dp)) },
                    onClick = onPreview,
                )
            }

            DestructiveButton(
                text = "Delete scan",
                modifier = Modifier.fillMaxWidth(),
                onClick = onDelete,
            )
        }
    }
}

@Composable
private fun PdfPreviewDialog(
    doc: ScannedDocument,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var pageIndex by remember(doc.id) { mutableIntStateOf(0) }
    var totalPages by remember(doc.id) { mutableIntStateOf(doc.pageCount.coerceAtLeast(1)) }
    val renderState by produceState<PdfPageRenderState>(
        initialValue = PdfPageRenderState.Loading,
        key1 = doc.id,
        key2 = pageIndex,
    ) {
        val rendered = withContext(Dispatchers.IO) {
            val file = runCatching { ScanHistoryStore.fileFor(context, doc) }.getOrNull() ?: return@withContext null
            ScanHistoryStore.renderPage(file, pageIndex = pageIndex, maxEdgePx = 1800)
        }
        value = if (rendered != null) {
            totalPages = rendered.second
            PdfPageRenderState.Loaded(rendered.first.asImageBitmap(), rendered.second)
        } else {
            PdfPageRenderState.Error
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0E1014))
                .systemBarsPadding()
                .padding(Spacing.lg),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = doc.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Page ${pageIndex + 1} of $totalPages",
                        style = MaterialTheme.typography.bodySmall.tabularNums,
                        color = Color.White.copy(alpha = 0.7f),
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close preview", tint = Color.White)
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = Spacing.md),
                contentAlignment = Alignment.Center,
            ) {
                when (val state = renderState) {
                    is PdfPageRenderState.Loaded -> {
                        Image(
                            bitmap = state.bitmap,
                            contentDescription = "Page ${pageIndex + 1}",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(12.dp)),
                        )
                    }
                    PdfPageRenderState.Loading -> {
                        LoadingIndicator(delayMillis = 0L)
                    }
                    PdfPageRenderState.Error -> {
                        Text(
                            text = "Couldn't render this PDF page",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.75f),
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }

            if (totalPages > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SecondaryButton(
                        text = "Previous",
                        enabled = pageIndex > 0,
                        modifier = Modifier.weight(1f),
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null, Modifier.size(18.dp)) },
                        onClick = { if (pageIndex > 0) pageIndex-- },
                    )
                    SecondaryButton(
                        text = "Next",
                        enabled = pageIndex < totalPages - 1,
                        modifier = Modifier.weight(1f),
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp)) },
                        onClick = { if (pageIndex < totalPages - 1) pageIndex++ },
                    )
                }
            }
        }
    }
}

@Composable
private fun ScannerFeaturePill(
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

private fun scannerErrorMessage(error: Throwable): String {
    if (error is MlKitException) {
        val msg = error.message.orEmpty()
        return when {
            msg.contains("RAM", ignoreCase = true) ||
                error.errorCode == MlKitException.UNSUPPORTED ->
                "This device doesn't have enough memory to run the document scanner"
            error.errorCode == MlKitException.NOT_ENOUGH_SPACE ->
                "Free up storage space to download the document scanner"
            error.errorCode == MlKitException.NETWORK_ISSUE ->
                "Connect to the internet to download the document scanner"
            error.errorCode == MlKitException.UNAVAILABLE ||
                msg.contains("Google Play services", ignoreCase = true) ->
                "Update Google Play services to use the document scanner"
            else -> "Document scanner is unavailable on this device"
        }
    }
    if (error is ApiException) {
        return when (error.statusCode) {
            CommonStatusCodes.NETWORK_ERROR ->
                "Connect to the internet to download the document scanner"
            ConnectionResult.SERVICE_VERSION_UPDATE_REQUIRED,
            ConnectionResult.SERVICE_MISSING,
            ConnectionResult.SERVICE_DISABLED,
            CommonStatusCodes.API_NOT_CONNECTED,
            -> "Update Google Play services to use the document scanner"
            else -> "Document scanner is unavailable on this device"
        }
    }
    return "Document scanner is unavailable on this device"
}

private fun Context.sharePdf(uri: Uri, displayName: String): Boolean {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "application/pdf"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, displayName)
        clipData = ClipData.newRawUri(displayName, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(intent, "Share $displayName").apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    return runCatching { startActivity(chooser) }.isSuccess
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}
