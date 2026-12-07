package com.daykit.feature.canvas.ui

import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import com.daykit.DayKitApplication
import com.daykit.core.designsystem.LocalReduceMotion
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.background.frostedBackdrop
import com.daykit.core.designsystem.components.AppBottomSheet
import com.daykit.core.designsystem.components.AppSearchBar
import com.daykit.core.designsystem.components.FilterChipButton
import com.daykit.core.designsystem.components.PrimaryButton
import com.daykit.core.designsystem.extendedColors
import com.daykit.feature.weather.CitySearchResult
import com.daykit.feature.weather.WeatherApiClient
import com.daykit.feature.weather.WeatherCloudPuffCache
import com.daykit.feature.weather.WeatherGlassRenderer
import com.daykit.feature.weather.WeatherIcons
import com.daykit.feature.weather.WeatherLocationHelper
import com.daykit.feature.weather.WeatherPhysicsEngine
import com.daykit.feature.weather.WeatherPrefs
import com.daykit.feature.weather.WeatherSnapshot
import com.daykit.feature.weather.WeatherSyncWorker
import com.daykit.feature.weather.WeatherVisualKind
import com.daykit.feature.widget.SolarArcWidgetProvider
import com.daykit.feature.widget.WeatherGlassWidgetProvider
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private fun previewConditionLabel(kind: WeatherVisualKind): String = when (kind) {
    WeatherVisualKind.CLEAR -> "Clear"
    WeatherVisualKind.PARTLY_CLOUDY -> "Partly Cloudy"
    WeatherVisualKind.CLOUDY -> "Cloudy"
    WeatherVisualKind.FOG -> "Foggy"
    WeatherVisualKind.DRIZZLE -> "Drizzle"
    WeatherVisualKind.RAIN -> "Rain"
    WeatherVisualKind.HEAVY_RAIN -> "Heavy Rain"
    WeatherVisualKind.SNOW -> "Snow"
    WeatherVisualKind.THUNDERSTORM -> "Thunderstorm"
}

private fun piecewiseLerp(t: Float, a: Float, b: Float, c: Float, d: Float): Float = when {
    t <= 0.333f -> lerpFloat(a, b, t / 0.333f)
    t <= 0.666f -> lerpFloat(b, c, (t - 0.333f) / 0.333f)
    else -> lerpFloat(c, d, (t - 0.666f) / 0.334f)
}

private fun lerpFloat(a: Float, b: Float, t: Float): Float = a + (b - a) * t.coerceIn(0f, 1f)

private fun markExpectingExternalActivity(context: Context) {
    (context.applicationContext as? DayKitApplication)
        ?.container
        ?.sensitiveKeyManager
        ?.expectingActivityResult = true
}

/**
 * Interactive Daily Weather Glass Studio (opened in an [AppBottomSheet] from Canvas -> Daily).
 * Uses the shared [WeatherPhysicsEngine] and [WeatherGlassRenderer] for 1:1 parity with
 * the Home Screen widget and Live Wallpaper.
 */
@Composable
fun DailyWeatherWidgetShowcase(
    pinnedCount: Int,
    onPin: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val reduceMotion = LocalReduceMotion.current

    var snapshot by remember { mutableStateOf(WeatherPrefs.loadSnapshot(context)) }
    var useFahrenheit by remember { mutableStateOf(WeatherPrefs.useFahrenheit(context)) }

    var windStrength by remember { mutableFloatStateOf(snapshot.windStrength) }
    var intensity by remember { mutableFloatStateOf(snapshot.intensity) }
    var previewKindOverride by remember { mutableStateOf<WeatherVisualKind?>(null) }
    var isPreviewOverride by remember { mutableStateOf(false) }

    var isSyncing by remember { mutableStateOf(false) }
    var showCitySearch by remember { mutableStateOf(false) }

    var cloudPuffs by remember { mutableStateOf<List<Bitmap>?>(WeatherCloudPuffCache.getOrNull()) }
    LaunchedEffect(Unit) {
        if (cloudPuffs == null) {
            cloudPuffs = WeatherCloudPuffCache.warmUp()
        }
    }

    val physics = remember { WeatherPhysicsEngine(maxRaindrops = 170, maxSplashes = 240, maxRipples = 32) }
    val renderer = remember { WeatherGlassRenderer() }
    var frameTick by remember { mutableLongStateOf(0L) }

    val activeKind = when {
        previewKindOverride != null -> previewKindOverride!!
        isPreviewOverride -> WeatherApiClient.intensityToVisualKind(intensity)
        else -> snapshot.visualKind
    }
    val latestActiveKind by androidx.compose.runtime.rememberUpdatedState(activeKind)

    fun applyLiveSnapshot(live: WeatherSnapshot) {
        snapshot = live
        intensity = live.intensity
        windStrength = live.windStrength
        previewKindOverride = null
        isPreviewOverride = false
        WeatherPrefs.saveSnapshot(context, live)
        WeatherSyncWorker.schedulePeriodicSync(context)
        WeatherGlassWidgetProvider.refreshAll(context)
        SolarArcWidgetProvider.refreshAll(context)
    }

    fun syncCurrentCityWeather() {
        scope.launch {
            isSyncing = true
            val live = WeatherApiClient.fetchLiveWeather(
                city = snapshot.city,
                latitude = snapshot.latitude,
                longitude = snapshot.longitude,
            )
            isSyncing = false
            if (live != null) {
                applyLiveSnapshot(live)
            } else {
                onShowMessage("Could not fetch live weather. Check your internet connection.")
            }
        }
    }

    fun detectLocationAndSync() {
        scope.launch {
            isSyncing = true
            val detected = WeatherLocationHelper.detectCurrentCity(context)
            if (detected == null) {
                isSyncing = false
                onShowMessage("Could not detect your location. Try searching your city instead.")
                return@launch
            }
            val live = WeatherApiClient.fetchLiveWeather(
                city = detected.name,
                latitude = detected.latitude,
                longitude = detected.longitude,
            )
            isSyncing = false
            if (live != null) {
                applyLiveSnapshot(live)
                onShowMessage("Synced live weather for ${live.city}")
            } else {
                onShowMessage("Detected ${detected.name}, but weather fetch failed.")
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            detectLocationAndSync()
        } else {
            onShowMessage("Location permission denied. You can still search your city manually.")
        }
    }

    // Auto-sync on first open if never synced yet (or stale > 30 min)
    LaunchedEffect(Unit) {
        WeatherSyncWorker.schedulePeriodicSync(context)
        val stale = System.currentTimeMillis() - snapshot.updatedAtMillis > 30 * 60_000L
        if (!snapshot.isLiveSynced || stale) {
            if (WeatherLocationHelper.hasCoarseLocationPermission(context) && !snapshot.isLiveSynced) {
                detectLocationAndSync()
            } else {
                syncCurrentCityWeather()
            }
        }
    }

    // Dedicated 60fps simulation loop (skipped when Reduce Motion is enabled)
    LaunchedEffect(physics, reduceMotion) {
        if (reduceMotion) return@LaunchedEffect
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                    physics.step(dt, intensity = intensity, windStrength = windStrength, kind = latestActiveKind)
                }
                lastNanos = now
                frameTick = now
            }
        }
    }

    val displayTemp: Int
    val displayHigh: Int
    val displayLow: Int
    val displayCondition: String
    if (!isPreviewOverride && snapshot.isLiveSynced) {
        displayTemp = snapshot.displayTemp(useFahrenheit)
        displayHigh = snapshot.displayHigh(useFahrenheit)
        displayLow = snapshot.displayLow(useFahrenheit)
        displayCondition = snapshot.conditionLabel
    } else {
        val previewTempF = if (activeKind == WeatherVisualKind.SNOW) {
            28f
        } else {
            piecewiseLerp(intensity, 72f, 59f, 53f, 49f)
        }
        val previewHighF = if (activeKind == WeatherVisualKind.SNOW) 33f else piecewiseLerp(intensity, 72f, 70f, 66f, 58f)
        val previewLowF = if (activeKind == WeatherVisualKind.SNOW) 22f else piecewiseLerp(intensity, 55f, 54f, 52f, 48f)
        displayTemp = if (useFahrenheit) previewTempF.roundToInt() else ((previewTempF - 32f) * 5f / 9f).roundToInt()
        displayHigh = if (useFahrenheit) previewHighF.roundToInt() else ((previewHighF - 32f) * 5f / 9f).roundToInt()
        displayLow = if (useFahrenheit) previewLowF.roundToInt() else ((previewLowF - 32f) * 5f / 9f).roundToInt()
        displayCondition = previewConditionLabel(activeKind)
    }
    val unitSymbol = if (useFahrenheit) "°F" else "°C"
    val isNight = remember(snapshot) { snapshot.isNight() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 1. Live City & Sync Controls Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.extendedColors.inputField)
                    .clickable { showCitySearch = true }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    Icons.Rounded.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = snapshot.city,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    text = if (isPreviewOverride) "· Preview" else if (snapshot.isLiveSynced) "· Live" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isPreviewOverride) {
                        MaterialTheme.extendedColors.accents.orange
                    } else {
                        MaterialTheme.extendedColors.accents.green
                    },
                )
                Spacer(Modifier.weight(1f))
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = "Search city",
                    tint = MaterialTheme.extendedColors.textMuted,
                    modifier = Modifier.size(16.dp),
                )
            }

            Spacer(Modifier.width(6.dp))

            IconButton(
                onClick = {
                    if (WeatherLocationHelper.hasCoarseLocationPermission(context)) {
                        detectLocationAndSync()
                    } else {
                        markExpectingExternalActivity(context)
                        locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    }
                },
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    Icons.Rounded.MyLocation,
                    contentDescription = "Use current location",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.extendedColors.inputField)
                    .clickable {
                        val next = !useFahrenheit
                        useFahrenheit = next
                        WeatherPrefs.setUseFahrenheit(context, next)
                        WeatherGlassWidgetProvider.refreshAll(context)
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = unitSymbol,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            IconButton(
                onClick = {
                    previewKindOverride = null
                    isPreviewOverride = false
                    syncCurrentCityWeather()
                },
                enabled = !isSyncing,
                modifier = Modifier.size(40.dp),
            ) {
                if (isSyncing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                } else {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = "Sync live weather",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // 2. Centered Transparent Frosted-Glass Weather Cube
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(268.dp),
            contentAlignment = Alignment.Center,
        ) {
            val density = LocalDensity.current
            val cardSize = min(maxWidth * 0.78f, 252.dp).coerceAtLeast(196.dp)
            val cornerRadius = cardSize * 0.22f
            val cornerRadiusPx = with(density) { cornerRadius.toPx() }
            val cardShape = RoundedCornerShape(cornerRadius)

            Box(
                modifier = Modifier
                    .size(cardSize)
                    .shadow(
                        elevation = 20.dp,
                        shape = cardShape,
                        clip = false,
                        ambientColor = Color.Black.copy(alpha = 0.35f),
                        spotColor = Color.Black.copy(alpha = 0.45f),
                    )
                    .frostedBackdrop(cardShape, Color(0xFF141B24).copy(alpha = 0.22f))
                    .clip(cardShape),
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    @Suppress("UNUSED_VARIABLE")
                    val tick = frameTick
                    val s = size.minDimension
                    physics.updateBounds(s, s, cornerRadiusPx)
                    drawIntoCanvas { c ->
                        if (reduceMotion) {
                            renderer.drawStaticCube(
                                canvas = c.nativeCanvas,
                                rect = RectF(0f, 0f, s, s),
                                snapshot = snapshot.copy(
                                    intensity = intensity,
                                    windStrength = windStrength,
                                    conditionLabel = displayCondition,
                                ),
                                useFahrenheit = useFahrenheit,
                                transparentOverWallpaper = true,
                                puffs = cloudPuffs,
                            )
                        } else {
                            renderer.drawLiveBackdropAndAtmosphere(
                                canvas = c.nativeCanvas,
                                s = s,
                                cornerRadius = cornerRadiusPx,
                                intensity = intensity,
                                kind = activeKind,
                                isNight = isNight,
                                engine = physics,
                                puffs = cloudPuffs,
                                transparentOverWallpaper = true,
                            )
                        }
                    }
                }

                if (!reduceMotion) {
                    WeatherCubeContent(
                        city = snapshot.city,
                        tempText = "$displayTemp$unitSymbol",
                        conditionLabel = displayCondition,
                        highLowText = "H:${displayHigh}°  L:${displayLow}°",
                        kind = activeKind,
                        windStrength = windStrength,
                        isNight = isNight,
                        elapsedProvider = { physics.elapsed },
                        frameTickProvider = { frameTick },
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = cardSize * 0.105f, vertical = cardSize * 0.095f),
                    )
                }
            }
        }

        Spacer(Modifier.height(Spacing.sm))

        // Quick weather condition preview chips (including Live reset, Fog, Snow, Storm)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isPreviewOverride) {
                FilterChipButton(
                    text = "Live",
                    selected = false,
                    onClick = {
                        previewKindOverride = null
                        isPreviewOverride = false
                        intensity = snapshot.intensity
                        windStrength = snapshot.windStrength
                    },
                )
            }
            val presets = listOf(
                "Clear" to (WeatherVisualKind.CLEAR to 0.0f),
                "Cloudy" to (WeatherVisualKind.CLOUDY to 0.22f),
                "Fog" to (WeatherVisualKind.FOG to 0.24f),
                "Rain" to (WeatherVisualKind.RAIN to 0.70f),
                "Snow" to (WeatherVisualKind.SNOW to 0.62f),
                "Storm" to (WeatherVisualKind.THUNDERSTORM to 1.0f),
            )
            presets.forEach { (label, pair) ->
                val (kind, presetIntensity) = pair
                FilterChipButton(
                    text = label,
                    selected = isPreviewOverride && activeKind == kind,
                    onClick = {
                        previewKindOverride = kind
                        intensity = presetIntensity
                        isPreviewOverride = true
                    },
                )
            }
        }

        Spacer(Modifier.height(Spacing.sm))

        // 3. Wind & Intensity sliders
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CanvasControlSlider(
                label = "Wind",
                value = windStrength,
                onValueChange = {
                    windStrength = it
                    isPreviewOverride = true
                },
                valueLabel = "${(windStrength * 100).roundToInt()}%",
                modifier = Modifier.weight(1f),
            )
            CanvasControlSlider(
                label = "Intensity",
                value = intensity,
                onValueChange = {
                    intensity = it
                    previewKindOverride = null
                    isPreviewOverride = true
                },
                valueLabel = displayCondition,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(Spacing.md))

        // 4. Add to Home Screen bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = Spacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (pinnedCount > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.extendedColors.accents.green,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = if (pinnedCount == 1) "Added to Home" else "$pinnedCount on Home",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.extendedColors.accents.green,
                    )
                }
            } else {
                Text(
                    text = "Transparent 2 × 2 widget",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.extendedColors.textMuted,
                )
            }

            PrimaryButton(
                text = if (pinnedCount > 0) "Add another" else "Add to Home",
                leadingIcon = {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                onClick = onPin,
            )
        }
    }

    if (showCitySearch) {
        CitySearchSheet(
            initialQuery = snapshot.city,
            onDismiss = { showCitySearch = false },
            onSelectCity = { city ->
                showCitySearch = false
                scope.launch {
                    isSyncing = true
                    val live = WeatherApiClient.fetchLiveWeather(
                        city = city.name,
                        latitude = city.latitude,
                        longitude = city.longitude,
                    )
                    isSyncing = false
                    if (live != null) {
                        applyLiveSnapshot(live)
                        onShowMessage("Synced live weather for ${live.city}")
                    } else {
                        onShowMessage("Could not fetch weather for ${city.name}")
                    }
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CitySearchSheet(
    initialQuery: String,
    onDismiss: () -> Unit,
    onSelectCity: (CitySearchResult) -> Unit,
) {
    var query by remember { mutableStateOf(initialQuery) }
    var hasUserEdited by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<CitySearchResult>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }

    LaunchedEffect(query, hasUserEdited) {
        if (!hasUserEdited || query.trim().length < 2) {
            results = emptyList()
            searching = false
            return@LaunchedEffect
        }
        delay(280)
        searching = true
        results = WeatherApiClient.searchCities(query)
        searching = false
    }

    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                text = "Choose city",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            AppSearchBar(
                query = query,
                onQueryChange = {
                    hasUserEdited = true
                    query = it
                },
                placeholder = "Search city (e.g. Bengaluru, London)",
            )
            if (searching) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = Spacing.lg),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                }
            } else if (hasUserEdited && results.isEmpty() && query.trim().length >= 2) {
                Text(
                    text = "No matching cities found",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.extendedColors.textMuted,
                    modifier = Modifier.padding(vertical = Spacing.md),
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    results.forEach { item ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(MaterialTheme.extendedColors.card)
                                .clickable { onSelectCity(item) }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (item.subtitle.isNotBlank()) {
                                Text(
                                    text = item.subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.extendedColors.textMuted,
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(Spacing.md))
        }
    }
}

@Composable
private fun WeatherCubeContent(
    city: String,
    tempText: String,
    conditionLabel: String,
    highLowText: String,
    kind: WeatherVisualKind,
    windStrength: Float,
    isNight: Boolean,
    elapsedProvider: () -> Float,
    frameTickProvider: () -> Long,
    modifier: Modifier = Modifier,
) {
    val textShadow = remember {
        Shadow(
            color = Color.Black.copy(alpha = 0.38f),
            offset = Offset(0f, 3f),
            blurRadius = 10f,
        )
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.Start,
    ) {
        Text(
            text = city,
            style = TextStyle(
                color = Color.White.copy(alpha = 0.95f),
                fontSize = 18.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.2).sp,
                shadow = textShadow,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(Modifier.height(2.dp))

        Text(
            text = tempText,
            style = TextStyle(
                color = Color.White,
                fontSize = 50.sp,
                lineHeight = 54.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-1.6).sp,
                fontFeatureSettings = "tnum",
                shadow = textShadow,
            ),
            maxLines = 1,
        )

        Spacer(Modifier.weight(1f))

        Canvas(modifier = Modifier.size(34.dp)) {
            @Suppress("UNUSED_VARIABLE")
            val tick = frameTickProvider()
            drawIntoCanvas { c ->
                WeatherIcons.drawConditionIcon(
                    canvas = c.nativeCanvas,
                    cx = size.width * 0.48f,
                    cy = size.height * 0.50f,
                    size = size.minDimension,
                    kind = kind,
                    isNight = isNight,
                    windStrength = windStrength,
                    elapsedSec = elapsedProvider(),
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        AnimatedContent(
            targetState = conditionLabel,
            transitionSpec = {
                (fadeIn(tween(220)) + slideInVertically(tween(220)) { it / 4 }) togetherWith
                    (fadeOut(tween(160)) + slideOutVertically(tween(160)) { -it / 4 })
            },
            label = "WeatherConditionLabel",
        ) { label ->
            Text(
                text = label,
                style = TextStyle(
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                    shadow = textShadow,
                ),
                maxLines = 1,
            )
        }

        Spacer(Modifier.height(4.dp))

        Text(
            text = highLowText,
            style = TextStyle(
                color = Color.White.copy(alpha = 0.92f),
                fontSize = 16.sp,
                fontWeight = FontWeight.Normal,
                fontFeatureSettings = "tnum",
                shadow = textShadow,
            ),
            maxLines = 1,
        )
    }
}

/**
 * Shared dark translucent horizontal slider used across Weather Studio and Wallpaper Studio.
 */
@Composable
internal fun CanvasControlSlider(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueLabel: String,
    modifier: Modifier = Modifier,
) {
    val latestOnValueChange by androidx.compose.runtime.rememberUpdatedState(onValueChange)
    val shape = RoundedCornerShape(16.dp)
    BoxWithConstraints(
        modifier = modifier
            .height(48.dp)
            .clip(shape)
            .background(Color(0xFF0D1014).copy(alpha = 0.78f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), shape)
            .semantics {
                contentDescription = label
                stateDescription = valueLabel
            }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val fraction = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    latestOnValueChange(fraction)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    val fraction = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    latestOnValueChange(fraction)
                }
            },
    ) {
        val clamped = value.coerceIn(0f, 1f)

        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(clamped.coerceAtLeast(0.001f))
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color.White.copy(alpha = 0.14f),
                        0.85f to Color.White.copy(alpha = 0.24f),
                        1.0f to Color.White.copy(alpha = 0.34f),
                    ),
                ),
        )

        if (clamped > 0.02f && clamped < 0.99f) {
            Box(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = maxWidth * clamped - 2.dp)
                    .width(2.5.dp)
                    .height(20.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.78f)),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = 0.08f),
                        1.0f to Color.Transparent,
                    ),
                ),
        )

        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = label,
                style = TextStyle(
                    color = Color.White.copy(alpha = 0.94f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.1).sp,
                ),
                maxLines = 1,
            )
            Text(
                text = valueLabel,
                style = TextStyle(
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
            )
        }
    }
}
