package com.daykit.feature.filelocker.ui

import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Movie
import com.daykit.core.designsystem.components.showUndo
import com.daykit.core.designsystem.components.TrashItem
import com.daykit.core.designsystem.components.RecentlyDeletedSheet
import com.daykit.core.designsystem.components.RecentlyDeletedAction
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daykit.AppContainer
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.AppExtendedFab
import com.daykit.core.designsystem.components.BetaBadge
import com.daykit.core.designsystem.components.AppTopBar
import com.daykit.core.designsystem.components.AppTopBarHeight
import com.daykit.core.designsystem.components.EmptyState
import com.daykit.core.designsystem.components.SecondaryButton
import com.daykit.core.designsystem.components.StatTile
import com.daykit.core.designsystem.components.rememberErrorReporter
import com.daykit.core.designsystem.extendedColors
import com.daykit.feature.filelocker.data.VaultFile
import com.daykit.feature.filelocker.data.VaultFileRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileLockerScreen(
    container: AppContainer,
    onBack: (() -> Unit)?,
) {
    com.daykit.core.security.SensitiveScreen(container.sensitiveKeyManager)
    val unlocked by container.sensitiveKeyManager.unlockedFlow.collectAsState()
    val authorize = com.daykit.feature.settings.ui.rememberSensitiveActions(container)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = container.vaultFileRepository
    val snackbarHostState = remember { SnackbarHostState() }
    val errors = rememberErrorReporter(snackbarHostState, scope)
    val selectedIds = remember { mutableStateListOf<String>() }
    var working by remember { mutableStateOf(false) }
    var pendingExportIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingShareConfirm by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var previewItem by remember { mutableStateOf<FileLockerPreviewItem?>(null) }
    var showTrash by remember { mutableStateOf(false) }

    val files by repository.observeFiles().collectAsStateWithLifecycle(initialValue = emptyList())
    val trashedFiles by repository.observeTrash().collectAsStateWithLifecycle(initialValue = emptyList())
    val selectionMode = selectedIds.isNotEmpty()
    val gridState = rememberLazyGridState()

    fun snack(text: String) {
        scope.launch { snackbarHostState.showSnackbar(text) }
    }

    // Drop selections that no longer exist outside composition.
    LaunchedEffect(files) {
        selectedIds.removeAll { id -> files.none { it.fileId == id } }
    }

    val exportFolderLauncher = rememberLauncherForActivityResult(DestinationFolderPickerContract()) { destinationUri ->
        if (destinationUri == null) {
            pendingExportIds = emptySet()
            snack("Choose a destination folder to export the selected files.")
            return@rememberLauncherForActivityResult
        }
        val exportIds = pendingExportIds
        pendingExportIds = emptySet()
        container.sensitiveKeyManager.runWhenUnlocked {
            if (exportIds.isNotEmpty()) authorize("Export ${exportIds.size} files outside DayKit") {
                errors.launchGuarded(
                    failureMessage = "Export failed. The files are still in the vault.",
                    onFailure = { working = false },
                ) {
                    working = true
                    val exported = withContext(Dispatchers.IO) {
                        val selected = repository.getFiles(exportIds)
                        exportFiles(context, repository, selected, destinationUri)
                    }
                    selectedIds.clear()
                    working = false
                    snack("$exported file(s) exported. The originals remain protected in the vault.")
                }
            }
        }
    }

    fun importUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        if (uris.size > 100) { snack("Choose at most 100 files"); return }
        errors.launchGuarded(
            failureMessage = "Import failed. Nothing was added to the vault.",
            onFailure = { working = false },
        ) {
            working = true
            var imported = 0
            var failed = 0
            var removedOriginals = 0
            withContext(Dispatchers.IO) {
                uris.forEach { uri ->
                    runCatching {
                        if (repository.importFile(uri)) removedOriginals += 1
                        imported += 1
                    }.onFailure { error ->
                        if (error is CancellationException) throw error
                        android.util.Log.w("FileVault", "Import failed")
                        failed += 1
                    }
                }
            }
            working = false
            snack(
                buildString {
                    append("$imported file(s) encrypted into the vault.")
                    if (failed > 0) append(" $failed failed.")
                    if (imported > removedOriginals) {
                        append(" If an original still appears in Gallery, delete it manually.")
                    }
                },
            )
        }
    }

    val pickMediaLauncher = rememberLauncherForActivityResult(HideableMediaPickerContract()) { uris ->
        if (uris.isNotEmpty()) {
            container.sensitiveKeyManager.runWhenUnlocked { pendingShareConfirm = uris }
        }
    }

    // Media shared into the app ("share to DayKit"): ask for confirmation before encrypting & moving.
    LaunchedEffect(Unit) {
        container.pendingVaultShares.collect { shared ->
            if (shared.isNotEmpty()) {
                container.pendingVaultShares.value = emptyList()
                pendingShareConfirm = shared
            }
        }
    }

    LaunchedEffect(unlocked) { if (!unlocked) previewItem = null }
    val activePreview = previewItem.takeIf { unlocked }
    if (activePreview != null) {
        FileLockerPreviewScreen(
            item = activePreview,
            repository = repository,
            onBack = { previewItem = null },
        )
        return
    }

    BackHandler(enabled = selectionMode) { selectedIds.clear() }

    val totalBytes = remember(files) { files.sumOf { it.sizeBytes } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (selectionMode) {
                SelectionTopBar(
                    onCancel = { selectedIds.clear() },
                    onExport = {
                        snack("Choose where to export the selected files.")
                        pendingExportIds = selectedIds.toSet()
                        container.sensitiveKeyManager.expectingActivityResult = true
                        exportFolderLauncher.launch(Unit)
                    },
                    onRestore = {
                        val toRestore = selectedIds.toList()
                        authorize("Move ${toRestore.size} files to shared storage") {
                        errors.launchGuarded(
                            failureMessage = "Unlock failed. The files are still in the vault.",
                            onFailure = { working = false },
                        ) {
                            working = true
                            var restored = 0
                            withContext(Dispatchers.IO) {
                                toRestore.forEach { fileId ->
                                    if (repository.restoreToGallery(fileId)) restored += 1
                                }
                            }
                            selectedIds.clear()
                            working = false
                            snack(
                                if (restored == toRestore.size) {
                                    "$restored file(s) unlocked back to Gallery."
                                } else {
                                    "$restored of ${toRestore.size} file(s) unlocked back to Gallery."
                                },
                            )
                        }
                        }
                    },
                    onDelete = {
                        val toDelete = selectedIds.toList()
                        errors.launchGuarded(
                            failureMessage = "Delete failed. Some files may still be in the vault.",
                            onFailure = { working = false },
                        ) {
                            working = true
                            withContext(Dispatchers.IO) {
                                toDelete.forEach { repository.delete(it) }
                            }
                            selectedIds.clear()
                            working = false
                            scope.launch {
                                snackbarHostState.showUndo("${toDelete.size} file(s) moved to Recently deleted") {
                                    toDelete.forEach { repository.restoreFromTrash(it) }
                                }
                            }
                        }
                    },
                    actionsEnabled = !working,
                )
            } else {
                AppTopBar(
                    title = "File Vault",
                    onBack = onBack,
                    titleContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "File Vault",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                            Spacer(Modifier.width(8.dp))
                            BetaBadge()
                        }
                    },
                    actions = { RecentlyDeletedAction(onClick = { showTrash = true }) },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (!selectionMode && files.isNotEmpty()) {
                AppExtendedFab(
                    icon = Icons.Rounded.Lock,
                    text = if (working) "Working…" else "Add files",
                    onClick = {
                        if (!working) {
                            container.sensitiveKeyManager.expectingActivityResult = true
                            pickMediaLauncher.launch(Unit)
                        }
                    },
                )
            }
        },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(bottom = innerPadding.calculateBottomPadding())) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                state = gridState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = Spacing.md, end = Spacing.md,
                    top = innerPadding.calculateTopPadding() +
                        if (selectionMode) 10.dp else Spacing.md,
                    bottom = Spacing.xxl + 72.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        if (selectionMode) {
                            Text(
                                text = "${selectedIds.size} selected",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(Spacing.md))
                        }
                        if (files.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                StatTile(
                                    label = "Protected files",
                                    value = "${files.size}",
                                    icon = Icons.Rounded.Shield,
                                    accent = MaterialTheme.extendedColors.accents.purple,
                                    modifier = Modifier.weight(1f),
                                )
                                StatTile(
                                    label = "Total size",
                                    value = totalBytes.toReadableSize(),
                                    icon = Icons.Rounded.FolderOpen,
                                    accent = MaterialTheme.extendedColors.accents.blue,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Spacer(Modifier.height(Spacing.sm))
                        }
                        SecurityInfo()
                        Spacer(Modifier.height(Spacing.md))
                    }
                }

                if (files.isEmpty()) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        EmptyState(
                            icon = Icons.Rounded.Shield,
                            title = "No protected files",
                            description = "Encrypt photos and videos so they stay protected in your vault.",
                            actionText = "Add files",
                            onAction = {
                                if (!working) {
                                    container.sensitiveKeyManager.expectingActivityResult = true
                                    pickMediaLauncher.launch(Unit)
                                }
                            },
                            modifier = Modifier.padding(top = Spacing.lg),
                        )
                    }
                } else {
                    items(files, key = { it.fileId }) { file ->
                        VaultFileTile(
                            file = file,
                            repository = repository,
                            selected = selectedIds.contains(file.fileId),
                            selectionMode = selectionMode,
                            onClick = {
                                if (selectionMode) {
                                    if (selectedIds.contains(file.fileId)) selectedIds.remove(file.fileId)
                                    else selectedIds.add(file.fileId)
                                } else {
                                    previewItem = FileLockerPreviewItem(
                                        fileId = file.fileId,
                                        name = file.name,
                                        mimeType = file.mimeType,
                                    )
                                }
                            },
                            onLongClick = {
                                if (!selectedIds.contains(file.fileId)) selectedIds.add(file.fileId)
                            },
                        )
                    }
                }
            }

            if (working) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth(),
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }

    // Deleting only moves files to Recently deleted. Deleting forever there is
    // permanent: the plaintext original was removed from Gallery on import, and
    // vault files are excluded from backup unless the user opted in.
    if (showTrash) {
        RecentlyDeletedSheet(
            items = trashedFiles.map { file ->
                TrashItem(
                    id = file.fileId,
                    title = file.name,
                    deletedAtMillis = file.deletedAtMillis ?: 0L,
                    icon = when {
                        file.isVideo -> Icons.Rounded.Movie
                        file.isImage -> Icons.Rounded.Image
                        else -> Icons.Rounded.Description
                    },
                )
            },
            onDismiss = { showTrash = false },
            onRestore = { item ->
                errors.launchGuarded("Couldn't restore that file.") { repository.restoreFromTrash(item.id) }
            },
            onDeleteForever = { item ->
                errors.launchGuarded("Couldn't delete that file.") {
                    withContext(Dispatchers.IO) { repository.deleteForever(item.id) }
                }
            },
            onEmpty = {
                errors.launchGuarded("Couldn't empty Recently deleted.") {
                    withContext(Dispatchers.IO) { repository.emptyTrash() }
                }
            },
        )
    }

    if (pendingShareConfirm.isNotEmpty()) {
        val count = pendingShareConfirm.size
        AlertDialog(
            onDismissRequest = { pendingShareConfirm = emptyList() },
            containerColor = MaterialTheme.extendedColors.card,
            shape = MaterialTheme.shapes.large,
            title = { Text("Add to File Vault?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    text = "Encrypt $count selected ${if (count == 1) "file" else "files"} into your File Vault? " +
                        "If Android permits, the original copy will be removed from Gallery after encryption.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.extendedColors.textMuted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val toImport = pendingShareConfirm
                        pendingShareConfirm = emptyList()
                        container.sensitiveKeyManager.runWhenUnlocked { importUris(toImport) }
                    },
                ) {
                    Text("Encrypt and move")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingShareConfirm = emptyList() }) {
                    Text("Cancel", color = MaterialTheme.extendedColors.textMuted)
                }
            },
        )
    }
}

@Composable
private fun SecurityInfo() {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Row(
            modifier = Modifier
                .clip(MaterialTheme.shapes.small)
                .clickable { expanded = !expanded }
                .padding(vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Rounded.Info,
                contentDescription = "How your files are protected",
                tint = MaterialTheme.extendedColors.textMuted,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(Spacing.sm))
            Text(
                text = "How your files are protected",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.extendedColors.textMuted,
            )
        }
        if (expanded) {
            Spacer(Modifier.height(Spacing.sm))
            AppCard(contentPadding = PaddingValues(Spacing.md)) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.extendedColors.textMuted,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(Spacing.sm))
                    Text(
                        text = "Files are encrypted (AES-256) and stored only inside this app. " +
                            "Other apps, file managers, and USB cannot read them. Export a file to use it elsewhere.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.extendedColors.textMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectionTopBar(
    onCancel: () -> Unit,
    onExport: () -> Unit,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
    actionsEnabled: Boolean,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.extendedColors.card)
            .windowInsetsPadding(WindowInsets.statusBars)
            .height(AppTopBarHeight)
            .padding(horizontal = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onCancel) {
            Icon(Icons.Rounded.Close, contentDescription = "Cancel", tint = MaterialTheme.colorScheme.onSurface)
        }
        Spacer(Modifier.weight(1f))
        IconButton(onClick = onDelete, enabled = actionsEnabled) {
            Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.width(Spacing.xs))
        SecondaryButton(
            text = "Unlock",
            enabled = actionsEnabled,
            leadingIcon = { Icon(Icons.Rounded.LockOpen, contentDescription = null, modifier = Modifier.size(16.dp)) },
            onClick = onRestore,
        )
        Spacer(Modifier.width(Spacing.xs))
        SecondaryButton(
            text = "Export",
            enabled = actionsEnabled,
            leadingIcon = { Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp)) },
            onClick = onExport,
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VaultFileTile(
    file: VaultFile,
    repository: VaultFileRepository,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    var thumb by remember(file.fileId) { mutableStateOf<ImageBitmap?>(null) }

    // Decrypt a downsampled thumbnail to RAM only. Videos show a placeholder.
    LaunchedEffectThumb(file, repository) { thumb = it }

    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.extendedColors.inputField)
            .then(
                if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, MaterialTheme.shapes.medium)
                else Modifier,
            )
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        val bmp = thumb
        if (bmp != null) {
            Image(
                bitmap = bmp,
                contentDescription = file.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    if (file.isVideo) Icons.Rounded.PlayCircle else Icons.Rounded.Image,
                    contentDescription = null,
                    tint = MaterialTheme.extendedColors.textMuted,
                    modifier = Modifier.size(28.dp),
                )
            }
        }

        if (file.isVideo && bmp != null) {
            Icon(
                Icons.Rounded.PlayCircle,
                contentDescription = "Video",
                tint = Color.White,
                modifier = Modifier.align(Alignment.Center).size(36.dp),
            )
        }

        if (selectionMode) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(Spacing.xs)
                    .size(22.dp)
                    .background(
                        if (selected) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.4f),
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun LaunchedEffectThumb(
    file: VaultFile,
    repository: VaultFileRepository,
    onLoaded: (ImageBitmap?) -> Unit,
) {
    androidx.compose.runtime.LaunchedEffect(file.fileId) {
        if (!file.isImage) return@LaunchedEffect
        val bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                repository.openDecryptedStream(file.fileId)?.use { input ->
                    BitmapFactory.decodeStream(input, null, bounds)
                }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 360) {
                    sample *= 2
                }
                repository.openDecryptedStream(file.fileId)?.use { input ->
                    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                    BitmapFactory.decodeStream(input, null, opts)?.asImageBitmap()
                }
            }.getOrNull()
        }
        onLoaded(bitmap)
    }
}

private class HideableMediaPickerContract : ActivityResultContract<Unit, List<Uri>>() {
    override fun createIntent(context: Context, input: Unit): Intent {
        return Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/*", "video/*"))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
    }

    override fun parseResult(resultCode: Int, intent: Intent?): List<Uri> {
        if (resultCode != Activity.RESULT_OK) return emptyList()
        val data = intent ?: return emptyList()
        val clipData = data.clipData
        if (clipData != null) {
            return List(clipData.itemCount) { index -> clipData.getItemAt(index).uri }
        }
        return data.data?.let(::listOf).orEmpty()
    }
}

private class DestinationFolderPickerContract : ActivityResultContract<Unit, Uri?>() {
    override fun createIntent(context: Context, input: Unit): Intent {
        return Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
    }

    override fun parseResult(resultCode: Int, intent: Intent?): Uri? {
        if (resultCode != Activity.RESULT_OK) return null
        return intent?.data
    }
}

private suspend fun exportFiles(
    context: Context,
    repository: VaultFileRepository,
    files: List<VaultFile>,
    destinationTreeUri: Uri,
): Int {
    val resolver = context.contentResolver
    val treeDocumentId = DocumentsContract.getTreeDocumentId(destinationTreeUri)
    val destinationDocumentUri = DocumentsContract.buildDocumentUriUsingTree(destinationTreeUri, treeDocumentId)
    var exported = 0
    files.forEach { file ->
        var outputUri: Uri? = null
        var ok = false
        runCatching {
            val created = DocumentsContract.createDocument(
                resolver,
                destinationDocumentUri,
                file.mimeType.ifBlank { "application/octet-stream" },
                file.name,
            ) ?: return@runCatching
            outputUri = created
            val out = resolver.openOutputStream(created) ?: return@runCatching
            ok = repository.exportTo(file.fileId, out)
            if (ok) exported += 1
        }.onFailure { error ->
            if (!ok && outputUri != null) {
                runCatching { DocumentsContract.deleteDocument(resolver, outputUri!!) }
            }
            if (error is CancellationException) throw error
        }
        if (!ok && outputUri != null) {
            runCatching { DocumentsContract.deleteDocument(resolver, outputUri!!) }
        }
    }
    return exported
}

private fun Long.toReadableSize(): String {
    if (this == 0L) return "0 B"
    if (this < 0L) return "Unknown size"
    val kb = this / 1024.0
    if (kb < 1024) return "${kb.toInt()} KB"
    val mb = kb / 1024.0
    if (mb < 1024) return "${String.format(java.util.Locale.US, "%.1f", mb)} MB"
    val gb = mb / 1024.0
    return "${String.format(java.util.Locale.US, "%.1f", gb)} GB"
}
