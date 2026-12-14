@file:OptIn(
    androidx.compose.foundation.ExperimentalFoundationApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package com.daykit.feature.editor.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.FindReplace
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SaveAs
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.daykit.core.backup.BackupLimits
import com.daykit.core.data.AppPreferences
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.asAccentContainer
import com.daykit.core.designsystem.components.AppBottomSheet
import com.daykit.core.designsystem.components.AppListRow
import com.daykit.core.designsystem.components.AppTextField
import com.daykit.core.designsystem.components.AppTopBar
import com.daykit.core.designsystem.components.DestructiveButton
import com.daykit.core.designsystem.components.FilterChipButton
import com.daykit.core.designsystem.components.PrimaryButton
import com.daykit.core.designsystem.components.RowDivider
import com.daykit.core.designsystem.components.SecondaryButton
import com.daykit.core.designsystem.components.rememberKeyboardBringIntoViewSpec
import com.daykit.core.designsystem.extendedColors
import com.daykit.core.designsystem.tabularNums
import com.daykit.feature.editor.data.EditorDraft
import com.daykit.feature.editor.data.EditorFontFamily
import com.daykit.feature.editor.data.EditorFontSize
import com.daykit.feature.editor.data.EditorSearch
import com.daykit.feature.editor.data.EditorStats
import com.daykit.feature.editor.data.EditorStorage
import com.daykit.feature.editor.data.MarkdownBlock
import com.daykit.feature.editor.data.MarkdownParser
import com.daykit.feature.editor.data.RecentEditorFile
import com.daykit.feature.editor.data.TextUndoStack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private enum class SaveTarget {
    TextFile,
    Pdf,
    ImagesPdf,
}

private sealed interface PendingLeaveAction {
    data object Back : PendingLeaveAction
    data object NewDocument : PendingLeaveAction
    data object OpenPicker : PendingLeaveAction
    data class OpenRecent(val file: RecentEditorFile) : PendingLeaveAction
}

private val RecentDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())

@Composable
fun EditorScreen(
    onBack: () -> Unit,
    // Must run before every external launch: otherwise backgrounding swaps the
    // whole UI for the unlock gate, dropping the result and the unsaved text.
    onExpectActivityResult: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var fileName by remember { mutableStateOf("untitled.txt") }
    var fileUri by remember { mutableStateOf<Uri?>(null) }
    val contentState = remember { TextFieldState() }
    var savedContent by remember { mutableStateOf("") }
    var renamedDirty by remember { mutableStateOf(false) }
    val contentText by remember { derivedStateOf { contentState.text.toString() } }
    val isDirty by remember {
        derivedStateOf { renamedDirty || contentText != savedContent }
    }

    // Undo / Redo stack
    val undoStack = remember { TextUndoStack(maxEntries = 60) }
    var undoVersion by remember { mutableIntStateOf(0) }
    var suppressUndoRecord by remember { mutableStateOf(false) }
    val canUndo = remember(undoVersion) { undoStack.canUndo }
    val canRedo = remember(undoVersion) { undoStack.canRedo }

    // Find & Replace + Preview
    var findOpen by rememberSaveable { mutableStateOf(false) }
    var replaceExpanded by rememberSaveable { mutableStateOf(false) }
    var findQuery by rememberSaveable { mutableStateOf("") }
    var replaceQuery by rememberSaveable { mutableStateOf("") }
    var matchCase by rememberSaveable { mutableStateOf(false) }
    var activeMatchIndex by remember { mutableIntStateOf(0) }
    var previewMode by rememberSaveable { mutableStateOf(false) }

    // Preferences: typography & recent files
    val fontSizePref by AppPreferences.rememberPreference(AppPreferences.KEY_EDITOR_FONT_SIZE) {
        EditorFontSize.fromName(AppPreferences.editorFontSizeName)
    }
    val fontFamilyPref by AppPreferences.rememberPreference(AppPreferences.KEY_EDITOR_FONT_FAMILY) {
        EditorFontFamily.fromName(AppPreferences.editorFontFamilyName)
    }
    val recentFilesJson by AppPreferences.rememberPreference(AppPreferences.KEY_EDITOR_RECENT_FILES) {
        AppPreferences.editorRecentFilesJson
    }
    val recentFiles = remember(recentFilesJson) { EditorStorage.parseRecent(recentFilesJson) }

    var pendingSaveTargetName by rememberSaveable { mutableStateOf(SaveTarget.TextFile.name) }
    var pendingImageUriStrings by rememberSaveable { mutableStateOf<List<String>>(emptyList()) }
    var pendingLeaveAction by remember { mutableStateOf<PendingLeaveAction?>(null) }
    var postSaveAction by remember { mutableStateOf<PendingLeaveAction?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var renameOpen by remember { mutableStateOf(false) }
    var draftChecked by remember { mutableStateOf(false) }

    fun setPendingSaveTarget(target: SaveTarget) {
        pendingSaveTargetName = target.name
    }

    fun showMessage(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    fun recordRecent(uri: Uri, name: String) {
        val next = EditorStorage.addRecent(recentFiles, uri.toString(), name)
        AppPreferences.editorRecentFilesJson = EditorStorage.serializeRecent(next)
    }

    fun removeRecent(uriString: String) {
        val next = recentFiles.filterNot { it.uriString == uriString }
        AppPreferences.editorRecentFilesJson = EditorStorage.serializeRecent(next)
    }

    fun setEditorText(newText: String, resetUndo: Boolean = false, cursorPos: Int? = null) {
        suppressUndoRecord = true
        contentState.edit {
            replace(0, length, newText)
            val target = (cursorPos ?: newText.length).coerceIn(0, newText.length)
            placeCursorBeforeCharAt(target)
        }
        if (resetUndo) {
            undoStack.reset(newText)
            undoVersion++
        }
    }

    // Restore unsaved draft once on launch
    LaunchedEffect(Unit) {
        val draft = withContext(Dispatchers.IO) { EditorStorage.loadDraft(context) }
        if (draft != null && contentState.text.isEmpty()) {
            fileName = draft.fileName
            fileUri = draft.uriString?.let { runCatching { Uri.parse(it) }.getOrNull() }
            savedContent = draft.savedContent
            renamedDirty = draft.content != draft.savedContent
            setEditorText(draft.content, resetUndo = true, cursorPos = 0)
            showMessage("Restored unsaved draft")
        }
        draftChecked = true
    }

    // Debounced undo snapshot recording
    LaunchedEffect(contentText) {
        if (suppressUndoRecord) {
            suppressUndoRecord = false
            return@LaunchedEffect
        }
        delay(350L)
        undoStack.record(contentText)
        undoVersion++
    }

    // Debounced draft autosave / cleanup
    LaunchedEffect(draftChecked, contentText, fileName, isDirty) {
        if (!draftChecked) return@LaunchedEffect
        delay(600L)
        withContext(Dispatchers.IO) {
            if (isDirty) {
                EditorStorage.saveDraft(
                    context,
                    EditorDraft(
                        fileName = fileName,
                        uriString = fileUri?.toString(),
                        content = contentText,
                        savedContent = savedContent,
                    ),
                )
            } else {
                EditorStorage.clearDraft(context)
            }
        }
    }

    fun openUriDirectly(uri: Uri, pruneOnFailure: Boolean = false) {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    takePersistableReadWritePermission(context, uri)
                    val bytes = context.contentResolver.openInputStream(uri)?.use {
                        BackupLimits.readBounded(it, MAX_EDITOR_FILE_BYTES, "File exceeds the 5 MB editor limit.")
                    } ?: error("Cannot open file")
                    val name = context.displayName(uri) ?: "opened.txt"
                    name to bytes.toString(Charsets.UTF_8)
                }
            }
            result.onSuccess { (name, text) ->
                fileName = name
                fileUri = uri
                savedContent = text
                renamedDirty = false
                previewMode = false
                setEditorText(text, resetUndo = true, cursorPos = 0)
                recordRecent(uri, name)
                withContext(Dispatchers.IO) { EditorStorage.clearDraft(context) }
                showMessage("Opened $name")
            }.onFailure {
                if (pruneOnFailure) removeRecent(uri.toString())
                showMessage(if (pruneOnFailure) "File is no longer accessible" else "Open failed (max 5 MB)")
            }
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        openUriDirectly(uri, pruneOnFailure = false)
    }

    fun resetToNewDocument() {
        fileName = "untitled.txt"
        fileUri = null
        savedContent = ""
        renamedDirty = false
        previewMode = false
        suppressUndoRecord = true
        contentState.clearText()
        undoStack.reset("")
        undoVersion++
        scope.launch(Dispatchers.IO) { EditorStorage.clearDraft(context) }
    }

    fun executeAction(action: PendingLeaveAction) {
        when (action) {
            PendingLeaveAction.Back -> onBack()
            PendingLeaveAction.NewDocument -> resetToNewDocument()
            PendingLeaveAction.OpenPicker -> {
                onExpectActivityResult()
                runCatching {
                    openDocumentLauncher.launch(
                        arrayOf("text/*", "application/json", "text/csv", "application/xml", "application/javascript"),
                    )
                }.onFailure { showMessage("No file picker available") }
            }
            is PendingLeaveAction.OpenRecent -> {
                val parsed = runCatching { Uri.parse(action.file.uriString) }.getOrNull()
                if (parsed != null) openUriDirectly(parsed, pruneOnFailure = true)
            }
        }
    }

    fun requestAction(action: PendingLeaveAction) {
        if (isDirty) {
            pendingLeaveAction = action
        } else {
            executeAction(action)
        }
    }

    fun writeTextTo(uri: Uri, onSaved: (() -> Unit)? = null) {
        val textSnapshot = contentState.text.toString()
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.openTruncatingOutputStream(uri)?.use { output ->
                        output.write(textSnapshot.toByteArray(Charsets.UTF_8))
                    } ?: error("Cannot open file")
                    runCatching { context.displayName(uri) }.getOrNull()
                }
            }
            result.onSuccess { resolvedName ->
                val finalName = resolvedName ?: fileName
                fileName = finalName
                fileUri = uri
                savedContent = textSnapshot
                renamedDirty = false
                recordRecent(uri, finalName)
                withContext(Dispatchers.IO) { EditorStorage.clearDraft(context) }
                showMessage("Saved")
                onSaved?.invoke()
            }.onFailure {
                postSaveAction = null
                showMessage("Save failed")
            }
        }
    }

    fun writePdfTo(uri: Uri) {
        val textSnapshot = contentState.text.toString()
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.openTruncatingOutputStream(uri)?.use { output ->
                        val pdf = createPdfBytes(textSnapshot)
                        try {
                            pdf.writeTo(output)
                        } finally {
                            pdf.close()
                        }
                    } ?: error("Cannot create PDF")
                }
            }
            result.onSuccess { showMessage("PDF exported") }
                .onFailure { showMessage("PDF export failed") }
        }
    }

    fun writeImagesPdfTo(uri: Uri, imageUris: List<Uri>) {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    context.openTruncatingOutputStream(uri)?.use { output ->
                        val pdf = createPdfFromImages(context, imageUris)
                        try {
                            pdf.writeTo(output)
                        } finally {
                            pdf.close()
                        }
                    } ?: error("Cannot create PDF")
                }
            }
            result.onSuccess { showMessage("Image PDF exported") }
                .onFailure { showMessage("Image PDF failed") }
        }
    }

    val createDocumentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*"),
    ) { uri ->
        if (uri == null) {
            postSaveAction = null
            return@rememberLauncherForActivityResult
        }
        takePersistableCreatePermission(context, uri)
        val target = runCatching { SaveTarget.valueOf(pendingSaveTargetName) }.getOrDefault(SaveTarget.TextFile)
        when (target) {
            SaveTarget.TextFile -> {
                val followUp = postSaveAction
                postSaveAction = null
                writeTextTo(uri) { followUp?.let(::executeAction) }
            }
            SaveTarget.Pdf -> writePdfTo(uri)
            SaveTarget.ImagesPdf -> {
                val uris = pendingImageUriStrings.mapNotNull { runCatching { Uri.parse(it) }.getOrNull() }
                pendingImageUriStrings = emptyList()
                writeImagesPdfTo(uri, uris)
            }
        }
    }

    val pickImagesLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetMultipleContents(),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        pendingImageUriStrings = uris.map { it.toString() }
        setPendingSaveTarget(SaveTarget.ImagesPdf)
        onExpectActivityResult()
        runCatching {
            createDocumentLauncher.launch("images.pdf")
        }.onFailure {
            pendingImageUriStrings = emptyList()
            showMessage("No file saver available")
        }
    }

    fun saveCurrent(thenExecute: PendingLeaveAction? = null) {
        val uri = fileUri
        if (uri != null) {
            writeTextTo(uri) { thenExecute?.let(::executeAction) }
        } else {
            postSaveAction = thenExecute
            setPendingSaveTarget(SaveTarget.TextFile)
            onExpectActivityResult()
            runCatching {
                createDocumentLauncher.launch(fileName.cleanFileName("untitled.txt"))
            }.onFailure {
                postSaveAction = null
                showMessage("No file saver available")
            }
        }
    }

    fun share() {
        val textSnapshot = contentState.text.toString()
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { context.shareableTextUri(fileName.cleanFileName("untitled.txt"), textSnapshot) }
            }
            result.onSuccess {
                onExpectActivityResult()
                context.shareFile(it, fileName.cleanFileName("untitled.txt"))
            }.onFailure {
                showMessage("Share failed")
            }
        }
    }

    BackHandler(enabled = isDirty) {
        pendingLeaveAction = PendingLeaveAction.Back
    }

    val matches = remember(contentText, findQuery, matchCase, findOpen) {
        if (!findOpen || findQuery.isEmpty()) emptyList()
        else EditorSearch.findMatches(contentText, findQuery, ignoreCase = !matchCase)
    }
    LaunchedEffect(matches.size) {
        activeMatchIndex = if (matches.isEmpty()) 0 else activeMatchIndex.coerceIn(0, matches.lastIndex)
    }

    val wordCount by remember { derivedStateOf { EditorStats.wordCount(contentText) } }
    val lineCount by remember { derivedStateOf { EditorStats.lineCount(contentText) } }
    val charCount by remember { derivedStateOf { contentText.length } }
    val isEmpty by remember { derivedStateOf { contentText.isEmpty() } }

    val scrollState = rememberScrollState()
    val bringIntoViewSpec = rememberKeyboardBringIntoViewSpec(bottomMargin = Spacing.xl)
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    var getTextLayoutResult by remember { mutableStateOf<(() -> TextLayoutResult?)?>(null) }
    var editorFocused by remember { mutableStateOf(false) }
    var viewportHeightPx by remember { mutableIntStateOf(0) }
    var previousViewportHeightPx by remember { mutableIntStateOf(0) }
    var wasFocused by remember { mutableStateOf(false) }

    fun jumpToMatch(index: Int) {
        if (matches.isEmpty()) return
        val safe = ((index % matches.size) + matches.size) % matches.size
        activeMatchIndex = safe
        val range = matches[safe]
        previewMode = false
        contentState.edit {
            selection = TextRange(range.first, (range.last + 1).coerceAtMost(length))
        }
        scope.launch {
            val layout = getTextLayoutResult?.invoke() ?: return@launch
            val offset = range.first.coerceIn(0, layout.layoutInput.text.length)
            bringIntoViewRequester.bringIntoView(layout.getCursorRect(offset))
        }
    }

    LaunchedEffect(editorFocused, viewportHeightPx) {
        val viewportShrunk = previousViewportHeightPx > 0 && viewportHeightPx in 1 until previousViewportHeightPx
        val newlyFocused = editorFocused && !wasFocused
        previousViewportHeightPx = viewportHeightPx
        wasFocused = editorFocused
        if (editorFocused && (viewportShrunk || newlyFocused)) {
            val layout = getTextLayoutResult?.invoke() ?: return@LaunchedEffect
            val offset = contentState.selection.end.coerceIn(0, layout.layoutInput.text.length)
            bringIntoViewRequester.bringIntoView(layout.getCursorRect(offset))
        }
    }

    val editorFontFamily = when (fontFamilyPref) {
        EditorFontFamily.Monospace -> FontFamily.Monospace
        EditorFontFamily.Sans -> FontFamily.Default
    }
    val editorFontSize = fontSizePref.sp.sp
    val ext = MaterialTheme.extendedColors

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
        ) {
            AppTopBar(
                title = fileName,
                onBack = { requestAction(PendingLeaveAction.Back) },
                titleContent = {
                    Column(Modifier.clickable { renameOpen = true }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = fileName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            if (isDirty) {
                                Spacer(Modifier.width(Spacing.sm))
                                Box(
                                    Modifier
                                        .size(8.dp)
                                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                                )
                            }
                        }
                        Text(
                            text = when {
                                previewMode -> "Markdown preview"
                                isDirty -> "Unsaved changes"
                                fileUri == null -> "New document"
                                else -> "Saved locally"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { saveCurrent() }) {
                        Icon(Icons.Rounded.Save, contentDescription = "Save", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = { share() }) {
                        Icon(Icons.Rounded.Share, contentDescription = "Share", tint = MaterialTheme.colorScheme.onSurface)
                    }
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "More", tint = MaterialTheme.colorScheme.onSurface)
                    }
                },
            )

            // Collapsible Find & Replace bar
            if (findOpen) {
                FindReplaceBar(
                    findQuery = findQuery,
                    onFindQueryChange = { findQuery = it },
                    replaceQuery = replaceQuery,
                    onReplaceQueryChange = { replaceQuery = it },
                    replaceExpanded = replaceExpanded,
                    onToggleReplace = { replaceExpanded = !replaceExpanded },
                    matchCase = matchCase,
                    onToggleMatchCase = { matchCase = !matchCase },
                    matchCount = matches.size,
                    activeIndex = activeMatchIndex,
                    onPrev = { jumpToMatch(activeMatchIndex - 1) },
                    onNext = { jumpToMatch(activeMatchIndex + 1) },
                    onReplaceOne = {
                        if (matches.isNotEmpty()) {
                            val range = matches[activeMatchIndex.coerceIn(0, matches.lastIndex)]
                            val updated = EditorSearch.replaceRange(contentText, range, replaceQuery)
                            undoStack.record(contentText)
                            setEditorText(updated, cursorPos = range.first + replaceQuery.length)
                            undoStack.record(updated)
                            undoVersion++
                        }
                    },
                    onReplaceAll = {
                        if (findQuery.isNotEmpty()) {
                            val (updated, count) = EditorSearch.replaceAll(
                                contentText,
                                findQuery,
                                replaceQuery,
                                ignoreCase = !matchCase,
                            )
                            if (count > 0) {
                                undoStack.record(contentText)
                                setEditorText(updated, cursorPos = 0)
                                undoStack.record(updated)
                                undoVersion++
                                showMessage("Replaced $count occurrence${if (count == 1) "" else "s"}")
                            }
                        }
                    },
                    onClose = { findOpen = false },
                )
            }

            // Borderless full-bleed editor OR Markdown preview
            if (previewMode) {
                MarkdownPreviewBody(
                    markdown = contentText,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                )
            } else {
                CompositionLocalProvider(LocalBringIntoViewSpec provides bringIntoViewSpec) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .onSizeChanged { viewportHeightPx = it.height }
                            .verticalScroll(scrollState)
                            .padding(
                                start = Spacing.lg,
                                end = Spacing.lg,
                                top = 10.dp,
                            ),
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (isEmpty) {
                                Text(
                                    text = "Start writing…",
                                    color = ext.textMuted,
                                    style = TextStyle(
                                        fontFamily = editorFontFamily,
                                        fontSize = editorFontSize,
                                        lineHeight = (fontSizePref.sp + 7).sp,
                                    ),
                                )
                            }
                            BasicTextField(
                                state = contentState,
                                lineLimits = TextFieldLineLimits.MultiLine(),
                                textStyle = TextStyle(
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontFamily = editorFontFamily,
                                    fontSize = editorFontSize,
                                    lineHeight = (fontSizePref.sp + 7).sp,
                                ),
                                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None),
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                onTextLayout = { getResult -> getTextLayoutResult = getResult },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .bringIntoViewRequester(bringIntoViewRequester)
                                    .onFocusChanged { editorFocused = it.isFocused },
                            )
                        }
                        Spacer(Modifier.height(Spacing.xxl))
                    }
                }
            }

            // Bottom stats + quick tool bar (Undo / Redo / Find / Preview)
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(0.5.dp)
                    .background(ext.divider),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = Spacing.lg, end = Spacing.xs, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "$lineCount ln · $wordCount w · $charCount ch",
                    style = MaterialTheme.typography.labelMedium.tabularNums,
                    color = ext.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    enabled = canUndo && !previewMode,
                    onClick = {
                        undoStack.undo()?.let { prev ->
                            setEditorText(prev)
                            undoVersion++
                        }
                    },
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Undo",
                        tint = if (canUndo && !previewMode) MaterialTheme.colorScheme.onSurface else ext.textTertiary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    enabled = canRedo && !previewMode,
                    onClick = {
                        undoStack.redo()?.let { next ->
                            setEditorText(next)
                            undoVersion++
                        }
                    },
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = "Redo",
                        tint = if (canRedo && !previewMode) MaterialTheme.colorScheme.onSurface else ext.textTertiary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = {
                        findOpen = !findOpen
                        if (findOpen) previewMode = false
                    },
                ) {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = "Find and replace",
                        tint = if (findOpen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
                IconButton(
                    onClick = {
                        previewMode = !previewMode
                        if (previewMode) findOpen = false
                    },
                ) {
                    Icon(
                        imageVector = if (previewMode) Icons.Rounded.Edit else Icons.Rounded.Visibility,
                        contentDescription = if (previewMode) "Edit text" else "Markdown preview",
                        tint = if (previewMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                .padding(bottom = 52.dp),
        )
    }

    // Unsaved changes guard sheet (Save / Discard / Keep editing)
    pendingLeaveAction?.let { action ->
        AppBottomSheet(onDismissRequest = { pendingLeaveAction = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.lg)
                    .padding(bottom = Spacing.xl),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Text(
                    text = "Unsaved changes",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Save changes to \"$fileName\" before continuing?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ext.textMuted,
                )
                Spacer(Modifier.height(Spacing.sm))
                PrimaryButton(
                    text = "Save",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        pendingLeaveAction = null
                        saveCurrent(thenExecute = action)
                    },
                )
                DestructiveButton(
                    text = "Discard changes",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        pendingLeaveAction = null
                        scope.launch(Dispatchers.IO) { EditorStorage.clearDraft(context) }
                        executeAction(action)
                    },
                )
                SecondaryButton(
                    text = "Keep editing",
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { pendingLeaveAction = null },
                )
            }
        }
    }

    // Document, View Options & Recent Files sheet
    if (menuOpen) {
        AppBottomSheet(onDismissRequest = { menuOpen = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = Spacing.lg),
            ) {
                Text(
                    text = "Document",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
                )
                AppListRow(
                    headline = "New document",
                    leadingIcon = Icons.Rounded.Add,
                    onClick = {
                        menuOpen = false
                        requestAction(PendingLeaveAction.NewDocument)
                    },
                )
                AppListRow(
                    headline = "Open…",
                    leadingIcon = Icons.Rounded.FileOpen,
                    onClick = {
                        menuOpen = false
                        requestAction(PendingLeaveAction.OpenPicker)
                    },
                )
                AppListRow(
                    headline = "Save as…",
                    leadingIcon = Icons.Rounded.SaveAs,
                    onClick = {
                        menuOpen = false
                        setPendingSaveTarget(SaveTarget.TextFile)
                        onExpectActivityResult()
                        runCatching {
                            createDocumentLauncher.launch(fileName.cleanFileName("untitled.txt"))
                        }.onFailure { showMessage("No file saver available") }
                    },
                )
                AppListRow(
                    headline = "Export as PDF",
                    leadingIcon = Icons.Rounded.PictureAsPdf,
                    onClick = {
                        menuOpen = false
                        setPendingSaveTarget(SaveTarget.Pdf)
                        onExpectActivityResult()
                        runCatching {
                            createDocumentLauncher.launch(fileName.withExtension("pdf"))
                        }.onFailure { showMessage("No file saver available") }
                    },
                )
                AppListRow(
                    headline = "Rename",
                    leadingIcon = Icons.Rounded.DriveFileRenameOutline,
                    onClick = {
                        menuOpen = false
                        renameOpen = true
                    },
                )
                AppListRow(
                    headline = "Images to PDF",
                    leadingIcon = Icons.Rounded.Image,
                    onClick = {
                        menuOpen = false
                        onExpectActivityResult()
                        runCatching {
                            pickImagesLauncher.launch("image/*")
                        }.onFailure { showMessage("No photo picker available") }
                    },
                )

                // View options
                Spacer(Modifier.height(Spacing.sm))
                RowDivider(startIndent = Spacing.lg)
                Spacer(Modifier.height(Spacing.md))
                Text(
                    text = "Appearance",
                    style = MaterialTheme.typography.titleSmall,
                    color = ext.textMuted,
                    modifier = Modifier.padding(horizontal = Spacing.lg),
                )
                Spacer(Modifier.height(Spacing.sm))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.lg),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    EditorFontSize.entries.forEach { size ->
                        FilterChipButton(
                            text = size.label,
                            selected = fontSizePref == size,
                            onClick = { AppPreferences.editorFontSizeName = size.name },
                        )
                    }
                    EditorFontFamily.entries.forEach { family ->
                        FilterChipButton(
                            text = family.label,
                            selected = fontFamilyPref == family,
                            onClick = { AppPreferences.editorFontFamilyName = family.name },
                        )
                    }
                }

                // Recent files
                if (recentFiles.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.md))
                    RowDivider(startIndent = Spacing.lg)
                    Spacer(Modifier.height(Spacing.md))
                    Text(
                        text = "Recent files",
                        style = MaterialTheme.typography.titleSmall,
                        color = ext.textMuted,
                        modifier = Modifier.padding(horizontal = Spacing.lg),
                    )
                    Spacer(Modifier.height(Spacing.xs))
                    recentFiles.take(6).forEach { recent ->
                        val dateText = remember(recent.lastOpenedMillis) {
                            Instant.ofEpochMilli(recent.lastOpenedMillis)
                                .atZone(ZoneId.systemDefault())
                                .format(RecentDateFormatter)
                        }
                        AppListRow(
                            headline = recent.name,
                            leadingIcon = Icons.Rounded.History,
                            leadingAccent = ext.accents.orange,
                            trailingValue = dateText,
                            onClick = {
                                menuOpen = false
                                requestAction(PendingLeaveAction.OpenRecent(recent))
                            },
                        )
                    }
                }
            }
        }
    }

    if (renameOpen) {
        var draft by remember { mutableStateOf(fileName) }
        AppBottomSheet(onDismissRequest = { renameOpen = false }) {
            Column(
                Modifier
                    .padding(horizontal = Spacing.lg)
                    .padding(bottom = Spacing.lg),
            ) {
                Text(
                    text = "File name",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(Spacing.lg))
                AppTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    label = "File name",
                    placeholder = "untitled.txt",
                )
                Spacer(Modifier.height(Spacing.lg))
                PrimaryButton(
                    text = "Done",
                    modifier = Modifier.fillMaxWidth(),
                    enabled = draft.isNotBlank(),
                    onClick = {
                        fileName = draft.trim()
                        renamedDirty = true
                        renameOpen = false
                    },
                )
            }
        }
    }
}

@Composable
private fun FindReplaceBar(
    findQuery: String,
    onFindQueryChange: (String) -> Unit,
    replaceQuery: String,
    onReplaceQueryChange: (String) -> Unit,
    replaceExpanded: Boolean,
    onToggleReplace: () -> Unit,
    matchCase: Boolean,
    onToggleMatchCase: () -> Unit,
    matchCount: Int,
    activeIndex: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onReplaceOne: () -> Unit,
    onReplaceAll: () -> Unit,
    onClose: () -> Unit,
) {
    val ext = MaterialTheme.extendedColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ext.card)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            AppTextField(
                value = findQuery,
                onValueChange = onFindQueryChange,
                placeholder = "Find…",
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (findQuery.isEmpty()) "—" else "${if (matchCount == 0) 0 else activeIndex + 1}/$matchCount",
                style = MaterialTheme.typography.labelSmall.tabularNums,
                color = ext.textMuted,
            )
            IconButton(onClick = onPrev, enabled = matchCount > 0, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Previous match", modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onNext, enabled = matchCount > 0, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Next match", modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onToggleReplace, modifier = Modifier.size(34.dp)) {
                Icon(
                    Icons.Rounded.FindReplace,
                    contentDescription = "Toggle replace",
                    tint = if (replaceExpanded) MaterialTheme.colorScheme.primary else ext.textMuted,
                    modifier = Modifier.size(19.dp),
                )
            }
            IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Close find", modifier = Modifier.size(19.dp))
            }
        }

        if (replaceExpanded) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            ) {
                AppTextField(
                    value = replaceQuery,
                    onValueChange = onReplaceQueryChange,
                    placeholder = "Replace with…",
                    modifier = Modifier.weight(1f),
                )
                FilterChipButton(
                    text = "Aa",
                    selected = matchCase,
                    onClick = onToggleMatchCase,
                )
                SecondaryButton(
                    text = "One",
                    enabled = matchCount > 0,
                    onClick = onReplaceOne,
                )
                SecondaryButton(
                    text = "All",
                    enabled = matchCount > 0,
                    onClick = onReplaceAll,
                )
            }
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .height(0.5.dp)
            .background(ext.divider),
    )
}

@Composable
private fun MarkdownPreviewBody(
    markdown: String,
    modifier: Modifier = Modifier,
) {
    val ext = MaterialTheme.extendedColors
    val blocks = remember(markdown) { MarkdownParser.parse(markdown) }
    val inlineCodeBg = ext.inputField

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.lg, vertical = Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        if (blocks.isEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Icon(Icons.Rounded.Description, contentDescription = null, tint = ext.textMuted, modifier = Modifier.size(18.dp))
                Text(
                    text = "Nothing to preview yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = ext.textMuted,
                )
            }
            return@Column
        }

        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold)
                        2 -> MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        else -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    }
                    Text(
                        text = buildInlineMarkdown(block.text, inlineCodeBg),
                        style = style,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = Spacing.xs),
                    )
                }
                is MarkdownBlock.Bullet -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Text("•", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = buildInlineMarkdown(block.text, inlineCodeBg),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                is MarkdownBlock.Numbered -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Text(
                            block.marker,
                            style = MaterialTheme.typography.bodyLarge.tabularNums,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = buildInlineMarkdown(block.text, inlineCodeBg),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                is MarkdownBlock.Checkbox -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        Icon(
                            imageVector = if (block.checked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                            contentDescription = null,
                            tint = if (block.checked) ext.success else ext.textMuted,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = buildInlineMarkdown(block.text, inlineCodeBg),
                            style = MaterialTheme.typography.bodyLarge,
                            textDecoration = if (block.checked) TextDecoration.LineThrough else null,
                            color = if (block.checked) ext.textMuted else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                is MarkdownBlock.Quote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primary.asAccentContainer())
                            .padding(Spacing.md),
                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    ) {
                        Box(
                            Modifier
                                .width(3.dp)
                                .height(18.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape),
                        )
                        Text(
                            text = buildInlineMarkdown(block.text, inlineCodeBg),
                            style = MaterialTheme.typography.bodyMedium,
                            fontStyle = FontStyle.Italic,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                is MarkdownBlock.CodeBlock -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(ext.inputField)
                            .border(0.5.dp, ext.divider, RoundedCornerShape(10.dp))
                            .padding(Spacing.md),
                    ) {
                        Text(
                            text = block.code,
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = buildInlineMarkdown(block.text, inlineCodeBg),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                MarkdownBlock.Divider -> {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = Spacing.xs)
                            .height(1.dp)
                            .background(ext.divider),
                    )
                }
            }
        }
        Spacer(Modifier.height(Spacing.xxl))
    }
}

private fun buildInlineMarkdown(text: String, codeBg: Color): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > i + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append(text[i])
                    i++
                }
            }
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg)) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }
            text[i] == '*' -> {
                val end = text.indexOf('*', i + 1)
                if (end > i + 1) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }
            else -> {
                append(text[i])
                i++
            }
        }
    }
}

private fun Context.displayName(uri: Uri): String? {
    return runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }.getOrNull()
}

/**
 * Opens [uri] for overwrite. Plain "w" does not truncate on some providers, so a
 * shorter save would leave the old file's tail behind; "wt" does, but not every
 * provider accepts it, hence the fallback.
 */
private fun Context.openTruncatingOutputStream(uri: Uri): java.io.OutputStream? {
    return try {
        contentResolver.openOutputStream(uri, "wt")
    } catch (_: IllegalArgumentException) {
        contentResolver.openOutputStream(uri, "w")
    } catch (_: java.io.FileNotFoundException) {
        contentResolver.openOutputStream(uri, "w")
    }
}

private fun takePersistableReadWritePermission(context: Context, uri: Uri) {
    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
        .recoverCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
}

private fun takePersistableCreatePermission(context: Context, uri: Uri) {
    val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
        .recoverCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
}

private const val MAX_EDITOR_FILE_BYTES = 5 * 1024 * 1024
private const val MAX_PDF_IMAGE_EDGE = 1600

private fun String.cleanFileName(fallback: String): String {
    val clean = trim()
        .replace(Regex("""[/\\:*?"<>|]"""), "_")
        .trimStart('.')
    return if (clean.isBlank() || clean == "." || clean == "..") fallback else clean
}

private fun String.withExtension(extension: String): String {
    val clean = cleanFileName("untitled.txt")
    val base = clean.substringBeforeLast('.', clean)
    return "$base.$extension"
}

private fun createPdfBytes(text: String): PdfDocument {
    val pdf = PdfDocument()
    val pageWidth = 595
    val pageHeight = 842
    val margin = 42f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.BLACK
        textSize = 12f
        typeface = Typeface.MONOSPACE
    }
    val lineHeight = (paint.fontSpacing * 1.25f).roundToInt().coerceAtLeast(18)
    val maxLineWidth = pageWidth - margin * 2
    val lines = text.ifEmpty { " " }.lineSequence().flatMap { it.wrapForPdf(paint, maxLineWidth).asSequence() }.toList()
    var lineIndex = 0
    var pageNumber = 1
    while (lineIndex < lines.size) {
        val page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create())
        var y = margin + lineHeight
        while (lineIndex < lines.size && y < pageHeight - margin) {
            page.canvas.drawText(lines[lineIndex], margin, y, paint)
            y += lineHeight
            lineIndex++
        }
        pdf.finishPage(page)
        pageNumber++
    }
    return pdf
}

private fun createPdfFromImages(context: Context, imageUris: List<Uri>): PdfDocument {
    val pdf = PdfDocument()
    var pagesAdded = 0
    try {
        imageUris.forEach { uri ->
            val bitmap = runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                    val longest = maxOf(info.size.width, info.size.height)
                    if (longest > MAX_PDF_IMAGE_EDGE) {
                        val scale = MAX_PDF_IMAGE_EDGE.toFloat() / longest
                        decoder.setTargetSize(
                            (info.size.width * scale).roundToInt().coerceAtLeast(1),
                            (info.size.height * scale).roundToInt().coerceAtLeast(1),
                        )
                    }
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            }.getOrNull() ?: return@forEach
            try {
                val portrait = bitmap.height >= bitmap.width
                val pageWidth = if (portrait) 595 else 842
                val pageHeight = if (portrait) 842 else 595
                pagesAdded++
                val page = pdf.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pagesAdded).create())
                val target = bitmap.fitRect(pageWidth.toFloat(), pageHeight.toFloat(), 28f)
                page.canvas.drawColor(android.graphics.Color.WHITE)
                page.canvas.drawBitmap(bitmap, null, target, Paint(Paint.ANTI_ALIAS_FLAG))
                pdf.finishPage(page)
            } finally {
                bitmap.recycle()
            }
        }
        if (pagesAdded == 0) {
            error("No readable images selected")
        }
        return pdf
    } catch (t: Throwable) {
        pdf.close()
        throw t
    }
}

private fun Bitmap.fitRect(pageWidth: Float, pageHeight: Float, margin: Float): RectF {
    val maxWidth = pageWidth - margin * 2
    val maxHeight = pageHeight - margin * 2
    val scale = minOf(maxWidth / width, maxHeight / height)
    val drawWidth = width * scale
    val drawHeight = height * scale
    val left = (pageWidth - drawWidth) / 2f
    val top = (pageHeight - drawHeight) / 2f
    return RectF(left, top, left + drawWidth, top + drawHeight)
}

private fun String.wrapForPdf(paint: Paint, maxWidth: Float): List<String> {
    if (isBlank()) return listOf("")
    val output = mutableListOf<String>()
    var remaining = this
    while (remaining.isNotEmpty()) {
        val count = paint.breakText(remaining, true, maxWidth, null).coerceAtLeast(1)
        output += remaining.take(count)
        remaining = remaining.drop(count)
    }
    return output
}

private fun Context.shareableTextUri(fileName: String, content: String): Uri {
    val dir = File(cacheDir, "editor-share").apply {
        mkdirs()
        listFiles()?.forEach { it.delete() }
    }
    val file = File(dir, fileName.cleanFileName("shared.txt"))
    require(file.canonicalPath.startsWith(dir.canonicalPath + File.separator)) { "Invalid share filename" }
    file.writeText(content)
    return FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
}

private fun Context.shareFile(uri: Uri, fileName: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mimeTypeForFileName(fileName)
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { startActivity(Intent.createChooser(intent, "Share file")) }
}

private fun mimeTypeForFileName(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase()) {
    "txt" -> "text/plain"
    "md", "markdown" -> "text/markdown"
    "csv" -> "text/csv"
    "json" -> "application/json"
    "xml" -> "application/xml"
    "html", "htm" -> "text/html"
    "css" -> "text/css"
    "js" -> "application/javascript"
    else -> "text/plain"
}
