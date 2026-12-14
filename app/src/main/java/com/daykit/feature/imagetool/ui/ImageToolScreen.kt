@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.daykit.feature.imagetool.ui

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.CropRotate
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.LocationOff
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.daykit.AppContainer
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.asAccentContainer
import com.daykit.core.designsystem.components.AccentIconTile
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.AppTextButton
import com.daykit.core.designsystem.components.AppTextField
import com.daykit.core.designsystem.components.AppTopBar
import com.daykit.core.designsystem.components.EmptyState
import com.daykit.core.designsystem.components.FilterChipButton
import com.daykit.core.designsystem.components.PrimaryButton
import com.daykit.core.designsystem.components.SecondaryButton
import com.daykit.core.designsystem.components.SegmentedControl
import com.daykit.core.designsystem.extendedColors
import com.daykit.core.designsystem.tabularNums
import com.daykit.feature.imagetool.domain.CropRect
import com.daykit.feature.imagetool.domain.ImageExifReader
import com.daykit.feature.imagetool.domain.ImageMath
import com.daykit.feature.imagetool.domain.ImageMetadataSummary
import com.daykit.feature.imagetool.domain.ImageOptions
import com.daykit.feature.imagetool.domain.ImageProcessor
import com.daykit.feature.imagetool.domain.ImageSource
import com.daykit.feature.imagetool.domain.OutputFormat
import com.daykit.feature.imagetool.domain.ProcessedImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private val DimensionPresets = listOf<Int?>(null, 640, 1080, 1600, 2048)
private const val MAX_BATCH_ITEMS = 20

private data class BatchResultSummary(
    val savedCount: Int,
    val totalCount: Int,
    val inputBytes: Long,
    val outputBytes: Long,
)

@Composable
fun ImageToolScreen(container: AppContainer, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    fun message(text: String) {
        scope.launch { snackbar.showSnackbar(text) }
    }

    // Single-image state
    var uri by remember { mutableStateOf<Uri?>(null) }
    var source by remember { mutableStateOf<ImageSource?>(null) }
    var metadata by remember { mutableStateOf<ImageMetadataSummary?>(null) }
    var metadataExpanded by remember { mutableStateOf(false) }
    var crop by remember { mutableStateOf<CropRect?>(null) }
    var rotationDegrees by remember { mutableIntStateOf(0) }
    var flipH by remember { mutableStateOf(false) }
    var flipV by remember { mutableStateOf(false) }
    var cropPreview by remember { mutableStateOf<ImageBitmap?>(null) }
    var result by remember { mutableStateOf<ProcessedImage?>(null) }

    // Batch state
    var batchUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var batchProgress by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var batchSummary by remember { mutableStateOf<BatchResultSummary?>(null) }

    // Shared output options
    var format by remember { mutableStateOf(OutputFormat.JPEG) }
    var maxDimension by remember { mutableStateOf<Int?>(null) }
    var useCustomDimension by remember { mutableStateOf(false) }
    var customDimensionText by remember { mutableStateOf("") }
    var quality by remember { mutableIntStateOf(ImageMath.DEFAULT_QUALITY) }
    var targetKb by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    val customDimension = customDimensionText.trim().toIntOrNull()?.takeIf { it in 16..12000 }
    val customDimensionInvalid = useCustomDimension && customDimensionText.isNotBlank() && customDimension == null
    val effectiveMaxDimension = if (useCustomDimension) customDimension else maxDimension
    val targetBytes = targetKb.trim().toLongOrNull()?.takeIf { it > 0 }?.let { it * 1024 }
    val targetInvalid = targetKb.isNotBlank() && targetBytes == null
    val optionsValid = !targetInvalid && !customDimensionInvalid && (!useCustomDimension || customDimension != null)

    fun resetTransforms() {
        crop = null
        rotationDegrees = 0
        flipH = false
        flipV = false
        result = null
    }

    val pickSingleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { picked ->
        if (picked == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            runCatching {
                withContext(Dispatchers.IO) {
                    val src = ImageProcessor.readSource(context, picked)
                    val exif = ImageExifReader.read(context, picked)
                    src to exif
                }
            }.onSuccess { (src, exif) ->
                batchUris = emptyList()
                batchSummary = null
                uri = picked
                source = src
                metadata = exif
                metadataExpanded = false
                resetTransforms()
            }.onFailure {
                message("Couldn't open that image")
            }
            busy = false
        }
    }

    val pickBatchLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = MAX_BATCH_ITEMS),
    ) { picked ->
        if (picked.isEmpty()) return@rememberLauncherForActivityResult
        if (picked.size == 1) {
            // Single photo selected via multi-picker -> open full single-photo editor
            val single = picked.first()
            scope.launch {
                busy = true
                runCatching {
                    withContext(Dispatchers.IO) {
                        ImageProcessor.readSource(context, single) to ImageExifReader.read(context, single)
                    }
                }.onSuccess { (src, exif) ->
                    batchUris = emptyList()
                    batchSummary = null
                    uri = single
                    source = src
                    metadata = exif
                    metadataExpanded = false
                    resetTransforms()
                }.onFailure {
                    message("Couldn't open that image")
                }
                busy = false
            }
        } else {
            uri = null
            source = null
            metadata = null
            result = null
            batchUris = picked
            batchSummary = null
        }
    }

    val outputName = source?.let { ImageMath.outputFileName(it.name, format) } ?: "image.${format.extension}"
    val saveContract = remember(format.mime) { ActivityResultContracts.CreateDocument(format.mime) }
    val saveLauncher = rememberLauncherForActivityResult(saveContract) { dest ->
        val bytes = result?.bytes ?: return@rememberLauncherForActivityResult
        if (dest == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(dest)!!.use { it.write(bytes) }
                }
            }.isSuccess
            message(if (ok) "Image saved" else "Couldn't save image")
        }
    }

    fun launchSinglePicker() {
        container.sensitiveKeyManager.expectingActivityResult = true
        runCatching {
            pickSingleLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }.onFailure {
            container.sensitiveKeyManager.expectingActivityResult = false
            message("Could not open photo picker")
        }
    }

    fun launchBatchPicker() {
        container.sensitiveKeyManager.expectingActivityResult = true
        runCatching {
            pickBatchLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }.onFailure {
            container.sensitiveKeyManager.expectingActivityResult = false
            message("Could not open photo picker")
        }
    }

    fun processSingle() {
        val src = uri ?: return
        if (!optionsValid) return
        scope.launch {
            busy = true
            runCatching {
                withContext(Dispatchers.Default) {
                    ImageProcessor.process(
                        context = context,
                        uri = src,
                        options = ImageOptions(
                            format = format,
                            maxDimension = effectiveMaxDimension,
                            targetBytes = targetBytes,
                            crop = crop,
                            quality = quality,
                            rotationDegrees = rotationDegrees,
                            flipHorizontal = flipH,
                            flipVertical = flipV,
                        ),
                    )
                }
            }.onSuccess {
                result = it
                if (!it.targetMet) message("Couldn't reach the target size — this is the smallest possible")
            }.onFailure {
                message("Couldn't process this image")
            }
            busy = false
        }
    }

    fun processBatch() {
        if (batchUris.isEmpty() || !optionsValid || busy) return
        scope.launch {
            busy = true
            batchSummary = null
            val opts = ImageOptions(
                format = format,
                maxDimension = effectiveMaxDimension,
                targetBytes = targetBytes,
                quality = quality,
            )
            var saved = 0
            var totalIn = 0L
            var totalOut = 0L
            val total = batchUris.size
            batchUris.forEachIndexed { index, itemUri ->
                batchProgress = (index + 1) to total
                runCatching {
                    withContext(Dispatchers.Default) {
                        val src = ImageProcessor.readSource(context, itemUri)
                        val processed = ImageProcessor.process(context, itemUri, opts)
                        val name = ImageMath.outputFileName(src.name, format)
                        val galleryUri = ImageProcessor.saveToGallery(context, name, format.mime, processed.bytes)
                        Triple(src.bytes.coerceAtLeast(0L), processed.bytes.size.toLong(), galleryUri != null)
                    }
                }.onSuccess { (inB, outB, ok) ->
                    if (ok) {
                        saved++
                        totalIn += inB
                        totalOut += outB
                    }
                }
            }
            batchProgress = null
            busy = false
            batchSummary = BatchResultSummary(saved, total, totalIn, totalOut)
            message(
                if (saved == total) "Saved $saved photos to Pictures/DayKit"
                else "Saved $saved of $total photos to Pictures/DayKit",
            )
        }
    }

    cropPreview?.let { preview ->
        ImageCropDialog(
            image = preview,
            initialCrop = crop,
            onDismiss = { cropPreview = null },
            onConfirm = {
                crop = it
                result = null
                cropPreview = null
            },
        )
    }

    val ext = MaterialTheme.extendedColors
    val hasActiveSession = source != null || batchUris.isNotEmpty()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            AppTopBar(
                title = "Image Tool",
                onBack = onBack,
                actions = {
                    if (hasActiveSession) {
                        IconButton(
                            enabled = !busy,
                            onClick = {
                                uri = null
                                source = null
                                metadata = null
                                result = null
                                batchUris = emptyList()
                                batchSummary = null
                                resetTransforms()
                            },
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear selection", tint = ext.textMuted)
                        }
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
                .consumeWindowInsets(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            if (!hasActiveSession) {
                // Clean empty state hero
                EmptyState(
                    icon = Icons.Rounded.CropRotate,
                    title = "Edit & clean photos",
                    description = "Crop, rotate, resize, compress to a file size, convert format, and strip GPS metadata — all on your device.",
                    actionText = "Choose photo",
                    accent = ext.accents.mint,
                    onAction = ::launchSinglePicker,
                    modifier = Modifier.padding(top = Spacing.lg),
                )
                SecondaryButton(
                    text = "Batch multiple photos",
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = { Icon(Icons.Rounded.Collections, null, Modifier.size(18.dp)) },
                    onClick = ::launchBatchPicker,
                )
            } else if (batchUris.isNotEmpty()) {
                // ── Batch Mode ──
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AccentIconTile(
                            icon = Icons.Rounded.Collections,
                            accent = ext.accents.mint,
                            size = 42.dp,
                            iconSize = 22.dp,
                        )
                        Spacer(Modifier.width(Spacing.md))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "${batchUris.size} photos selected",
                                style = MaterialTheme.typography.titleMedium.tabularNums,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "EXIF & GPS metadata will be stripped from every photo",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textMuted,
                            )
                        }
                    }
                    Spacer(Modifier.height(Spacing.md))
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        SecondaryButton(
                            text = "Pick batch",
                            enabled = !busy,
                            modifier = Modifier.weight(1f),
                            onClick = ::launchBatchPicker,
                        )
                        SecondaryButton(
                            text = "Single photo",
                            enabled = !busy,
                            modifier = Modifier.weight(1f),
                            onClick = ::launchSinglePicker,
                        )
                    }
                }

                OutputOptionsCard(
                    format = format,
                    onFormatChange = { format = it; batchSummary = null },
                    maxDimension = maxDimension,
                    useCustomDimension = useCustomDimension,
                    customDimensionText = customDimensionText,
                    customDimensionInvalid = customDimensionInvalid,
                    onSelectPreset = { d -> maxDimension = d; useCustomDimension = false; batchSummary = null },
                    onSelectCustom = { useCustomDimension = true; batchSummary = null },
                    onCustomDimensionChange = { customDimensionText = it.filter(Char::isDigit).take(5); batchSummary = null },
                    quality = quality,
                    onQualityChange = { quality = it; batchSummary = null },
                    targetKb = targetKb,
                    targetInvalid = targetInvalid,
                    onTargetKbChange = { targetKb = it.filter(Char::isDigit).take(6); batchSummary = null },
                )

                val progressLabel = batchProgress?.let { (cur, tot) -> "Processing $cur of $tot…" }
                PrimaryButton(
                    text = progressLabel ?: "Process & save to Gallery",
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy && optionsValid,
                    loading = busy,
                    leadingIcon = { Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(18.dp)) },
                    onClick = ::processBatch,
                )

                batchSummary?.let { summary ->
                    val savedPct = ImageMath.savingsPercent(summary.inputBytes, summary.outputBytes)
                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AccentIconTile(
                                icon = Icons.Rounded.CheckCircle,
                                accent = ext.success,
                                size = 36.dp,
                                iconSize = 20.dp,
                            )
                            Spacer(Modifier.width(Spacing.md))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "Saved ${summary.savedCount} of ${summary.totalCount} to Pictures/DayKit",
                                    style = MaterialTheme.typography.titleMedium.tabularNums,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                if (summary.inputBytes > 0L) {
                                    val pctPart = savedPct?.takeIf { it > 0 }?.let { " · $it% smaller" }.orEmpty()
                                    Text(
                                        text = "${ImageMath.formatSize(summary.inputBytes)} → ${ImageMath.formatSize(summary.outputBytes)}$pctPart",
                                        style = MaterialTheme.typography.bodySmall.tabularNums,
                                        color = ext.textMuted,
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // ── Single Photo Mode ──
                val src = source!!
                val currentUri = uri!!
                val (orientedW, orientedH) = ImageMath.orientedSize(src.width, src.height, rotationDegrees)
                val (finalW, finalH) = ImageMath.croppedSize(orientedW, orientedH, crop)
                val hasTransform = crop != null || rotationDegrees != 0 || flipH || flipV

                val sourcePreview by produceState<ImageBitmap?>(
                    initialValue = null,
                    key1 = currentUri,
                    key2 = rotationDegrees,
                    key3 = flipH to flipV,
                ) {
                    value = withContext(Dispatchers.IO) {
                        runCatching {
                            ImageProcessor.loadPreview(
                                context = context,
                                uri = currentUri,
                                maxEdge = 1200,
                                rotationDegrees = rotationDegrees,
                                flipHorizontal = flipH,
                                flipVertical = flipV,
                            ).asImageBitmap()
                        }.getOrNull()
                    }
                }

                // Live source preview + info + metadata badge
                AppCard(modifier = Modifier.fillMaxWidth()) {
                    sourcePreview?.let { bmp ->
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 140.dp, max = 240.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.Black.copy(alpha = if (ext.isDark) 0.4f else 0.06f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                bitmap = bmp,
                                contentDescription = "Selected photo preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 240.dp),
                            )
                            if (crop != null) {
                                CropIndicatorBadge(
                                    text = "Cropped · $finalW × $finalH",
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(Spacing.sm),
                                )
                            }
                        }
                        Spacer(Modifier.height(Spacing.md))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = src.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "$finalW × $finalH px · ${if (src.bytes > 0) ImageMath.formatSize(src.bytes) else "unknown size"}",
                                style = MaterialTheme.typography.bodySmall.tabularNums,
                                color = ext.textMuted,
                            )
                        }
                        AppTextButton(text = "Change", enabled = !busy, onClick = ::launchSinglePicker)
                    }

                    metadata?.let { meta ->
                        Spacer(Modifier.height(Spacing.sm))
                        MetadataStrip(
                            summary = meta,
                            expanded = metadataExpanded,
                            onToggle = { metadataExpanded = !metadataExpanded },
                        )
                    }
                }

                // Transform quick bar
                AppCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = Spacing.sm, vertical = Spacing.sm),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TransformActionButton(
                            icon = Icons.Rounded.Crop,
                            label = if (crop == null) "Crop" else "Cropped",
                            active = crop != null,
                            enabled = !busy,
                            onClick = {
                                scope.launch {
                                    busy = true
                                    runCatching {
                                        withContext(Dispatchers.IO) {
                                            ImageProcessor.loadPreview(
                                                context = context,
                                                uri = currentUri,
                                                maxEdge = 1600,
                                                rotationDegrees = rotationDegrees,
                                                flipHorizontal = flipH,
                                                flipVertical = flipV,
                                            ).asImageBitmap()
                                        }
                                    }.onSuccess { cropPreview = it }
                                        .onFailure { message("Couldn't open the crop editor") }
                                    busy = false
                                }
                            },
                        )
                        TransformActionButton(
                            icon = Icons.AutoMirrored.Rounded.RotateRight,
                            label = if (rotationDegrees == 0) "Rotate" else "${rotationDegrees}°",
                            active = rotationDegrees != 0,
                            enabled = !busy,
                            onClick = {
                                rotationDegrees = (rotationDegrees + 90) % 360
                                crop = null
                                result = null
                            },
                        )
                        TransformActionButton(
                            icon = Icons.Rounded.Flip,
                            label = "Flip H",
                            active = flipH,
                            enabled = !busy,
                            onClick = {
                                flipH = !flipH
                                crop = null
                                result = null
                            },
                        )
                        TransformActionButton(
                            icon = Icons.Rounded.SwapVert,
                            label = "Flip V",
                            active = flipV,
                            enabled = !busy,
                            onClick = {
                                flipV = !flipV
                                crop = null
                                result = null
                            },
                        )
                        if (hasTransform) {
                            TransformActionButton(
                                icon = Icons.Rounded.RestartAlt,
                                label = "Reset",
                                active = false,
                                enabled = !busy,
                                onClick = ::resetTransforms,
                            )
                        }
                    }
                }

                // Format, dimensions, quality, target size
                OutputOptionsCard(
                    format = format,
                    onFormatChange = { format = it; result = null },
                    maxDimension = maxDimension,
                    useCustomDimension = useCustomDimension,
                    customDimensionText = customDimensionText,
                    customDimensionInvalid = customDimensionInvalid,
                    onSelectPreset = { d -> maxDimension = d; useCustomDimension = false; result = null },
                    onSelectCustom = { useCustomDimension = true; result = null },
                    onCustomDimensionChange = { customDimensionText = it.filter(Char::isDigit).take(5); result = null },
                    quality = quality,
                    onQualityChange = { quality = it; result = null },
                    targetKb = targetKb,
                    targetInvalid = targetInvalid,
                    onTargetKbChange = { targetKb = it.filter(Char::isDigit).take(6); result = null },
                )

                PrimaryButton(
                    text = if (busy) "Processing…" else "Process image",
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy && optionsValid,
                    loading = busy,
                    leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, null, Modifier.size(18.dp)) },
                    onClick = ::processSingle,
                )

                // Processed Result Card
                result?.let { out ->
                    val preview by produceState<ImageBitmap?>(initialValue = null, key1 = out) {
                        value = withContext(Dispatchers.IO) { decodeBoundedPreview(out.bytes, maxEdge = 1600) }
                    }
                    val outBytes = out.bytes.size.toLong()
                    val savingsPct = ImageMath.savingsPercent(src.bytes, outBytes)

                    AppCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Result",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (savingsPct != null && savingsPct > 0) {
                                SavingsPill(
                                    text = "$savingsPct% smaller",
                                    accent = ext.success,
                                )
                            } else if (savingsPct != null && savingsPct < 0) {
                                SavingsPill(
                                    text = "+${-savingsPct}% larger",
                                    accent = ext.warning,
                                )
                            }
                        }
                        Spacer(Modifier.height(Spacing.sm))
                        preview?.let {
                            Image(
                                bitmap = it,
                                contentDescription = "Processed image preview",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 260.dp)
                                    .clip(RoundedCornerShape(10.dp)),
                            )
                            Spacer(Modifier.height(Spacing.sm))
                        }
                        val sizeComparison = if (src.bytes > 0L) {
                            "${ImageMath.formatSize(src.bytes)} → ${ImageMath.formatSize(outBytes)}"
                        } else {
                            ImageMath.formatSize(outBytes)
                        }
                        Text(
                            text = "${out.width} × ${out.height} px · $sizeComparison",
                            style = MaterialTheme.typography.titleSmall.tabularNums,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                Icons.Rounded.LocationOff,
                                contentDescription = null,
                                tint = ext.success,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Location and camera metadata removed",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textMuted,
                            )
                        }
                        Spacer(Modifier.height(Spacing.md))
                        PrimaryButton(
                            text = "Save to Gallery",
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = { Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(18.dp)) },
                            onClick = {
                                scope.launch {
                                    val saved = withContext(Dispatchers.IO) {
                                        runCatching {
                                            ImageProcessor.saveToGallery(context, outputName, out.format.mime, out.bytes) != null
                                        }.getOrDefault(false)
                                    }
                                    message(if (saved) "Saved to Pictures/DayKit" else "Couldn't save to Gallery")
                                }
                            },
                        )
                        Spacer(Modifier.height(Spacing.sm))
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            SecondaryButton(
                                text = "Save as…",
                                modifier = Modifier.weight(1f),
                                leadingIcon = { Icon(Icons.Rounded.Save, null, Modifier.size(16.dp)) },
                                onClick = {
                                    container.sensitiveKeyManager.expectingActivityResult = true
                                    runCatching {
                                        saveLauncher.launch(outputName)
                                    }.onFailure {
                                        container.sensitiveKeyManager.expectingActivityResult = false
                                        message("Could not open file saver")
                                    }
                                },
                            )
                            SecondaryButton(
                                text = "Share",
                                modifier = Modifier.weight(1f),
                                leadingIcon = { Icon(Icons.Rounded.Share, null, Modifier.size(16.dp)) },
                                onClick = {
                                    scope.launch {
                                        val shared = runCatching {
                                            withContext(Dispatchers.IO) { context.shareableImageUri(outputName, out.bytes) }
                                        }.getOrNull()
                                        if (shared == null) {
                                            message("Couldn't share image")
                                        } else {
                                            container.sensitiveKeyManager.expectingActivityResult = true
                                            context.shareImage(shared, out.format.mime)
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(Spacing.lg))
        }
    }
}

@Composable
private fun OutputOptionsCard(
    format: OutputFormat,
    onFormatChange: (OutputFormat) -> Unit,
    maxDimension: Int?,
    useCustomDimension: Boolean,
    customDimensionText: String,
    customDimensionInvalid: Boolean,
    onSelectPreset: (Int?) -> Unit,
    onSelectCustom: () -> Unit,
    onCustomDimensionChange: (String) -> Unit,
    quality: Int,
    onQualityChange: (Int) -> Unit,
    targetKb: String,
    targetInvalid: Boolean,
    onTargetKbChange: (String) -> Unit,
) {
    val ext = MaterialTheme.extendedColors
    val hasTarget = targetKb.isNotBlank()

    AppCard(modifier = Modifier.fillMaxWidth()) {
        SectionLabel("Format")
        Spacer(Modifier.height(Spacing.sm))
        SegmentedControl(
            items = OutputFormat.entries.map { it.label },
            selectedIndex = OutputFormat.entries.indexOf(format),
            onSelect = { onFormatChange(OutputFormat.entries[it]) },
        )

        Spacer(Modifier.height(Spacing.md))
        SectionLabel("Longest side")
        Spacer(Modifier.height(Spacing.sm))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            DimensionPresets.forEach { d ->
                FilterChipButton(
                    text = d?.let { "$it px" } ?: "Original",
                    selected = !useCustomDimension && maxDimension == d,
                    onClick = { onSelectPreset(d) },
                )
            }
            FilterChipButton(
                text = "Custom",
                selected = useCustomDimension,
                onClick = onSelectCustom,
            )
        }
        if (useCustomDimension) {
            Spacer(Modifier.height(Spacing.sm))
            AppTextField(
                value = customDimensionText,
                onValueChange = onCustomDimensionChange,
                placeholder = "e.g. 1200",
                label = "Max longest edge (px)",
                isError = customDimensionInvalid,
                supportingText = if (customDimensionInvalid) "Enter a value between 16 and 12000 px" else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }

        if (format.lossy) {
            Spacer(Modifier.height(Spacing.md))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionLabel("Quality")
                Text(
                    text = if (hasTarget) "Auto (target size)" else "$quality%",
                    style = MaterialTheme.typography.labelLarge.tabularNums,
                    color = if (hasTarget) ext.textMuted else MaterialTheme.colorScheme.primary,
                )
            }
            Slider(
                value = quality.toFloat(),
                onValueChange = { onQualityChange(it.roundToInt()) },
                valueRange = 10f..100f,
                enabled = !hasTarget,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(Spacing.sm))
        SectionLabel("Target file size (optional)")
        Spacer(Modifier.height(Spacing.xs))
        AppTextField(
            value = targetKb,
            onValueChange = onTargetKbChange,
            placeholder = "e.g. 200",
            isError = targetInvalid,
            supportingText = if (format == OutputFormat.PNG) {
                "PNG is lossless, so the image is scaled down to fit (KB)"
            } else {
                "Quality is lowered, then scaled down, until it fits (KB)"
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
    }
}

@Composable
private fun MetadataStrip(
    summary: ImageMetadataSummary,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val ext = MaterialTheme.extendedColors
    val accent = when {
        summary.hasGps -> ext.warning
        summary.hasAny -> ext.accents.blue
        else -> ext.success
    }
    val headline = when {
        summary.hasGps -> "GPS location & EXIF found · will be stripped"
        summary.hasAny -> "Camera EXIF found (${summary.tagCount}) · will be stripped"
        else -> "No EXIF or GPS metadata detected"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(accent.asAccentContainer())
            .then(if (summary.hasAny) Modifier.clickable(onClick = onToggle) else Modifier)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (summary.hasGps) Icons.Rounded.LocationOn else Icons.Rounded.LocationOff,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(Spacing.sm))
            Text(
                text = headline,
                style = MaterialTheme.typography.labelMedium,
                color = accent,
                modifier = Modifier.weight(1f),
            )
            if (summary.hasAny) {
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Hide metadata" else "Inspect metadata",
                    tint = accent,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        if (expanded && summary.hasAny) {
            Spacer(Modifier.height(Spacing.xs))
            if (summary.hasGps) {
                MetadataLine("Location", "GPS coordinates embedded")
            }
            summary.camera?.let { MetadataLine("Camera", it) }
            summary.dateTaken?.let { MetadataLine("Captured", it) }
            summary.software?.let { MetadataLine("Software", it) }
        }
    }
}

@Composable
private fun MetadataLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.extendedColors.textMuted,
        )
        Spacer(Modifier.width(Spacing.md))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TransformActionButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val ext = MaterialTheme.extendedColors
    val tint = when {
        !enabled -> ext.textTertiary
        active -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val bg = if (active) MaterialTheme.colorScheme.primaryContainer else Color.Transparent

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
        )
    }
}

@Composable
private fun CropIndicatorBadge(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.tabularNums,
            color = Color.White,
        )
    }
}

@Composable
private fun SavingsPill(text: String, accent: Color) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(accent.asAccentContainer())
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.tabularNums,
            fontWeight = FontWeight.SemiBold,
            color = accent,
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.extendedColors.textMuted)
}

private fun decodeBoundedPreview(bytes: ByteArray, maxEdge: Int): ImageBitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val w = bounds.outWidth
    val h = bounds.outHeight
    if (w <= 0 || h <= 0) return null
    var sample = 1
    while (w / sample > maxEdge || h / sample > maxEdge) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
}

private fun Context.shareableImageUri(fileName: String, bytes: ByteArray): Uri {
    val dir = File(cacheDir, "image-share").apply {
        mkdirs()
        listFiles()?.forEach { it.delete() }
    }
    val sanitized = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_").trimStart('.')
    val safeName = if (sanitized.isBlank() || sanitized == "." || sanitized == "..") "image.jpg" else sanitized
    val file = File(dir, safeName)
    require(file.canonicalPath.startsWith(dir.canonicalPath + File.separator)) { "Invalid share filename" }
    file.writeBytes(bytes)
    return FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
}

private fun Context.shareImage(uri: Uri, mime: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = mime
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { startActivity(Intent.createChooser(intent, "Share image")) }
}
