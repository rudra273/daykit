package com.daykit.feature.canvas

import com.daykit.feature.dailywidgets.AgendaEventItem
import com.daykit.feature.dailywidgets.DailyWidgetDataProvider
import com.daykit.feature.dailywidgets.DailyWidgetType
import com.daykit.feature.dailywidgets.DeviceStepCounter
import com.daykit.feature.dailywidgets.WallpaperLayoutPrefs
import com.daykit.feature.dailywidgets.WallpaperWidgetSlot
import com.daykit.feature.dailywidgets.WidgetSurfaceTheme
import com.daykit.feature.wallpaper.BlackHoleConfig
import com.daykit.feature.wallpaper.BlackHolePalette
import com.daykit.feature.wallpaper.EarthGeographyData
import com.daykit.feature.wallpaper.OrbitalAstronomy
import com.daykit.feature.wallpaper.OrbitalCountries
import com.daykit.feature.wallpaper.OrbitalHorizonConfig
import com.daykit.feature.wallpaper.OrbitalHorizonRenderer
import com.daykit.feature.wallpaper.ShaderWallpaperConfig
import com.daykit.feature.wallpaper.ShaderWallpaperRegistry
import com.daykit.feature.wallpaper.SolarPhase
import com.daykit.feature.wallpaper.WallpaperPreset
import com.daykit.feature.weather.WeatherApiClient
import com.daykit.feature.weather.WeatherSnapshot
import com.daykit.feature.weather.WeatherVisualKind
import com.daykit.feature.widget.BaseDailyCanvasWidgetProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.SimpleTimeZone

class CanvasUtilsTest {

    private fun utcMillis(hour: Int, minute: Int): Long {
        val cal = Calendar.getInstance(SimpleTimeZone(0, "UTC")).apply {
            set(2026, Calendar.JUNE, 15, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    @Test
    fun solarArcCurveMapsSunriseNoonSunsetAndTimezone() {
        // City at UTC+05:30 (19800s): sunrise 06:00 local (00:30 UTC), sunset 18:00 local (12:30 UTC)
        val offsetSec = 5 * 3600 + 30 * 60
        val sunrise = utcMillis(0, 30)
        val noon = utcMillis(6, 30)
        val sunset = utcMillis(12, 30)

        val atSunrise = DailyWidgetDataProvider.computeSolarArcState(
            nowMillis = sunrise,
            sunriseMillis = sunrise,
            sunsetMillis = sunset,
            utcOffsetSeconds = offsetSec,
            use24Hour = true,
        )
        assertTrue(atSunrise.isDaytime)
        assertEquals("06:00", atSunrise.sunriseText)
        assertEquals("18:00", atSunrise.sunsetText)
        assertEquals(0.25f, atSunrise.curveProgress, 0.01f)

        val atNoon12h = DailyWidgetDataProvider.computeSolarArcState(
            nowMillis = noon,
            sunriseMillis = sunrise,
            sunsetMillis = sunset,
            utcOffsetSeconds = offsetSec,
            use24Hour = false,
        )
        assertTrue(atNoon12h.isDaytime)
        assertEquals("6:00 AM", atNoon12h.sunriseText)
        assertEquals("6:00 PM", atNoon12h.sunsetText)
        assertEquals(0.50f, atNoon12h.curveProgress, 0.01f)

        val atMidnight = DailyWidgetDataProvider.computeSolarArcState(
            nowMillis = utcMillis(18, 30), // 00:00 local
            sunriseMillis = sunrise,
            sunsetMillis = sunset,
            utcOffsetSeconds = offsetSec,
            use24Hour = true,
        )
        assertFalse(atMidnight.isDaytime)
    }

    @Test
    fun weatherIsNightHonorsNowMillisAndCityOffsetInFallback() {
        val unsyncedTokyo = WeatherSnapshot(
            sunriseMillis = 0L,
            sunsetMillis = 0L,
            utcOffsetSeconds = 9 * 3600,
        )
        // 03:00 UTC == 12:00 Tokyo (day)
        assertFalse(unsyncedTokyo.isNight(utcMillis(3, 0)))
        // 13:00 UTC == 22:00 Tokyo (night)
        assertTrue(unsyncedTokyo.isNight(utcMillis(13, 0)))
    }

    @Test
    fun weatherVisualKindMapsDistinctConditions() {
        assertEquals(WeatherVisualKind.CLEAR, WeatherApiClient.visualKindFor(0, 0f))
        assertEquals(WeatherVisualKind.PARTLY_CLOUDY, WeatherApiClient.visualKindFor(2, 0.12f))
        assertEquals(WeatherVisualKind.CLOUDY, WeatherApiClient.visualKindFor(3, 0.19f))
        assertEquals(WeatherVisualKind.FOG, WeatherApiClient.visualKindFor(45, 0.21f))
        assertEquals(WeatherVisualKind.DRIZZLE, WeatherApiClient.visualKindFor(53, 0.42f))
        assertEquals(WeatherVisualKind.RAIN, WeatherApiClient.visualKindFor(63, 0.72f))
        assertEquals(WeatherVisualKind.HEAVY_RAIN, WeatherApiClient.visualKindFor(65, 0.92f))
        assertEquals(WeatherVisualKind.SNOW, WeatherApiClient.visualKindFor(73, 0.62f))
        assertEquals(WeatherVisualKind.THUNDERSTORM, WeatherApiClient.visualKindFor(95, 1.0f))
    }

    @Test
    fun wallpaperSlotsJsonRoundTripsAndClampsBounds() {
        val slots = listOf(
            WallpaperWidgetSlot(
                uid = "s1",
                type = DailyWidgetType.SOLAR_ARC,
                centerX = 0.50f,
                centerY = 0.25f,
                widthFraction = 0.80f,
                aspectRatioOverride = 2.0f,
            ),
            WallpaperWidgetSlot(
                uid = "s2",
                type = DailyWidgetType.BENTO_BATTERY,
                centerX = 0.99f, // should clamp to 0.90
                centerY = 0.01f, // should clamp to 0.08
                widthFraction = 0.10f, // should clamp to 0.32
                surfaceTheme = WidgetSurfaceTheme.DARK,
            ),
        )
        val json = WallpaperLayoutPrefs.encodeSlotsJson(slots)
        val decoded = WallpaperLayoutPrefs.parseSlotsJson(json)
        assertEquals(2, decoded.size)
        assertEquals(DailyWidgetType.SOLAR_ARC, decoded[0].type)
        assertEquals(2.0f, decoded[0].aspectRatioOverride!!, 0.001f)
        assertEquals(WidgetSurfaceTheme.AUTO, decoded[0].surfaceTheme)

        assertEquals(0.90f, decoded[1].centerX, 0.001f)
        assertEquals(0.08f, decoded[1].centerY, 0.001f)
        assertEquals(0.32f, decoded[1].widthFraction, 0.001f)
        assertEquals(WidgetSurfaceTheme.DARK, decoded[1].surfaceTheme)
    }

    @Test
    fun stepCounterDeltaHandlesStartAndRebootMidSession() {
        // Initial baseline reading anchors at 0 steps
        val r0 = DeviceStepCounter.computeNextSteps(rawTotal = 5000, startRaw = -1, lastRaw = -1, carried = 0, prevSteps = 0)
        assertEquals(5000, r0.startRaw)
        assertEquals(0, r0.steps)

        // Normal walking delta
        val r1 = DeviceStepCounter.computeNextSteps(rawTotal = 5420, startRaw = 5000, lastRaw = 5000, carried = 0, prevSteps = 0)
        assertEquals(420, r1.steps)

        // Device reboots mid-session: hardware counter resets to 85
        val r2 = DeviceStepCounter.computeNextSteps(rawTotal = 85, startRaw = 5000, lastRaw = 5420, carried = 0, prevSteps = 420)
        assertEquals(0, r2.startRaw)
        assertEquals(420, r2.carried)
        assertEquals(505, r2.steps)
    }

    @Test
    fun binderBitmapBudgetClampsOversizedDimensionsPreservingAspect() {
        val (w, h) = BaseDailyCanvasWidgetProvider.clampToBinderSafeBudget(1080, 560)
        assertTrue(w.toLong() * h.toLong() <= 340_000L)
        assertEquals(1080f / 560f, w.toFloat() / h.toFloat(), 0.03f)
    }

    @Test
    fun agendaStateFormatsEmptyAndNonEmptyCounts() {
        val empty = DailyWidgetDataProvider.buildAgendaState(utcMillis(9, 0), emptyList())
        assertEquals("All clear today", empty.eventCountLabel)

        val single = DailyWidgetDataProvider.buildAgendaState(
            utcMillis(9, 0),
            listOf(AgendaEventItem("09:30", "Standup", "Reminder")),
        )
        assertEquals("1 item today", single.eventCountLabel)
    }

    @Test
    fun blackHoleConfigClampsAndPresetResolves() {
        assertEquals(WallpaperPreset.LIVE_BLACK_HOLE, WallpaperPreset.fromId("live_black_hole"))
        assertTrue(WallpaperPreset.LIVE_BLACK_HOLE.isLive)
        assertTrue(WallpaperPreset.LIVE_BLACK_HOLE.isDark)

        assertEquals(BlackHolePalette.QUASAR_BLUE, BlackHolePalette.fromId("quasar_blue"))
        assertEquals(BlackHolePalette.GARGANTUA, BlackHolePalette.fromId("unknown_palette"))

        val clamped = BlackHoleConfig(
            size = 5.0f,
            spinSpeed = -2.0f,
            tilt = 1.5f,
            glowIntensity = 0.1f,
            starDensity = 2.0f,
            offsetY = -0.9f,
        ).clamped()
        assertEquals(BlackHoleConfig.MAX_SIZE, clamped.size, 0.001f)
        assertEquals(BlackHoleConfig.MIN_SPIN, clamped.spinSpeed, 0.001f)
        assertEquals(BlackHoleConfig.MAX_TILT, clamped.tilt, 0.001f)
        assertEquals(BlackHoleConfig.MIN_GLOW, clamped.glowIntensity, 0.001f)
        assertEquals(1f, clamped.starDensity, 0.001f)
        assertEquals(BlackHoleConfig.MIN_OFFSET_Y, clamped.offsetY, 0.001f)
    }

    @Test
    fun allStudioShaderWallpapersHaveValidSpecsPalettesAndAgslContract() {
        val shaderPresets = listOf(
            WallpaperPreset.LIVE_FLUTED_PRISM,
            WallpaperPreset.LIVE_CHLADNI_RESONANCE,
            WallpaperPreset.LIVE_RAIN_GLASS,
            WallpaperPreset.LIVE_NEBULA_FORGE,
            WallpaperPreset.LIVE_FERROFLUID,
            WallpaperPreset.LIVE_PULSAR,
            WallpaperPreset.LIVE_ABYSSAL_GLOW,
            WallpaperPreset.LIVE_TOPO_PULSE,
        )

        val uniqueIds = WallpaperPreset.entries.map { it.id }.toSet()
        assertEquals(WallpaperPreset.entries.size, uniqueIds.size)
        assertEquals(8, ShaderWallpaperRegistry.allSpecs.size)

        val requiredUniforms = listOf(
            "uniform float2 uResolution;",
            "uniform float uTime;",
            "uniform float uPageOffset;",
            "uniform float uP1;",
            "uniform float uP2;",
            "uniform float uP3;",
            "uniform float uP4;",
            "uniform float uP5;",
            "uniform float uP6;",
            "uniform float3 uColorA;",
            "uniform float3 uColorB;",
            "uniform float3 uColorC;",
            "uniform float3 uBgColor;",
            "uniform float uIsLight;",
        )
        val forbiddenTokens = listOf(
            "dFdx(", "dFdy(", "fwidth(", "vec2(", "vec3(", "vec4(", "gl_FragCoord", "gl_FragColor",
        )

        for (preset in shaderPresets) {
            assertEquals(preset, WallpaperPreset.fromId(preset.id))
            assertTrue("${preset.id} must be live", preset.isLive)
            assertTrue("${preset.id} must have shader studio", preset.hasShaderStudio)

            val spec = ShaderWallpaperRegistry.specFor(preset)
            assertTrue("Missing spec for ${preset.id}", spec != null)
            spec!!

            // Palettes validation
            assertTrue("${preset.id} should have >= 4 palettes", spec.palettes.size >= 4)
            assertEquals(spec.palettes.size, spec.palettes.map { it.id }.toSet().size)
            for (pal in spec.palettes) {
                assertEquals(3, pal.colorA.size)
                assertEquals(3, pal.colorB.size)
                assertEquals(3, pal.colorC.size)
                assertEquals(3, pal.bgColor.size)
                assertEquals(pal, spec.resolvePalette(pal.id))
            }
            assertEquals(spec.palettes.first(), spec.resolvePalette("nonexistent_id"))

            // 6 tuning parameters validation
            assertEquals(6, spec.params.size)
            for (param in spec.params) {
                assertTrue(param.shortLabel.isNotBlank())
                assertTrue(param.sliderLabel.isNotBlank())
                assertTrue(param.defaultValue in 0f..1f)
                assertTrue(param.formatValue(0f).isNotBlank())
                assertTrue(param.formatValue(0.5f).isNotBlank())
                assertTrue(param.formatValue(1f).isNotBlank())
            }

            // Config clamping and param indexing
            val clamped = ShaderWallpaperConfig(
                paletteId = spec.palettes.first().id,
                p1 = -2f, p2 = 5f, p3 = -0.1f, p4 = 1.9f, p5 = 0.5f, p6 = 3f,
            ).clamped()
            assertEquals(0f, clamped.p1, 0.0001f)
            assertEquals(1f, clamped.p2, 0.0001f)
            assertEquals(0f, clamped.p3, 0.0001f)
            assertEquals(1f, clamped.p4, 0.0001f)
            assertEquals(0.5f, clamped.p5, 0.0001f)
            assertEquals(1f, clamped.p6, 0.0001f)
            val updated = clamped.withParam(2, 0.73f)
            assertEquals(0.73f, updated.paramValue(2), 0.0001f)

            // AGSL contract verification
            val src = spec.agslSource
            assertTrue("${preset.id} missing AGSL main()", src.contains("half4 main(float2 fragCoord)"))
            for (u in requiredUniforms) {
                assertTrue("${preset.id} missing uniform: $u", src.contains(u))
            }
            if (spec.usesWeatherUniforms) {
                assertTrue("${preset.id} missing uniform: uniform float uWeatherIntensity;", src.contains("uniform float uWeatherIntensity;"))
                assertTrue("${preset.id} missing uniform: uniform float uWeatherWind;", src.contains("uniform float uWeatherWind;"))
                assertTrue("${preset.id} missing uniform: uniform float uIsNight;", src.contains("uniform float uIsNight;"))
            }
            for (bad in forbiddenTokens) {
                assertFalse("${preset.id} contains forbidden GLSL token: $bad", src.contains(bad))
            }
            // Ensure every pow() guards its base with max(..., 0.0001) to prevent Adreno/Mali NaN artifacts
            val powLines = src.lines().filter { it.contains("pow(") && !it.trim().startsWith("//") }
            for (line in powLines) {
                assertTrue(
                    "${preset.id} has unguarded pow() base: ${line.trim()}",
                    line.contains("pow(max("),
                )
            }
            assertEquals(
                "${preset.id} unbalanced braces",
                src.count { it == '{' },
                src.count { it == '}' },
            )
            assertEquals(
                "${preset.id} unbalanced parens",
                src.count { it == '(' },
                src.count { it == ')' },
            )
        }

        // Adaptive Dark/Light palette detection
        val lightFerro = ShaderWallpaperRegistry.specFor(WallpaperPreset.LIVE_FERROFLUID)!!
            .defaultConfig().copy(paletteId = "pearl_silver")
        assertFalse(WallpaperPreset.LIVE_FERROFLUID.effectiveIsDark(lightFerro))
        val darkFerro = lightFerro.copy(paletteId = "obsidian_chrome")
        assertTrue(WallpaperPreset.LIVE_FERROFLUID.effectiveIsDark(darkFerro))

        val lightTopo = ShaderWallpaperRegistry.specFor(WallpaperPreset.LIVE_TOPO_PULSE)!!
            .defaultConfig().copy(paletteId = "paper_ink")
        assertFalse(WallpaperPreset.LIVE_TOPO_PULSE.effectiveIsDark(lightTopo))

        val lightFluted = ShaderWallpaperRegistry.specFor(WallpaperPreset.LIVE_FLUTED_PRISM)!!
            .defaultConfig().copy(paletteId = "frost_studio")
        assertFalse(WallpaperPreset.LIVE_FLUTED_PRISM.effectiveIsDark(lightFluted))

        val lightChladni = ShaderWallpaperRegistry.specFor(WallpaperPreset.LIVE_CHLADNI_RESONANCE)!!
            .defaultConfig().copy(paletteId = "ivory_ink")
        assertFalse(WallpaperPreset.LIVE_CHLADNI_RESONANCE.effectiveIsDark(lightChladni))

        val lightRain = ShaderWallpaperRegistry.specFor(WallpaperPreset.LIVE_RAIN_GLASS)!!
            .defaultConfig().copy(paletteId = "morning_drizzle")
        assertFalse(WallpaperPreset.LIVE_RAIN_GLASS.effectiveIsDark(lightRain))
    }

    private fun utcDateMillis(year: Int, monthCal: Int, day: Int, hour: Int, minute: Int): Long {
        val cal = Calendar.getInstance(SimpleTimeZone(0, "UTC")).apply {
            set(year, monthCal, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    @Test
    fun orbitalAstronomySolsticesEquinoxesSubsolarAndPolarRegimesAreAccurate() {
        // June solstice 2026-06-21 12:00 UTC -> declination ~ +23.44°, subsolar lon ~ 0°
        val juneSolstice = OrbitalAstronomy.computeState(
            utcMillis = utcDateMillis(2026, Calendar.JUNE, 21, 12, 0),
            targetLatDeg = 21.5,
            targetLonDeg = 79.0,
        )
        assertEquals(23.44, juneSolstice.solarDeclinationDeg, 0.25)
        assertEquals(0.0, juneSolstice.subsolarLonDeg, 2.5)

        // December solstice 2026-12-21 12:00 UTC -> declination ~ -23.44°
        val decSolstice = OrbitalAstronomy.computeState(
            utcMillis = utcDateMillis(2026, Calendar.DECEMBER, 21, 12, 0),
            targetLatDeg = 21.5,
            targetLonDeg = 79.0,
        )
        assertEquals(-23.44, decSolstice.solarDeclinationDeg, 0.25)

        // March equinox 2026-03-20 15:00 UTC -> declination near 0°
        val marEquinox = OrbitalAstronomy.computeState(
            utcMillis = utcDateMillis(2026, Calendar.MARCH, 20, 15, 0),
            targetLatDeg = 0.0,
            targetLonDeg = 0.0,
        )
        assertEquals(0.0, marEquinox.solarDeclinationDeg, 0.6)

        // 06:30 UTC on equinox -> Solar noon in India (~+82°E: Daylight), night in central US (-98°W)
        val indiaNoonUtc = utcDateMillis(2026, Calendar.MARCH, 21, 6, 30)
        val indiaState = OrbitalAstronomy.computeState(indiaNoonUtc, 21.5, 79.0)
        val usaNightState = OrbitalAstronomy.computeState(indiaNoonUtc, 39.0, -98.5)
        assertEquals(SolarPhase.DAYLIGHT, indiaState.solarPhase)
        assertTrue("Expected high midday sun in India, got ${indiaState.solarAltitudeDeg}", indiaState.solarAltitudeDeg > 55.0)
        assertTrue("Expected night in USA when India is at noon, got ${usaNightState.solarAltitudeDeg}", usaNightState.solarAltitudeDeg < -20.0)
        assertEquals(SolarPhase.NIGHT, usaNightState.solarPhase)

        // Arctic Norway (Tromsø 69.6°N) Polar Night in December vs Midnight Sun in June
        val osloZone = java.time.ZoneId.of("Europe/Oslo")
        val decArctic = OrbitalAstronomy.computeDaySkyProfile(
            date = java.time.LocalDate.of(2026, 12, 21),
            zoneId = osloZone,
            targetLatDeg = 69.6,
            targetLonDeg = 18.9,
        )
        assertTrue("Expected Arctic polar night in December", decArctic.isPolarNight)
        assertFalse(decArctic.isPolarDay)

        val junArctic = OrbitalAstronomy.computeDaySkyProfile(
            date = java.time.LocalDate.of(2026, 6, 21),
            zoneId = osloZone,
            targetLatDeg = 69.6,
            targetLonDeg = 18.9,
        )
        assertTrue("Expected Arctic midnight sun in June", junArctic.isPolarDay)
        assertFalse(junArctic.isPolarNight)

        // 24-hour local minute <-> UTC round-trip for half-hour offset timezone (Asia/Kolkata UTC+05:30)
        val istZone = java.time.ZoneId.of("Asia/Kolkata")
        val refUtc = utcDateMillis(2026, Calendar.OCTOBER, 10, 12, 0)
        val scrubbedUtc = OrbitalAstronomy.localMinuteToUtcMillis(refUtc, istZone, 14f * 60f + 30f)
        val roundTripped = OrbitalAstronomy.utcMillisToLocalMinute(scrubbedUtc, istZone)
        assertEquals(14f * 60f + 30f, roundTripped, 0.2f)
    }

    @Test
    fun earthGeographyCoversEverySelectableCountryAndExcludesMajorOceans() {
        val failedCountries = OrbitalCountries.countries.filterNot { c ->
            EarthGeographyData.isLandPoint(c.latDeg, c.lonDeg)
        }
        assertTrue(
            "Every selectable country must lie inside Earth's land polygons; failed: ${failedCountries.map { "${it.name}(${it.latDeg},${it.lonDeg})" }}",
            failedCountries.isEmpty(),
        )

        // Major oceans and inland seas must resolve to water
        val waterPoints = listOf(
            "Pacific Ocean" to (0.0 to -140.0),
            "North Atlantic" to (32.0 to -45.0),
            "South Atlantic" to (-25.0 to -18.0),
            "Indian Ocean" to (-15.0 to 75.0),
            "Southern Ocean" to (-58.0 to 20.0),
            "Caspian Sea" to (42.0 to 50.5),
            "Lake Victoria" to (-1.2 to 33.0),
        )
        for ((name, coords) in waterPoints) {
            assertFalse(
                "$name (${coords.first}, ${coords.second}) should be water",
                EarthGeographyData.isLandPoint(coords.first, coords.second),
            )
        }
    }

    @Test
    fun featuredWallpaperOrder() {
        assertEquals(
            listOf("Orbital Horizon", "Singularity", "ONE DAY", "Midnight Garage", "Ghost Samurai", "Velvet"),
            WallpaperPreset.entries.filter { it.isFeatured }.map { it.title },
        )
        val regular = WallpaperPreset.entries.filter { !it.isFeatured && !it.hasShaderStudio }
        assertTrue(regular.map { it.title }.containsAll(listOf("Midnight Signal", "Koi", "Deep Blue", "Silent Peaks")))
    }

    @Test
    fun orbitalHorizonIsFeaturedAndPassesAgslAndConfigContracts() {
        assertEquals(WallpaperPreset.LIVE_ORBITAL_HORIZON, WallpaperPreset.entries.first())
        assertTrue(WallpaperPreset.LIVE_ORBITAL_HORIZON.isFeatured)
        assertTrue(WallpaperPreset.LIVE_ORBITAL_HORIZON.isLive)
        assertTrue(WallpaperPreset.LIVE_BLACK_HOLE.isFeatured)
        assertFalse(WallpaperPreset.LIVE_NEBULA_FORGE.isFeatured)

        // Config clamping & unknown country fallback
        val clamped = OrbitalHorizonConfig(
            countryId = "atlantis",
            syncWithTime = false,
            manualMinutes = 9999f,
            atmosphere = -1f,
            clouds = 4f,
            altitude = -0.5f,
            stars = 2f,
            aurora = -2f,
            horizon = 5f,
        ).clamped()
        assertEquals(OrbitalCountries.AUTO_ID, clamped.countryId)
        assertEquals(1439.9f, clamped.manualMinutes, 0.01f)
        assertEquals(0f, clamped.atmosphere, 0.0001f)
        assertEquals(1f, clamped.clouds, 0.0001f)
        assertEquals(0f, clamped.altitude, 0.0001f)
        assertEquals(1f, clamped.stars, 0.0001f)
        assertEquals(0f, clamped.aurora, 0.0001f)
        assertEquals(1f, clamped.horizon, 0.0001f)

        // Timezone matching in Auto mode
        assertEquals("in", OrbitalCountries.matchCountryForTimeZone("Asia/Kolkata").id)
        assertEquals("jp", OrbitalCountries.matchCountryForTimeZone("Asia/Tokyo").id)
        assertEquals("gb", OrbitalCountries.matchCountryForTimeZone("Europe/London").id)
        assertEquals("us", OrbitalCountries.matchCountryForTimeZone("America/New_York").id)

        // Orbital Horizon AGSL contract verification
        val src = OrbitalHorizonRenderer.ORBITAL_HORIZON_AGSL
        val requiredUniforms = listOf(
            "uniform shader uEarthDay;",
            "uniform shader uEarthNight;",
            "uniform shader uEarthClouds;",
            "uniform float2 uResolution;",
            "uniform float2 uTexSize;",
            "uniform float2 uCloudSize;",
            "uniform float uTime;",
            "uniform float3 uCamPos;",
            "uniform float3 uCamFwd;",
            "uniform float3 uCamRight;",
            "uniform float3 uCamUp;",
            "uniform float3 uSunDir;",
            "uniform float3 uMoonDir;",
            "uniform float uGmst;",
            "uniform float uAtmosphere;",
            "uniform float uClouds;",
            "uniform float uStars;",
            "uniform float uAurora;",
        )
        val forbiddenTokens = listOf(
            "dFdx(", "dFdy(", "fwidth(", "vec2(", "vec3(", "vec4(", "gl_FragCoord", "gl_FragColor",
        )
        assertTrue(src.contains("half4 main(float2 fragCoord)"))
        for (u in requiredUniforms) {
            assertTrue("Orbital Horizon AGSL missing uniform: $u", src.contains(u))
        }
        for (bad in forbiddenTokens) {
            assertFalse("Orbital Horizon AGSL contains forbidden token: $bad", src.contains(bad))
        }
        val powLines = src.lines().filter { it.contains("pow(") && !it.trim().startsWith("//") }
        for (line in powLines) {
            assertTrue("Orbital Horizon AGSL has unguarded pow() base: ${line.trim()}", line.contains("pow(max("))
        }
        assertEquals("Orbital Horizon AGSL unbalanced braces", src.count { it == '{' }, src.count { it == '}' })
        assertEquals("Orbital Horizon AGSL unbalanced parens", src.count { it == '(' }, src.count { it == ')' })
    }
}
