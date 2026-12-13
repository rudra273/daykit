package com.daykit.feature.canvas.ui

import android.app.WallpaperManager
import androidx.compose.foundation.lazy.LazyRow
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daykit.DayKitApplication
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.components.AccentIconTile
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.PrimaryButton
import com.daykit.core.designsystem.components.SecondaryButton
import com.daykit.core.designsystem.extendedColors
import com.daykit.core.designsystem.pressScale
import com.daykit.feature.dailywidgets.DailyWidgetStyle
import com.daykit.feature.dailywidgets.WallpaperLayoutPrefs
import com.daykit.feature.dailywidgets.WallpaperWidgetSlot
import com.daykit.feature.wallpaper.BlackHoleConfig
import com.daykit.feature.wallpaper.BlackHolePrefs
import com.daykit.feature.wallpaper.LiquidGlassWallpaperRenderer
import com.daykit.feature.wallpaper.OrbitalCountries
import com.daykit.feature.wallpaper.OrbitalHorizonConfig
import com.daykit.feature.wallpaper.OrbitalHorizonPrefs
import com.daykit.feature.wallpaper.ShaderWallpaperConfig
import com.daykit.feature.wallpaper.ShaderWallpaperPrefs
import com.daykit.feature.wallpaper.ShaderWallpaperRegistry
import com.daykit.feature.wallpaper.WallpaperPreset
import com.daykit.feature.wallpaper.WeatherGlassWallpaperService
import com.daykit.feature.weather.WeatherPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

internal fun isDayKitLiveWallpaperActive(context: Context): Boolean {
    return runCatching {
        val info = WallpaperManager.getInstance(context).wallpaperInfo
        info?.packageName == context.packageName &&
            info.serviceName == WeatherGlassWallpaperService::class.java.name
    }.getOrDefault(false)
}

internal fun markExpectingActivityResult(context: Context) {
    (context.applicationContext as? DayKitApplication)
        ?.container
        ?.sensitiveKeyManager
        ?.expectingActivityResult = true
}

internal suspend fun applyWallpaperSelection(
    context: Context,
    selectedPreset: WallpaperPreset?,
    hasWidgets: Boolean,
    onShowMessage: (String) -> Unit,
): Boolean {
    val staticPreset = selectedPreset?.takeIf { !it.isLive && !hasWidgets }
    if (staticPreset != null) {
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
        if (applied) {
            onShowMessage("${staticPreset.title} set as static wallpaper")
        } else {
            onShowMessage("Could not set static wallpaper on this device")
        }
        return applied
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
        return started
    }
}

internal suspend fun clearSystemLiveWallpaper(
    context: Context,
    onShowMessage: (String) -> Unit,
) {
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

/**
 * In-memory portrait thumbnail cache shared between the Curated Gallery and the
 * Full-Screen Studio's Backdrops switcher so navigating back and forth is instant.
 */
internal object WallpaperThumbCache {
    @Volatile
    private var signature: String = ""

    @Volatile
    private var thumbs: Map<WallpaperPreset, ImageBitmap> = emptyMap()

    fun getIfValid(sig: String): Map<WallpaperPreset, ImageBitmap>? {
        val current = thumbs
        return if (signature == sig && current.size == WallpaperPreset.entries.size) current else null
    }

    fun getPartial(sig: String): Map<WallpaperPreset, ImageBitmap> {
        return if (signature == sig) thumbs else emptyMap()
    }

    fun putAll(sig: String, next: Map<WallpaperPreset, ImageBitmap>) {
        signature = sig
        thumbs = next
    }
}

@Composable
internal fun rememberProgressiveWallpaperThumbs(
    blackHoleConfig: BlackHoleConfig,
    orbitalConfig: OrbitalHorizonConfig,
    shaderConfigs: Map<WallpaperPreset, ShaderWallpaperConfig>,
): Map<WallpaperPreset, ImageBitmap> {
    val context = LocalContext.current
    val signature = remember(blackHoleConfig.palette, orbitalConfig.countryId, shaderConfigs) {
        blackHoleConfig.palette.id + "|" + orbitalConfig.countryId + "|" +
            shaderConfigs.entries.joinToString(",") { "${it.key.id}:${it.value.paletteId}" }
    }

    var thumbs by remember(signature) {
        mutableStateOf(WallpaperThumbCache.getPartial(signature))
    }

    LaunchedEffect(signature) {
        val cached = WallpaperThumbCache.getIfValid(signature)
        if (cached != null) {
            thumbs = cached
            return@LaunchedEffect
        }
        val heroOrbital = orbitalConfig.copy(
            syncWithTime = false,
            manualMinutes = 510f, // Crisp golden-morning orbital light for swatch clarity
            altitude = 0.42f,
            horizon = 0.56f,
        )
        val accumulated = LinkedHashMap<WallpaperPreset, ImageBitmap>(WallpaperPreset.entries.size)
        val ordered = WallpaperPreset.entries
        ordered.forEachIndexed { index, preset ->
            val bmp = withContext(Dispatchers.Default) {
                val thumbShaderCfg = ShaderWallpaperRegistry.specFor(preset)?.let { spec ->
                    val activePalId = shaderConfigs[preset]?.paletteId ?: spec.palettes.first().id
                    spec.defaultConfig().copy(paletteId = activePalId)
                }
                LiquidGlassWallpaperRenderer.renderBitmap(
                    preset = preset,
                    width = 220,
                    height = 340,
                    timeSeconds = if (preset == WallpaperPreset.LIVE_VELVET) 0f else 1.8f,
                    blackHoleConfig = blackHoleConfig.copy(size = 1.15f, offsetY = 0f),
                    orbitalConfig = heroOrbital,
                    shaderConfig = thumbShaderCfg,
                    context = context,
                ).asImageBitmap()
            }
            accumulated[preset] = bmp
            // Emit Featured cards immediately, then stream remaining cards in pairs for smooth 60fps appearance
            if (index < 2 || index % 2 == 1 || index == ordered.lastIndex) {
                val snapshot = LinkedHashMap(accumulated)
                WallpaperThumbCache.putAll(signature, snapshot)
                thumbs = snapshot
            }
        }
    }

    return thumbs
}

/**
 * Curated Wallpaper Gallery under Canvas -> Wallpapers.
 * Showcases your active setup hero card alongside categorized portrait collections
 * (Featured Astrophysics, GPU Live Shaders, Minimal & Static, and My Photo).
 * Tapping any wallpaper or Customize opens the Full-Screen Immersive Studio.
 */
@Composable
fun WallpaperGallerySection(
    refreshTrigger: Int,
    onOpenStudio: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var hasWallpaperPhoto by remember(refreshTrigger) { mutableStateOf(WeatherPrefs.hasWallpaperPhoto(context)) }
    var photoVersion by remember(refreshTrigger) { mutableLongStateOf(WeatherPrefs.wallpaperPhotoVersion(context)) }
    var selectedPreset by remember(refreshTrigger) {
        mutableStateOf(WallpaperPreset.fromId(WeatherPrefs.wallpaperPresetId(context)))
    }
    var wallpaperDim by remember(refreshTrigger) { mutableFloatStateOf(WeatherPrefs.wallpaperDim(context)) }
    var slots by remember(refreshTrigger) { mutableStateOf(WallpaperLayoutPrefs.loadSlots(context)) }
    val blackHoleConfig = remember(refreshTrigger) { BlackHolePrefs.load(context) }
    val orbitalConfig = remember(refreshTrigger) { OrbitalHorizonPrefs.load(context) }
    val shaderConfigs = remember(refreshTrigger) { ShaderWallpaperPrefs.loadAll(context) }
    var isLiveActive by remember(refreshTrigger) { mutableStateOf(isDayKitLiveWallpaperActive(context)) }
    var isApplying by remember { mutableStateOf(false) }
    var isRemoving by remember { mutableStateOf(false) }

    val thumbs = rememberProgressiveWallpaperThumbs(
        blackHoleConfig = blackHoleConfig,
        orbitalConfig = orbitalConfig,
        shaderConfigs = shaderConfigs,
    )

    var photoThumbBitmap by remember { mutableStateOf<Bitmap?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            photoThumbBitmap = null
        }
    }
    LaunchedEffect(photoVersion, hasWallpaperPhoto) {
        photoThumbBitmap = if (hasWallpaperPhoto) {
            withContext(Dispatchers.IO) {
                val file = WeatherPrefs.wallpaperPhotoFile(context)
                if (file.exists()) {
                    val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                    runCatching { BitmapFactory.decodeFile(file.absolutePath, opts) }.getOrNull()
                } else {
                    null
                }
            }
        } else {
            null
        }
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
                    onOpenStudio()
                } else {
                    onShowMessage("Could not load selected photo")
                }
            }
        }
    }

    fun openPresetInStudio(preset: WallpaperPreset) {
        selectedPreset = preset
        WeatherPrefs.setWallpaperPreset(context, preset.id)
        onOpenStudio()
    }

    fun launchPhotoPicker() {
        markExpectingActivityResult(context)
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
    }

    val featuredPresets = remember { WallpaperPreset.entries.filter { it.isFeatured } }
    val shaderPresets = remember { WallpaperPreset.entries.filter { !it.isFeatured && it.hasShaderStudio } }
    val minimalPresets = remember { WallpaperPreset.entries.filter { !it.isFeatured && !it.hasShaderStudio } }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = Spacing.lg,
            end = Spacing.lg,
            top = Spacing.xs,
            bottom = Spacing.xxl,
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        // 1. Active Setup Hero Card
        item(key = "active-setup-hero") {
            ActiveWallpaperHeroCard(
                selectedPreset = selectedPreset,
                thumbs = thumbs,
                photoThumb = photoThumbBitmap,
                hasWallpaperPhoto = hasWallpaperPhoto,
                wallpaperDim = wallpaperDim,
                slots = slots,
                isLiveActive = isLiveActive,
                isApplying = isApplying,
                isRemoving = isRemoving,
                blackHoleConfig = blackHoleConfig,
                orbitalConfig = orbitalConfig,
                shaderConfigs = shaderConfigs,
                onCustomize = onOpenStudio,
                onApply = {
                    scope.launch {
                        isApplying = true
                        applyWallpaperSelection(
                            context = context,
                            selectedPreset = selectedPreset,
                            hasWidgets = slots.isNotEmpty(),
                            onShowMessage = onShowMessage,
                        )
                        isApplying = false
                        isLiveActive = isDayKitLiveWallpaperActive(context)
                    }
                },
                onRemove = {
                    scope.launch {
                        isRemoving = true
                        clearSystemLiveWallpaper(context, onShowMessage)
                        isRemoving = false
                        isLiveActive = isDayKitLiveWallpaperActive(context)
                    }
                },
            )
        }

        // 2. Featured live wallpapers
        item(key = "header-featured") {
            GallerySectionHeader(
                title = "Featured",
                subtitle = "Earth, space and animated portraits",
                count = featuredPresets.size,
            )
        }
        item(key = "grid-featured") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                items(featuredPresets.size, key = { featuredPresets[it].id }) { index ->
                    val preset = featuredPresets[index]
                    WallpaperPortraitCard(
                        preset = preset,
                        thumb = thumbs[preset],
                        isSelected = selectedPreset == preset,
                        shaderConfig = shaderConfigs[preset],
                        blackHoleConfig = blackHoleConfig,
                        orbitalConfig = orbitalConfig,
                        aspectRatio = 0.68f,
                        onClick = { openPresetInStudio(preset) },
                        modifier = Modifier.fillParentMaxWidth(0.43f),
                    )
                }
            }
        }

        // 3. GPU Live Shaders (8 AGSL shaders in 2-column portrait rows)
        item(key = "header-shaders") {
            GallerySectionHeader(
                title = "GPU Live Shaders",
                subtitle = "60fps AGSL shaders with Dark & Light palettes",
                count = shaderPresets.size,
            )
        }
        shaderPresets.chunked(2).forEachIndexed { rowIdx, pair ->
            item(key = "grid-shader-row-$rowIdx") {
                WallpaperPortraitPairRow(
                    presets = pair,
                    selectedPreset = selectedPreset,
                    thumbs = thumbs,
                    shaderConfigs = shaderConfigs,
                    blackHoleConfig = blackHoleConfig,
                    orbitalConfig = orbitalConfig,
                    aspectRatio = 0.78f,
                    onSelect = ::openPresetInStudio,
                )
            }
        }

        // 4. Minimal & Static Backdrops
        item(key = "header-minimal") {
            GallerySectionHeader(
                title = "Minimal & Static",
                subtitle = "Crafted for Liquid Glass widgets",
                count = minimalPresets.size,
            )
        }
        minimalPresets.chunked(2).forEachIndexed { rowIdx, pair ->
            item(key = "grid-minimal-row-$rowIdx") {
                WallpaperPortraitPairRow(
                    presets = pair,
                    selectedPreset = selectedPreset,
                    thumbs = thumbs,
                    shaderConfigs = shaderConfigs,
                    blackHoleConfig = blackHoleConfig,
                    orbitalConfig = orbitalConfig,
                    aspectRatio = 0.84f,
                    onSelect = ::openPresetInStudio,
                )
            }
        }

        // 5. Custom User Photo Card
        item(key = "header-photo") {
            GallerySectionHeader(
                title = "Your Photo",
                subtitle = "Pair any photo with dim control & live widgets",
            )
        }
        item(key = "card-my-photo") {
            MyPhotoGalleryCard(
                hasPhoto = hasWallpaperPhoto,
                isSelected = selectedPreset == null && hasWallpaperPhoto,
                photoThumb = photoThumbBitmap,
                wallpaperDim = wallpaperDim,
                onOpenOrPick = {
                    if (hasWallpaperPhoto) {
                        selectedPreset = null
                        WeatherPrefs.setWallpaperPreset(context, null)
                        onOpenStudio()
                    } else {
                        launchPhotoPicker()
                    }
                },
                onChangePhoto = ::launchPhotoPicker,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveWallpaperHeroCard(
    selectedPreset: WallpaperPreset?,
    thumbs: Map<WallpaperPreset, ImageBitmap>,
    photoThumb: Bitmap?,
    hasWallpaperPhoto: Boolean,
    wallpaperDim: Float,
    slots: List<WallpaperWidgetSlot>,
    isLiveActive: Boolean,
    isApplying: Boolean,
    isRemoving: Boolean,
    blackHoleConfig: BlackHoleConfig,
    orbitalConfig: OrbitalHorizonConfig,
    shaderConfigs: Map<WallpaperPreset, ShaderWallpaperConfig>,
    onCustomize: () -> Unit,
    onApply: () -> Unit,
    onRemove: () -> Unit,
) {
    val ext = MaterialTheme.extendedColors
    val activeTitle = selectedPreset?.title ?: if (hasWallpaperPhoto) "My Photo" else "Wallpaper Studio"
    val activeDetail = remember(selectedPreset, blackHoleConfig, orbitalConfig, shaderConfigs, hasWallpaperPhoto, wallpaperDim) {
        when {
            selectedPreset == WallpaperPreset.LIVE_ORBITAL_HORIZON -> {
                val target = OrbitalCountries.resolveTarget(orbitalConfig.countryId)
                val syncLabel = if (orbitalConfig.syncWithTime) "Live Sun" else "Custom Time"
                "${target.displayLabel} · $syncLabel"
            }
            selectedPreset == WallpaperPreset.LIVE_BLACK_HOLE -> "${blackHoleConfig.palette.label} · 60fps"
            selectedPreset?.hasShaderStudio == true -> {
                val spec = ShaderWallpaperRegistry.specFor(selectedPreset)
                val pal = spec?.resolvePalette(shaderConfigs[selectedPreset]?.paletteId ?: "")
                if (pal != null) "${pal.label} · GPU Shader" else selectedPreset.subtitle
            }
            selectedPreset != null -> selectedPreset.subtitle
            hasWallpaperPhoto -> if (wallpaperDim > 0.01f) "Custom photo · Dim ${(wallpaperDim * 100).roundToInt()}%" else "Custom photo"
            else -> "Pick a backdrop to start"
        }
    }

    val applyAsStaticDirect = selectedPreset != null && !selectedPreset.isLive && slots.isEmpty()

    AppCard(onClick = onCustomize) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Miniature live-layout phone frame
            MiniPhoneSetupPreview(
                preset = selectedPreset,
                thumb = selectedPreset?.let { thumbs[it] },
                photoThumb = photoThumb,
                wallpaperDim = wallpaperDim,
                slots = slots,
                modifier = Modifier
                    .width(78.dp)
                    .aspectRatio(9f / 19.5f),
            )

            Spacer(Modifier.width(Spacing.lg))

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (isLiveActive) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(ext.successContainer)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(ext.success),
                            )
                            Text(
                                text = "Active",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = ext.success,
                                maxLines = 1,
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(ext.inputField)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = "Current Setup",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textMuted,
                                maxLines = 1,
                            )
                        }
                    }

                    if (slots.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer)
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = if (slots.size == 1) "1 widget" else "${slots.size} widgets",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(Spacing.sm))

                Text(
                    text = activeTitle,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(Modifier.height(2.dp))

                Text(
                    text = activeDetail,
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Spacer(Modifier.height(Spacing.md))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) {
                    PrimaryButton(
                        text = "Customize",
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        onClick = onCustomize,
                    )

                    SecondaryButton(
                        text = when {
                            isApplying -> "…"
                            applyAsStaticDirect -> "Set"
                            else -> "Apply"
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.Wallpaper,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        },
                        enabled = !isApplying,
                        onClick = onApply,
                    )
                }

                if (isLiveActive) {
                    Spacer(Modifier.height(Spacing.xs))
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(enabled = !isRemoving, onClick = onRemove)
                            .padding(vertical = 4.dp, horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            tint = ext.textMuted,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = if (isRemoving) "Removing…" else "Remove live wallpaper",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textMuted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniPhoneSetupPreview(
    preset: WallpaperPreset?,
    thumb: ImageBitmap?,
    photoThumb: Bitmap?,
    wallpaperDim: Float,
    slots: List<WallpaperWidgetSlot>,
    modifier: Modifier = Modifier,
) {
    val frameShape = RoundedCornerShape(16.dp)
    BoxWithConstraints(
        modifier = modifier
            .clip(frameShape)
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF102238), Color(0xFF182C44), Color(0xFF0C141E)),
                ),
            )
            .border(1.2.dp, MaterialTheme.extendedColors.divider, frameShape),
    ) {
        val density = LocalDensity.current
        val frameW = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
        val frameH = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)

        if (preset != null && thumb != null) {
            Image(
                bitmap = thumb,
                contentDescription = preset.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (preset == null && photoThumb != null && !photoThumb.isRecycled) {
            Image(
                bitmap = photoThumb.asImageBitmap(),
                contentDescription = "My Photo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (wallpaperDim > 0.005f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = wallpaperDim)),
                )
            }
        }

        // Miniature translucent silhouettes representing each placed widget's real layout position
        slots.forEach { slot ->
            val cardWPx = (frameW * slot.widthFraction).coerceIn(frameW * 0.30f, frameW * 0.94f)
            val cardHPx = (cardWPx / slot.effectiveAspectRatio).coerceIn(frameH * 0.10f, frameH * 0.62f)
            val leftPx = (frameW * slot.centerX - cardWPx * 0.5f)
                .coerceIn(frameW * 0.04f, (frameW - cardWPx - frameW * 0.04f).coerceAtLeast(frameW * 0.04f))
            val topPx = (frameH * slot.centerY - cardHPx * 0.5f)
                .coerceIn(frameH * 0.05f, (frameH - cardHPx - frameH * 0.05f).coerceAtLeast(frameH * 0.05f))
            val cardWDp = with(density) { cardWPx.toDp() }
            val cardHDp = with(density) { cardHPx.toDp() }
            val isGlass = slot.type.style == DailyWidgetStyle.LIQUID_GLASS
            val slotShape = RoundedCornerShape(6.dp)
            Box(
                modifier = Modifier
                    .offset { IntOffset(leftPx.roundToInt(), topPx.roundToInt()) }
                    .size(width = cardWDp, height = cardHDp)
                    .clip(slotShape)
                    .background(
                        if (isGlass) Color.White.copy(alpha = 0.24f) else Color(0xCC181B22),
                    )
                    .border(0.75.dp, Color.White.copy(alpha = 0.45f), slotShape),
            )
        }
    }
}

@Composable
private fun GallerySectionHeader(
    title: String,
    subtitle: String,
    count: Int? = null,
) {
    val ext = MaterialTheme.extendedColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = ext.textMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (count != null) {
            Spacer(Modifier.width(Spacing.sm))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(ext.inputField)
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            ) {
                Text(
                    text = "$count",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textMuted,
                )
            }
        }
    }
}

@Composable
private fun WallpaperPortraitPairRow(
    presets: List<WallpaperPreset>,
    selectedPreset: WallpaperPreset?,
    thumbs: Map<WallpaperPreset, ImageBitmap>,
    shaderConfigs: Map<WallpaperPreset, ShaderWallpaperConfig>,
    blackHoleConfig: BlackHoleConfig,
    orbitalConfig: OrbitalHorizonConfig,
    aspectRatio: Float,
    onSelect: (WallpaperPreset) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        presets.forEach { preset ->
            WallpaperPortraitCard(
                preset = preset,
                thumb = thumbs[preset],
                isSelected = selectedPreset == preset,
                shaderConfig = shaderConfigs[preset],
                blackHoleConfig = blackHoleConfig,
                orbitalConfig = orbitalConfig,
                aspectRatio = aspectRatio,
                onClick = { onSelect(preset) },
                modifier = Modifier.weight(1f),
            )
        }
        if (presets.size == 1) {
            Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun WallpaperPortraitCard(
    preset: WallpaperPreset,
    thumb: ImageBitmap?,
    isSelected: Boolean,
    shaderConfig: ShaderWallpaperConfig?,
    blackHoleConfig: BlackHoleConfig,
    orbitalConfig: OrbitalHorizonConfig,
    aspectRatio: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val presetIsDark = preset.effectiveIsDark(shaderConfig)
    val cardShape = RoundedCornerShape(20.dp)
    val borderColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        preset.isFeatured -> Color(0xFFFFCA68).copy(alpha = 0.56f)
        else -> MaterialTheme.extendedColors.divider
    }

    val caption = remember(preset, shaderConfig, blackHoleConfig, orbitalConfig) {
        when {
            preset == WallpaperPreset.LIVE_ORBITAL_HORIZON -> {
                val target = OrbitalCountries.resolveTarget(orbitalConfig.countryId)
                "${target.displayLabel} · Live Earth"
            }
            preset == WallpaperPreset.LIVE_BLACK_HOLE -> blackHoleConfig.palette.label
            preset.hasShaderStudio -> {
                val spec = ShaderWallpaperRegistry.specFor(preset)
                val pal = spec?.resolvePalette(shaderConfig?.paletteId ?: "")
                if (preset == WallpaperPreset.LIVE_RAIN_GLASS) {
                    "${pal?.label ?: "Weather"} · Weather Sync"
                } else {
                    pal?.label ?: preset.subtitle
                }
            }
            else -> preset.subtitle
        }
    }

    Box(
        modifier = modifier
            .pressScale(pressedScale = 0.97f)
            .aspectRatio(aspectRatio)
            .clip(cardShape)
            .background(if (presetIsDark) Color(0xFF0A1124) else Color(0xFF458CE0))
            .border(if (isSelected) 2.2.dp else 1.dp, borderColor, cardShape)
            .clickable(onClick = onClick),
    ) {
        if (thumb != null) {
            Image(
                bitmap = thumb,
                contentDescription = preset.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }

        // Bottom legibility scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.14f),
                        0.45f to Color.Transparent,
                        0.72f to Color.Black.copy(alpha = 0.25f),
                        1.0f to Color.Black.copy(alpha = 0.78f),
                    ),
                ),
        )

        // Top badges row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (preset.isFeatured) Color(0xCC1E1608) else Color.Black.copy(alpha = 0.46f),
                    )
                    .then(
                        if (preset.isFeatured) {
                            Modifier.border(0.75.dp, Color(0xAAFFCA68), CircleShape)
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 7.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                if (preset.isFeatured) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = Color(0xFFFFD166),
                        modifier = Modifier.size(10.dp),
                    )
                } else if (preset.isLive) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = Color(0xFF7CE8FF),
                        modifier = Modifier.size(10.dp),
                    )
                }
                Text(
                    text = when {
                        preset.isFeatured -> "Featured"
                        preset.isLive -> "Live"
                        else -> "Static"
                    },
                    color = if (preset.isFeatured) Color(0xFFFFE4A3) else Color.White,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }

            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.46f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (presetIsDark) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                    contentDescription = if (presetIsDark) "Dark palette" else "Light palette",
                    tint = if (presetIsDark) Color(0xFFC8D8FF) else Color(0xFFFFE59E),
                    modifier = Modifier.size(12.dp),
                )
            }
        }

        // Bottom title + active palette / subtitle + selected mark
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = preset.title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = caption,
                    color = Color.White.copy(alpha = 0.76f),
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isSelected) {
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Selected",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun MyPhotoGalleryCard(
    hasPhoto: Boolean,
    isSelected: Boolean,
    photoThumb: Bitmap?,
    wallpaperDim: Float,
    onOpenOrPick: () -> Unit,
    onChangePhoto: () -> Unit,
) {
    val ext = MaterialTheme.extendedColors
    AppCard(onClick = onOpenOrPick) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (hasPhoto && photoThumb != null && !photoThumb.isRecycled) {
                val thumbShape = RoundedCornerShape(14.dp)
                Box(
                    modifier = Modifier
                        .width(56.dp)
                        .height(82.dp)
                        .clip(thumbShape)
                        .border(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else ext.divider,
                            shape = thumbShape,
                        ),
                ) {
                    Image(
                        bitmap = photoThumb.asImageBitmap(),
                        contentDescription = "My Photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                    if (wallpaperDim > 0.005f) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = wallpaperDim)),
                        )
                    }
                    if (isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Selected",
                            tint = Color.White,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(4.dp)
                                .size(15.dp),
                        )
                    }
                }
            } else {
                AccentIconTile(
                    icon = Icons.Rounded.PhotoLibrary,
                    accent = ext.accents.teal,
                    size = 46.dp,
                    iconSize = 23.dp,
                )
            }

            Spacer(Modifier.width(Spacing.md))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (hasPhoto) "My Photo" else "Pick a Photo",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (hasPhoto) {
                        "Tap to edit dim & live widgets on your photo"
                    } else {
                        "Import any image from your gallery as a backdrop"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = ext.textMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.width(Spacing.sm))

            if (hasPhoto) {
                SecondaryButton(
                    text = "Change",
                    onClick = onChangePhoto,
                )
            } else {
                PrimaryButton(
                    text = "Choose",
                    onClick = onOpenOrPick,
                )
            }
        }
    }
}
