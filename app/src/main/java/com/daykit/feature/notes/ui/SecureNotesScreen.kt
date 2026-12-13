@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.daykit.feature.notes.ui

import android.text.format.DateUtils
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.daykit.AppContainer
import com.daykit.core.designsystem.SolidPage
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.components.AppBackButton
import com.daykit.core.designsystem.components.AppBottomSheet
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.AppFab
import com.daykit.core.designsystem.components.AppTextField
import com.daykit.core.designsystem.components.AppTopBar
import com.daykit.core.designsystem.components.EmptyState
import com.daykit.core.designsystem.components.FilterChipButton
import com.daykit.core.designsystem.components.LoadingIndicator
import com.daykit.core.designsystem.components.RecentlyDeletedAction
import com.daykit.core.designsystem.components.RecentlyDeletedSheet
import com.daykit.core.designsystem.components.SearchAppTopBar
import com.daykit.core.designsystem.components.TrashItem
import com.daykit.core.designsystem.components.rememberErrorReporter
import com.daykit.core.designsystem.components.rememberKeyboardBringIntoViewSpec
import com.daykit.core.designsystem.components.showUndo
import com.daykit.core.designsystem.extendedColors
import com.daykit.feature.notes.data.SecureNote
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private sealed interface NoteEditorState {
    data object Add : NoteEditorState
    data class Edit(val note: SecureNote) : NoteEditorState
}

@Composable
fun SecureNotesScreen(
    container: AppContainer,
    onBack: (() -> Unit)?,
) {
    com.daykit.core.security.SensitiveScreen(container.sensitiveKeyManager)
    val unlocked by container.sensitiveKeyManager.unlockedFlow.collectAsState()
    val context = androidx.compose.ui.platform.LocalContext.current
    if (!unlocked && !container.sensitiveKeyManager.expectingActivityResult) return
    val errors = rememberErrorReporter()
    var editorState by remember { mutableStateOf<NoteEditorState?>(null) }
    var actionNote by remember { mutableStateOf<SecureNote?>(null) }
    var showTrash by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var searchActive by remember { mutableStateOf(false) }
    var selectedLabel by remember { mutableStateOf<String?>(null) }
    val notes by container.secureNoteRepository
        .observeNotes()
        .collectAsStateWithLifecycle(initialValue = null)
    val imagesByNote by container.secureNoteRepository
        .observeImagesByNote()
        .collectAsStateWithLifecycle(initialValue = emptyMap())
    val trashedNotes by container.secureNoteRepository
        .observeTrash()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    BackHandler(enabled = searchActive || query.isNotBlank() || selectedLabel != null || onBack != null) {
        when {
            searchActive -> {
                searchActive = false
                query = ""
                selectedLabel = null
            }
            query.isNotBlank() || selectedLabel != null -> {
                query = ""
                selectedLabel = null
            }
            else -> onBack?.invoke()
        }
    }

    val filteredNotes = remember(notes, query, selectedLabel) {
        notes.orEmpty().filter { note ->
            val matchesQuery = query.isBlank() ||
                note.title.contains(query, ignoreCase = true) ||
                note.content.contains(query, ignoreCase = true) ||
                note.labels.contains(query, ignoreCase = true)
            val labels = note.labelList()
            val matchesLabel = selectedLabel == null || selectedLabel in labels
            matchesQuery && matchesLabel
        }
    }
    val uniqueLabels = remember(notes) {
        notes.orEmpty().flatMap { it.labelList() }.distinct().sorted()
    }

    editorState?.let { currentEditor ->
        // Writing gets a solid, plain page whatever the wallpaper.
        SolidPage {
            NoteEditorPage(
                state = currentEditor,
                existingLabels = uniqueLabels,
                repository = container.secureNoteRepository,
                onExpectActivityResult = {
                    container.sensitiveKeyManager.expectingActivityResult = true
                },
                onResultRequiresUnlock = container.sensitiveKeyManager::runWhenUnlocked,
                onClose = { editorState = null },
            )
        }
        return
    }

    val gridState = rememberLazyStaggeredGridState()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(errors.host) },
        topBar = {
            SearchAppTopBar(
                title = "Notes",
                query = query,
                onQueryChange = { query = it },
                searchActive = searchActive,
                onSearchActiveChange = { searchActive = it; if (!it) query = "" },
                onBack = onBack,
                searchPlaceholder = "Search notes",
                actions = { RecentlyDeletedAction(onClick = { showTrash = true }) },
            )
        },
        floatingActionButton = {
            AppFab(
                icon = Icons.Rounded.Add,
                contentDescription = "New note",
                onClick = { editorState = NoteEditorState.Add },
            )
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            when (val currentNotes = notes) {
                null -> Box(
                    modifier = Modifier.fillMaxSize().padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) { LoadingIndicator() }

                else -> LazyVerticalStaggeredGrid(
                    state = gridState,
                    columns = StaggeredGridCells.Fixed(2),
                    verticalItemSpacing = Spacing.md,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    contentPadding = PaddingValues(
                        start = Spacing.lg,
                        end = Spacing.lg,
                        top = innerPadding.calculateTopPadding() + Spacing.md,
                        bottom = Spacing.xxl + 72.dp,
                    ),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (uniqueLabels.isNotEmpty()) {
                        item(span = StaggeredGridItemSpan.FullLine) {
                            androidx.compose.foundation.layout.FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = Spacing.sm),
                            ) {
                                uniqueLabels.forEach { label ->
                                    FilterChipButton(
                                        text = label,
                                        selected = selectedLabel == label,
                                        onClick = {
                                            selectedLabel = if (selectedLabel == label) null else label
                                        },
                                    )
                                }
                            }
                        }
                    }

                    if (currentNotes.isEmpty()) {
                        item(span = StaggeredGridItemSpan.FullLine) {
                            EmptyState(
                                icon = Icons.AutoMirrored.Rounded.Notes,
                                title = "No secure notes",
                                description = "Tap + to write your first note.",
                                modifier = Modifier.padding(top = Spacing.xxl),
                            )
                        }
                    } else if (filteredNotes.isEmpty()) {
                        item(span = StaggeredGridItemSpan.FullLine) {
                            EmptyState(
                                icon = Icons.Rounded.SearchOff,
                                title = "No matching notes",
                                modifier = Modifier.padding(top = Spacing.xxl),
                            )
                        }
                    }

                    itemsIndexed(filteredNotes, key = { _, it -> it.noteId }) { _, note ->
                        NoteCard(
                            note = note,
                            previewImage = imagesByNote[note.noteId]?.firstOrNull(),
                            onClick = { editorState = NoteEditorState.Edit(note) },
                            onLongPress = { actionNote = note },
                        )
                    }
                }
            }
        }
    }

    actionNote?.let { note ->
        AppBottomSheet(onDismissRequest = { actionNote = null }) {
            NoteActionRow(
                icon = Icons.Rounded.Edit,
                text = "Edit",
                onClick = {
                    val target = note
                    actionNote = null
                    editorState = NoteEditorState.Edit(target)
                },
            )
            NoteActionRow(
                icon = Icons.Rounded.Delete,
                text = "Delete",
                destructive = true,
                onClick = {
                    actionNote = null
                    errors.launchGuarded("Couldn't delete that note.") {
                        container.secureNoteRepository.deleteNote(note.noteId)
                        scope.launch {
                            errors.host.showUndo("Moved to Recently deleted") {
                                container.secureNoteRepository.restoreNote(note.noteId)
                            }
                        }
                    }
                },
            )
            Spacer(Modifier.height(Spacing.sm))
        }
    }

    if (showTrash) {
        RecentlyDeletedSheet(
            items = trashedNotes.map { note ->
                TrashItem(
                    id = note.noteId,
                    title = note.title.ifBlank { note.content.lineSequence().firstOrNull().orEmpty() },
                    deletedAtMillis = note.deletedAtMillis ?: 0L,
                    icon = Icons.Rounded.Description,
                )
            },
            onDismiss = { showTrash = false },
            onRestore = { item ->
                errors.launchGuarded("Couldn't restore that note.") {
                    container.secureNoteRepository.restoreNote(item.id)
                }
            },
            onDeleteForever = { item ->
                errors.launchGuarded("Couldn't delete that note.") {
                    container.secureNoteRepository.deleteNoteForever(item.id)
                }
            },
            onEmpty = {
                errors.launchGuarded("Couldn't empty Recently deleted.") {
                    container.secureNoteRepository.emptyTrash()
                }
            },
        )
    }
}

@Composable
private fun NoteCard(
    note: SecureNote,
    previewImage: com.daykit.feature.notes.data.SecureNoteImage?,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    AppCard(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
                onLongClick = onLongPress,
            ),
        contentPadding = PaddingValues(Spacing.md),
    ) {
        if (previewImage != null) {
            var bitmap by remember(previewImage.imageId) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
            LaunchedEffect(previewImage.imageId) {
                bitmap = withContext(Dispatchers.Default) {
                    decodeSampledByteArray(previewImage.bytes, maxEdgePx = 480)?.asImageBitmap()
                }
            }
            val loaded = bitmap
            if (loaded != null) {
                androidx.compose.foundation.Image(
                    bitmap = loaded,
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp)
                        .clip(RoundedCornerShape(8.dp)),
                )
                Spacer(Modifier.height(Spacing.sm))
            }
        }
        Text(
            text = note.title.ifBlank { "Untitled" },
            style = MaterialTheme.typography.titleMedium,
            color = if (note.title.isBlank()) {
                MaterialTheme.extendedColors.textMuted
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        val preview = note.content.trim()
        if (preview.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.xs))
            Text(
                text = preview,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.extendedColors.textMuted,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val labels = note.labelList()
        if (labels.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.sm))
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                modifier = Modifier.fillMaxWidth(),
            ) {
                labels.forEach { label ->
                    NoteLabelChip(label)
                }
            }
        }
        Spacer(Modifier.height(Spacing.sm))
        Text(
            text = relativeDate(note.updatedAtMillis),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.extendedColors.textMuted,
        )
    }
}

@Composable
private fun NoteLabelChip(label: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.extendedColors.inputField,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 2.dp),
        )
    }
}

@Composable
private fun NoteActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    destructive: Boolean = false,
    onClick: () -> Unit,
) {
    val tint = if (destructive) MaterialTheme.extendedColors.danger else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(onClick = onClick)
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(Spacing.md))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = tint)
    }
}

@Composable
private fun NoteEditorPage(
    state: NoteEditorState,
    existingLabels: List<String>,
    repository: com.daykit.feature.notes.data.SecureNoteRepository,
    onExpectActivityResult: () -> Unit,
    onResultRequiresUnlock: (() -> Unit) -> Unit,
    onClose: () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val errors = rememberErrorReporter()
    val editingNote = (state as? NoteEditorState.Edit)?.note
    val titleState = remember(editingNote?.noteId) {
        TextFieldState(initialText = editingNote?.title.orEmpty())
    }
    val contentState = remember(editingNote?.noteId) {
        TextFieldState(initialText = editingNote?.content.orEmpty())
    }
    var selectedLabels by remember(editingNote?.noteId) {
        mutableStateOf(editingNote?.labelList()?.toSet().orEmpty())
    }
    var labelSheetOpen by remember { mutableStateOf(false) }
    // Persisted id: non-null once the note exists in the DB (immediately for edits,
    // or after the first image is attached to a new note).
    var persistedNoteId by remember(editingNote?.noteId) { mutableStateOf(editingNote?.noteId) }
    var images by remember(editingNote?.noteId) {
        mutableStateOf<List<com.daykit.feature.notes.data.SecureNoteImage>>(emptyList())
    }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val saveMutex = remember(editingNote?.noteId) { Mutex() }
    var lastSaved by remember(editingNote?.noteId) {
        mutableStateOf(Triple(titleState.text.toString(), contentState.text.toString(), selectedLabels))
    }

    suspend fun saveChanges() = withContext(NonCancellable) { saveMutex.withLock {
        val currentTitle = titleState.text.toString()
        val currentContent = contentState.text.toString()
        val snapshot = Triple(currentTitle, currentContent, selectedLabels)
        if (snapshot == lastSaved) return@withLock
        val cleanTitle = currentTitle.ifBlank { "Untitled" }
        val cleanContent = currentContent.ifBlank { " " }
        val labels = selectedLabels.sorted().joinToString(", ")
        if (persistedNoteId == null && currentTitle.isBlank() && currentContent.isBlank() && selectedLabels.isEmpty()) return@withLock
        val id = persistedNoteId
        if (id == null) persistedNoteId = repository.addNote(cleanTitle, cleanContent, labels)
        else repository.updateNote(id, cleanTitle, cleanContent, labels)
        lastSaved = snapshot
    } }

    // Save during editing as Android may stop the activity without a back press.
    LaunchedEffect(titleState, contentState) {
        snapshotFlow {
            Triple(titleState.text.toString(), contentState.text.toString(), selectedLabels)
        }.collectLatest {
            delay(250)
            try { saveChanges() } catch (e: CancellationException) { throw e }
            catch (e: Exception) { errors.show("Couldn't autosave this note.") }
        }
    }
    val latestSave by rememberUpdatedState<suspend () -> Unit>({ saveChanges() })
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                scope.launch(start = CoroutineStart.UNDISPATCHED) {
                    try { latestSave() } catch (e: Exception) {
                        android.util.Log.e("DayKit", "Saving note on pause failed", e)
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(editingNote?.noteId) {
        val id = editingNote?.noteId ?: return@LaunchedEffect
        try {
            images = repository.getImages(id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.e("DayKit", "Loading note images failed", e)
            errors.show("Couldn't load this note's images.")
        }
    }

    // Ensures the note is saved under saveMutex so image attach never races autosave.
    suspend fun ensureNoteId(): String = withContext(NonCancellable) {
        saveMutex.withLock {
            val currentTitle = titleState.text.toString()
            val currentContent = contentState.text.toString()
            val snapshot = Triple(currentTitle, currentContent, selectedLabels)
            val cleanTitle = currentTitle.ifBlank { "Untitled" }
            val cleanContent = currentContent.ifBlank { " " }
            val labels = selectedLabels.sorted().joinToString(", ")
            val existing = persistedNoteId
            if (existing != null) {
                repository.updateNote(existing, cleanTitle, cleanContent, labels)
                lastSaved = snapshot
                return@withLock existing
            }
            val newId = repository.addNote(cleanTitle, cleanContent, labels)
            persistedNoteId = newId
            lastSaved = snapshot
            newId
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            onResultRequiresUnlock {
                errors.launchGuarded("Couldn't attach that image.") {
                    val bytes = withContext(Dispatchers.IO) { decodeImageBytes(context, uri) }
                    if (bytes == null) {
                        errors.show("Could not decode that image.")
                        return@launchGuarded
                    }
                    val noteId = ensureNoteId()
                    repository.addImage(noteId, bytes)
                    images = repository.getImages(noteId)
                }
            }
        }
    }

    fun finish() {
        // On failure the editor deliberately stays open with the text intact — closing
        // here would silently discard whatever the user just wrote.
        errors.launchGuarded("Couldn't save this note. Your text is still here.") {
            saveChanges()
            onClose()
        }
    }

    BackHandler { finish() }

    val scrollState = rememberScrollState()
    val bringIntoViewSpec = rememberKeyboardBringIntoViewSpec(bottomMargin = Spacing.xl)
    var viewportHeightPx by remember { mutableIntStateOf(0) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(errors.host) },
        topBar = {
            AppTopBar(
                title = "",
                onBack = { finish() },
                titleContent = {
                    val headerLabels = selectedLabels.sorted()
                    if (headerLabels.isNotEmpty()) {
                        androidx.compose.foundation.layout.FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            headerLabels.forEach { label ->
                                FilterChipButton(
                                    text = label,
                                    selected = true,
                                    onClick = { selectedLabels = selectedLabels - label },
                                )
                            }
                        }
                    }
                },
                actions = {
                    androidx.compose.material3.IconButton(
                        onClick = {
                            onExpectActivityResult()
                            imagePicker.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                    ) {
                        Icon(
                            Icons.Rounded.Image,
                            contentDescription = "Add image",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                    androidx.compose.material3.IconButton(onClick = { labelSheetOpen = true }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Label,
                            contentDescription = "Add label",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                },
            )
        },
    ) { padding ->
        CompositionLocalProvider(LocalBringIntoViewSpec provides bringIntoViewSpec) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .consumeWindowInsets(padding)
                    .imePadding()
                    .onSizeChanged { viewportHeightPx = it.height }
                    .verticalScroll(scrollState)
                    .padding(horizontal = Spacing.xl),
            ) {
                NotePlainField(
                    state = titleState,
                    placeholder = "Title",
                    textStyle = MaterialTheme.typography.titleLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    singleLine = true,
                    viewportHeightPx = viewportHeightPx,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = Spacing.lg),
                )
                if (images.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.md))
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        images.forEach { image ->
                            EditorImageThumbnail(
                                image = image,
                                onDelete = {
                                    errors.launchGuarded("Couldn't remove that image.") {
                                        repository.deleteImage(image.imageId)
                                        persistedNoteId?.let { images = repository.getImages(it) }
                                    }
                                },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(Spacing.md))
                NotePlainField(
                    state = contentState,
                    placeholder = "Write something…",
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    singleLine = false,
                    viewportHeightPx = viewportHeightPx,
                    modifier = Modifier.fillMaxWidth(),
                )
                // Always larger than cursorBottomMarginPx so the last line can scroll
                // cleanly above the keyboard with comfortable breathing room.
                Spacer(Modifier.height(Spacing.xxl))
            }
        }
    }

    if (labelSheetOpen) {
        LabelSheet(
            existingLabels = existingLabels,
            selectedLabels = selectedLabels,
            onToggleLabel = { label ->
                selectedLabels = if (label in selectedLabels) {
                    selectedLabels - label
                } else {
                    selectedLabels + label
                }
            },
            onCreateLabel = { label -> selectedLabels = selectedLabels + label.trim() },
            onDismiss = { labelSheetOpen = false },
        )
    }
}

@Composable
private fun EditorImageThumbnail(
    image: com.daykit.feature.notes.data.SecureNoteImage,
    onDelete: () -> Unit,
) {
    var bitmap by remember(image.imageId) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(image.imageId) {
        bitmap = withContext(Dispatchers.Default) {
            decodeSampledByteArray(image.bytes, maxEdgePx = 320)?.asImageBitmap()
        }
    }
    Box(
        modifier = Modifier
            .size(96.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.extendedColors.inputField),
    ) {
        val loaded = bitmap
        if (loaded != null) {
            androidx.compose.foundation.Image(
                bitmap = loaded,
                contentDescription = "Note image",
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        androidx.compose.material3.Surface(
            onClick = onDelete,
            shape = androidx.compose.foundation.shape.CircleShape,
            color = MaterialTheme.extendedColors.card.copy(alpha = 0.7f),
            contentColor = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(4.dp)
                .size(24.dp),
        ) {
            Icon(
                Icons.Rounded.Close,
                contentDescription = "Remove image",
                modifier = Modifier.padding(4.dp),
            )
        }
    }
}

/** Decodes and downscales the picked image to a reasonable-size JPEG byte array. */
private fun decodeImageBytes(
    context: android.content.Context,
    uri: android.net.Uri,
): ByteArray? {
    return runCatching {
        val source = android.graphics.ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap = android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.isMutableRequired = false
            val maxDimension = 1600
            val (w, h) = info.size.width to info.size.height
            val largest = maxOf(w, h)
            if (largest > maxDimension) {
                val scale = maxDimension.toFloat() / largest
                decoder.setTargetSize(
                    (w * scale).toInt().coerceAtLeast(1),
                    (h * scale).toInt().coerceAtLeast(1),
                )
            }
        }
        val stream = java.io.ByteArrayOutputStream()
        bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 80, stream)
        bitmap.recycle()
        stream.toByteArray()
    }.getOrNull()
}

private fun decodeSampledByteArray(bytes: ByteArray, maxEdgePx: Int): android.graphics.Bitmap? {
    return runCatching {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxEdgePx) {
            sample *= 2
        }
        android.graphics.BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            android.graphics.BitmapFactory.Options().apply { inSampleSize = sample },
        )
    }.getOrNull()
}

@Composable
private fun LabelSheet(
    existingLabels: List<String>,
    selectedLabels: Set<String>,
    onToggleLabel: (String) -> Unit,
    onCreateLabel: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var newLabel by remember { mutableStateOf("") }
    val cleanNewLabel = newLabel.trim()
    val visibleLabels = remember(existingLabels, selectedLabels) {
        (existingLabels + selectedLabels).map { it.trim() }
            .filter { it.isNotBlank() }.distinct().sorted()
    }

    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Text(
                "Labels",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (visibleLabels.isNotEmpty()) {
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    visibleLabels.forEach { label ->
                        FilterChipButton(
                            text = label,
                            selected = label in selectedLabels,
                            onClick = { onToggleLabel(label) },
                        )
                    }
                }
            }
            AppTextField(
                value = newLabel,
                onValueChange = { newLabel = it },
                placeholder = "New label",
                trailingIcon = {
                    androidx.compose.material3.IconButton(
                        enabled = cleanNewLabel.isNotBlank(),
                        onClick = {
                            onCreateLabel(cleanNewLabel)
                            newLabel = ""
                        },
                    ) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = "Add label",
                            tint = if (cleanNewLabel.isNotBlank()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.extendedColors.textMuted
                            },
                        )
                    }
                },
            )
            Spacer(Modifier.height(Spacing.sm))
        }
    }
}

@Composable
private fun NotePlainField(
    state: TextFieldState,
    placeholder: String,
    textStyle: androidx.compose.ui.text.TextStyle,
    viewportHeightPx: Int,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
) {
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    var getTextLayoutResult by remember(state) { mutableStateOf<(() -> TextLayoutResult?)?>(null) }
    var isFocused by remember { mutableStateOf(false) }
    var previousViewportHeightPx by remember { mutableIntStateOf(0) }
    var wasFocused by remember { mutableStateOf(false) }
    val isEmpty by remember(state) { derivedStateOf { state.text.isEmpty() } }

    // BasicTextField(TextFieldState) brings the cursor into view automatically on edits and
    // cursor moves, but when the viewport shrinks (keyboard opening/expanding) or focus jumps
    // back into the field, explicitly bring the current cursor rect into view too.
    LaunchedEffect(isFocused, viewportHeightPx) {
        val viewportShrunk = previousViewportHeightPx > 0 && viewportHeightPx in 1 until previousViewportHeightPx
        val newlyFocused = isFocused && !wasFocused
        previousViewportHeightPx = viewportHeightPx
        wasFocused = isFocused
        if (isFocused && (viewportShrunk || newlyFocused)) {
            val layout = getTextLayoutResult?.invoke() ?: return@LaunchedEffect
            val offset = state.selection.end.coerceIn(0, layout.layoutInput.text.length)
            bringIntoViewRequester.bringIntoView(layout.getCursorRect(offset))
        }
    }

    Box(modifier = modifier) {
        if (isEmpty) {
            Text(placeholder, style = textStyle, color = MaterialTheme.extendedColors.textMuted)
        }
        BasicTextField(
            state = state,
            textStyle = textStyle,
            lineLimits = if (singleLine) {
                TextFieldLineLimits.SingleLine
            } else {
                TextFieldLineLimits.MultiLine()
            },
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Sentences,
                imeAction = if (singleLine) ImeAction.Next else ImeAction.Default,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            onTextLayout = { getResult -> getTextLayoutResult = getResult },
            modifier = Modifier
                .fillMaxWidth()
                .bringIntoViewRequester(bringIntoViewRequester)
                .onFocusChanged { isFocused = it.isFocused },
        )
    }
}

private fun relativeDate(millis: Long): String {
    if (millis <= 0L) return ""
    return DateUtils.getRelativeTimeSpanString(
        millis,
        System.currentTimeMillis(),
        DateUtils.MINUTE_IN_MILLIS,
        DateUtils.FORMAT_ABBREV_RELATIVE,
    ).toString()
}

private fun SecureNote.labelList(): List<String> {
    return labels.split(",").map { it.trim() }.filter { it.isNotBlank() }
}
