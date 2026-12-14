package com.daykit.feature.canvas.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.daykit.core.designsystem.HapticStore
import com.daykit.core.designsystem.LocalReduceMotion
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.components.AppBottomSheet
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.AppListRow
import com.daykit.core.designsystem.components.AppSwitch
import com.daykit.core.designsystem.components.FilterChipButton
import com.daykit.core.designsystem.components.PrimaryButton
import com.daykit.core.designsystem.components.RowDivider
import com.daykit.core.designsystem.components.SectionHeader
import com.daykit.core.designsystem.extendedColors
import com.daykit.core.designsystem.isAppInDarkTheme
import com.daykit.feature.dailywidgets.AgendaState
import com.daykit.feature.dailywidgets.BatteryState
import com.daykit.feature.dailywidgets.DailyWidgetDataProvider
import com.daykit.feature.dailywidgets.DailyWidgetStyle
import com.daykit.feature.dailywidgets.DailyWidgetType
import com.daykit.feature.dailywidgets.SolarArcState
import com.daykit.feature.dailywidgets.StepsChartState
import com.daykit.feature.dailywidgets.WallpaperWidgetSlot
import com.daykit.feature.dailywidgets.WidgetSurfaceTheme
import com.daykit.feature.wallpaper.BlackHoleConfig
import com.daykit.feature.wallpaper.BlackHolePalette
import com.daykit.feature.wallpaper.LiquidGlassWallpaperRenderer
import com.daykit.feature.wallpaper.OrbitalCountries
import com.daykit.feature.wallpaper.OrbitalHorizonConfig
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.TextButton
import com.daykit.feature.wallpaper.SignalEffect
import com.daykit.feature.wallpaper.OneDay
import com.daykit.feature.wallpaper.KoiPond
import com.daykit.feature.wallpaper.SceneMotion
import com.daykit.feature.wallpaper.GarageEffect
import com.daykit.feature.wallpaper.VelvetEffect
import com.daykit.feature.wallpaper.ShaderWallpaperConfig
import com.daykit.feature.wallpaper.ShaderWallpaperRegistry
import com.daykit.feature.wallpaper.ShaderWallpaperSpec
import com.daykit.feature.wallpaper.WallpaperPreset
import com.daykit.feature.weather.WeatherCloudPuffCache
import com.daykit.feature.weather.WeatherGlassRenderer
import com.daykit.feature.weather.WeatherPrefs
import com.daykit.feature.weather.WeatherSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

private const val SNAP_THRESHOLD = 0.018f
private val SNAP_Y_TARGETS = floatArrayOf(0.25f, 0.50f, 0.75f)

private enum class StudioDockMode(val label: String, val icon: ImageVector) {
    BACKDROPS("Backdrops", Icons.Rounded.Wallpaper),
    TUNE("Tune", Icons.Rounded.Tune),
    WIDGETS("Widgets", Icons.Rounded.Widgets),
}

private enum class BlackHoleTuneParam(val label: String) {
    SIZE("Size"),
    TILT("Tilt"),
    SPIN("Spin"),
    GLOW("Glow"),
    STARS("Stars"),
    POSITION("Position"),
}

private fun isBackdropTunable(preset: WallpaperPreset?, hasPhoto: Boolean): Boolean {
    if (preset == null) return hasPhoto
    return preset in SceneMotion.groups || preset == WallpaperPreset.LIVE_MIDNIGHT_SIGNAL ||
        preset == WallpaperPreset.LIVE_ONE_DAY ||
        preset == WallpaperPreset.LIVE_ORBITAL_HORIZON ||
        preset == WallpaperPreset.LIVE_BLACK_HOLE ||
        preset == WallpaperPreset.LIVE_MIDNIGHT_GARAGE ||
        preset == WallpaperPreset.LIVE_VELVET ||
        preset.hasShaderStudio
}

/**
 * Full-Screen Immersive Wallpaper Studio launched from Canvas -> Wallpapers.
 *
 * Uses a spacious hero preview stage, clean floating utility bar (Guides, Fullscreen Clean
 * Preview, Studio Options sheet), a single-layer 3-mode Studio Dock (`Backdrops`, `Tune`,
 * `Widgets` + automatic Selected Widget Inspector), and a single confident Apply CTA.
 */
@Composable
fun WallpaperStudioScreen(
    preview: String? = null,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val isDark = isAppInDarkTheme()
    val reduceMotion = LocalReduceMotion.current

    var refreshTrigger by remember { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTrigger++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val snapshot = remember(refreshTrigger) { WeatherPrefs.loadSnapshot(context) }
    val useFahrenheit = remember(refreshTrigger) { WeatherPrefs.useFahrenheit(context) }

    val draft = remember { WallpaperDraft(context, preview) }
    DisposableEffect(draft) { onDispose { draft.discard() } }
    val hasWallpaperPhoto by draft.hasPhoto
    var photoVersion by remember { mutableLongStateOf(0L) }
    var selectedPreset by draft.preset
    var onlyOnFirstPage by draft.firstPage
    var wallpaperDim by draft.dim
    var previewDays by remember(selectedPreset) { mutableIntStateOf(0) }
    var signalEffects by draft.signalEffects
    var signalPlaying by remember(selectedPreset) { mutableStateOf(true) }
    var scenes by draft.scenes
    val sceneMotion = scenes[selectedPreset].orEmpty()
    fun updateScene(next: Set<SceneMotion>) {
        val preset = selectedPreset ?: return
        scenes = scenes + (preset to next)
    }
    var garageEffects by draft.garage
    var velvetEffects by draft.velvet
    var blackHoleConfig by draft.blackHole
    var orbitalConfig by draft.orbital
    var shaderConfigs by draft.shaders
    var slots by draft.slots
    var selectedUid by remember { mutableStateOf<String?>(null) }

    var dockMode by rememberSaveable {
        mutableStateOf(
            when {
                isBackdropTunable(selectedPreset, hasWallpaperPhoto) -> StudioDockMode.TUNE
                slots.isNotEmpty() -> StudioDockMode.WIDGETS
                else -> StudioDockMode.BACKDROPS
            },
        )
    }
    var activeBhParam by remember { mutableStateOf(BlackHoleTuneParam.SIZE) }
    var activeOrbitalParam by remember { mutableStateOf(OrbitalTuneParam.TIME) }
    var activeShaderParamIdx by remember { mutableIntStateOf(0) }
    var showSafeZones by remember { mutableStateOf(false) }
    var cleanPreviewMode by remember { mutableStateOf(false) }
    var showOptionsSheet by remember { mutableStateOf(false) }
    var showCountryPickerSheet by remember { mutableStateOf(false) }
    var showAddWidgetSheet by remember { mutableStateOf(false) }

    var snapGuideX by remember { mutableStateOf<Float?>(null) }
    var snapGuideY by remember { mutableStateOf<Float?>(null) }

    var isLiveActive by remember(refreshTrigger) { mutableStateOf(isDayKitLiveWallpaperActive(context)) }
    var isRemoving by remember { mutableStateOf(false) }
    var isApplying by remember { mutableStateOf(false) }

    fun showSnack(message: String) {
        scope.launch { snackbarHostState.showSnackbar(message) }
    }

    // Intercept system back to exit Clean Preview or deselect widget before leaving Studio
    BackHandler {
        when {
            cleanPreviewMode -> cleanPreviewMode = false
            selectedUid != null -> selectedUid = null
            else -> onBack()
        }
    }

    var cloudPuffs by remember { mutableStateOf<List<Bitmap>?>(WeatherCloudPuffCache.getOrNull()) }
    LaunchedEffect(Unit) {
        if (cloudPuffs == null) {
            cloudPuffs = WeatherCloudPuffCache.warmUp()
        }
    }
    val weatherRenderer = remember { WeatherGlassRenderer() }

    var liveAnimSeconds by remember { mutableFloatStateOf(0f) }
    val stillBackdrop = (selectedPreset in SceneMotion.groups && sceneMotion.isEmpty()) ||
        (selectedPreset == WallpaperPreset.LIVE_MIDNIGHT_GARAGE && garageEffects.isEmpty()) ||
        (selectedPreset == WallpaperPreset.LIVE_VELVET && velvetEffects.isEmpty()) ||
        (selectedPreset == WallpaperPreset.LIVE_MIDNIGHT_SIGNAL && signalEffects.none { it != SignalEffect.SYNC })
    LaunchedEffect(selectedPreset, reduceMotion, stillBackdrop) {
        if (selectedPreset?.isLive == true && !reduceMotion && !stillBackdrop) {
            var startNanos = 0L
            while (true) {
                withFrameNanos { frameNanos ->
                    if (startNanos == 0L) startNanos = frameNanos
                    liveAnimSeconds = (frameNanos - startNanos) / 1_000_000_000f
                }
            }
        } else {
            liveAnimSeconds = if (selectedPreset == WallpaperPreset.LIVE_VELVET) 0f else 1.8f
        }
    }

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

    val thumbs = rememberProgressiveWallpaperThumbs(
        blackHoleConfig = blackHoleConfig,
        orbitalConfig = orbitalConfig,
        shaderConfigs = shaderConfigs,
    )

    var previewBgBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewBlurBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var photoThumbBitmap by remember { mutableStateOf<Bitmap?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            // Release references without calling Bitmap.recycle(): Compose RenderThread
            // may still draw recorded DisplayLists during navigation exit animations.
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
                val file = draft.photoFile
                if (file.exists()) {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                    runCatching { BitmapFactory.decodeFile(file.absolutePath, opts) }.getOrNull()
                } else {
                    null
                }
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
                val file = draft.photoFile
                if (file.exists()) {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 6 }
                    runCatching { BitmapFactory.decodeFile(file.absolutePath, opts) }.getOrNull()
                } else {
                    null
                }
            }
        } else {
            null
        }
        previewBgBitmap = nextBg
        previewBlurBitmap = nextBlur
        photoThumbBitmap = nextThumb
    }

    var loadingPhoto by remember { mutableStateOf(false) }
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                loadingPhoto = true
                val ok = try {
                    draft.pick(uri)
                } finally {
                    loadingPhoto = false
                }
                if (ok) {
                    photoVersion++
                    showSnack("Photo preview ready")
                } else {
                    showSnack("Could not load selected photo")
                }
            }
        }
    }

    fun launchPhotoPicker() {
        markExpectingActivityResult(context)
        runCatching {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
            )
        }.onFailure {
            showSnack("Could not open photo picker")
        }
    }

    var pickerRequested by rememberSaveable { mutableStateOf(preview == WallpaperDraft.PICK_PHOTO) }
    LaunchedEffect(pickerRequested) {
        if (pickerRequested) {
            pickerRequested = false
            launchPhotoPicker()
        }
    }

    fun selectPreset(preset: WallpaperPreset) {
        selectedPreset = preset
        activeShaderParamIdx = 0
    }

    fun selectPhotoBackdrop() {
        if (hasWallpaperPhoto) {
            selectedPreset = null
        } else {
            launchPhotoPicker()
        }
    }

    fun updateBlackHole(transform: (BlackHoleConfig) -> BlackHoleConfig) {
        val next = transform(blackHoleConfig).clamped()
        blackHoleConfig = next
    }

    fun updateOrbitalConfig(transform: (OrbitalHorizonConfig) -> OrbitalHorizonConfig) {
        val next = transform(orbitalConfig).clamped()
        orbitalConfig = next
    }

    fun updateShaderConfig(
        preset: WallpaperPreset,
        transform: (ShaderWallpaperConfig) -> ShaderWallpaperConfig,
    ) {
        val spec = ShaderWallpaperRegistry.specFor(preset) ?: return
        val current = shaderConfigs[preset] ?: spec.defaultConfig()
        val next = transform(current).clamped()
        shaderConfigs = shaderConfigs + (preset to next)
    }

    fun updateVelvet(next: Set<VelvetEffect>) {
        velvetEffects = next
    }

    fun resetActiveWallpaperTuning() {
        when {
            selectedPreset == WallpaperPreset.LIVE_MIDNIGHT_SIGNAL -> {
                signalEffects = SignalEffect.defaults
                signalPlaying = true
            }
            selectedPreset == WallpaperPreset.LIVE_ONE_DAY -> previewDays = 0
            selectedPreset in SceneMotion.groups -> updateScene(SceneMotion.groups[selectedPreset].orEmpty().toSet())
            selectedPreset == WallpaperPreset.LIVE_MIDNIGHT_GARAGE -> garageEffects = GarageEffect.defaults
            selectedPreset == WallpaperPreset.LIVE_VELVET -> {
                updateVelvet(VelvetEffect.defaults)
                showSnack("Velvet effects reset")
            }
            selectedPreset == WallpaperPreset.LIVE_ORBITAL_HORIZON -> {
                orbitalConfig = OrbitalHorizonConfig()
                activeOrbitalParam = OrbitalTuneParam.TIME
                showSnack("Orbital Horizon reset to live Earth default")
            }
            selectedPreset == WallpaperPreset.LIVE_BLACK_HOLE -> {
                blackHoleConfig = BlackHoleConfig()
                showSnack("Black Hole reset to Gargantua default")
            }
            selectedPreset?.hasShaderStudio == true -> {
                val p = selectedPreset!!
                val reset = ShaderWallpaperRegistry.specFor(p)?.defaultConfig() ?: return
                shaderConfigs = shaderConfigs + (p to reset)
                showSnack("${p.title} reset to defaults")
            }
            selectedPreset == null && hasWallpaperPhoto -> {
                wallpaperDim = 0f
                showSnack("Photo dim reset")
            }
        }
    }

    fun updateSlots(next: List<WallpaperWidgetSlot>) {
        slots = next
    }

    fun updateSlot(uid: String, transform: (WallpaperWidgetSlot) -> WallpaperWidgetSlot) {
        updateSlots(slots.map { if (it.uid == uid) transform(it) else it })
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
        updateSlots(slots + newSlot)
        selectedUid = newSlot.uid
    }

    fun removeSlot(uid: String) {
        val next = slots.filterNot { it.uid == uid }
        updateSlots(next)
        if (selectedUid == uid) {
            selectedUid = null
        }
    }

    val selectedSlot = slots.firstOrNull { it.uid == selectedUid }
    val blurPaint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    val tunable = isBackdropTunable(selectedPreset, hasWallpaperPhoto)
    val applyAsStaticDirect = selectedPreset != null && !selectedPreset!!.isLive && slots.isEmpty()

    Box(modifier = Modifier.fillMaxSize()) {
        if (cleanPreviewMode) {
            // Edge-to-edge distraction-free cinema preview
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
            ) {
                InteractiveWallpaperStage(
                    selectedPreset = selectedPreset,
                    previewBgBitmap = previewBgBitmap,
                    previewBlurBitmap = previewBlurBitmap,
                    wallpaperDim = wallpaperDim,
                    previewDays = previewDays,
                    liveAnimSeconds = liveAnimSeconds,
                    signalEffects = signalEffects,
                    signalPlaying = signalPlaying,
                    sceneMotion = sceneMotion,
                    garageEffects = garageEffects,
                    velvetEffects = velvetEffects,
                    blackHoleConfig = blackHoleConfig,
                    orbitalConfig = orbitalConfig,
                    shaderConfigs = shaderConfigs,
                    snapshot = snapshot,
                    useFahrenheit = useFahrenheit,
                    cloudPuffs = cloudPuffs,
                    weatherRenderer = weatherRenderer,
                    minuteNowMillis = minuteNowMillis,
                    solarState = solarState,
                    stepsState = stepsState,
                    batteryState = batteryState,
                    agendaState = agendaState,
                    slots = slots,
                    selectedUid = null,
                    showSafeZones = showSafeZones,
                    snapGuideX = null,
                    snapGuideY = null,
                    reduceMotion = reduceMotion,
                    isDark = isDark,
                    blurPaint = blurPaint,
                    interactive = false,
                    onTapStage = { cleanPreviewMode = false },
                    onSelectSlot = {},
                    onRemoveSlot = {},
                    onDragSlot = { _, _, _ -> },
                    onSnapGuidesChange = { _, _ -> },
                    modifier = Modifier.fillMaxSize(),
                )

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = Spacing.xl)
                        .clip(CircleShape)
                        .background(Color(0xB30C1018))
                        .border(1.dp, Color.White.copy(alpha = 0.20f), CircleShape)
                        .clickable { cleanPreviewMode = false }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Tap anywhere to return to Studio",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.92f),
                    )
                }
            }
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(horizontal = Spacing.lg),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // 1. Clean Floating Studio Top Bar
                    StudioTopBar(
                        title = selectedPreset?.title ?: if (hasWallpaperPhoto) "My Photo" else "Wallpaper Studio",
                        subtitle = selectedPreset?.subtitle ?: "Custom Photo",
                        widgetCount = slots.size,
                        showSafeZones = showSafeZones,
                        onBack = onBack,
                        onToggleGuides = { showSafeZones = !showSafeZones },
                        onOpenCleanPreview = {
                            selectedUid = null
                            cleanPreviewMode = true
                        },
                        onOpenOptions = { showOptionsSheet = true },
                    )

                    Spacer(Modifier.height(Spacing.xs))

                    // 2. Hero Interactive Phone Canvas (large & stable!)
                    val bezelShape = RoundedCornerShape(30.dp)
                    InteractiveWallpaperStage(
                        selectedPreset = selectedPreset,
                        previewBgBitmap = previewBgBitmap,
                        previewBlurBitmap = previewBlurBitmap,
                        wallpaperDim = wallpaperDim,
                        previewDays = previewDays,
                        liveAnimSeconds = liveAnimSeconds,
                        signalEffects = signalEffects,
                        signalPlaying = signalPlaying,
                        sceneMotion = sceneMotion,
                        garageEffects = garageEffects,
                        velvetEffects = velvetEffects,
                        blackHoleConfig = blackHoleConfig,
                        orbitalConfig = orbitalConfig,
                        shaderConfigs = shaderConfigs,
                        snapshot = snapshot,
                        useFahrenheit = useFahrenheit,
                        cloudPuffs = cloudPuffs,
                        weatherRenderer = weatherRenderer,
                        minuteNowMillis = minuteNowMillis,
                        solarState = solarState,
                        stepsState = stepsState,
                        batteryState = batteryState,
                        agendaState = agendaState,
                        slots = slots,
                        selectedUid = selectedUid,
                        showSafeZones = showSafeZones,
                        snapGuideX = snapGuideX,
                        snapGuideY = snapGuideY,
                        reduceMotion = reduceMotion,
                        isDark = isDark,
                        blurPaint = blurPaint,
                        interactive = true,
                        onTapStage = { selectedUid = null },
                        onSelectSlot = { selectedUid = it },
                        onRemoveSlot = ::removeSlot,
                        onDragSlot = { uid, x, y ->
                            updateSlot(uid) { it.copy(centerX = x, centerY = y) }
                        },
                        onSnapGuidesChange = { gx, gy ->
                            snapGuideX = gx
                            snapGuideY = gy
                        },
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(9f / 19.5f)
                            .clip(bezelShape)
                            .border(1.5.dp, MaterialTheme.extendedColors.divider, bezelShape),
                    )

                    Spacer(Modifier.height(Spacing.md))

                    // 3. Single-Layer 3-Mode Studio Dock (or Selected Widget Inspector)
                    AppCard(
                        shape = RoundedCornerShape(22.dp),
                        contentPadding = PaddingValues(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        AnimatedContent(
                            targetState = selectedSlot != null,
                            transitionSpec = {
                                if (reduceMotion) {
                                    fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                } else {
                                    fadeIn(tween(150)) togetherWith fadeOut(tween(120))
                                }
                            },
                            label = "studio dock inspector switch",
                        ) { inspectingWidget ->
                            if (inspectingWidget && selectedSlot != null) {
                                SelectedWidgetInspectorPanel(
                                    slot = selectedSlot,
                                    onUpdate = { transform -> updateSlot(selectedSlot.uid, transform) },
                                    onRemove = { removeSlot(selectedSlot.uid) },
                                    onDone = { selectedUid = null },
                                )
                            } else {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    StudioDockModeRow(
                                        activeMode = dockMode,
                                        tunable = tunable,
                                        widgetCount = slots.size,
                                        onSelectMode = { dockMode = it },
                                    )

                                    AnimatedContent(
                                        targetState = dockMode,
                                        transitionSpec = {
                                            if (reduceMotion) {
                                                fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                            } else {
                                                fadeIn(tween(140)) togetherWith fadeOut(tween(100))
                                            }
                                        },
                                        label = "studio dock mode content",
                                    ) { mode ->
                                        when (mode) {
                                            StudioDockMode.BACKDROPS -> {
                                                StudioBackdropQuickStrip(
                                                    selectedPreset = selectedPreset,
                                                    thumbs = thumbs,
                                                    shaderConfigs = shaderConfigs,
                                                    hasPhoto = hasWallpaperPhoto,
                                                    photoThumb = photoThumbBitmap,
                                                    onSelectPreset = ::selectPreset,
                                                    onSelectPhoto = ::selectPhotoBackdrop,
                                                )
                                            }

                                            StudioDockMode.TUNE -> {
                                                StudioTunePanel(
                                                    selectedPreset = selectedPreset,
                                                    hasWallpaperPhoto = hasWallpaperPhoto,
                                                    wallpaperDim = wallpaperDim,
                                                    orbitalConfig = orbitalConfig,
                                                    activeOrbitalParam = activeOrbitalParam,
                                                    blackHoleConfig = blackHoleConfig,
                                                    signalEffects = signalEffects,
                                                    signalPlaying = signalPlaying,
                                                    sceneMotion = sceneMotion,
                                                    garageEffects = garageEffects,
                                                    velvetEffects = velvetEffects,
                                                    previewDays = previewDays,
                                                    onPreviewDays = { previewDays = it },
                                                    onSignalEffects = {
                                                        signalEffects = it
                                                        if (SignalEffect.SYNC !in it) signalPlaying = true
                                                    },
                                                    onSignalPlaying = { signalPlaying = it },
                                                    onSceneMotion = ::updateScene,
                                                    onGarageEffects = { garageEffects = it },
                                                    onUpdateVelvet = ::updateVelvet,
                                                    activeBhParam = activeBhParam,
                                                    shaderConfigs = shaderConfigs,
                                                    activeShaderParamIdx = activeShaderParamIdx,
                                                    minuteNowMillis = minuteNowMillis,
                                                    snapshot = snapshot,
                                                    onSelectOrbitalParam = { activeOrbitalParam = it },
                                                    onUpdateOrbital = ::updateOrbitalConfig,
                                                    onOpenCountryPicker = { showCountryPickerSheet = true },
                                                    onSelectBhParam = { activeBhParam = it },
                                                    onUpdateBlackHole = ::updateBlackHole,
                                                    onSelectShaderParam = { activeShaderParamIdx = it },
                                                    onUpdateShader = ::updateShaderConfig,
                                                    onChangeDim = { nextDim ->
                                                        wallpaperDim = nextDim
                                                    },
                                                    onPickPhoto = ::launchPhotoPicker,
                                                    onClearPhoto = {
                                                        draft.removePhoto()
                                                    },
                                                    onResetActive = ::resetActiveWallpaperTuning,
                                                    onSwitchToWidgets = { dockMode = StudioDockMode.WIDGETS },
                                                )
                                            }

                                            StudioDockMode.WIDGETS -> {
                                                StudioWidgetsTray(
                                                    slots = slots,
                                                    onAddWidget = { showAddWidgetSheet = true },
                                                    onSelectSlot = { selectedUid = it },
                                                    onRemoveSlot = ::removeSlot,
                                                    onClearAll = {
                                                        updateSlots(emptyList())
                                                        selectedUid = null
                                                    },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(Spacing.sm))

                    // 4. Single Confident Primary CTA
                    PrimaryButton(
                        text = when {
                            isApplying -> "Applying…"
                            applyAsStaticDirect -> "Set Static Wallpaper"
                            isLiveActive -> "Update Live Wallpaper"
                            else -> "Apply Wallpaper"
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Wallpaper,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        enabled = !isApplying && !loadingPhoto,
                        onClick = {
                            scope.launch {
                                isApplying = true
                                try {
                                    val preset = selectedPreset
                                    val hasWidgets = slots.isNotEmpty()
                                    if (applyAsStaticDirect) {
                                        if (applyWallpaperSelection(context, preset, hasWidgets, ::showSnack)) {
                                            if (!withContext(Dispatchers.IO) { draft.publish() }) {
                                                showSnack("Could not save photo changes")
                                            }
                                        }
                                    } else if (!withContext(Dispatchers.IO) { draft.publish() }) {
                                        showSnack("Could not save photo changes")
                                    } else if (isDayKitLiveWallpaperActive(context)) {
                                        showSnack("Live wallpaper updated")
                                    } else {
                                        applyWallpaperSelection(context, preset, hasWidgets, ::showSnack)
                                    }
                                } finally {
                                    isApplying = false
                                }
                                isLiveActive = isDayKitLiveWallpaperActive(context)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = Spacing.sm),
                    )
                }
            }
        }
    }

    // Studio Options Bottom Sheet (Page 1 only, Guides, Photo, Reset, Clear Widgets, Remove Live Wallpaper)
    if (showOptionsSheet) {
        StudioOptionsSheet(
            onlyOnFirstPage = onlyOnFirstPage,
            showSafeZones = showSafeZones,
            hasPhoto = hasWallpaperPhoto,
            widgetCount = slots.size,
            canResetTuning = tunable,
            isRemoving = isRemoving,
            onDismiss = { showOptionsSheet = false },
            onToggleFirstPage = { next ->
                onlyOnFirstPage = next
            },
            onToggleGuides = { showSafeZones = it },
            onPickPhoto = {
                showOptionsSheet = false
                launchPhotoPicker()
            },
            onClearPhoto = {
                showOptionsSheet = false
                draft.removePhoto()
                showSnack("Custom photo cleared")
            },
            onClearWidgets = {
                showOptionsSheet = false
                updateSlots(emptyList())
                selectedUid = null
                showSnack("Cleared wallpaper widgets")
            },
            onResetTuning = {
                showOptionsSheet = false
                resetActiveWallpaperTuning()
            },
            onRemoveLiveWallpaper = {
                showOptionsSheet = false
                scope.launch {
                    isRemoving = true
                    clearSystemLiveWallpaper(context, ::showSnack)
                    isRemoving = false
                    isLiveActive = isDayKitLiveWallpaperActive(context)
                }
            },
        )
    }

    // Searchable 65+ Country Picker Sheet for Orbital Horizon
    if (showCountryPickerSheet) {
        OrbitalCountryPickerSheet(
            selectedCountryId = orbitalConfig.countryId,
            nowUtcMillis = minuteNowMillis,
            onDismiss = { showCountryPickerSheet = false },
            onSelectCountry = { country ->
                showCountryPickerSheet = false
                updateOrbitalConfig { it.copy(countryId = country.id) }
                showSnack(
                    when (country.id) {
                        OrbitalCountries.AUTO_ID -> "Orbital view synced to your local region"
                        OrbitalCountries.FREE_ORBIT_ID -> "Switched to continuous 51.6° ISS orbit"
                        else -> "Orbital camera centered over ${country.name}"
                    },
                )
            },
        )
    }

    // Upgraded Add Widget Sheet with live visual previews grouped by Liquid Glass & Solid
    if (showAddWidgetSheet) {
        val countsByType = remember(slots) { slots.groupingBy { it.type }.eachCount() }
        AddWallpaperWidgetSheet(
            countsByType = countsByType,
            snapshot = snapshot,
            useFahrenheit = useFahrenheit,
            cloudPuffs = cloudPuffs,
            weatherRenderer = weatherRenderer,
            minuteNowMillis = minuteNowMillis,
            solarState = solarState,
            stepsState = stepsState,
            batteryState = batteryState,
            agendaState = agendaState,
            onDismiss = { showAddWidgetSheet = false },
            onSelect = { type ->
                showAddWidgetSheet = false
                addWidget(type)
                showSnack("Added ${type.title} to wallpaper")
            },
        )
    }
}

@Composable
private fun StudioTopBar(
    title: String,
    subtitle: String,
    widgetCount: Int,
    showSafeZones: Boolean,
    onBack: () -> Unit,
    onToggleGuides: () -> Unit,
    onOpenCleanPreview: () -> Unit,
    onOpenOptions: () -> Unit,
) {
    val ext = MaterialTheme.extendedColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StudioIconPillButton(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Back to Gallery",
            onClick = onBack,
        )

        Spacer(Modifier.width(Spacing.sm))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Text(
                    text = if (widgetCount > 0) "Preview · $widgetCount widgets" else "Preview · $subtitle",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(Modifier.width(Spacing.sm))

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StudioIconPillButton(
                icon = Icons.Rounded.GridOn,
                contentDescription = "Toggle safe-zone guides",
                selected = showSafeZones,
                onClick = onToggleGuides,
            )
            StudioIconPillButton(
                icon = Icons.Rounded.Fullscreen,
                contentDescription = "Clean fullscreen preview",
                onClick = onOpenCleanPreview,
            )
            StudioIconPillButton(
                icon = Icons.Rounded.MoreHoriz,
                contentDescription = "Studio options",
                onClick = onOpenOptions,
            )
        }
    }
}

@Composable
private fun StudioIconPillButton(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.extendedColors.inputField
    val tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(bg)
            .then(
                if (selected) {
                    Modifier.border(1.dp, MaterialTheme.colorScheme.primary, CircleShape)
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(19.dp),
        )
    }
}

@Composable
private fun InteractiveWallpaperStage(
    selectedPreset: WallpaperPreset?,
    previewBgBitmap: Bitmap?,
    previewBlurBitmap: Bitmap?,
    wallpaperDim: Float,
    liveAnimSeconds: Float,
    previewDays: Int,
    signalEffects: Set<SignalEffect>,
    signalPlaying: Boolean,
    sceneMotion: Set<SceneMotion>,
    garageEffects: Set<GarageEffect>,
    velvetEffects: Set<VelvetEffect>,
    blackHoleConfig: BlackHoleConfig,
    orbitalConfig: OrbitalHorizonConfig,
    shaderConfigs: Map<WallpaperPreset, ShaderWallpaperConfig>,
    snapshot: WeatherSnapshot,
    useFahrenheit: Boolean,
    cloudPuffs: List<Bitmap>?,
    weatherRenderer: WeatherGlassRenderer,
    minuteNowMillis: Long,
    solarState: SolarArcState,
    stepsState: StepsChartState,
    batteryState: BatteryState,
    agendaState: AgendaState,
    slots: List<WallpaperWidgetSlot>,
    selectedUid: String?,
    showSafeZones: Boolean,
    snapGuideX: Float?,
    snapGuideY: Float?,
    reduceMotion: Boolean,
    isDark: Boolean,
    blurPaint: Paint,
    interactive: Boolean,
    onTapStage: () -> Unit,
    onSelectSlot: (String) -> Unit,
    onRemoveSlot: (String) -> Unit,
    onDragSlot: (uid: String, centerX: Float, centerY: Float) -> Unit,
    onSnapGuidesChange: (Float?, Float?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val pond = remember(selectedPreset, sceneMotion) {
        if (selectedPreset == WallpaperPreset.LIVE_KOI) KoiPond() else null
    }
    val sceneTime by rememberUpdatedState(liveAnimSeconds)
    val latestOnTapStage by rememberUpdatedState(onTapStage)
    val latestOnSelectSlot by rememberUpdatedState(onSelectSlot)
    val latestOnRemoveSlot by rememberUpdatedState(onRemoveSlot)
    val latestOnDragSlot by rememberUpdatedState(onDragSlot)
    val latestOnSnapGuidesChange by rememberUpdatedState(onSnapGuidesChange)

    BoxWithConstraints(
        modifier = modifier
            .background(
                Brush.verticalGradient(
                    0.0f to Color(0xFF102238),
                    0.55f to Color(0xFF182C44),
                    1.0f to Color(0xFF0C141E),
                ),
            )
            .pointerInput(pond, reduceMotion) {
                if (pond != null && !reduceMotion) {
                    awaitPointerEventScope {
                        while (true) {
                            val hit = awaitPointerEvent().changes.firstOrNull { it.pressed } ?: continue
                            pond.point(hit.position.x/size.width, hit.position.y/size.height, sceneTime)
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { latestOnTapStage() }
            },
    ) {
        val density = LocalDensity.current
        val frameW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val frameH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        val activeLivePreset = selectedPreset?.takeIf { it.isLive }
        val bg = previewBgBitmap
        val blurredBg = previewBlurBitmap
        if (activeLivePreset != null) {
            val previewMillis = remember(minuteNowMillis, previewDays) {
                java.time.Instant.ofEpochMilli(minuteNowMillis).atZone(java.time.ZoneId.systemDefault())
                    .plusDays(previewDays.toLong()).toInstant().toEpochMilli()
            }
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawIntoCanvas { canvas ->
                    LiquidGlassWallpaperRenderer.draw(
                        canvas = canvas.nativeCanvas,
                        preset = activeLivePreset,
                        width = size.width,
                        height = size.height,
                        timeSeconds = liveAnimSeconds,
                        pond = pond,
                        signalEffects = signalEffects,
                        signalPlaying = signalPlaying,
                        sceneMotion = if (reduceMotion && pond != null) emptySet() else sceneMotion,
                        garageEffects = garageEffects,
                        velvetEffects = velvetEffects,
                        blackHoleConfig = blackHoleConfig,
                        orbitalConfig = orbitalConfig,
                        shaderConfig = shaderConfigs[activeLivePreset],
                        pageOffset = 0.5f,
                        solarProgress = solarState.curveProgress,
                        nowUtcMillis = if (activeLivePreset == WallpaperPreset.LIVE_ONE_DAY) {
                            previewMillis
                        } else if (reduceMotion) minuteNowMillis else System.currentTimeMillis(),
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
            val isSelected = interactive && slot.uid == selectedUid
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
            val latestSnapX by rememberUpdatedState(snapGuideX)
            val latestSnapY by rememberUpdatedState(snapGuideY)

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
                    .then(
                        if (interactive) {
                            Modifier
                                .pointerInput(slot.uid, frameW, frameH) {
                                    detectTapGestures { latestOnSelectSlot(slot.uid) }
                                }
                                .pointerInput(slot.uid, frameW, frameH) {
                                    var rawX = 0.5f
                                    var rawY = 0.3f
                                    detectDragGestures(
                                        onDragStart = {
                                            latestOnSelectSlot(slot.uid)
                                            rawX = latestSlot.centerX
                                            rawY = latestSlot.centerY
                                        },
                                        onDragEnd = { latestOnSnapGuidesChange(null, null) },
                                        onDragCancel = { latestOnSnapGuidesChange(null, null) },
                                    ) { change, dragAmount ->
                                        change.consume()
                                        val cur = latestSlot
                                        rawX = (rawX + dragAmount.x / frameW).coerceIn(0.10f, 0.90f)
                                        rawY = (rawY + dragAmount.y / frameH).coerceIn(0.08f, 0.92f)

                                        val snappedX = if (abs(rawX - 0.50f) < SNAP_THRESHOLD) 0.50f else rawX
                                        val snappedY = SNAP_Y_TARGETS.firstOrNull { abs(rawY - it) < SNAP_THRESHOLD } ?: rawY

                                        val nextGuideX = if (snappedX == 0.50f) 0.50f else null
                                        val nextGuideY = if (snappedY != rawY) snappedY else null
                                        if ((nextGuideX != null && latestSnapX == null) ||
                                            (nextGuideY != null && latestSnapY == null)
                                        ) {
                                            if (HapticStore.get(context)) {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            }
                                        }
                                        latestOnSnapGuidesChange(nextGuideX, nextGuideY)
                                        latestOnDragSlot(cur.uid, snappedX, snappedY)
                                    }
                                }
                        } else {
                            Modifier
                        },
                    ),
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
                            .clickable { latestOnRemoveSlot(slot.uid) },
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
                val guideColor = Color.White.copy(alpha = 0.40f)
                val topSafeY = size.height * 0.08f
                val dockTopY = size.height * 0.84f
                drawLine(guideColor, Offset(0f, topSafeY), Offset(size.width, topSafeY), strokeWidth = 1.5f, pathEffect = dash)
                drawLine(guideColor, Offset(0f, dockTopY), Offset(size.width, dockTopY), strokeWidth = 1.5f, pathEffect = dash)
                val dockR = size.width * 0.068f
                val dockY = size.height * 0.91f
                for (i in 0 until 4) {
                    val cx = size.width * (0.18f + i * 0.213f)
                    drawCircle(
                        color = Color.White.copy(alpha = 0.22f),
                        radius = dockR,
                        center = Offset(cx, dockY),
                    )
                }
            }
            // Subtle ghost status-bar reference inside top safe zone
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "10:43",
                    color = Color.White.copy(alpha = 0.52f),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Box(
                    modifier = Modifier
                        .width(14.dp)
                        .height(7.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(2.dp))
                        .padding(1.5.dp)
                        .background(Color.White.copy(alpha = 0.45f)),
                )
            }
        }

        // Live magnetic snap guides while dragging
        if (snapGuideX != null || snapGuideY != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val snapColor = Color(0xFF4CE8FF).copy(alpha = 0.85f)
                snapGuideX?.let { gx ->
                    drawLine(snapColor, Offset(size.width * gx, 0f), Offset(size.width * gx, size.height), strokeWidth = 2f)
                }
                snapGuideY?.let { gy ->
                    drawLine(snapColor, Offset(0f, size.height * gy), Offset(size.width, size.height * gy), strokeWidth = 2f)
                }
            }
        }
    }
}

@Composable
private fun StudioDockModeRow(
    activeMode: StudioDockMode,
    tunable: Boolean,
    widgetCount: Int,
    onSelectMode: (StudioDockMode) -> Unit,
) {
    val ext = MaterialTheme.extendedColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(ext.inputField)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        StudioDockMode.entries.forEach { mode ->
            val selected = mode == activeMode
            val label = when {
                mode == StudioDockMode.WIDGETS && widgetCount > 0 -> "${mode.label} ($widgetCount)"
                else -> mode.label
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (selected) ext.card else Color.Transparent)
                    .selectable(
                        selected = selected,
                        role = Role.Tab,
                        onClick = { onSelectMode(mode) },
                    )
                    .padding(vertical = 8.dp, horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center,
            ) {
                Icon(
                    imageVector = mode.icon,
                    contentDescription = null,
                    tint = if (selected) MaterialTheme.colorScheme.primary else ext.textMuted,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (selected) MaterialTheme.colorScheme.onSurface else ext.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (mode == StudioDockMode.TUNE && tunable && !selected) {
                    Spacer(Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
            }
        }
    }
}

@Composable
private fun SelectedWidgetInspectorPanel(
    slot: WallpaperWidgetSlot,
    onUpdate: ((WallpaperWidgetSlot) -> WallpaperWidgetSlot) -> Unit,
    onRemove: () -> Unit,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val ext = MaterialTheme.extendedColors

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = slot.type.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${slot.type.style.label} · Drag on preview to position",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.width(Spacing.sm))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                // Quick center horizontally
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(ext.inputField)
                        .clickable {
                            if (HapticStore.get(context)) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                            onUpdate { it.copy(centerX = 0.50f) }
                        }
                        .semantics { contentDescription = "Center horizontally" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.FormatAlignCenter,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(16.dp),
                    )
                }

                // Remove widget
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(ext.dangerContainer)
                        .clickable(onClick = onRemove)
                        .semantics { contentDescription = "Remove ${slot.type.title}" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = ext.danger,
                        modifier = Modifier.size(16.dp),
                    )
                }

                // Done editing widget
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(ext.actionFill)
                        .clickable(onClick = onDone)
                        .padding(horizontal = 11.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = null,
                        tint = ext.onActionFill,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Done",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = ext.onActionFill,
                    )
                }
            }
        }

        // Widget-specific quick toggles
        if (slot.type == DailyWidgetType.SOLAR_ARC) {
            val isWide = slot.effectiveAspectRatio >= 1.38f
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChipButton(
                    text = "Square (2×2)",
                    selected = !isWide,
                    onClick = {
                        onUpdate {
                            it.copy(aspectRatioOverride = 1.0f, widthFraction = it.widthFraction.coerceAtMost(0.72f))
                        }
                    },
                )
                FilterChipButton(
                    text = "Wide (4×2)",
                    selected = isWide,
                    onClick = {
                        onUpdate {
                            it.copy(aspectRatioOverride = 2.0f, widthFraction = it.widthFraction.coerceAtLeast(0.78f))
                        }
                    },
                )
            }
        } else if (slot.type == DailyWidgetType.BENTO_BATTERY ||
            slot.type == DailyWidgetType.BENTO_AGENDA
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                WidgetSurfaceTheme.entries.forEach { theme ->
                    FilterChipButton(
                        text = theme.label,
                        selected = slot.surfaceTheme == theme,
                        onClick = { onUpdate { it.copy(surfaceTheme = theme) } },
                    )
                }
            }
        }

        val normalizedSize = ((slot.widthFraction - 0.34f) / (0.94f - 0.34f)).coerceIn(0f, 1f)
        CanvasControlSlider(
            label = "${slot.type.title} Size",
            value = normalizedSize,
            valueLabel = "${(slot.widthFraction * 100).roundToInt()}%",
            onValueChange = { frac ->
                val nextW = 0.34f + (0.94f - 0.34f) * frac.coerceIn(0f, 1f)
                onUpdate { it.copy(widthFraction = nextW) }
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun StudioBackdropQuickStrip(
    selectedPreset: WallpaperPreset?,
    thumbs: Map<WallpaperPreset, ImageBitmap>,
    shaderConfigs: Map<WallpaperPreset, ShaderWallpaperConfig>,
    hasPhoto: Boolean,
    photoThumb: Bitmap?,
    onSelectPreset: (WallpaperPreset) -> Unit,
    onSelectPhoto: () -> Unit,
) {
    val cardShape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Custom photo tile first for quick access
        val isPhotoSelected = selectedPreset == null && hasPhoto
        Box(
            modifier = Modifier
                .width(66.dp)
                .height(98.dp)
                .clip(cardShape)
                .background(MaterialTheme.extendedColors.inputField)
                .border(
                    width = if (isPhotoSelected) 2.dp else 1.dp,
                    color = if (isPhotoSelected) MaterialTheme.colorScheme.primary else MaterialTheme.extendedColors.divider,
                    shape = cardShape,
                )
                .clickable(onClick = onSelectPhoto),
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
                            Brush.verticalGradient(0.4f to Color.Transparent, 1.0f to Color.Black.copy(alpha = 0.72f)),
                        ),
                )
                Text(
                    text = "Photo",
                    color = Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp),
                )
                if (isPhotoSelected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Selected",
                        tint = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(5.dp)
                            .size(14.dp),
                    )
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
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Photo",
                        color = MaterialTheme.extendedColors.textMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                    )
                }
            }
        }

        WallpaperPreset.entries.forEach { preset ->
            val isSelected = selectedPreset == preset
            val presetIsDark = preset.effectiveIsDark(shaderConfigs[preset])
            val borderColor = when {
                isSelected -> MaterialTheme.colorScheme.primary
                preset.isFeatured -> Color(0xFFFFCA68).copy(alpha = 0.56f)
                else -> MaterialTheme.extendedColors.divider
            }
            Box(
                modifier = Modifier
                    .width(68.dp)
                    .height(98.dp)
                    .clip(cardShape)
                    .background(if (presetIsDark) Color(0xFF0A1124) else Color(0xFF458CE0))
                    .border(if (isSelected) 2.dp else 1.dp, borderColor, cardShape)
                    .clickable { onSelectPreset(preset) },
            ) {
                thumbs[preset]?.let { bmp ->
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
                            Brush.verticalGradient(0.45f to Color.Transparent, 1.0f to Color.Black.copy(alpha = 0.78f)),
                        ),
                )
                if (preset.isFeatured) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = Color(0xFFFFD166),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(5.dp)
                            .size(12.dp),
                    )
                }
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Selected",
                        tint = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(5.dp)
                            .size(14.dp),
                    )
                }
                Text(
                    text = preset.title,
                    color = Color.White,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    lineHeight = 11.sp,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                )
            }
        }
    }
}

@Composable
private fun StudioTunePanel(
    signalEffects: Set<SignalEffect>,
    signalPlaying: Boolean,
    sceneMotion: Set<SceneMotion>,
    garageEffects: Set<GarageEffect>,
    velvetEffects: Set<VelvetEffect>,
    previewDays: Int,
    onPreviewDays: (Int) -> Unit,
    onSignalEffects: (Set<SignalEffect>) -> Unit,
    onSignalPlaying: (Boolean) -> Unit,
    onSceneMotion: (Set<SceneMotion>) -> Unit,
    onGarageEffects: (Set<GarageEffect>) -> Unit,
    onUpdateVelvet: (Set<VelvetEffect>) -> Unit,
    selectedPreset: WallpaperPreset?,
    hasWallpaperPhoto: Boolean,
    wallpaperDim: Float,
    orbitalConfig: OrbitalHorizonConfig,
    activeOrbitalParam: OrbitalTuneParam,
    blackHoleConfig: BlackHoleConfig,
    activeBhParam: BlackHoleTuneParam,
    shaderConfigs: Map<WallpaperPreset, ShaderWallpaperConfig>,
    activeShaderParamIdx: Int,
    minuteNowMillis: Long,
    snapshot: WeatherSnapshot,
    onSelectOrbitalParam: (OrbitalTuneParam) -> Unit,
    onUpdateOrbital: ((OrbitalHorizonConfig) -> OrbitalHorizonConfig) -> Unit,
    onOpenCountryPicker: () -> Unit,
    onSelectBhParam: (BlackHoleTuneParam) -> Unit,
    onUpdateBlackHole: ((BlackHoleConfig) -> BlackHoleConfig) -> Unit,
    onSelectShaderParam: (Int) -> Unit,
    onUpdateShader: (WallpaperPreset, (ShaderWallpaperConfig) -> ShaderWallpaperConfig) -> Unit,
    onChangeDim: (Float) -> Unit,
    onPickPhoto: () -> Unit,
    onClearPhoto: () -> Unit,
    onResetActive: () -> Unit,
    onSwitchToWidgets: () -> Unit,
) {
    when {
        selectedPreset == WallpaperPreset.LIVE_ONE_DAY -> {
            val date = java.time.Instant.ofEpochMilli(minuteNowMillis)
                .atZone(java.time.ZoneId.systemDefault()).toLocalDate().plusDays(previewDays.toLong())
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text("${date.month.name.take(3)} ${date.dayOfMonth}  ·  ${OneDay.on(date).scene}",
                    style = MaterialTheme.typography.titleSmall)
                Row {
                    TextButton(onClick = { onPreviewDays(previewDays - 1) }) { Text("Previous") }
                    TextButton(onClick = { onPreviewDays(0) }, enabled = previewDays != 0) { Text("Today") }
                    TextButton(onClick = { onPreviewDays(previewDays + 1) }) { Text("Next") }
                }
                Text("Preview only. The wallpaper changes at local midnight.",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        selectedPreset == WallpaperPreset.LIVE_MIDNIGHT_SIGNAL -> {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (SignalEffect.SYNC in signalEffects) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Preview", style = MaterialTheme.typography.labelMedium)
                        FilterChipButton(text = "Playing", selected = signalPlaying, onClick = { onSignalPlaying(true) })
                        FilterChipButton(text = "Paused", selected = !signalPlaying, onClick = { onSignalPlaying(false) })
                    }
                }
                EffectSwitches(SignalEffect.entries, signalEffects, onSignalEffects) { it.label }
            }
        }
        selectedPreset in SceneMotion.groups ->
            EffectSwitches(SceneMotion.groups[selectedPreset].orEmpty(), sceneMotion, onSceneMotion) { it.label }
        selectedPreset == WallpaperPreset.LIVE_MIDNIGHT_GARAGE ->
            EffectSwitches(GarageEffect.entries, garageEffects, onGarageEffects) { it.label }
        selectedPreset == WallpaperPreset.LIVE_VELVET ->
            EffectSwitches(VelvetEffect.entries, velvetEffects, onUpdateVelvet) { it.label }
        selectedPreset == WallpaperPreset.LIVE_ORBITAL_HORIZON -> {
            OrbitalHorizonControlsPanel(
                config = orbitalConfig,
                activeParam = activeOrbitalParam,
                nowUtcMillis = minuteNowMillis,
                weatherLat = if (snapshot.isLiveSynced) snapshot.latitude else null,
                weatherLon = if (snapshot.isLiveSynced) snapshot.longitude else null,
                weatherCity = if (snapshot.isLiveSynced) snapshot.city else null,
                onSelectParam = onSelectOrbitalParam,
                onUpdate = onUpdateOrbital,
                onOpenCountryPicker = onOpenCountryPicker,
                onReset = onResetActive,
            )
        }

        selectedPreset == WallpaperPreset.LIVE_BLACK_HOLE -> {
            BlackHoleControlsPanel(
                config = blackHoleConfig,
                activeParam = activeBhParam,
                onSelectParam = onSelectBhParam,
                onUpdate = onUpdateBlackHole,
                onReset = onResetActive,
            )
        }

        selectedPreset?.hasShaderStudio == true -> {
            val spec = ShaderWallpaperRegistry.specFor(selectedPreset)
            if (spec != null) {
                val currentConfig = shaderConfigs[selectedPreset] ?: spec.defaultConfig()
                ShaderWallpaperControlsPanel(
                    spec = spec,
                    config = currentConfig,
                    activeParamIndex = activeShaderParamIdx.coerceIn(0, spec.params.lastIndex),
                    onSelectParam = onSelectShaderParam,
                    onUpdate = { transform -> onUpdateShader(selectedPreset, transform) },
                    onReset = onResetActive,
                )
            }
        }

        selectedPreset == null && hasWallpaperPhoto -> {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Custom Photo",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChipButton(
                            text = "Change Photo",
                            selected = false,
                            onClick = onPickPhoto,
                        )
                        FilterChipButton(
                            text = "Clear",
                            selected = false,
                            onClick = onClearPhoto,
                        )
                    }
                }
                CanvasControlSlider(
                    label = "Photo Dim",
                    value = (wallpaperDim / 0.55f).coerceIn(0f, 1f),
                    valueLabel = "${(wallpaperDim * 100).roundToInt()}%",
                    onValueChange = { frac -> onChangeDim((frac * 0.55f).coerceIn(0f, 0.55f)) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        else -> {
            val ext = MaterialTheme.extendedColors
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = selectedPreset?.title ?: "No custom photo",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (selectedPreset != null) {
                            "Pre-tuned for Liquid Glass widgets. Pair with live widgets!"
                        } else {
                            "Choose a photo from your device to adjust dim & widgets."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = ext.textMuted,
                    )
                }
                Spacer(Modifier.width(Spacing.sm))
                FilterChipButton(
                    text = if (selectedPreset != null) "Add Widgets" else "Pick Photo",
                    selected = true,
                    onClick = if (selectedPreset != null) onSwitchToWidgets else onPickPhoto,
                )
            }
        }
    }
}

@Composable
private fun StudioWidgetsTray(
    slots: List<WallpaperWidgetSlot>,
    onAddWidget: () -> Unit,
    onSelectSlot: (String) -> Unit,
    onRemoveSlot: (String) -> Unit,
    onClearAll: () -> Unit,
) {
    val ext = MaterialTheme.extendedColors
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(ext.actionFill)
                    .clickable(onClick = onAddWidget)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    Icons.Rounded.Add,
                    contentDescription = null,
                    tint = ext.onActionFill,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "Add Widget",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = ext.onActionFill,
                )
            }

            if (slots.isNotEmpty()) {
                Text(
                    text = "Clear all",
                    style = MaterialTheme.typography.labelMedium,
                    color = ext.danger,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onClearAll)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }

        if (slots.isEmpty()) {
            Text(
                text = "Place live weather, clocks, solar arc, steps or agenda directly onto your wallpaper.",
                style = MaterialTheme.typography.bodySmall,
                color = ext.textMuted,
            )
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                slots.forEach { slot ->
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(ext.inputField)
                            .clickable { onSelectSlot(slot.uid) }
                            .padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = slot.type.title,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f))
                                .clickable { onRemoveSlot(slot.uid) }
                                .semantics { contentDescription = "Remove ${slot.type.title}" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = null,
                                tint = ext.textMuted,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ColorOrbSwatchRow(
    activeLabel: String,
    swatches: List<ColorOrbItem>,
    onSelect: (String) -> Unit,
    onReset: () -> Unit,
) {
    val ext = MaterialTheme.extendedColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            swatches.forEach { item ->
                val ringColor = if (item.selected) {
                    MaterialTheme.colorScheme.primary
                } else if (item.isLight) {
                    Color.Black.copy(alpha = 0.18f)
                } else {
                    ext.divider
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .border(if (item.selected) 2.dp else 1.dp, ringColor, CircleShape)
                        .padding(if (item.selected) 3.dp else 1.5.dp)
                        .clip(CircleShape)
                        .background(item.color)
                        .clickable { onSelect(item.id) }
                        .semantics { contentDescription = item.label },
                )
            }
            Spacer(Modifier.width(2.dp))
            Text(
                text = activeLabel,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }

        Spacer(Modifier.width(Spacing.xs))

        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(ext.inputField)
                .clickable(onClick = onReset)
                .semantics { contentDescription = "Reset tuning" },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.RestartAlt,
                contentDescription = null,
                tint = ext.textMuted,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

private data class ColorOrbItem(
    val id: String,
    val label: String,
    val color: Color,
    val selected: Boolean,
    val isLight: Boolean = false,
)

@Composable
private fun BlackHoleControlsPanel(
    config: BlackHoleConfig,
    activeParam: BlackHoleTuneParam,
    onSelectParam: (BlackHoleTuneParam) -> Unit,
    onUpdate: ((BlackHoleConfig) -> BlackHoleConfig) -> Unit,
    onReset: () -> Unit,
) {
    val swatches = remember(config.palette) {
        BlackHolePalette.entries.map { pal ->
            ColorOrbItem(
                id = pal.id,
                label = pal.label,
                color = Color(pal.swatchColor),
                selected = config.palette == pal,
            )
        }
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ColorOrbSwatchRow(
            activeLabel = config.palette.label,
            swatches = swatches,
            onSelect = { id ->
                onUpdate { it.copy(palette = BlackHolePalette.fromId(id)) }
            },
            onReset = onReset,
        )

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
        }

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
                    valueLabel = String.format(Locale.US, "%.1f×", config.spinSpeed),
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
    val swatches = remember(spec, activePalette.id) {
        spec.palettes.map { pal ->
            ColorOrbItem(
                id = pal.id,
                label = pal.label,
                color = Color(pal.swatchColor),
                selected = activePalette.id == pal.id,
                isLight = pal.isLight,
            )
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ColorOrbSwatchRow(
            activeLabel = activePalette.label,
            swatches = swatches,
            onSelect = { palId -> onUpdate { it.copy(paletteId = palId) } },
            onReset = onReset,
        )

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
        }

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StudioOptionsSheet(
    onlyOnFirstPage: Boolean,
    showSafeZones: Boolean,
    hasPhoto: Boolean,
    widgetCount: Int,
    canResetTuning: Boolean,
    isRemoving: Boolean,
    onDismiss: () -> Unit,
    onToggleFirstPage: (Boolean) -> Unit,
    onToggleGuides: (Boolean) -> Unit,
    onPickPhoto: () -> Unit,
    onClearPhoto: () -> Unit,
    onClearWidgets: () -> Unit,
    onResetTuning: () -> Unit,
    onRemoveLiveWallpaper: () -> Unit,
) {
    val ext = MaterialTheme.extendedColors
    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = Spacing.lg),
        ) {
            Text(
                text = "Studio options",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            )

            AppListRow(
                headline = "Page 1 only",
                supporting = "Show wallpaper widgets only on your primary home screen page",
                leadingIcon = Icons.Rounded.ViewCarousel,
                leadingAccent = ext.accents.blue,
                trailing = {
                    AppSwitch(
                        checked = onlyOnFirstPage,
                        onCheckedChange = onToggleFirstPage,
                    )
                },
                onClick = { onToggleFirstPage(!onlyOnFirstPage) },
            )
            RowDivider()

            AppListRow(
                headline = "Safe-zone guides",
                supporting = "Overlay status bar and launcher dock clearances",
                leadingIcon = Icons.Rounded.GridOn,
                leadingAccent = ext.accents.indigo,
                trailing = {
                    AppSwitch(
                        checked = showSafeZones,
                        onCheckedChange = onToggleGuides,
                    )
                },
                onClick = { onToggleGuides(!showSafeZones) },
            )
            RowDivider()

            AppListRow(
                headline = if (hasPhoto) "Change custom photo" else "Pick custom photo",
                supporting = "Import an image from your gallery as a backdrop",
                leadingIcon = Icons.Rounded.PhotoLibrary,
                leadingAccent = ext.accents.teal,
                onClick = onPickPhoto,
            )

            if (canResetTuning) {
                RowDivider()
                AppListRow(
                    headline = "Reset wallpaper tuning",
                    supporting = "Restore default palette and shader parameters",
                    leadingIcon = Icons.Rounded.RestartAlt,
                    leadingAccent = ext.accents.orange,
                    onClick = onResetTuning,
                )
            }

            if (widgetCount > 0) {
                RowDivider()
                AppListRow(
                    headline = "Clear all widgets ($widgetCount)",
                    supporting = "Remove every widget placed on the wallpaper canvas",
                    leadingIcon = Icons.Rounded.LayersClear,
                    leadingAccent = ext.accents.pink,
                    onClick = onClearWidgets,
                )
            }

            if (hasPhoto) {
                RowDivider()
                AppListRow(
                    headline = "Clear custom photo",
                    supporting = "Remove the saved custom backdrop image",
                    leadingIcon = Icons.Rounded.DeleteOutline,
                    leadingAccent = ext.danger,
                    onClick = onClearPhoto,
                )
            }

            RowDivider()
            AppListRow(
                headline = if (isRemoving) "Removing live wallpaper…" else "Remove live wallpaper",
                supporting = "Reset your device back to its default system wallpaper",
                leadingIcon = Icons.Rounded.DeleteOutline,
                leadingAccent = ext.danger,
                enabled = !isRemoving,
                onClick = onRemoveLiveWallpaper,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddWallpaperWidgetSheet(
    countsByType: Map<DailyWidgetType, Int>,
    snapshot: WeatherSnapshot,
    useFahrenheit: Boolean,
    cloudPuffs: List<Bitmap>?,
    weatherRenderer: WeatherGlassRenderer,
    minuteNowMillis: Long,
    solarState: SolarArcState,
    stepsState: StepsChartState,
    batteryState: BatteryState,
    agendaState: AgendaState,
    onDismiss: () -> Unit,
    onSelect: (DailyWidgetType) -> Unit,
) {
    val isDark = isAppInDarkTheme()
    val glassWidgets = remember { DailyWidgetType.entries.filter { it.style == DailyWidgetStyle.LIQUID_GLASS } }
    val solidWidgets = remember { DailyWidgetType.entries.filter { it.style == DailyWidgetStyle.SOLID } }

    AppBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp),
            contentPadding = PaddingValues(
                start = Spacing.lg,
                end = Spacing.lg,
                top = Spacing.xs,
                bottom = Spacing.xl,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "title") {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Add widget to wallpaper",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Widgets render live on your wallpaper and snap cleanly to center & thirds",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.extendedColors.textMuted,
                    )
                }
            }

            item(key = "sec-glass") {
                SectionHeader(text = "Liquid Glass", topPadding = Spacing.xs)
            }
            items(glassWidgets, key = { "add-${it.id}" }) { type ->
                AddWidgetSheetRow(
                    type = type,
                    placedCount = countsByType[type] ?: 0,
                    snapshot = snapshot,
                    useFahrenheit = useFahrenheit,
                    cloudPuffs = cloudPuffs,
                    weatherRenderer = weatherRenderer,
                    minuteNowMillis = minuteNowMillis,
                    solarState = solarState,
                    stepsState = stepsState,
                    batteryState = batteryState,
                    agendaState = agendaState,
                    isDark = isDark,
                    onClick = { onSelect(type) },
                )
            }

            item(key = "sec-solid") {
                SectionHeader(text = "Solid", topPadding = Spacing.sm)
            }
            items(solidWidgets, key = { "add-${it.id}" }) { type ->
                AddWidgetSheetRow(
                    type = type,
                    placedCount = countsByType[type] ?: 0,
                    snapshot = snapshot,
                    useFahrenheit = useFahrenheit,
                    cloudPuffs = cloudPuffs,
                    weatherRenderer = weatherRenderer,
                    minuteNowMillis = minuteNowMillis,
                    solarState = solarState,
                    stepsState = stepsState,
                    batteryState = batteryState,
                    agendaState = agendaState,
                    isDark = isDark,
                    onClick = { onSelect(type) },
                )
            }
        }
    }
}

@Composable
private fun AddWidgetSheetRow(
    type: DailyWidgetType,
    placedCount: Int,
    snapshot: WeatherSnapshot,
    useFahrenheit: Boolean,
    cloudPuffs: List<Bitmap>?,
    weatherRenderer: WeatherGlassRenderer,
    minuteNowMillis: Long,
    solarState: SolarArcState,
    stepsState: StepsChartState,
    batteryState: BatteryState,
    agendaState: AgendaState,
    isDark: Boolean,
    onClick: () -> Unit,
) {
    val ext = MaterialTheme.extendedColors
    val thumbBg = when (type) {
        DailyWidgetType.GLASS_WEATHER -> Brush.verticalGradient(listOf(Color(0xFF143154), Color(0xFF0A1226)))
        DailyWidgetType.SOLAR_ARC -> Brush.verticalGradient(listOf(Color(0xFF4F88C6), Color(0xFF286BB5)))
        DailyWidgetType.RADIAL_DIAL_CLOCK -> Brush.linearGradient(listOf(Color(0xFF152414), Color(0xFF284222)))
        DailyWidgetType.LIQUID_GLASS_CLOCK -> Brush.linearGradient(listOf(Color(0xFF0D4E9C), Color(0xFF1D74D8)))
        else -> Brush.linearGradient(
            listOf(
                if (isDark) Color(0xFF121419) else Color(0xFFE7E7E2),
                if (isDark) Color(0xFF1A1E24) else Color(0xFFDDDCD7),
            ),
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(ext.card)
            .border(0.5.dp, ext.divider, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Live miniature widget thumbnail
        Box(
            modifier = Modifier
                .size(width = 64.dp, height = 46.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(thumbBg)
                .padding(4.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (type == DailyWidgetType.GLASS_WEATHER) {
                StaticGlassWeatherPreview(
                    snapshot = snapshot,
                    useFahrenheit = useFahrenheit,
                    puffs = cloudPuffs,
                    renderer = weatherRenderer,
                    nowMillis = minuteNowMillis,
                    transparentOverWallpaper = false,
                    modifier = Modifier.size(38.dp),
                )
            } else {
                val previewMod = if (type.aspectRatio <= 1.1f) {
                    Modifier.size(38.dp)
                } else {
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(type.aspectRatio)
                }
                DailyWidgetLivePreview(
                    type = type,
                    nowMillis = minuteNowMillis,
                    solarState = solarState,
                    stepsState = stepsState,
                    batteryState = batteryState,
                    agendaState = agendaState,
                    darkSurface = isDark,
                    modifier = previewMod,
                )
            }
        }

        Spacer(Modifier.width(Spacing.md))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = type.title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = type.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = ext.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Spacer(Modifier.width(Spacing.sm))

        if (placedCount > 0) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(ext.successContainer)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
            ) {
                Text(
                    text = "$placedCount",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = ext.success,
                )
            }
            Spacer(Modifier.width(6.dp))
        }

        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Add ${type.title}",
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun <T> EffectSwitches(
    choices: List<T>, selected: Set<T>, onChange: (Set<T>) -> Unit, label: (T) -> String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        choices.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { effect ->
                    val enabled = effect in selected
                    Row(
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            .toggleable(enabled, role = Role.Switch) { checked ->
                                onChange(if (checked) selected + effect else selected - effect)
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(label(effect), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                        AppSwitch(checked = enabled, onCheckedChange = null)
                    }
                }
            }
        }
    }
}
