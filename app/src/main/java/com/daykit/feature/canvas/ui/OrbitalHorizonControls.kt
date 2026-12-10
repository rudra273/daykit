package com.daykit.feature.canvas.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daykit.core.designsystem.HapticStore
import com.daykit.core.designsystem.Spacing
import com.daykit.core.designsystem.components.AppBottomSheet
import com.daykit.core.designsystem.components.AppSearchBar
import com.daykit.core.designsystem.components.FilterChipButton
import com.daykit.core.designsystem.extendedColors
import com.daykit.feature.wallpaper.DaySkyProfile
import com.daykit.feature.wallpaper.OrbitalAstronomy
import com.daykit.feature.wallpaper.OrbitalCountries
import com.daykit.feature.wallpaper.OrbitalCountry
import com.daykit.feature.wallpaper.OrbitalHorizonConfig
import com.daykit.feature.wallpaper.OrbitalHorizonRenderer
import com.daykit.feature.wallpaper.SolarPhase
import java.time.Instant
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

internal enum class OrbitalTuneParam(val label: String) {
    TIME("24h Time"),
    ATMOSPHERE("Atmosphere"),
    CLOUDS("Clouds"),
    ALTITUDE("Altitude"),
    STARS("Stars"),
    AURORA("Aurora"),
    HORIZON("Horizon"),
}

private fun format24hMinutes(minutes: Float): String {
    val totalMin = minutes.roundToInt().coerceIn(0, 1439)
    val h = totalMin / 60
    val m = totalMin % 60
    return String.format(Locale.US, "%02d:%02d", h, m)
}

private fun skyColorForSolarAltitude(altDeg: Float): Color = when {
    altDeg >= 24f -> Color(0xFF4CA8F5)  // Bright orbital midday sky
    altDeg >= 8f -> Color(0xFF2B7FD4)   // Crisp daytime cerulean
    altDeg >= 0f -> Color(0xFFEA9C44)   // Golden hour amber
    altDeg >= -5f -> Color(0xFFC45238)  // Civil twilight crimson-orange
    altDeg >= -12f -> Color(0xFF22366B) // Nautical twilight cobalt
    else -> Color(0xFF0A1024)           // Deep space night indigo
}

private fun phaseAccentColor(phase: SolarPhase): Color = when (phase) {
    SolarPhase.DAYLIGHT -> Color(0xFF63C3FF)
    SolarPhase.GOLDEN_HOUR, SolarPhase.MIDNIGHT_SUN -> Color(0xFFFFB24D)
    SolarPhase.CIVIL_TWILIGHT -> Color(0xFFFF7A52)
    SolarPhase.NAUTICAL_TWILIGHT, SolarPhase.ASTRO_TWILIGHT -> Color(0xFF8A9BFF)
    SolarPhase.NIGHT, SolarPhase.POLAR_NIGHT -> Color(0xFF7CE8A8)
}

/**
 * Flagship studio controls panel for **Orbital Horizon**:
 *  - Row 1: Country picker trigger, Live Time Sync toggle pill, and one-tap quick-pick countries.
 *  - Row 2: Parameter tabs (24h Time, Atmosphere, Clouds, Altitude, Stars, Aurora, Horizon) + Reset.
 *  - Row 3: Interactive 24-hour astronomical time-slot scroller (default) or live tuning slider.
 */
@Composable
internal fun OrbitalHorizonControlsPanel(
    config: OrbitalHorizonConfig,
    activeParam: OrbitalTuneParam,
    nowUtcMillis: Long,
    weatherLat: Double?,
    weatherLon: Double?,
    weatherCity: String?,
    onSelectParam: (OrbitalTuneParam) -> Unit,
    onUpdate: ((OrbitalHorizonConfig) -> OrbitalHorizonConfig) -> Unit,
    onOpenCountryPicker: () -> Unit,
    onReset: () -> Unit,
) {
    val resolvedFrame = remember(config, nowUtcMillis, weatherLat, weatherLon, weatherCity) {
        OrbitalHorizonRenderer.resolveFrame(
            config = config,
            nowUtcMillis = nowUtcMillis,
            timeSeconds = 0f,
            pageOffset = 0.5f,
            weatherLat = weatherLat,
            weatherLon = weatherLon,
            weatherCity = weatherCity,
        )
    }
    val target = resolvedFrame.target
    val localDate = remember(nowUtcMillis, target.zoneId) {
        Instant.ofEpochMilli(nowUtcMillis).atZone(target.zoneId).toLocalDate()
    }
    val daySkyProfile = remember(localDate, target.zoneId, resolvedFrame.targetLatDeg, resolvedFrame.targetLonDeg) {
        OrbitalAstronomy.computeDaySkyProfile(
            date = localDate,
            zoneId = target.zoneId,
            targetLatDeg = resolvedFrame.targetLatDeg,
            targetLonDeg = resolvedFrame.targetLonDeg,
        )
    }
    val liveLocalMinutes = remember(nowUtcMillis, target.zoneId) {
        OrbitalAstronomy.utcMillisToLocalMinute(nowUtcMillis, target.zoneId)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Row 1: Country selector + Live Time Sync toggle + Quick country chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Country picker button (opens searchable 65+ country modal)
            val countryChipLabel = when (config.countryId) {
                OrbitalCountries.AUTO_ID -> "Auto · ${target.displayLabel}"
                else -> target.displayLabel
            }
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
                    .border(1.2.dp, MaterialTheme.colorScheme.primary, CircleShape)
                    .clickable { onOpenCountryPicker() }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Public,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = countryChipLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                )
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Choose country",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
            }

            // Live Time Sync toggle pill
            val liveBg = if (config.syncWithTime) {
                Color(0xFF19C37D).copy(alpha = 0.18f)
            } else {
                MaterialTheme.extendedColors.inputField
            }
            val liveBorder = if (config.syncWithTime) {
                Color(0xFF2CE294)
            } else {
                MaterialTheme.extendedColors.divider
            }
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(liveBg)
                    .border(if (config.syncWithTime) 1.2.dp else 1.dp, liveBorder, CircleShape)
                    .clickable {
                        if (config.syncWithTime) {
                            onSelectParam(OrbitalTuneParam.TIME)
                            onUpdate { it.copy(syncWithTime = false, manualMinutes = liveLocalMinutes) }
                        } else {
                            onUpdate { it.copy(syncWithTime = true) }
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                if (config.syncWithTime) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF34F0A0)),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.extendedColors.textMuted,
                        modifier = Modifier.size(12.dp),
                    )
                }
                Text(
                    text = if (config.syncWithTime) "Live Sync" else "Sync Time",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (config.syncWithTime) Color(0xFF34F0A0) else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }

            // One-tap quick-pick iconic countries
            OrbitalCountries.quickPicks.forEach { country ->
                val active = config.countryId == country.id
                val bg = if (active) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                } else {
                    MaterialTheme.extendedColors.inputField
                }
                val border = if (active) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.extendedColors.divider
                }
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(bg)
                        .border(if (active) 1.2.dp else 1.dp, border, CircleShape)
                        .clickable { onUpdate { it.copy(countryId = country.id) } }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = if (country.id == OrbitalCountries.AUTO_ID) "Auto" else country.name,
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
            OrbitalTuneParam.entries.forEach { param ->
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

        // Row 3: 24-Hour Time Slot Scroller OR selected astrophysics tuning slider
        when (activeParam) {
            OrbitalTuneParam.TIME -> {
                OrbitalTime24hScroller(
                    displayMinutes = resolvedFrame.displayLocalMinutes,
                    liveMinutes = liveLocalMinutes,
                    syncWithTime = config.syncWithTime,
                    solarAltitudeDeg = resolvedFrame.astro.solarAltitudeDeg.toFloat(),
                    solarDeclinationDeg = resolvedFrame.astro.solarDeclinationDeg.toFloat(),
                    solarPhase = resolvedFrame.astro.solarPhase,
                    skyProfile = daySkyProfile,
                    onScrubMinutes = { mins ->
                        onUpdate { it.copy(syncWithTime = false, manualMinutes = mins) }
                    },
                    onEnableLiveSync = {
                        onUpdate { it.copy(syncWithTime = true) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            OrbitalTuneParam.ATMOSPHERE -> {
                CanvasControlSlider(
                    label = "Rayleigh & Mie Atmosphere",
                    value = config.atmosphere,
                    valueLabel = "${(config.atmosphere * 100f).roundToInt()}%",
                    onValueChange = { f -> onUpdate { it.copy(atmosphere = f) } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            OrbitalTuneParam.CLOUDS -> {
                CanvasControlSlider(
                    label = "Coriolis Cloud Deck",
                    value = config.clouds,
                    valueLabel = "${(config.clouds * 100f).roundToInt()}%",
                    onValueChange = { f -> onUpdate { it.copy(clouds = f) } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            OrbitalTuneParam.ALTITUDE -> {
                // Physical orbital altitude above Earth's surface: ~3,310 km .. ~11,150 km
                val km = (3310f + config.altitude * 7840f).roundToInt()
                CanvasControlSlider(
                    label = "Orbital Altitude",
                    value = config.altitude,
                    valueLabel = String.format(Locale.US, "%,d km", km),
                    onValueChange = { f -> onUpdate { it.copy(altitude = f) } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            OrbitalTuneParam.STARS -> {
                CanvasControlSlider(
                    label = "J2000 Stars & Milky Way",
                    value = config.stars,
                    valueLabel = "${(config.stars * 100f).roundToInt()}%",
                    onValueChange = { f -> onUpdate { it.copy(stars = f) } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            OrbitalTuneParam.AURORA -> {
                CanvasControlSlider(
                    label = "Airglow & Polar Aurora",
                    value = config.aurora,
                    valueLabel = "${(config.aurora * 100f).roundToInt()}%",
                    onValueChange = { f -> onUpdate { it.copy(aurora = f) } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            OrbitalTuneParam.HORIZON -> {
                val pct = ((config.horizon - 0.5f) * 44f).roundToInt()
                val label = when {
                    abs(pct) <= 1 -> "Center"
                    pct < 0 -> "Lower ${-pct}%"
                    else -> "Higher $pct%"
                }
                CanvasControlSlider(
                    label = "Horizon Framing",
                    value = config.horizon,
                    valueLabel = label,
                    onValueChange = { f -> onUpdate { it.copy(horizon = f) } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * Tactile 24-hour astronomical time-slot scroller (`00:00`..`24:00`) replacing the legacy sun cycle slider.
 * Renders the country's real astronomical daylight/twilight/night sky bar, 24 hourly slot ticks,
 * sunrise/sunset markers, live-now indicator, and a Sun/Moon scrubbing playhead with hour-slot haptics.
 */
@Composable
private fun OrbitalTime24hScroller(
    displayMinutes: Float,
    liveMinutes: Float,
    syncWithTime: Boolean,
    solarAltitudeDeg: Float,
    solarDeclinationDeg: Float,
    solarPhase: SolarPhase,
    skyProfile: DaySkyProfile,
    onScrubMinutes: (Float) -> Unit,
    onEnableLiveSync: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val latestOnScrub by rememberUpdatedState(onScrubMinutes)
    var lastHapticHour by remember { mutableIntStateOf((displayMinutes / 60f).toInt()) }

    val timeStr = format24hMinutes(displayMinutes)
    val altSign = if (solarAltitudeDeg >= 0f) "+" else ""
    val decSign = if (solarDeclinationDeg >= 0f) "+" else ""
    val telemetry = "$timeStr · ${solarPhase.label} · Sun $altSign${solarAltitudeDeg.roundToInt()}° · δ $decSign${String.format(Locale.US, "%.1f", solarDeclinationDeg)}°"

    val skyGradientColors = remember(skyProfile) {
        // Sample 12 evenly spaced stops across the 24h day (indices 0, 4, 8, ..., 44, plus wrap to 0)
        buildList {
            for (i in 0 until 48 step 4) {
                add(skyColorForSolarAltitude(skyProfile.halfHourAltitudesDeg[i]))
            }
            add(skyColorForSolarAltitude(skyProfile.halfHourAltitudesDeg[0]))
        }
    }

    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(Color(0xFF0C1018).copy(alpha = 0.86f))
            .border(1.dp, Color.White.copy(alpha = 0.16f), shape)
            .padding(horizontal = 12.dp, vertical = 7.dp)
            .semantics {
                contentDescription = "24-hour orbital time scroller"
                stateDescription = telemetry
            },
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // Telemetry header + Live snap pill
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(phaseAccentColor(solarPhase)),
                )
                Text(
                    text = telemetry,
                    style = TextStyle(
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                        letterSpacing = (-0.1).sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.width(8.dp))

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (syncWithTime) Color(0xFF19C37D).copy(alpha = 0.24f)
                        else Color.White.copy(alpha = 0.12f),
                    )
                    .border(
                        width = 1.dp,
                        color = if (syncWithTime) Color(0xFF34F0A0) else Color.White.copy(alpha = 0.22f),
                        shape = CircleShape,
                    )
                    .clickable { onEnableLiveSync() }
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (syncWithTime) "LIVE" else "Sync Live",
                    style = TextStyle(
                        color = if (syncWithTime) Color(0xFF4BF7AE) else Color.White.copy(alpha = 0.85f),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp,
                    ),
                    maxLines = 1,
                )
            }
        }

        // Interactive 24-hour sky bar with 24 hourly slot ticks + Sun/Moon cursor
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        val mins = (frac * 1439f).coerceIn(0f, 1439f)
                        val hr = (mins / 60f).toInt()
                        if (hr != lastHapticHour) {
                            lastHapticHour = hr
                            if (HapticStore.get(context)) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                        latestOnScrub(mins)
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        val mins = (frac * 1439f).coerceIn(0f, 1439f)
                        val hr = (mins / 60f).toInt()
                        if (hr != lastHapticHour) {
                            lastHapticHour = hr
                            if (HapticStore.get(context)) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                        latestOnScrub(mins)
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val trackTop = 2.dp.toPx()
                val trackHeight = 16.dp.toPx()
                val trackCorner = 7.dp.toPx()

                // 1. Physically computed 24-hour daylight/twilight/night sky ribbon
                drawRoundRect(
                    brush = Brush.horizontalGradient(skyGradientColors),
                    topLeft = Offset(0f, trackTop),
                    size = Size(size.width, trackHeight),
                    cornerRadius = CornerRadius(trackCorner, trackCorner),
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.16f),
                    topLeft = Offset(0f, trackTop),
                    size = Size(size.width, trackHeight),
                    cornerRadius = CornerRadius(trackCorner, trackCorner),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()),
                )

                // 2. 24 individual hour slot ticks across the bar
                for (hr in 0..24) {
                    val x = (hr / 24f) * size.width
                    val isMajor = hr % 3 == 0
                    val tickTop = if (isMajor) trackTop + 2.dp.toPx() else trackTop + 5.dp.toPx()
                    val tickBot = trackTop + trackHeight - 2.dp.toPx()
                    if (hr in 1..23) {
                        drawLine(
                            color = Color.White.copy(alpha = if (isMajor) 0.55f else 0.22f),
                            start = Offset(x, tickTop),
                            end = Offset(x, tickBot),
                            strokeWidth = if (isMajor) 1.2.dp.toPx() else 0.8.dp.toPx(),
                            cap = StrokeCap.Round,
                        )
                    }
                }

                // 3. Astronomical sunrise & sunset markers along the 24h track
                skyProfile.sunriseMinute?.let { sr ->
                    val sx = (sr / 1440f).coerceIn(0f, 1f) * size.width
                    drawCircle(
                        color = Color(0xFFFFCA68),
                        radius = 2.6.dp.toPx(),
                        center = Offset(sx, trackTop + trackHeight),
                    )
                }
                skyProfile.sunsetMinute?.let { ss ->
                    val sx = (ss / 1440f).coerceIn(0f, 1f) * size.width
                    drawCircle(
                        color = Color(0xFFFF7A4A),
                        radius = 2.6.dp.toPx(),
                        center = Offset(sx, trackTop + trackHeight),
                    )
                }

                // 4. Subtle green marker showing current real clock time when manually scrubbed
                if (!syncWithTime) {
                    val nowX = (liveMinutes / 1440f).coerceIn(0f, 1f) * size.width
                    drawLine(
                        color = Color(0xFF34F0A0).copy(alpha = 0.82f),
                        start = Offset(nowX, trackTop - 1.dp.toPx()),
                        end = Offset(nowX, trackTop + trackHeight + 1.dp.toPx()),
                        strokeWidth = 1.5.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }

                // 5. Active time-slot playhead cursor (golden Sun orb by day, crisp cyan-silver orb by night)
                val cursorFrac = (displayMinutes / 1440f).coerceIn(0f, 1f)
                val cx = cursorFrac * size.width
                val cy = trackTop + trackHeight * 0.5f
                val isSunUp = solarAltitudeDeg >= -0.833f
                val orbColor = if (isSunUp) Color(0xFFFFD86B) else Color(0xFF9CD4FF)

                drawCircle(
                    color = orbColor.copy(alpha = 0.32f),
                    radius = 9.dp.toPx(),
                    center = Offset(cx, cy),
                )
                drawLine(
                    color = Color.White,
                    start = Offset(cx, trackTop - 1.5.dp.toPx()),
                    end = Offset(cx, trackTop + trackHeight + 1.5.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = orbColor,
                    radius = 4.6.dp.toPx(),
                    center = Offset(cx, cy),
                )
                drawCircle(
                    color = Color.White,
                    radius = 2.dp.toPx(),
                    center = Offset(cx, cy),
                )
            }

            // Crisp 24-hour slot numbers along the bottom row
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val labels = listOf("00", "03", "06", "09", "12", "15", "18", "21", "24")
                labels.forEach { hrLabel ->
                    Text(
                        text = hrLabel,
                        style = TextStyle(
                            color = Color.White.copy(alpha = 0.58f),
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum",
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * Searchable bottom sheet allowing the user to pick any of 65+ countries (or Auto / Free Orbit),
 * displaying each country's live local time and real-time solar phase right now.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OrbitalCountryPickerSheet(
    selectedCountryId: String,
    nowUtcMillis: Long,
    onDismiss: () -> Unit,
    onSelectCountry: (OrbitalCountry) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var selectedRegion by remember { mutableStateOf("All") }
    val regions = remember {
        listOf("All", "Asia", "Europe", "Americas", "Middle East", "Africa", "Oceania", "Arctic")
    }

    val filtered = remember(query, selectedRegion) {
        OrbitalCountries.search(query).filter { c ->
            selectedRegion == "All" ||
                c.id == OrbitalCountries.AUTO_ID ||
                c.id == OrbitalCountries.FREE_ORBIT_ID ||
                c.region == selectedRegion
        }
    }

    AppBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Choose Earth View & Country",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Live sunlight, terminator, stars & cities sync to your chosen region",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.extendedColors.textMuted,
                )
            }

            AppSearchBar(
                query = query,
                onQueryChange = { query = it },
                placeholder = "Search country (e.g. India, Japan, Norway, USA)",
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                regions.forEach { region ->
                    FilterChipButton(
                        text = region,
                        selected = selectedRegion == region,
                        onClick = { selectedRegion = region },
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(filtered, key = { it.id }) { country ->
                    val isSelected = country.id == selectedCountryId
                    val previewState = remember(country.id, nowUtcMillis) {
                        val resolved = OrbitalCountries.resolveTarget(country.id)
                        val astro = OrbitalAstronomy.computeState(nowUtcMillis, resolved.latDeg, resolved.lonDeg)
                        val mins = OrbitalAstronomy.utcMillisToLocalMinute(nowUtcMillis, resolved.zoneId)
                        Triple(format24hMinutes(mins), astro.solarPhase, resolved.displayLabel)
                    }
                    val (localTimeStr, phase, resolvedName) = previewState

                    val rowBg = if (isSelected) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    } else {
                        MaterialTheme.extendedColors.card
                    }
                    val rowBorder = if (isSelected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.extendedColors.divider
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(rowBg)
                            .border(if (isSelected) 1.5.dp else 1.dp, rowBorder, RoundedCornerShape(14.dp))
                            .clickable { onSelectCountry(country) }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (country.id == OrbitalCountries.AUTO_ID) "Auto ($resolvedName)" else country.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val coordText = when (country.id) {
                                OrbitalCountries.FREE_ORBIT_ID -> "Continuous 51.6° ISS global ground track"
                                OrbitalCountries.AUTO_ID -> "Matches your local timezone & region"
                                else -> {
                                    val ns = if (country.latDeg >= 0) "N" else "S"
                                    val ew = if (country.lonDeg >= 0) "E" else "W"
                                    "${country.region} · ${String.format(Locale.US, "%.1f°%s, %.1f°%s", abs(country.latDeg), ns, abs(country.lonDeg), ew)}"
                                }
                            }
                            Text(
                                text = coordText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.extendedColors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Spacer(Modifier.width(10.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (country.id != OrbitalCountries.FREE_ORBIT_ID) {
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = localTimeStr,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(6.dp)
                                                .clip(CircleShape)
                                                .background(phaseAccentColor(phase)),
                                        )
                                        Text(
                                            text = phase.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.extendedColors.textMuted,
                                        )
                                    }
                                }
                            }

                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(Spacing.sm))
        }
    }
}
