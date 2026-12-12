package com.daykit.feature.canvas.ui

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.RectF
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.daykit.core.designsystem.LocalReduceMotion
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.components.AppBottomSheet
import com.daykit.core.designsystem.components.AppCard
import com.daykit.core.designsystem.components.PrimaryButton
import com.daykit.core.designsystem.extendedColors
import com.daykit.core.designsystem.isAppInDarkTheme
import com.daykit.feature.dailywidgets.AgendaState
import com.daykit.feature.dailywidgets.BatteryState
import com.daykit.feature.dailywidgets.DailyWidgetDataProvider
import com.daykit.feature.dailywidgets.DailyWidgetRenderer
import com.daykit.feature.dailywidgets.DailyWidgetStyle
import com.daykit.feature.dailywidgets.DailyWidgetType
import com.daykit.feature.dailywidgets.DeviceStepCounter
import com.daykit.feature.dailywidgets.SolarArcState
import com.daykit.feature.dailywidgets.StepsChartState
import com.daykit.feature.weather.WeatherCloudPuffCache
import com.daykit.feature.weather.WeatherGlassRenderer
import com.daykit.feature.weather.WeatherPrefs
import com.daykit.feature.weather.WeatherSnapshot
import com.daykit.feature.widget.BaseDailyCanvasWidgetProvider
import com.daykit.feature.widget.StepsChartWidgetProvider
import kotlinx.coroutines.delay

internal enum class DailyWidgetFilter(val label: String) {
    ALL("All"),
    LIQUID_GLASS("Liquid Glass"),
    SOLID("Solid"),
}

internal class DailyWidgetsGalleryState(
    val allWidgets: List<DailyWidgetType>,
    val filteredWidgets: List<DailyWidgetType>,
    val pinnedCounts: Map<DailyWidgetType, Int>,
    val totalPinnedTypes: Int,
    val glassCount: Int,
    val solidCount: Int,
    val weatherSnap: WeatherSnapshot,
    val useFahrenheit: Boolean,
    val cloudPuffs: List<Bitmap>?,
    val weatherRenderer: WeatherGlassRenderer,
    val minuteNowMillis: Long,
    val solarState: SolarArcState,
    val stepsState: StepsChartState,
    val batteryState: BatteryState,
    val agendaState: AgendaState,
    val solarWidePreview: Boolean,
    val showWeatherStudioSheet: Boolean,
    val onSolarWideChange: (Boolean) -> Unit,
    val onOpenWeatherStudio: () -> Unit,
    val onDismissWeatherStudio: () -> Unit,
    val onStepsTap: (nx: Float, ny: Float) -> Unit,
)

/**
 * Holds live data, sensor listeners, pinned widget counts, and preview state for the
 * Daily Widgets section inside Canvas -> Widgets.
 */
@Composable
internal fun rememberDailyWidgetsGalleryState(
    refreshTrigger: Int,
    filter: DailyWidgetFilter,
    onShowMessage: (String) -> Unit,
): DailyWidgetsGalleryState {
    val context = LocalContext.current
    val currentShowMessage by rememberUpdatedState(onShowMessage)
    var showWeatherStudioSheet by rememberSaveable { mutableStateOf(false) }
    var weatherRefreshTick by remember { mutableIntStateOf(0) }
    var solarWidePreview by rememberSaveable { mutableStateOf(false) }
    var hasStepPermission by remember { mutableStateOf(DeviceStepCounter.hasPermission(context)) }
    val hasStepSensor = remember { DeviceStepCounter.isSensorAvailable(context) }
    var stepTick by remember { mutableIntStateOf(0) }
    var sessionRunning by remember { mutableStateOf(DeviceStepCounter.isRunning(context)) }

    var cloudPuffs by remember { mutableStateOf<List<Bitmap>?>(WeatherCloudPuffCache.getOrNull()) }
    LaunchedEffect(Unit) {
        if (cloudPuffs == null) {
            cloudPuffs = WeatherCloudPuffCache.warmUp()
        }
    }

    val startOrStopRun: () -> Unit = {
        if (DeviceStepCounter.isRunning(context)) {
            StepsChartWidgetProvider.cancelSessionTick(context)
            DeviceStepCounter.stopSession(context) { saved ->
                sessionRunning = false
                stepTick++
                StepsChartWidgetProvider.refreshAll(context)
                if (saved != null) {
                    currentShowMessage("Saved run: ${saved.steps} steps")
                } else {
                    currentShowMessage("Run discarded (0 steps)")
                }
            }
        } else {
            DeviceStepCounter.startSession(context) {
                sessionRunning = true
                StepsChartWidgetProvider.scheduleSessionTick(context)
                stepTick++
                StepsChartWidgetProvider.refreshAll(context)
                currentShowMessage("Run started from 0 steps")
            }
        }
    }

    val stepPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasStepPermission = granted || DeviceStepCounter.hasPermission(context)
        if (hasStepPermission) {
            startOrStopRun()
        } else {
            currentShowMessage("Physical activity permission is needed to count steps")
        }
    }

    // Only listen to the hardware step sensor while a walk/run session is actively running
    DisposableEffect(sessionRunning, hasStepPermission, hasStepSensor) {
        if (sessionRunning && hasStepPermission && hasStepSensor) {
            val unregister = DeviceStepCounter.registerLiveListener(context) {
                stepTick++
                StepsChartWidgetProvider.refreshAll(context)
            }
            onDispose { unregister() }
        } else {
            onDispose {}
        }
    }

    // Align gallery refresh to minute boundaries instead of recomposing every second
    var minuteNowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            val now = System.currentTimeMillis()
            minuteNowMillis = now
            val waitMs = (60_000L - (now % 60_000L) + 120L).coerceIn(500L, 60_500L)
            delay(waitMs)
        }
    }

    val allWidgets = remember { DailyWidgetType.entries }
    val glassCount = remember(allWidgets) { allWidgets.count { it.style == DailyWidgetStyle.LIQUID_GLASS } }
    val solidCount = remember(allWidgets) { allWidgets.count { it.style == DailyWidgetStyle.SOLID } }
    val filteredWidgets = remember(filter, allWidgets) {
        when (filter) {
            DailyWidgetFilter.ALL -> allWidgets
            DailyWidgetFilter.LIQUID_GLASS -> allWidgets.filter { it.style == DailyWidgetStyle.LIQUID_GLASS }
            DailyWidgetFilter.SOLID -> allWidgets.filter { it.style == DailyWidgetStyle.SOLID }
        }
    }

    val pinnedCounts = remember(refreshTrigger, allWidgets) {
        val mgr = AppWidgetManager.getInstance(context)
        allWidgets.associateWith { type ->
            val cls = BaseDailyCanvasWidgetProvider.providerClassFor(type)
            runCatching { mgr.getAppWidgetIds(ComponentName(context, cls)).size }.getOrDefault(0)
        }
    }
    val totalPinnedTypes = remember(pinnedCounts) { pinnedCounts.values.count { it > 0 } }

    val weatherSnap = remember(refreshTrigger, weatherRefreshTick) { WeatherPrefs.loadSnapshot(context) }
    val useFahrenheit = remember(refreshTrigger, weatherRefreshTick) { WeatherPrefs.useFahrenheit(context) }
    val weatherRenderer = remember { WeatherGlassRenderer() }

    val solarState = remember(refreshTrigger, weatherRefreshTick, minuteNowMillis) {
        DailyWidgetDataProvider.loadSolarArcState(context, minuteNowMillis)
    }
    val stepsState = remember(refreshTrigger, stepTick, minuteNowMillis) {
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

    return DailyWidgetsGalleryState(
        allWidgets = allWidgets,
        filteredWidgets = filteredWidgets,
        pinnedCounts = pinnedCounts,
        totalPinnedTypes = totalPinnedTypes,
        glassCount = glassCount,
        solidCount = solidCount,
        weatherSnap = weatherSnap,
        useFahrenheit = useFahrenheit,
        cloudPuffs = cloudPuffs,
        weatherRenderer = weatherRenderer,
        minuteNowMillis = minuteNowMillis,
        solarState = solarState,
        stepsState = stepsState,
        batteryState = batteryState,
        agendaState = agendaState,
        solarWidePreview = solarWidePreview,
        showWeatherStudioSheet = showWeatherStudioSheet,
        onSolarWideChange = { solarWidePreview = it },
        onOpenWeatherStudio = { showWeatherStudioSheet = true },
        onDismissWeatherStudio = {
            showWeatherStudioSheet = false
            weatherRefreshTick++
        },
        onStepsTap = { nx, ny ->
            if (nx >= 0.76f && ny <= 0.36f) {
                if (!hasStepSensor) {
                    currentShowMessage("No step counter sensor on this device")
                } else if (!DeviceStepCounter.hasPermission(context) &&
                    Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
                ) {
                    (context.applicationContext as? com.daykit.DayKitApplication)
                        ?.container?.sensitiveKeyManager?.expectingActivityResult = true
                    stepPermissionLauncher.launch(
                        Manifest.permission.ACTIVITY_RECOGNITION,
                    )
                } else {
                    startOrStopRun()
                }
            } else if (ny >= 0.42f) {
                val chartNorm = ((nx - 0.045f) / 0.91f).coerceIn(0f, 0.999f)
                val slotIdx = (chartNorm * DeviceStepCounter.VISIBLE_SLOTS).toInt()
                DeviceStepCounter.selectBar(context, slotIdx)
                stepTick++
                StepsChartWidgetProvider.refreshAll(context)
            }
        },
    )
}

/**
 * Compact inline style filter scoped exclusively to the Daily Widgets section
 * (`All`, `Liquid Glass`, `Solid`), visually nested inside its section banner.
 */
@Composable
internal fun DailyWidgetStyleToggle(
    filter: DailyWidgetFilter,
    totalCount: Int,
    glassCount: Int,
    solidCount: Int,
    onSelect: (DailyWidgetFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(MaterialTheme.extendedColors.inputField)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DailyWidgetFilter.entries.forEach { item ->
                val count = when (item) {
                    DailyWidgetFilter.ALL -> totalCount
                    DailyWidgetFilter.LIQUID_GLASS -> glassCount
                    DailyWidgetFilter.SOLID -> solidCount
                }
                val selected = filter == item
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (selected) MaterialTheme.extendedColors.actionFill else Color.Transparent,
                        )
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            onClick = { onSelect(item) },
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "${item.label} ($count)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) {
                            MaterialTheme.extendedColors.onActionFill
                        } else {
                            MaterialTheme.extendedColors.textMuted
                        },
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * Renders a single Daily Widget showcase card (Glass Weather or live canvas preview)
 * inside the unified Canvas -> Widgets list.
 */
@Composable
internal fun DailyWidgetShowcaseCard(
    type: DailyWidgetType,
    state: DailyWidgetsGalleryState,
    onPinProvider: (Class<*>) -> Unit,
) {
    val isDark = isAppInDarkTheme()
    val pinned = state.pinnedCounts[type] ?: 0
    val providerClass = BaseDailyCanvasWidgetProvider.providerClassFor(type)
    val currentStepsTap by rememberUpdatedState(state.onStepsTap)

    if (type == DailyWidgetType.GLASS_WEATHER) {
        AppCard {
            DailyWidgetHeader(
                type = type,
                trailingAction = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.extendedColors.inputField)
                            .clickable(onClick = state.onOpenWeatherStudio)
                            .padding(horizontal = 12.dp, vertical = 7.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "Tune",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                },
            )
            Spacer(Modifier.height(Spacing.sm))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.verticalGradient(
                            if (state.weatherSnap.isNight(state.minuteNowMillis)) {
                                listOf(Color(0xFF0A1226), Color(0xFF050812))
                            } else {
                                listOf(Color(0xFF143154), Color(0xFF0B1626))
                            },
                        ),
                    )
                    .clickable(onClick = state.onOpenWeatherStudio)
                    .padding(vertical = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                StaticGlassWeatherPreview(
                    snapshot = state.weatherSnap,
                    useFahrenheit = state.useFahrenheit,
                    puffs = state.cloudPuffs,
                    renderer = state.weatherRenderer,
                    nowMillis = state.minuteNowMillis,
                    transparentOverWallpaper = false,
                    modifier = Modifier.size(192.dp),
                )
            }
            Spacer(Modifier.height(Spacing.md))
            DailyWidgetFooter(
                type = type,
                pinnedCount = pinned,
                onPin = { onPinProvider(providerClass) },
            )
        }
    } else {
        AppCard {
            DailyWidgetHeader(
                type = type,
                trailingAction = if (type == DailyWidgetType.SOLAR_ARC) {
                    {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.extendedColors.inputField)
                                .padding(3.dp),
                        ) {
                            listOf("2×2" to false, "4×2" to true).forEach { (label, isWide) ->
                                val active = state.solarWidePreview == isWide
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(
                                            if (active) MaterialTheme.extendedColors.actionFill else Color.Transparent,
                                        )
                                        .clickable { state.onSolarWideChange(isWide) }
                                        .padding(horizontal = 10.dp, vertical = 5.dp),
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (active) {
                                            MaterialTheme.extendedColors.onActionFill
                                        } else {
                                            MaterialTheme.extendedColors.textMuted
                                        },
                                    )
                                }
                            }
                        }
                    }
                } else {
                    null
                },
            )

            Spacer(Modifier.height(Spacing.sm))

            val stageBrush = when (type) {
                DailyWidgetType.SOLAR_ARC -> if (state.solarState.isDaytime) {
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF8EA7C2),
                            Color(0xFF4F88C6),
                            Color(0xFF286BB5),
                        ),
                    )
                } else {
                    Brush.verticalGradient(
                        listOf(
                            Color(0xFF1A2438),
                            Color(0xFF10192A),
                            Color(0xFF0A101C),
                        ),
                    )
                }
                DailyWidgetType.RADIAL_DIAL_CLOCK -> Brush.linearGradient(
                    listOf(Color(0xFF152414), Color(0xFF284222), Color(0xFF0F1A10)),
                )
                DailyWidgetType.LIQUID_GLASS_CLOCK -> Brush.linearGradient(
                    listOf(Color(0xFF0D4E9C), Color(0xFF1D74D8), Color(0xFF0E5BB8)),
                )
                DailyWidgetType.STEPS_BAR_CHART -> Brush.linearGradient(
                    listOf(Color(0xFF1E2220), Color(0xFF2B302D)),
                )
                else -> Brush.linearGradient(
                    listOf(
                        if (isDark) Color(0xFF101216) else Color(0xFFE9E9E5),
                        if (isDark) Color(0xFF181B21) else Color(0xFFE0E0DB),
                    ),
                )
            }

            val previewAspect = if (type == DailyWidgetType.SOLAR_ARC) {
                if (state.solarWidePreview) 2.0f else 1.0f
            } else {
                type.aspectRatio
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(stageBrush)
                    .padding(horizontal = 14.dp, vertical = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                val widthFraction = if (previewAspect <= 1.1f) 0.62f else 1.0f
                val previewModifier = Modifier
                    .fillMaxWidth(widthFraction)
                    .aspectRatio(previewAspect)
                    .then(
                        if (type == DailyWidgetType.STEPS_BAR_CHART) {
                            Modifier.pointerInput(Unit) {
                                detectTapGestures { offset ->
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                    currentStepsTap(offset.x / w, offset.y / h)
                                }
                            }
                        } else {
                            Modifier
                        },
                    )
                DailyWidgetLivePreview(
                    type = type,
                    nowMillis = state.minuteNowMillis,
                    solarState = state.solarState,
                    stepsState = state.stepsState,
                    batteryState = state.batteryState,
                    agendaState = state.agendaState,
                    darkSurface = isDark,
                    modifier = previewModifier,
                )
            }

            Spacer(Modifier.height(Spacing.md))

            DailyWidgetFooter(
                type = type,
                pinnedCount = pinned,
                onPin = { onPinProvider(providerClass) },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DailyWeatherStudioSheetIfOpen(
    state: DailyWidgetsGalleryState,
    onPinProvider: (Class<*>) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    if (!state.showWeatherStudioSheet) return
    val weatherPinned = state.pinnedCounts[DailyWidgetType.GLASS_WEATHER] ?: 0
    val weatherProvider = BaseDailyCanvasWidgetProvider.providerClassFor(DailyWidgetType.GLASS_WEATHER)
    AppBottomSheet(onDismissRequest = state.onDismissWeatherStudio) {
        DailyWeatherWidgetShowcase(
            pinnedCount = weatherPinned,
            onPin = { onPinProvider(weatherProvider) },
            onShowMessage = onShowMessage,
        )
    }
}

@Composable
internal fun StaticGlassWeatherPreview(
    snapshot: WeatherSnapshot,
    useFahrenheit: Boolean,
    puffs: List<Bitmap>?,
    renderer: WeatherGlassRenderer,
    nowMillis: Long,
    transparentOverWallpaper: Boolean,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val rect = RectF(0f, 0f, size.width, size.height)
        drawIntoCanvas { c ->
            renderer.drawStaticCube(
                canvas = c.nativeCanvas,
                rect = rect,
                snapshot = snapshot,
                useFahrenheit = useFahrenheit,
                transparentOverWallpaper = transparentOverWallpaper,
                puffs = puffs,
                nowMillis = nowMillis,
            )
        }
    }
}

@Composable
private fun DailyWidgetHeader(
    type: DailyWidgetType,
    trailingAction: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = type.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                val isGlass = type.style == DailyWidgetStyle.LIQUID_GLASS
                val pillBg = if (isGlass) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                } else {
                    MaterialTheme.extendedColors.inputField
                }
                val pillFg = if (isGlass) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.extendedColors.textMuted
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(pillBg)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = type.style.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = pillFg,
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = type.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.extendedColors.textMuted,
            )
        }
        if (trailingAction != null) {
            Spacer(Modifier.width(8.dp))
            trailingAction()
        }
    }
}

@Composable
fun DailyWidgetLivePreview(
    type: DailyWidgetType,
    nowMillis: Long,
    solarState: SolarArcState,
    stepsState: StepsChartState,
    batteryState: BatteryState,
    agendaState: AgendaState,
    darkSurface: Boolean,
    overWallpaperBlur: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = LocalReduceMotion.current
    var clockMillis by remember(nowMillis) { mutableLongStateOf(nowMillis) }
    // Isolate 1-second colon pulse strictly to LIQUID_GLASS_CLOCK so sibling cards don't recompose
    if (type == DailyWidgetType.LIQUID_GLASS_CLOCK && !reduceMotion) {
        LaunchedEffect(Unit) {
            while (true) {
                clockMillis = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }

    Canvas(modifier = modifier) {
        val rect = RectF(0f, 0f, size.width, size.height)
        drawIntoCanvas { c ->
            val nc = c.nativeCanvas
            when (type) {
                DailyWidgetType.SOLAR_ARC ->
                    DailyWidgetRenderer.drawSolarArc(nc, rect, solarState, overWallpaperBlur = overWallpaperBlur)
                DailyWidgetType.RADIAL_DIAL_CLOCK ->
                    DailyWidgetRenderer.drawRadialDialClock(nc, rect, nowMillis, overWallpaperBlur = overWallpaperBlur)
                DailyWidgetType.LIQUID_GLASS_CLOCK ->
                    DailyWidgetRenderer.drawLiquidGlassClock(nc, rect, clockMillis, overWallpaperBlur = overWallpaperBlur)
                DailyWidgetType.STEPS_BAR_CHART ->
                    DailyWidgetRenderer.drawStepsBarChart(nc, rect, stepsState)
                DailyWidgetType.BENTO_BATTERY ->
                    DailyWidgetRenderer.drawBentoBattery(nc, rect, batteryState, darkSurface = darkSurface)
                DailyWidgetType.BENTO_AGENDA ->
                    DailyWidgetRenderer.drawBentoAgenda(nc, rect, agendaState, darkSurface = darkSurface)
                DailyWidgetType.GLASS_WEATHER -> Unit
            }
        }
    }
}

@Composable
private fun DailyWidgetFooter(
    type: DailyWidgetType,
    pinnedCount: Int,
    onPin: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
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
                text = "${type.style.label} · ${type.sizeLabel}",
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
