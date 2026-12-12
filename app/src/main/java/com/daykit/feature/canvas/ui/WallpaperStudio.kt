package com.daykit.feature.canvas.ui

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daykit.DayKitApplication
import com.daykit.core.designsystem.HapticStore
import com.daykit.core.designsystem.LocalReduceMotion
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.components.AppBottomSheet
import com.daykit.core.designsystem.components.FilterChipButton
import com.daykit.core.designsystem.components.PrimaryButton
import com.daykit.core.designsystem.extendedColors
import com.daykit.core.designsystem.isAppInDarkTheme
import com.daykit.feature.dailywidgets.DailyWidgetDataProvider
import com.daykit.feature.dailywidgets.DailyWidgetStyle
import com.daykit.feature.dailywidgets.DailyWidgetType
import com.daykit.feature.dailywidgets.WallpaperLayoutPrefs
import com.daykit.feature.dailywidgets.WallpaperWidgetSlot
import com.daykit.feature.dailywidgets.WidgetSurfaceTheme
import com.daykit.feature.wallpaper.BlackHoleConfig
import com.daykit.feature.wallpaper.BlackHolePalette
import com.daykit.feature.wallpaper.BlackHolePrefs
import com.daykit.feature.wallpaper.LiquidGlassWallpaperRenderer
import com.daykit.feature.wallpaper.OrbitalHorizonConfig
import com.daykit.feature.wallpaper.OrbitalHorizonPrefs
import com.daykit.feature.wallpaper.ShaderWallpaperConfig
import com.daykit.feature.wallpaper.ShaderWallpaperPrefs
import com.daykit.feature.wallpaper.ShaderWallpaperRegistry
import com.daykit.feature.wallpaper.ShaderWallpaperSpec
import com.daykit.feature.wallpaper.WallpaperPreset
import com.daykit.feature.wallpaper.WeatherGlassWallpaperService
import com.daykit.feature.weather.WeatherCloudPuffCache
import com.daykit.feature.weather.WeatherGlassRenderer
import com.daykit.feature.weather.WeatherPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

private const val SNAP_THRESHOLD = 0.018f
private val SNAP_Y_TARGETS = floatArrayOf(0.25f, 0.50f, 0.75f)

private enum class BlackHoleTuneParam(val label: String) {
    SIZE("Size"),
    TILT("Tilt"),
    SPIN("Spin"),
    GLOW("Glow"),
    STARS("Stars"),
    POSITION("Position"),
}

private fun isDayKitLiveWallpaperActive(context: Context): Boolean {
    return runCatching {
        val info = WallpaperManager.getInstance(context).wallpaperInfo
        info?.packageName == context.packageName &&
            info.serviceName == WeatherGlassWallpaperService::class.java.name
    }.getOrDefault(false)
}

private fun markExpectingActivityResult(context: Context) {
    (context.applicationContext as? DayKitApplication)
        ?.container
        ?.sensitiveKeyManager
        ?.expectingActivityResult = true
}

/**
 * Interactive Multi-Widget Live Wallpaper Studio under Canvas -> Wallpapers.
 * Features pixel-aligned frosted blur previews, real Glass Weather rendering,
 * magnetic snap-to-center/thirds alignment guides with haptics, Home safe-zone overlay,
 * per-widget Light/Dark overrides, and optional dim control for custom user photos.
 */
@Composable
fun WallpaperStudioSection(
    refreshTrigger: Int,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val isDark = isAppInDarkTheme()
    val reduceMotion = LocalReduceMotion.current

    val snapshot = remember(refreshTrigger) { WeatherPrefs.loadSnapshot(context) }
    val useFahrenheit = remember(refreshTrigger) { WeatherPrefs.useFahrenheit(context) }

    var hasWallpaperPhoto by remember { mutableStateOf(WeatherPrefs.hasWallpaperPhoto(context)) }
    var photoVersion by remember { mutableLongStateOf(WeatherPrefs.wallpaperPhotoVersion(context)) }
    var selectedPreset by remember {
        mutableStateOf(WallpaperPreset.fromId(WeatherPrefs.wallpaperPresetId(context)))
    }
    var onlyOnFirstPage by remember { mutableStateOf(WeatherPrefs.onlyOnFirstPage(context)) }
    var wallpaperDim by remember { mutableFloatStateOf(WeatherPrefs.wallpaperDim(context)) }
    var blackHoleConfig by remember { mutableStateOf(BlackHolePrefs.load(context)) }
    var orbitalConfig by remember { mutableStateOf(OrbitalHorizonPrefs.load(context)) }
    var shaderConfigs by remember { mutableStateOf(ShaderWallpaperPrefs.loadAll(context)) }
    var showBlackHoleControls by remember { mutableStateOf(selectedPreset == WallpaperPreset.LIVE_BLACK_HOLE) }
    var showOrbitalControls by remember { mutableStateOf(selectedPreset == WallpaperPreset.LIVE_ORBITAL_HORIZON) }
    var showShaderControls by remember { mutableStateOf(selectedPreset?.hasShaderStudio == true) }
    var activeBhParam by remember { mutableStateOf(BlackHoleTuneParam.SIZE) }
    var activeOrbitalParam by remember { mutableStateOf(OrbitalTuneParam.TIME) }
    var activeShaderParamIdx by remember { mutableIntStateOf(0) }
    var showCountryPickerSheet by remember { mutableStateOf(false) }
    var showSafeZones by remember { mutableStateOf(false) }
    var showDimSlider by remember { mutableStateOf(false) }
    var slots by remember { mutableStateOf(WallpaperLayoutPrefs.loadSlots(context)) }
    var selectedUid by remember { mutableStateOf(slots.firstOrNull()?.uid) }
    var showAddWidgetSheet by remember { mutableStateOf(false) }

    // Active drag snap guides (null when not snapped)
    var snapGuideX by remember { mutableStateOf<Float?>(null) }
    var snapGuideY by remember { mutableStateOf<Float?>(null) }

    var isLiveActive by remember(refreshTrigger) { mutableStateOf(isDayKitLiveWallpaperActive(context)) }
    var isRemoving by remember { mutableStateOf(false) }
    var isApplyingStatic by remember { mutableStateOf(false) }

    var cloudPuffs by remember { mutableStateOf<List<Bitmap>?>(WeatherCloudPuffCache.getOrNull()) }
    LaunchedEffect(Unit) {
        if (cloudPuffs == null) {
            cloudPuffs = WeatherCloudPuffCache.warmUp()
        }
    }
    val weatherRenderer = remember { WeatherGlassRenderer() }

    var liveAnimSeconds by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(selectedPreset, reduceMotion) {
        if (selectedPreset?.isLive == true && !reduceMotion) {
            var startNanos = 0L
            while (true) {
                withFrameNanos { frameNanos ->
                    if (startNanos == 0L) startNanos = frameNanos
                    liveAnimSeconds = (frameNanos - startNanos) / 1_000_000_000f
                }
            }
        } else {
            liveAnimSeconds = 1.8f
        }
    }

    // Minute-aligned clock for studio previews (avoids 1s full-studio recomposition)
    var minuteNowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            val now = System.currentTimeMillis()
            minuteNowMillis = now
            val waitMs = (60_000L - (now % 60_000L) + 120L).coerceIn(500L, 60_500L)
            delay(waitMs)
        }
    }

    val solarState = remember(refreshTrigger, minuteNowMillis) {
        DailyWidgetDataProvider.loadSolarArcState(context, minuteNowMillis)
    }
    val stepsState = remember(refreshTrigger, minuteNowMillis) {
        DailyWidgetDataProvider.loadStepsState(context, minuteNowMillis)
    }
    val batteryState = remember(refreshTrigger, minuteNowMillis) {
        DailyWidgetDataProvider.loadBatteryState(context)
    }
    var agendaState by remember {
        mutableStateOf(DailyWidgetDataProvider.loadAgendaState(context, minuteNowMillis))
    }
    LaunchedEffect(refreshTrigger, minuteNowMillis) {
        agendaState = DailyWidgetDataProvider.loadAgendaStateAsync(context, minuteNowMillis)
    }

    var previewBgBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewBlurBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var photoThumbBitmap by remember { mutableStateOf<Bitmap?>(null) }
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            previewBgBitmap?.recycle()
            previewBlurBitmap?.recycle()
            photoThumbBitmap?.recycle()
            previewBgBitmap = null
            previewBlurBitmap = null
            photoThumbBitmap = null
        }
    }
    LaunchedEffect(photoVersion, hasWallpaperPhoto, selectedPreset) {
        val preset = selectedPreset
        val nextBg = when {
            preset != null && preset.isLive -> null
            preset != null && !preset.isLive -> withContext(Dispatchers.Default) {
                LiquidGlassWallpaperRenderer.renderBitmap(preset, 540, 1170)
            }
            hasWallpaperPhoto -> withContext(Dispatchers.IO) {
                val file = WeatherPrefs.wallpaperPhotoFile(context)
                if (file.exists()) {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                    runCatching { BitmapFactory.decodeFile(file.absolutePath, opts) }.getOrNull()
                } else null
            }
            else -> null
        }
        val nextBlur = if (nextBg != null) {
            withContext(Dispatchers.Default) {
                LiquidGlassWallpaperRenderer.createSoftBlurredCopy(nextBg, downsampleDivisor = 8)
            }
        } else {
            null
        }
        val nextThumb = if (hasWallpaperPhoto) {
            withContext(Dispatchers.IO) {
                val file = WeatherPrefs.wallpaperPhotoFile(context)
                if (file.exists()) {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 6 }
                    runCatching { BitmapFactory.decodeFile(file.absolutePath, opts) }.getOrNull()
                } else null
            }
        } else {
            null
        }
        val oldBg = previewBgBitmap
        val oldBlur = previewBlurBitmap
        val oldThumb = photoThumbBitmap
        previewBgBitmap = nextBg
        previewBlurBitmap = nextBlur
        photoThumbBitmap = nextThumb
        if (oldBg !== nextBg) oldBg?.recycle()
        if (oldBlur !== nextBlur) oldBlur?.recycle()
        if (oldThumb !== nextThumb) oldThumb?.recycle()
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = WeatherPrefs.importWallpaperPhoto(context, uri)
                if (ok) {
                    hasWallpaperPhoto = true
                    selectedPreset = null
                    photoVersion = WeatherPrefs.wallpaperPhotoVersion(context)
                    onShowMessage("Wallpaper photo updated")
                } else {
                    onShowMessage("Could not load selected photo")
                }
            }
        }
    }

    fun selectPreset(preset: WallpaperPreset) {
        selectedPreset = preset
        showDimSlider = false
        showBlackHoleControls = preset == WallpaperPreset.LIVE_BLACK_HOLE
        showOrbitalControls = preset == WallpaperPreset.LIVE_ORBITAL_HORIZON
        showShaderControls = preset.hasShaderStudio
        activeShaderParamIdx = 0
        if (preset == WallpaperPreset.LIVE_BLACK_HOLE ||
            preset == WallpaperPreset.LIVE_ORBITAL_HORIZON ||
            preset.hasShaderStudio
        ) {
            selectedUid = null
        }
        WeatherPrefs.setWallpaperPreset(context, preset.id)
        photoVersion = WeatherPrefs.wallpaperPhotoVersion(context)
    }

    fun updateBlackHole(transform: (BlackHoleConfig) -> BlackHoleConfig) {
        val next = transform(blackHoleConfig).clamped()
        blackHoleConfig = next
        BlackHolePrefs.save(context, next)
    }

    fun updateOrbitalConfig(transform: (OrbitalHorizonConfig) -> OrbitalHorizonConfig) {
        val next = transform(orbitalConfig).clamped()
        orbitalConfig = next
        OrbitalHorizonPrefs.save(context, next)
    }

    fun updateShaderConfig(
        preset: WallpaperPreset,
        transform: (ShaderWallpaperConfig) -> ShaderWallpaperConfig,
    ) {
        val spec = ShaderWallpaperRegistry.specFor(preset) ?: return
        val current = shaderConfigs[preset] ?: spec.defaultConfig()
        val next = transform(current).clamped()
        shaderConfigs = shaderConfigs + (preset to next)
        ShaderWallpaperPrefs.save(context, preset, next)
    }

    fun selectPhotoBackdrop() {
        if (hasWallpaperPhoto) {
            selectedPreset = null
            WeatherPrefs.setWallpaperPreset(context, null)
            photoVersion = WeatherPrefs.wallpaperPhotoVersion(context)
        } else {
            markExpectingActivityResult(context)
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        }
    }

    fun persistSlots(next: List<WallpaperWidgetSlot>) {
        slots = next
        WallpaperLayoutPrefs.saveSlots(context, next)
    }

    fun updateSlot(uid: String, transform: (WallpaperWidgetSlot) -> WallpaperWidgetSlot) {
        val next = slots.map { if (it.uid == uid) transform(it) else it }
        persistSlots(next)
    }

    fun addWidget(type: DailyWidgetType) {
        val candidateYs = listOf(0.24f, 0.52f, 0.78f, 0.38f, 0.66f)
        val chosenY = candidateYs.firstOrNull { cy ->
            slots.none { abs(it.centerY - cy) < 0.14f }
        } ?: (0.25f + (slots.size % 4) * 0.18f).coerceAtMost(0.82f)

        val newSlot = WallpaperWidgetSlot(
            type = type,
            centerX = 0.50f,
            centerY = chosenY,
            widthFraction = type.defaultWidthFraction,
        )
        persistSlots(slots + newSlot)
        selectedUid = newSlot.uid
    }

    fun removeSlot(uid: String) {
        val next = slots.filterNot { it.uid == uid }
        persistSlots(next)
        if (selectedUid == uid) {
            selectedUid = next.lastOrNull()?.uid
        }
    }

    val selectedSlot = slots.firstOrNull { it.uid == selectedUid }
    val blurPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Header status row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = when {
                    slots.isEmpty() -> "Pick a backdrop & tap + Widget"
                    selectedSlot != null -> "Drag ${selectedSlot.type.title} · ${slots.size} on canvas"
                    else -> "Tap a widget to select or drag (${slots.size})"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.extendedColors.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (isLiveActive) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.extendedColors.accents.green,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Active",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.extendedColors.accents.green,
                    )
                }
            }
        }

        // Interactive phone-ratio wallpaper canvas
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .aspectRatio(9f / 19.5f)
                .clip(RoundedCornerShape(28.dp))
                .border(1.5.dp, MaterialTheme.extendedColors.divider, RoundedCornerShape(28.dp))
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0xFF102238),
                        0.55f to Color(0xFF182C44),
                        1.0f to Color(0xFF0C141E),
                    ),
                )
                .pointerInput(Unit) {
                    detectTapGestures { selectedUid = null }
                },
        ) {
            val density = LocalDensity.current
            val frameW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
            val frameH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

            val activeLivePreset = selectedPreset?.takeIf { it.isLive }
            val bg = previewBgBitmap
            val blurredBg = previewBlurBitmap
            if (activeLivePreset != null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawIntoCanvas { canvas ->
                        LiquidGlassWallpaperRenderer.draw(
                            canvas = canvas.nativeCanvas,
                            preset = activeLivePreset,
                            width = size.width,
                            height = size.height,
                            timeSeconds = liveAnimSeconds,
                            blackHoleConfig = blackHoleConfig,
                            orbitalConfig = orbitalConfig,
                            shaderConfig = shaderConfigs[activeLivePreset],
                            pageOffset = 0.5f,
                            solarProgress = solarState.curveProgress,
                            nowUtcMillis = if (reduceMotion) minuteNowMillis else System.currentTimeMillis(),
                            weatherLat = if (snapshot.isLiveSynced) snapshot.latitude else null,
                            weatherLon = if (snapshot.isLiveSynced) snapshot.longitude else null,
                            weatherCity = if (snapshot.isLiveSynced) snapshot.city else null,
                            context = context,
                            weatherIntensity = snapshot.intensity,
                            weatherWind = snapshot.windStrength,
                            isNight = snapshot.isNight(minuteNowMillis),
                        )
                    }
                }
            } else if (bg != null && !bg.isRecycled) {
                Image(
                    bitmap = bg.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (selectedPreset == null && wallpaperDim > 0.005f) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = wallpaperDim)),
                    )
                }
            }

            slots.forEach { slot ->
                val isSelected = slot.uid == selectedUid
                val cardWPx = (frameW * slot.widthFraction).coerceIn(frameW * 0.30f, frameW * 0.94f)
                val cardHPx = (cardWPx / slot.effectiveAspectRatio).coerceIn(frameH * 0.10f, frameH * 0.62f)
                val cardWDp = with(density) { cardWPx.toDp() }
                val cardHDp = with(density) { cardHPx.toDp() }
                val cornerDp = when (slot.type) {
                    DailyWidgetType.GLASS_WEATHER -> cardWDp * 0.22f
                    DailyWidgetType.SOLAR_ARC -> minOf(cardWDp, cardHDp) * 0.22f
                    DailyWidgetType.LIQUID_GLASS_CLOCK -> cardHDp * 0.24f
                    else -> cardHDp * 0.18f
                }
                val cardShape = RoundedCornerShape(cornerDp)

                val marginX = frameW * 0.03f
                val marginY = frameH * 0.04f
                val leftPx = (frameW * slot.centerX - cardWPx * 0.5f)
                    .coerceIn(marginX, (frameW - cardWPx - marginX).coerceAtLeast(marginX))
                val topPx = (frameH * slot.centerY - cardHPx * 0.5f)
                    .coerceIn(marginY, (frameH - cardHPx - marginY).coerceAtLeast(marginY))

                val latestSlot by rememberUpdatedState(slot)

                Box(
                    modifier = Modifier
                        .offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }
                        .size(width = cardWDp, height = cardHDp)
                        .clip(cardShape)
                        .then(
                            if (isSelected) {
                                Modifier.border(2.dp, Color(0xFF4C9BFF), cardShape)
                            } else {
                                Modifier
                            },
                        )
                        .pointerInput(slot.uid, frameW, frameH) {
                            detectTapGestures { selectedUid = slot.uid }
                        }
                        .pointerInput(slot.uid, frameW, frameH) {
                            var rawX = 0.5f
                            var rawY = 0.3f
                            detectDragGestures(
                                onDragStart = {
                                    selectedUid = slot.uid
                                    rawX = latestSlot.centerX
                                    rawY = latestSlot.centerY
                                },
                                onDragEnd = {
                                    snapGuideX = null
                                    snapGuideY = null
                                },
                                onDragCancel = {
                                    snapGuideX = null
                                    snapGuideY = null
                                },
                            ) { change, dragAmount ->
                                change.consume()
                                val cur = latestSlot
                                rawX = (rawX + dragAmount.x / frameW).coerceIn(0.10f, 0.90f)
                                rawY = (rawY + dragAmount.y / frameH).coerceIn(0.08f, 0.92f)

                                val snappedX = if (abs(rawX - 0.50f) < SNAP_THRESHOLD) 0.50f else rawX
                                val snappedY = SNAP_Y_TARGETS.firstOrNull { abs(rawY - it) < SNAP_THRESHOLD } ?: rawY

                                val nextGuideX = if (snappedX == 0.50f) 0.50f else null
                                val nextGuideY = if (snappedY != rawY) snappedY else null
                                if ((nextGuideX != null && snapGuideX == null) ||
                                    (nextGuideY != null && snapGuideY == null)
                                ) {
                                    if (HapticStore.get(context)) {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                }
                                snapGuideX = nextGuideX
                                snapGuideY = nextGuideY

                                updateSlot(cur.uid) { it.copy(centerX = snappedX, centerY = snappedY) }
                            }
                        },
                ) {
                    // Pixel-aligned frosted blur behind Liquid Glass slots (matches Live Wallpaper 1:1)
                    if (slot.type.style == DailyWidgetStyle.LIQUID_GLASS &&
                        blurredBg != null && !blurredBg.isRecycled
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawIntoCanvas { c ->
                                val nc = c.nativeCanvas
                                nc.save()
                                nc.translate(-leftPx, -topPx)
                                val bw = blurredBg.width.toFloat()
                                val bh = blurredBg.height.toFloat()
                                val scale = max(frameW / bw, frameH / bh)
                                val sw = bw * scale
                                val sh = bh * scale
                                val dl = (frameW - sw) * 0.5f
                                val dt = (frameH - sh) * 0.5f
                                nc.drawBitmap(
                                    blurredBg,
                                    Rect(0, 0, blurredBg.width, blurredBg.height),
                                    RectF(dl, dt, dl + sw, dt + sh),
                                    blurPaint,
                                )
                                nc.restore()
                            }
                        }
                    }

                    if (slot.type == DailyWidgetType.GLASS_WEATHER) {
                        StaticGlassWeatherPreview(
                            snapshot = snapshot,
                            useFahrenheit = useFahrenheit,
                            puffs = cloudPuffs,
                            renderer = weatherRenderer,
                            nowMillis = minuteNowMillis,
                            transparentOverWallpaper = true,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        val slotDark = slot.surfaceTheme.resolveDark(
                            selectedPreset?.effectiveIsDark(shaderConfigs[selectedPreset]) ?: isDark,
                        )
                        DailyWidgetLivePreview(
                            type = slot.type,
                            nowMillis = minuteNowMillis,
                            solarState = solarState,
                            stepsState = stepsState,
                            batteryState = batteryState,
                            agendaState = agendaState,
                            darkSurface = slotDark,
                            overWallpaperBlur = slot.type.style == DailyWidgetStyle.LIQUID_GLASS &&
                                (blurredBg != null || activeLivePreset != null),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    // Generous corner remove button when selected
                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(32.dp)
                                .clickable { removeSlot(slot.uid) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xD9111418))
                                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Remove widget",
                                    tint = Color.White,
                                    modifier = Modifier.size(13.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Optional Home Screen safe-zone overlay (status bar + launcher dock)
            if (showSafeZones) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    val guideColor = Color.White.copy(alpha = 0.36f)
                    val topSafeY = size.height * 0.08f
                    val dockTopY = size.height * 0.84f
                    drawLine(guideColor, Offset(0f, topSafeY), Offset(size.width, topSafeY), strokeWidth = 1.5f, pathEffect = dash)
                    drawLine(guideColor, Offset(0f, dockTopY), Offset(size.width, dockTopY), strokeWidth = 1.5f, pathEffect = dash)
                    // 4 mock dock icon outlines
                    val dockR = size.width * 0.068f
                    val dockY = size.height * 0.91f
                    for (i in 0 until 4) {
                        val cx = size.width * (0.18f + i * 0.213f)
                        drawCircle(
                            color = Color.White.copy(alpha = 0.20f),
                            radius = dockR,
                            center = Offset(cx, dockY),
                        )
                    }
                }
            }

            // Live magnetic snap guides while dragging
            if (snapGuideX != null || snapGuideY != null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val snapColor = Color(0xFF4CE8FF).copy(alpha = 0.82f)
                    snapGuideX?.let { gx ->
                        drawLine(snapColor, Offset(size.width * gx, 0f), Offset(size.width * gx, size.height), strokeWidth = 2f)
                    }
                    snapGuideY?.let { gy ->
                        drawLine(snapColor, Offset(0f, size.height * gy), Offset(size.width, size.height * gy), strokeWidth = 2f)
                    }
                }
            }
        }

        Spacer(Modifier.height(Spacing.sm))

        // DayKit featured & procedural Liquid Glass + GPU Shader wallpapers + User Photo
        WallpaperBackdropStrip(
            selectedPreset = selectedPreset,
            blackHoleConfig = blackHoleConfig,
            orbitalConfig = orbitalConfig,
            shaderConfigs = shaderConfigs,
            hasPhoto = hasWallpaperPhoto,
            photoThumb = photoThumbBitmap,
            onSelectPreset = ::selectPreset,
            onSelectPhoto = ::selectPhotoBackdrop,
        )

        Spacer(Modifier.height(Spacing.xs))

        // Studio control chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilterChipButton(
                text = "+ Widget",
                selected = true,
                onClick = { showAddWidgetSheet = true },
            )
            if (selectedPreset == WallpaperPreset.LIVE_ORBITAL_HORIZON) {
                FilterChipButton(
                    text = "Tune Orbital Horizon",
                    selected = showOrbitalControls && selectedUid == null,
                    onClick = {
                        if (selectedUid != null) {
                            selectedUid = null
                            showOrbitalControls = true
                        } else {
                            showOrbitalControls = !showOrbitalControls
                        }
                    },
                )
            } else if (selectedPreset == WallpaperPreset.LIVE_BLACK_HOLE) {
                FilterChipButton(
                    text = "Tune Black Hole",
                    selected = showBlackHoleControls && selectedUid == null,
                    onClick = {
                        if (selectedUid != null) {
                            selectedUid = null
                            showBlackHoleControls = true
                        } else {
                            showBlackHoleControls = !showBlackHoleControls
                        }
                    },
                )
            } else if (selectedPreset?.hasShaderStudio == true) {
                val activeShaderPreset = selectedPreset!!
                FilterChipButton(
                    text = "Tune ${activeShaderPreset.title}",
                    selected = showShaderControls && selectedUid == null,
                    onClick = {
                        if (selectedUid != null) {
                            selectedUid = null
                            showShaderControls = true
                        } else {
                            showShaderControls = !showShaderControls
                        }
                    },
                )
            }
            FilterChipButton(
                text = if (hasWallpaperPhoto) "Change Photo" else "Pick Photo",
                selected = selectedPreset == null && hasWallpaperPhoto,
                onClick = {
                    markExpectingActivityResult(context)
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                    )
                },
            )
            FilterChipButton(
                text = if (onlyOnFirstPage) "Page 1 only" else "All pages",
                selected = onlyOnFirstPage,
                onClick = {
                    val next = !onlyOnFirstPage
                    onlyOnFirstPage = next
                    WeatherPrefs.setOnlyOnFirstPage(context, next)
                },
            )
            FilterChipButton(
                text = "Guides",
                selected = showSafeZones,
                onClick = { showSafeZones = !showSafeZones },
            )
            if (selectedPreset == null && hasWallpaperPhoto) {
                FilterChipButton(
                    text = if (wallpaperDim > 0.01f) "Dim ${(wallpaperDim * 100).roundToInt()}%" else "Dim",
                    selected = showDimSlider || wallpaperDim > 0.01f,
                    onClick = {
                        showDimSlider = !showDimSlider
                        if (showDimSlider) selectedUid = null
                    },
                )
            }
            if (hasWallpaperPhoto) {
                Text(
                    text = "Clear Photo",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.extendedColors.textMuted,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            WeatherPrefs.clearWallpaperPhoto(context)
                            hasWallpaperPhoto = false
                            showDimSlider = false
                            photoVersion = WeatherPrefs.wallpaperPhotoVersion(context)
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
            if (slots.isNotEmpty()) {
                Text(
                    text = "Clear Widgets",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.extendedColors.textMuted,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable {
                            persistSlots(emptyList())
                            selectedUid = null
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
        }

        if (selectedSlot != null) {
            Spacer(Modifier.height(Spacing.xs))
            if (selectedSlot.type == DailyWidgetType.SOLAR_ARC) {
                val isWide = selectedSlot.effectiveAspectRatio >= 1.38f
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChipButton(
                        text = "Square (2×2)",
                        selected = !isWide,
                        onClick = {
                            updateSlot(selectedSlot.uid) {
                                it.copy(aspectRatioOverride = 1.0f, widthFraction = it.widthFraction.coerceAtMost(0.72f))
                            }
                        },
                    )
                    FilterChipButton(
                        text = "Wide (4×2)",
                        selected = isWide,
                        onClick = {
                            updateSlot(selectedSlot.uid) {
                                it.copy(aspectRatioOverride = 2.0f, widthFraction = it.widthFraction.coerceAtLeast(0.78f))
                            }
                        },
                    )
                }
                Spacer(Modifier.height(Spacing.xs))
            } else if (selectedSlot.type == DailyWidgetType.BENTO_BATTERY ||
                selectedSlot.type == DailyWidgetType.BENTO_AGENDA
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WidgetSurfaceTheme.entries.forEach { theme ->
                        FilterChipButton(
                            text = theme.label,
                            selected = selectedSlot.surfaceTheme == theme,
                            onClick = {
                                updateSlot(selectedSlot.uid) { it.copy(surfaceTheme = theme) }
                            },
                        )
                    }
                }
                Spacer(Modifier.height(Spacing.xs))
            }

            val normalizedSize = ((selectedSlot.widthFraction - 0.34f) / (0.94f - 0.34f)).coerceIn(0f, 1f)
            CanvasControlSlider(
                label = "${selectedSlot.type.title} Size",
                value = normalizedSize,
                valueLabel = "${(selectedSlot.widthFraction * 100).roundToInt()}%",
                onValueChange = { frac ->
                    val nextW = 0.34f + (0.94f - 0.34f) * frac.coerceIn(0f, 1f)
                    updateSlot(selectedSlot.uid) { it.copy(widthFraction = nextW) }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        } else if (selectedPreset == WallpaperPreset.LIVE_ORBITAL_HORIZON && showOrbitalControls) {
            Spacer(Modifier.height(Spacing.xs))
            OrbitalHorizonControlsPanel(
                config = orbitalConfig,
                activeParam = activeOrbitalParam,
                nowUtcMillis = minuteNowMillis,
                weatherLat = if (snapshot.isLiveSynced) snapshot.latitude else null,
                weatherLon = if (snapshot.isLiveSynced) snapshot.longitude else null,
                weatherCity = if (snapshot.isLiveSynced) snapshot.city else null,
                onSelectParam = { activeOrbitalParam = it },
                onUpdate = ::updateOrbitalConfig,
                onOpenCountryPicker = { showCountryPickerSheet = true },
                onReset = {
                    val reset = OrbitalHorizonPrefs.reset(context)
                    orbitalConfig = reset
                    activeOrbitalParam = OrbitalTuneParam.TIME
                    onShowMessage("Orbital Horizon reset to live Earth default")
                },
            )
        } else if (selectedPreset == WallpaperPreset.LIVE_BLACK_HOLE && showBlackHoleControls) {
            Spacer(Modifier.height(Spacing.xs))
            BlackHoleControlsPanel(
                config = blackHoleConfig,
                activeParam = activeBhParam,
                onSelectParam = { activeBhParam = it },
                onUpdate = ::updateBlackHole,
                onReset = {
                    val reset = BlackHolePrefs.reset(context)
                    blackHoleConfig = reset
                    onShowMessage("Black Hole reset to Gargantua default")
                },
            )
        } else if (selectedPreset?.hasShaderStudio == true && showShaderControls) {
            val activeShaderPreset = selectedPreset!!
            val spec = ShaderWallpaperRegistry.specFor(activeShaderPreset)
            if (spec != null) {
                val currentConfig = shaderConfigs[activeShaderPreset] ?: spec.defaultConfig()
                Spacer(Modifier.height(Spacing.xs))
                ShaderWallpaperControlsPanel(
                    spec = spec,
                    config = currentConfig,
                    activeParamIndex = activeShaderParamIdx.coerceIn(0, spec.params.lastIndex),
                    onSelectParam = { activeShaderParamIdx = it },
                    onUpdate = { transform -> updateShaderConfig(activeShaderPreset, transform) },
                    onReset = {
                        val reset = ShaderWallpaperPrefs.reset(context, activeShaderPreset)
                        shaderConfigs = shaderConfigs + (activeShaderPreset to reset)
                        onShowMessage("${activeShaderPreset.title} reset to defaults")
                    },
                )
            }
        } else if (showDimSlider && selectedPreset == null && hasWallpaperPhoto) {
            Spacer(Modifier.height(Spacing.xs))
            CanvasControlSlider(
                label = "Photo Dim",
                value = (wallpaperDim / 0.55f).coerceIn(0f, 1f),
                valueLabel = "${(wallpaperDim * 100).roundToInt()}%",
                onValueChange = { frac ->
                    val nextDim = (frac * 0.55f).coerceIn(0f, 0.55f)
                    wallpaperDim = nextDim
                    WeatherPrefs.setWallpaperDim(context, nextDim)
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        Spacer(Modifier.height(Spacing.sm))

        // Bottom actions: Remove Live Wallpaper + Apply Live Wallpaper
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = {
                    scope.launch {
                        isRemoving = true
                        val cleared = withContext(Dispatchers.IO) {
                            runCatching {
                                WallpaperManager.getInstance(context).clear(WallpaperManager.FLAG_SYSTEM)
                                true
                            }.getOrElse {
                                runCatching {
                                    @Suppress("DEPRECATION")
                                    WallpaperManager.getInstance(context).clear()
                                    true
                                }.getOrDefault(false)
                            }
                        }
                        isRemoving = false
                        isLiveActive = isDayKitLiveWallpaperActive(context)
                        if (cleared) {
                            onShowMessage("Live wallpaper removed")
                        } else {
                            markExpectingActivityResult(context)
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_SET_WALLPAPER))
                            }.onFailure {
                                onShowMessage("Could not remove wallpaper automatically. Change it from system wallpaper settings.")
                            }
                        }
                    }
                },
                enabled = !isRemoving,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text(text = if (isRemoving) "Removing…" else "Remove", maxLines = 1)
            }

            val applyAsStaticDirect = selectedPreset != null && !selectedPreset!!.isLive && slots.isEmpty()
            PrimaryButton(
                text = when {
                    isApplyingStatic -> "Applying…"
                    applyAsStaticDirect -> "Set Static"
                    isLiveActive -> "Re-apply"
                    else -> "Apply Wallpaper"
                },
                leadingIcon = {
                    Icon(Icons.Rounded.Wallpaper, contentDescription = null, modifier = Modifier.size(17.dp))
                },
                enabled = !isApplyingStatic,
                onClick = {
                    val staticPreset = selectedPreset?.takeIf { !it.isLive && slots.isEmpty() }
                    if (staticPreset != null) {
                        scope.launch {
                            isApplyingStatic = true
                            val applied = withContext(Dispatchers.Default) {
                                runCatching {
                                    val dm = context.resources.displayMetrics
                                    val targetW = dm.widthPixels.coerceIn(720, 1440)
                                    val targetH = dm.heightPixels.coerceIn(1280, 2880)
                                    val bmp = LiquidGlassWallpaperRenderer.renderBitmap(staticPreset, targetW, targetH)
                                    try {
                                        WallpaperManager.getInstance(context).setBitmap(bmp)
                                        true
                                    } finally {
                                        bmp.recycle()
                                    }
                                }.getOrDefault(false)
                            }
                            isApplyingStatic = false
                            isLiveActive = isDayKitLiveWallpaperActive(context)
                            if (applied) {
                                onShowMessage("${staticPreset.title} set as static wallpaper")
                            } else {
                                onShowMessage("Could not set static wallpaper on this device")
                            }
                        }
                    } else {
                        markExpectingActivityResult(context)
                        val intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).apply {
                            putExtra(
                                WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
                                ComponentName(context, WeatherGlassWallpaperService::class.java),
                            )
                        }
                        val started = runCatching { context.startActivity(intent) }.isSuccess
                        if (!started) {
                            runCatching {
                                context.startActivity(Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER))
                            }.onFailure {
                                onShowMessage("Live wallpaper picker is not available on this device.")
                            }
                        }
                    }
                },
                modifier = Modifier.weight(1.35f),
            )
        }
    }

    if (showCountryPickerSheet) {
        OrbitalCountryPickerSheet(
            selectedCountryId = orbitalConfig.countryId,
            nowUtcMillis = minuteNowMillis,
            onDismiss = { showCountryPickerSheet = false },
            onSelectCountry = { country ->
                showCountryPickerSheet = false
                updateOrbitalConfig { it.copy(countryId = country.id) }
                onShowMessage(
                    when (country.id) {
                        com.daykit.feature.wallpaper.OrbitalCountries.AUTO_ID -> "Orbital view synced to your local region"
                        com.daykit.feature.wallpaper.OrbitalCountries.FREE_ORBIT_ID -> "Switched to continuous 51.6° ISS orbit"
                        else -> "Orbital camera centered over ${country.name}"
                    },
                )
            },
        )
    }

    if (showAddWidgetSheet) {
        val countsByType = remember(slots) { slots.groupingBy { it.type }.eachCount() }
        AddWallpaperWidgetSheet(
            countsByType = countsByType,
            onDismiss = { showAddWidgetSheet = false },
            onSelect = { type ->
                showAddWidgetSheet = false
                addWidget(type)
                onShowMessage("Added ${type.title} to wallpaper")
            },
        )
    }
}

@Composable
private fun BlackHoleControlsPanel(
    config: BlackHoleConfig,
    activeParam: BlackHoleTuneParam,
    onSelectParam: (BlackHoleTuneParam) -> Unit,
    onUpdate: ((BlackHoleConfig) -> BlackHoleConfig) -> Unit,
    onReset: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Row 1: Ring color palette swatches
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BlackHolePalette.entries.forEach { pal ->
                val active = config.palette == pal
                val pillBg = if (active) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                } else {
                    MaterialTheme.extendedColors.inputField
                }
                val pillBorder = if (active) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.extendedColors.divider
                }
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(pillBg)
                        .border(if (active) 1.5.dp else 1.dp, pillBorder, CircleShape)
                        .clickable { onUpdate { it.copy(palette = pal) } }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(Color(pal.swatchColor))
                            .border(1.dp, Color.White.copy(alpha = 0.65f), CircleShape),
                    )
                    Text(
                        text = pal.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
            }
        }

        // Row 2: Parameter tabs + Reset
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BlackHoleTuneParam.entries.forEach { param ->
                FilterChipButton(
                    text = param.label,
                    selected = activeParam == param,
                    onClick = { onSelectParam(param) },
                )
            }
            Text(
                text = "Reset",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.extendedColors.textMuted,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { onReset() }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }

        // Row 3: Live 60fps parameter slider
        when (activeParam) {
            BlackHoleTuneParam.SIZE -> {
                val frac = ((config.size - BlackHoleConfig.MIN_SIZE) /
                    (BlackHoleConfig.MAX_SIZE - BlackHoleConfig.MIN_SIZE)).coerceIn(0f, 1f)
                CanvasControlSlider(
                    label = "Black Hole Size",
                    value = frac,
                    valueLabel = "${(config.size * 100).roundToInt()}%",
                    onValueChange = { f ->
                        val next = BlackHoleConfig.MIN_SIZE +
                            (BlackHoleConfig.MAX_SIZE - BlackHoleConfig.MIN_SIZE) * f
                        onUpdate { it.copy(size = next) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            BlackHoleTuneParam.TILT -> {
                val frac = ((config.tilt - BlackHoleConfig.MIN_TILT) /
                    (BlackHoleConfig.MAX_TILT - BlackHoleConfig.MIN_TILT)).coerceIn(0f, 1f)
                CanvasControlSlider(
                    label = "Disk Tilt Angle",
                    value = frac,
                    valueLabel = "${(config.tilt * 90f).roundToInt()}°",
                    onValueChange = { f ->
                        val next = BlackHoleConfig.MIN_TILT +
                            (BlackHoleConfig.MAX_TILT - BlackHoleConfig.MIN_TILT) * f
                        onUpdate { it.copy(tilt = next) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            BlackHoleTuneParam.SPIN -> {
                val frac = ((config.spinSpeed - BlackHoleConfig.MIN_SPIN) /
                    (BlackHoleConfig.MAX_SPIN - BlackHoleConfig.MIN_SPIN)).coerceIn(0f, 1f)
                CanvasControlSlider(
                    label = "Orbital Spin Speed",
                    value = frac,
                    valueLabel = String.format(java.util.Locale.US, "%.1f×", config.spinSpeed),
                    onValueChange = { f ->
                        val next = BlackHoleConfig.MIN_SPIN +
                            (BlackHoleConfig.MAX_SPIN - BlackHoleConfig.MIN_SPIN) * f
                        onUpdate { it.copy(spinSpeed = next) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            BlackHoleTuneParam.GLOW -> {
                val frac = ((config.glowIntensity - BlackHoleConfig.MIN_GLOW) /
                    (BlackHoleConfig.MAX_GLOW - BlackHoleConfig.MIN_GLOW)).coerceIn(0f, 1f)
                CanvasControlSlider(
                    label = "Accretion Glow",
                    value = frac,
                    valueLabel = "${(config.glowIntensity * 100).roundToInt()}%",
                    onValueChange = { f ->
                        val next = BlackHoleConfig.MIN_GLOW +
                            (BlackHoleConfig.MAX_GLOW - BlackHoleConfig.MIN_GLOW) * f
                        onUpdate { it.copy(glowIntensity = next) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            BlackHoleTuneParam.STARS -> {
                CanvasControlSlider(
                    label = "Lensed Starfield",
                    value = config.starDensity,
                    valueLabel = "${(config.starDensity * 100).roundToInt()}%",
                    onValueChange = { f -> onUpdate { it.copy(starDensity = f) } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            BlackHoleTuneParam.POSITION -> {
                val frac = ((config.offsetY - BlackHoleConfig.MIN_OFFSET_Y) /
                    (BlackHoleConfig.MAX_OFFSET_Y - BlackHoleConfig.MIN_OFFSET_Y)).coerceIn(0f, 1f)
                val pct = (config.offsetY * 100).roundToInt()
                val label = when {
                    abs(pct) <= 1 -> "Center"
                    pct < 0 -> "Up ${-pct}%"
                    else -> "Down $pct%"
                }
                CanvasControlSlider(
                    label = "Vertical Position",
                    value = frac,
                    valueLabel = label,
                    onValueChange = { f ->
                        val next = BlackHoleConfig.MIN_OFFSET_Y +
                            (BlackHoleConfig.MAX_OFFSET_Y - BlackHoleConfig.MIN_OFFSET_Y) * f
                        onUpdate { it.copy(offsetY = next) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun ShaderWallpaperControlsPanel(
    spec: ShaderWallpaperSpec,
    config: ShaderWallpaperConfig,
    activeParamIndex: Int,
    onSelectParam: (Int) -> Unit,
    onUpdate: ((ShaderWallpaperConfig) -> ShaderWallpaperConfig) -> Unit,
    onReset: () -> Unit,
) {
    val activePalette = spec.resolvePalette(config.paletteId)
    val safeIndex = activeParamIndex.coerceIn(0, spec.params.lastIndex)
    val activeParam = spec.params[safeIndex]
    val activeValue = config.paramValue(safeIndex)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Row 1: Curated shader palette swatches
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            spec.palettes.forEach { pal ->
                val active = activePalette.id == pal.id
                val pillBg = if (active) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                } else {
                    MaterialTheme.extendedColors.inputField
                }
                val pillBorder = if (active) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.extendedColors.divider
                }
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(pillBg)
                        .border(if (active) 1.5.dp else 1.dp, pillBorder, CircleShape)
                        .clickable { onUpdate { it.copy(paletteId = pal.id) } }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(Color(pal.swatchColor))
                            .border(
                                width = 1.dp,
                                color = if (pal.isLight) Color.Black.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.65f),
                                shape = CircleShape,
                            ),
                    )
                    Text(
                        text = pal.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
            }
        }

        // Row 2: Parameter tabs + Reset
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            spec.params.forEachIndexed { idx, param ->
                FilterChipButton(
                    text = param.shortLabel,
                    selected = safeIndex == idx,
                    onClick = { onSelectParam(idx) },
                )
            }
            Text(
                text = "Reset",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.extendedColors.textMuted,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable { onReset() }
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            )
        }

        // Row 3: Live 60fps parameter slider
        CanvasControlSlider(
            label = activeParam.sliderLabel,
            value = activeValue,
            valueLabel = activeParam.formatValue(activeValue),
            onValueChange = { next ->
                onUpdate { it.withParam(safeIndex, next) }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun WallpaperBackdropStrip(
    selectedPreset: WallpaperPreset?,
    blackHoleConfig: BlackHoleConfig,
    orbitalConfig: OrbitalHorizonConfig,
    shaderConfigs: Map<WallpaperPreset, ShaderWallpaperConfig>,
    hasPhoto: Boolean,
    photoThumb: Bitmap?,
    onSelectPreset: (WallpaperPreset) -> Unit,
    onSelectPhoto: () -> Unit,
) {
    val context = LocalContext.current
    var presetThumbs by remember { mutableStateOf<Map<WallpaperPreset, ImageBitmap>>(emptyMap()) }
    val paletteSignature = remember(blackHoleConfig.palette, orbitalConfig.countryId, shaderConfigs) {
        blackHoleConfig.palette.id + "|" + orbitalConfig.countryId + "|" +
            shaderConfigs.entries.joinToString(",") { "${it.key.id}:${it.value.paletteId}" }
    }
    LaunchedEffect(paletteSignature) {
        presetThumbs = withContext(Dispatchers.Default) {
            val heroOrbital = orbitalConfig.copy(
                syncWithTime = false,
                manualMinutes = 510f, // Crisp golden-morning orbital light for swatch card clarity
                altitude = 0.42f,
                horizon = 0.56f,
            )
            WallpaperPreset.entries.associateWith { preset ->
                val thumbShaderCfg = ShaderWallpaperRegistry.specFor(preset)?.let { spec ->
                    val activePalId = shaderConfigs[preset]?.paletteId ?: spec.palettes.first().id
                    spec.defaultConfig().copy(paletteId = activePalId)
                }
                LiquidGlassWallpaperRenderer.renderBitmap(
                    preset = preset,
                    width = 200,
                    height = 132,
                    timeSeconds = 1.8f,
                    blackHoleConfig = blackHoleConfig.copy(size = 1.15f, offsetY = 0f),
                    orbitalConfig = heroOrbital,
                    shaderConfig = thumbShaderCfg,
                    context = context,
                ).asImageBitmap()
            }
        }
    }
    val cardShape = RoundedCornerShape(14.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WallpaperPreset.entries.forEach { preset ->
            val isSelected = selectedPreset == preset
            val presetIsDark = preset.effectiveIsDark(shaderConfigs[preset])
            val borderColor = when {
                isSelected -> MaterialTheme.colorScheme.primary
                preset.isFeatured -> Color(0xFFFFCA68).copy(alpha = 0.52f)
                else -> MaterialTheme.extendedColors.divider
            }
            Box(
                modifier = Modifier
                    .width(if (preset.isFeatured) 114.dp else 106.dp)
                    .height(62.dp)
                    .clip(cardShape)
                    .background(if (presetIsDark) Color(0xFF0A1128) else Color(0xFF458CE0))
                    .border(if (isSelected) 2.dp else 1.dp, borderColor, cardShape)
                    .clickable { onSelectPreset(preset) },
            ) {
                presetThumbs[preset]?.let { bmp ->
                    Image(
                        bitmap = bmp,
                        contentDescription = preset.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                0.45f to Color.Black.copy(alpha = 0.12f),
                                1.0f to Color.Black.copy(alpha = 0.62f),
                            ),
                        ),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (preset.isFeatured) Color(0xCC1E1608) else Color.Black.copy(alpha = 0.44f),
                            )
                            .then(
                                if (preset.isFeatured) {
                                    Modifier.border(0.75.dp, Color(0xAAFFCA68), CircleShape)
                                } else {
                                    Modifier
                                },
                            )
                            .padding(horizontal = 5.dp, vertical = 1.5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (preset.isFeatured) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = Color(0xFFFFD166),
                                modifier = Modifier.size(9.dp),
                            )
                        } else if (preset.isLive) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = Color(0xFF7CE8FF),
                                modifier = Modifier.size(9.dp),
                            )
                        }
                        Text(
                            text = when {
                                preset.isFeatured -> "Featured"
                                preset.isLive -> "Live"
                                else -> "Static"
                            },
                            color = if (preset.isFeatured) Color(0xFFFFE4A3) else Color.White,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.44f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (presetIsDark) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                            contentDescription = if (presetIsDark) "Dark theme" else "Light theme",
                            tint = if (presetIsDark) Color(0xFFC8D8FF) else Color(0xFFFFE59E),
                            modifier = Modifier.size(10.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = preset.title,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (isSelected) {
                        Spacer(Modifier.width(3.dp))
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Selected",
                            tint = Color.White,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }
        }

        // Custom user photo swatch
        val isPhotoSelected = selectedPreset == null && hasPhoto
        Box(
            modifier = Modifier
                .width(86.dp)
                .height(62.dp)
                .clip(cardShape)
                .background(MaterialTheme.extendedColors.inputField)
                .border(
                    width = if (isPhotoSelected) 2.dp else 1.dp,
                    color = if (isPhotoSelected) MaterialTheme.colorScheme.primary else MaterialTheme.extendedColors.divider,
                    shape = cardShape,
                )
                .clickable { onSelectPhoto() },
            contentAlignment = Alignment.Center,
        ) {
            if (photoThumb != null && !photoThumb.isRecycled) {
                Image(
                    bitmap = photoThumb.asImageBitmap(),
                    contentDescription = "My Photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = 0.62f),
                            ),
                        ),
                )
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "My Photo",
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                    if (isPhotoSelected) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Selected",
                            tint = Color.White,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        tint = MaterialTheme.extendedColors.textMuted,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = "My Photo",
                        color = MaterialTheme.extendedColors.textMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddWallpaperWidgetSheet(
    countsByType: Map<DailyWidgetType, Int>,
    onDismiss: () -> Unit,
    onSelect: (DailyWidgetType) -> Unit,
) {
    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Add widget to wallpaper",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(Spacing.xs))
            DailyWidgetType.entries.forEach { type ->
                val placedCount = countsByType[type] ?: 0
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.extendedColors.card)
                        .clickable { onSelect(type) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = type.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "· ${type.style.label}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (type.style == DailyWidgetStyle.LIQUID_GLASS) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.extendedColors.textMuted
                                },
                            )
                        }
                        Text(
                            text = type.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.extendedColors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    if (placedCount > 0) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.extendedColors.accents.green.copy(alpha = 0.16f))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = "$placedCount added",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.extendedColors.accents.green,
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                    }
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add ${type.title}",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.height(Spacing.md))
        }
    }
}
