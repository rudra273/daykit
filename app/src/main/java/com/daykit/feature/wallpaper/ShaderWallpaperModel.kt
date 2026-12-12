package com.daykit.feature.wallpaper

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import com.daykit.feature.weather.WeatherPrefs
import java.util.EnumMap
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Curated 3-stop + backdrop color palette for any procedural AGSL wallpaper.
 * Supports both pure OLED dark palettes and luminous light studio palettes.
 */
data class ShaderPalette(
    val id: String,
    val label: String,
    val swatchColor: Int,
    val colorA: FloatArray,
    val colorB: FloatArray,
    val colorC: FloatArray,
    val bgColor: FloatArray = floatArrayOf(0f, 0f, 0f),
    val isLight: Boolean = false,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ShaderPalette) return false
        return id == other.id
    }

    override fun hashCode(): Int = id.hashCode()
}

/**
 * Metadata and formatting for one normalized (0..1) live shader tuning parameter.
 */
data class ShaderParamSpec(
    val shortLabel: String,
    val sliderLabel: String,
    val defaultValue: Float,
    val formatValue: (Float) -> String,
)

/**
 * Persisted user configuration for any AGSL shader wallpaper preset.
 * All 6 parameters are stored in normalized [0f, 1f] range and mapped to
 * physical domains inside each shader and its Canvas fallback.
 */
data class ShaderWallpaperConfig(
    val paletteId: String,
    val p1: Float,
    val p2: Float,
    val p3: Float,
    val p4: Float,
    val p5: Float,
    val p6: Float,
) {
    fun clamped(): ShaderWallpaperConfig = copy(
        p1 = p1.coerceIn(0f, 1f),
        p2 = p2.coerceIn(0f, 1f),
        p3 = p3.coerceIn(0f, 1f),
        p4 = p4.coerceIn(0f, 1f),
        p5 = p5.coerceIn(0f, 1f),
        p6 = p6.coerceIn(0f, 1f),
    )

    fun paramValue(index: Int): Float = when (index) {
        0 -> p1
        1 -> p2
        2 -> p3
        3 -> p4
        4 -> p5
        5 -> p6
        else -> 0.5f
    }.coerceIn(0f, 1f)

    fun withParam(index: Int, value: Float): ShaderWallpaperConfig {
        val v = value.coerceIn(0f, 1f)
        return when (index) {
            0 -> copy(p1 = v)
            1 -> copy(p2 = v)
            2 -> copy(p3 = v)
            3 -> copy(p4 = v)
            4 -> copy(p5 = v)
            5 -> copy(p6 = v)
            else -> this
        }
    }
}

/**
 * Complete definition of a procedural AGSL live wallpaper preset:
 * palettes, 6 custom tuning sliders, GPU AGSL shader source, and Canvas fallback.
 */
data class ShaderWallpaperSpec(
    val preset: WallpaperPreset,
    val palettes: List<ShaderPalette>,
    val params: List<ShaderParamSpec>,
    val agslSource: String,
    val drawFallback: (
        canvas: Canvas,
        width: Float,
        height: Float,
        timeSeconds: Float,
        config: ShaderWallpaperConfig,
        palette: ShaderPalette,
        pageOffset: Float,
        solarProgress: Float,
    ) -> Unit,
    val usesWeatherUniforms: Boolean = false,
) {
    init {
        require(palettes.isNotEmpty()) { "ShaderWallpaperSpec(${preset.id}) must define at least one palette" }
        require(params.size == 6) { "ShaderWallpaperSpec(${preset.id}) must define exactly 6 parameters" }
    }

    fun defaultConfig(): ShaderWallpaperConfig = ShaderWallpaperConfig(
        paletteId = palettes.first().id,
        p1 = params[0].defaultValue.coerceIn(0f, 1f),
        p2 = params[1].defaultValue.coerceIn(0f, 1f),
        p3 = params[2].defaultValue.coerceIn(0f, 1f),
        p4 = params[3].defaultValue.coerceIn(0f, 1f),
        p5 = params[4].defaultValue.coerceIn(0f, 1f),
        p6 = params[5].defaultValue.coerceIn(0f, 1f),
    )

    fun resolvePalette(paletteId: String?): ShaderPalette =
        palettes.firstOrNull { it.id == paletteId } ?: palettes.first()
}

/**
 * Registry of all 8 studio procedural GPU AGSL live wallpaper specifications.
 * (Flagships Orbital Horizon and Singularity have dedicated astrophysics engines.)
 */
object ShaderWallpaperRegistry {

    private fun pct(v: Float): String = "${(v.coerceIn(0f, 1f) * 100f).roundToInt()}%"

    private fun scalePct(v: Float, minPct: Int = 60, maxPct: Int = 145): String =
        "${(minPct + (maxPct - minPct) * v.coerceIn(0f, 1f)).roundToInt()}%"

    private fun speedMult(v: Float, maxMult: Float = 2.0f): String =
        String.format(Locale.US, "%.1f×", v.coerceIn(0f, 1f) * maxMult)

    private fun offsetLabel(v: Float): String {
        val pct = ((v.coerceIn(0f, 1f) - 0.5f) * 44f).roundToInt()
        return when {
            abs(pct) <= 1 -> "Center"
            pct < 0 -> "Up ${-pct}%"
            else -> "Down $pct%"
        }
    }

    private fun angleDeg(v: Float, minDeg: Float, maxDeg: Float): String =
        "${(minDeg + (maxDeg - minDeg) * v.coerceIn(0f, 1f)).roundToInt()}°"

    private fun liveWeatherOrPct(v: Float): String {
        val c = v.coerceIn(0f, 1f)
        return if (c <= 0.04f) "Live" else pct(c)
    }

    private fun chladniModeLabel(v: Float): String {
        val modes = listOf("2:3", "3:5", "4:7", "3:7", "5:8")
        val idx = (v.coerceIn(0f, 0.999f) * modes.size).toInt().coerceIn(0, modes.lastIndex)
        return modes[idx]
    }

    val allSpecs: Map<WallpaperPreset, ShaderWallpaperSpec> = linkedMapOf(
        // 1. Fluted Prism — Lenticular Reeded Architectural Glass & Dispersion
        WallpaperPreset.LIVE_FLUTED_PRISM to ShaderWallpaperSpec(
            preset = WallpaperPreset.LIVE_FLUTED_PRISM,
            palettes = listOf(
                ShaderPalette(
                    id = "smoked_amber",
                    label = "Smoked Amber",
                    swatchColor = 0xFFFF9838.toInt(),
                    colorA = floatArrayOf(1.00f, 0.92f, 0.78f),
                    colorB = floatArrayOf(0.98f, 0.54f, 0.16f),
                    colorC = floatArrayOf(0.24f, 0.18f, 0.34f),
                    bgColor = floatArrayOf(0.014f, 0.012f, 0.020f),
                    isLight = false,
                ),
                ShaderPalette(
                    id = "frost_studio",
                    label = "Frost Glass",
                    swatchColor = 0xFF9AC8FF.toInt(),
                    colorA = floatArrayOf(1.00f, 1.00f, 1.00f),
                    colorB = floatArrayOf(0.42f, 0.72f, 1.00f),
                    colorC = floatArrayOf(0.86f, 0.62f, 0.96f),
                    bgColor = floatArrayOf(0.93f, 0.95f, 0.98f),
                    isLight = true,
                ),
                ShaderPalette(
                    id = "cobalt_prism",
                    label = "Cobalt",
                    swatchColor = 0xFF2C8CFF.toInt(),
                    colorA = floatArrayOf(0.88f, 0.98f, 1.00f),
                    colorB = floatArrayOf(0.16f, 0.58f, 1.00f),
                    colorC = floatArrayOf(0.14f, 0.12f, 0.48f),
                    bgColor = floatArrayOf(0.008f, 0.012f, 0.032f),
                    isLight = false,
                ),
                ShaderPalette(
                    id = "champagne_rib",
                    label = "Champagne",
                    swatchColor = 0xFFF2D2A8.toInt(),
                    colorA = floatArrayOf(1.00f, 0.98f, 0.94f),
                    colorB = floatArrayOf(0.94f, 0.72f, 0.50f),
                    colorC = floatArrayOf(0.82f, 0.66f, 0.68f),
                    bgColor = floatArrayOf(0.96f, 0.94f, 0.90f),
                    isLight = true,
                ),
                ShaderPalette(
                    id = "neon_vapor",
                    label = "Neon Vapor",
                    swatchColor = 0xFFE04CFF.toInt(),
                    colorA = floatArrayOf(0.56f, 0.98f, 1.00f),
                    colorB = floatArrayOf(0.92f, 0.28f, 0.94f),
                    colorC = floatArrayOf(0.16f, 0.24f, 0.72f),
                    bgColor = floatArrayOf(0.012f, 0.008f, 0.024f),
                    isLight = false,
                ),
            ),
            params = listOf(
                ShaderParamSpec("Ribs", "Flute Rib Density", 0.44f) { pct(it) },
                ShaderParamSpec("Refract", "Optical Refraction", 0.58f) { pct(it) },
                ShaderParamSpec("Prism", "RGB Dispersion", 0.64f) { pct(it) },
                ShaderParamSpec("Speed", "Light Drift Speed", 0.38f) { speedMult(it) },
                ShaderParamSpec("Frost", "Glass Diffusion", 0.30f) { pct(it) },
                ShaderParamSpec("Glow", "Specular Rim Sheen", 0.62f) { pct(it) },
            ),
            agslSource = OpticalArchitecturalWallpapers.FLUTED_PRISM_AGSL,
            drawFallback = OpticalArchitecturalWallpapers::drawFlutedPrismFallback,
        ),

        // 2. Chladni Plate — Acoustic Standing-Wave Sand Geometry
        WallpaperPreset.LIVE_CHLADNI_RESONANCE to ShaderWallpaperSpec(
            preset = WallpaperPreset.LIVE_CHLADNI_RESONANCE,
            palettes = listOf(
                ShaderPalette(
                    id = "brass_plate",
                    label = "Brass Plate",
                    swatchColor = 0xFFF2BE52.toInt(),
                    colorA = floatArrayOf(1.00f, 0.95f, 0.78f),
                    colorB = floatArrayOf(0.94f, 0.68f, 0.22f),
                    colorC = floatArrayOf(0.32f, 0.20f, 0.08f),
                    bgColor = floatArrayOf(0.014f, 0.012f, 0.010f),
                    isLight = false,
                ),
                ShaderPalette(
                    id = "phosphor_scope",
                    label = "Phosphor",
                    swatchColor = 0xFF28F0A0.toInt(),
                    colorA = floatArrayOf(0.88f, 1.00f, 0.94f),
                    colorB = floatArrayOf(0.14f, 0.92f, 0.58f),
                    colorC = floatArrayOf(0.04f, 0.30f, 0.22f),
                    bgColor = floatArrayOf(0.008f, 0.018f, 0.014f),
                    isLight = false,
                ),
                ShaderPalette(
                    id = "ivory_ink",
                    label = "Ivory Ink",
                    swatchColor = 0xFFEFECE4.toInt(),
                    colorA = floatArrayOf(0.88f, 0.34f, 0.18f),
                    colorB = floatArrayOf(0.16f, 0.18f, 0.24f),
                    colorC = floatArrayOf(0.38f, 0.40f, 0.46f),
                    bgColor = floatArrayOf(0.95f, 0.94f, 0.90f),
                    isLight = true,
                ),
                ShaderPalette(
                    id = "laser_cyan",
                    label = "Laser Cyan",
                    swatchColor = 0xFF2CE4FF.toInt(),
                    colorA = floatArrayOf(0.92f, 0.99f, 1.00f),
                    colorB = floatArrayOf(0.14f, 0.84f, 1.00f),
                    colorC = floatArrayOf(0.06f, 0.22f, 0.54f),
                    bgColor = floatArrayOf(0.008f, 0.012f, 0.024f),
                    isLight = false,
                ),
                ShaderPalette(
                    id = "rose_gold",
                    label = "Rose Gold",
                    swatchColor = 0xFFF48BA8.toInt(),
                    colorA = floatArrayOf(1.00f, 0.92f, 0.94f),
                    colorB = floatArrayOf(0.94f, 0.50f, 0.64f),
                    colorC = floatArrayOf(0.38f, 0.14f, 0.24f),
                    bgColor = floatArrayOf(0.016f, 0.010f, 0.016f),
                    isLight = false,
                ),
            ),
            params = listOf(
                ShaderParamSpec("Mode", "Harmonic Mode (m:n)", 0.24f) { chladniModeLabel(it) },
                ShaderParamSpec("Detail", "Frequency Zoom", 0.46f) { scalePct(it) },
                ShaderParamSpec("Morph", "Resonance Drift", 0.38f) { speedMult(it) },
                ShaderParamSpec("Grain", "Sand Crispness", 0.58f) { pct(it) },
                ShaderParamSpec("Glow", "Acoustic Aura", 0.56f) { pct(it) },
                ShaderParamSpec("Position", "Vertical Framing", 0.50f) { offsetLabel(it) },
            ),
            agslSource = OpticalArchitecturalWallpapers.CHLADNI_RESONANCE_AGSL,
            drawFallback = OpticalArchitecturalWallpapers::drawChladniResonanceFallback,
        ),

        // 3. Rain Glass — Atmospheric Raindrop Windowpane & Live Weather Bokeh
        WallpaperPreset.LIVE_RAIN_GLASS to ShaderWallpaperSpec(
            preset = WallpaperPreset.LIVE_RAIN_GLASS,
            palettes = listOf(
                ShaderPalette(
                    id = "midnight_rain",
                    label = "Midnight",
                    swatchColor = 0xFF3C8CE8.toInt(),
                    colorA = floatArrayOf(1.00f, 0.84f, 0.56f),
                    colorB = floatArrayOf(0.24f, 0.68f, 1.00f),
                    colorC = floatArrayOf(0.14f, 0.24f, 0.48f),
                    bgColor = floatArrayOf(0.014f, 0.020f, 0.038f),
                    isLight = false,
                ),
                ShaderPalette(
                    id = "neon_tokyo",
                    label = "Neon Tokyo",
                    swatchColor = 0xFFFF3E9D.toInt(),
                    colorA = floatArrayOf(0.32f, 0.96f, 1.00f),
                    colorB = floatArrayOf(1.00f, 0.24f, 0.64f),
                    colorC = floatArrayOf(0.28f, 0.16f, 0.62f),
                    bgColor = floatArrayOf(0.016f, 0.010f, 0.032f),
                    isLight = false,
                ),
                ShaderPalette(
                    id = "amber_dusk",
                    label = "Amber Dusk",
                    swatchColor = 0xFFFF963C.toInt(),
                    colorA = floatArrayOf(1.00f, 0.92f, 0.72f),
                    colorB = floatArrayOf(1.00f, 0.52f, 0.18f),
                    colorC = floatArrayOf(0.30f, 0.16f, 0.24f),
                    bgColor = floatArrayOf(0.022f, 0.014f, 0.022f),
                    isLight = false,
                ),
                ShaderPalette(
                    id = "forest_mist",
                    label = "Forest Mist",
                    swatchColor = 0xFF34C88E.toInt(),
                    colorA = floatArrayOf(0.86f, 1.00f, 0.92f),
                    colorB = floatArrayOf(0.20f, 0.78f, 0.56f),
                    colorC = floatArrayOf(0.08f, 0.28f, 0.26f),
                    bgColor = floatArrayOf(0.010f, 0.024f, 0.022f),
                    isLight = false,
                ),
                ShaderPalette(
                    id = "morning_drizzle",
                    label = "Morning Mist",
                    swatchColor = 0xFFC6DDF2.toInt(),
                    colorA = floatArrayOf(1.00f, 0.98f, 0.94f),
                    colorB = floatArrayOf(0.56f, 0.78f, 0.98f),
                    colorC = floatArrayOf(0.76f, 0.82f, 0.92f),
                    bgColor = floatArrayOf(0.86f, 0.90f, 0.95f),
                    isLight = true,
                ),
            ),
            params = listOf(
                ShaderParamSpec("Rain", "Rain / Live Weather", 0.58f) { liveWeatherOrPct(it) },
                ShaderParamSpec("Mist", "Glass Condensation", 0.54f) { pct(it) },
                ShaderParamSpec("Speed", "Drop Slide Speed", 0.46f) { speedMult(it) },
                ShaderParamSpec("Wind", "Wind Streak Tilt", 0.50f) { angleDeg(it, -24f, 24f) },
                ShaderParamSpec("Bokeh", "City Light Bokeh", 0.66f) { pct(it) },
                ShaderParamSpec("Optics", "Droplet Refraction", 0.68f) { pct(it) },
            ),
            agslSource = OpticalArchitecturalWallpapers.RAIN_GLASS_AGSL,
            drawFallback = OpticalArchitecturalWallpapers::drawRainGlassFallback,
            usesWeatherUniforms = true,
        ),

        // 8. Nebula Forge — Cinematic 3D Volumetric Deep-Space Nebula (JWST / Cosmic Cliffs)
        WallpaperPreset.LIVE_NEBULA_FORGE to ShaderWallpaperSpec(
            preset = WallpaperPreset.LIVE_NEBULA_FORGE,
            palettes = listOf(
                ShaderPalette(
                    id = "carina",
                    label = "Carina Cliffs",
                    swatchColor = 0xFFFF962E.toInt(),
                    colorA = floatArrayOf(1.00f, 0.96f, 0.88f),
                    colorB = floatArrayOf(1.00f, 0.54f, 0.14f),
                    colorC = floatArrayOf(0.10f, 0.58f, 0.92f),
                    bgColor = floatArrayOf(0.004f, 0.007f, 0.015f),
                ),
                ShaderPalette(
                    id = "orion",
                    label = "Orion Heart",
                    swatchColor = 0xFFBC42FF.toInt(),
                    colorA = floatArrayOf(1.00f, 0.94f, 1.00f),
                    colorB = floatArrayOf(0.78f, 0.24f, 0.98f),
                    colorC = floatArrayOf(0.12f, 0.68f, 1.00f),
                    bgColor = floatArrayOf(0.007f, 0.004f, 0.016f),
                ),
                ShaderPalette(
                    id = "pillars",
                    label = "Creation",
                    swatchColor = 0xFF28C8A4.toInt(),
                    colorA = floatArrayOf(1.00f, 0.95f, 0.84f),
                    colorB = floatArrayOf(0.96f, 0.50f, 0.16f),
                    colorC = floatArrayOf(0.08f, 0.72f, 0.62f),
                    bgColor = floatArrayOf(0.004f, 0.010f, 0.012f),
                ),
                ShaderPalette(
                    id = "veil",
                    label = "Veil Shock",
                    swatchColor = 0xFF34C4FF.toInt(),
                    colorA = floatArrayOf(0.95f, 0.98f, 1.00f),
                    colorB = floatArrayOf(0.14f, 0.78f, 1.00f),
                    colorC = floatArrayOf(0.98f, 0.20f, 0.34f),
                    bgColor = floatArrayOf(0.005f, 0.007f, 0.014f),
                ),
                ShaderPalette(
                    id = "rosette",
                    label = "Rosette",
                    swatchColor = 0xFFFF3868.toInt(),
                    colorA = floatArrayOf(1.00f, 0.92f, 0.88f),
                    colorB = floatArrayOf(0.98f, 0.22f, 0.44f),
                    colorC = floatArrayOf(0.18f, 0.36f, 0.96f),
                    bgColor = floatArrayOf(0.008f, 0.004f, 0.014f),
                ),
            ),
            params = listOf(
                ShaderParamSpec("Density", "Dust & Gas Contrast", 0.58f) { pct(it) },
                ShaderParamSpec("Drift", "3D Camera Drift", 0.42f) { speedMult(it) },
                ShaderParamSpec("Stars", "JWST Starfield", 0.68f) { pct(it) },
                ShaderParamSpec("Scale", "Canyon Focal Zoom", 0.50f) { scalePct(it) },
                ShaderParamSpec("Glow", "Ionization Brilliance", 0.64f) { pct(it) },
                ShaderParamSpec("Position", "Vertical Framing", 0.50f) { offsetLabel(it) },
            ),
            agslSource = CosmicShaderWallpapers.NEBULA_FORGE_AGSL,
            drawFallback = CosmicShaderWallpapers::drawNebulaForgeFallback,
        ),

        // 2. Ferrofluid — Magnetic Liquid Metal Orb
        WallpaperPreset.LIVE_FERROFLUID to ShaderWallpaperSpec(
            preset = WallpaperPreset.LIVE_FERROFLUID,
            palettes = listOf(
                ShaderPalette(
                    id = "obsidian_chrome",
                    label = "Obsidian",
                    swatchColor = 0xFF6B9BE8.toInt(),
                    colorA = floatArrayOf(0.96f, 0.98f, 1.00f),
                    colorB = floatArrayOf(0.32f, 0.56f, 0.92f),
                    colorC = floatArrayOf(0.08f, 0.12f, 0.22f),
                    bgColor = floatArrayOf(0.010f, 0.014f, 0.024f),
                    isLight = false,
                ),
                ShaderPalette(
                    id = "liquid_gold",
                    label = "Liquid Gold",
                    swatchColor = 0xFFF7B838.toInt(),
                    colorA = floatArrayOf(1.00f, 0.96f, 0.82f),
                    colorB = floatArrayOf(0.98f, 0.70f, 0.20f),
                    colorC = floatArrayOf(0.42f, 0.20f, 0.04f),
                    bgColor = floatArrayOf(0.018f, 0.014f, 0.008f),
                    isLight = false,
                ),
                ShaderPalette(
                    id = "oil_slick",
                    label = "Iridescent",
                    swatchColor = 0xFFBE58FF.toInt(),
                    colorA = floatArrayOf(0.42f, 0.96f, 1.00f),
                    colorB = floatArrayOf(0.78f, 0.34f, 1.00f),
                    colorC = floatArrayOf(1.00f, 0.38f, 0.62f),
                    bgColor = floatArrayOf(0.012f, 0.010f, 0.022f),
                    isLight = false,
                ),
                ShaderPalette(
                    id = "cobalt_mercury",
                    label = "Cobalt",
                    swatchColor = 0xFF2E86FF.toInt(),
                    colorA = floatArrayOf(0.84f, 0.96f, 1.00f),
                    colorB = floatArrayOf(0.18f, 0.52f, 1.00f),
                    colorC = floatArrayOf(0.08f, 0.14f, 0.48f),
                    bgColor = floatArrayOf(0.010f, 0.018f, 0.046f),
                    isLight = false,
                ),
                ShaderPalette(
                    id = "pearl_silver",
                    label = "Studio Pearl",
                    swatchColor = 0xFFDCE2EE.toInt(),
                    colorA = floatArrayOf(1.00f, 1.00f, 1.00f),
                    colorB = floatArrayOf(0.44f, 0.52f, 0.66f),
                    colorC = floatArrayOf(0.72f, 0.76f, 0.86f),
                    bgColor = floatArrayOf(0.92f, 0.94f, 0.97f),
                    isLight = true,
                ),
            ),
            params = listOf(
                ShaderParamSpec("Size", "Orb Size", 0.52f) { scalePct(it) },
                ShaderParamSpec("Spikes", "Magnetic Spikes", 0.58f) { pct(it) },
                ShaderParamSpec("Speed", "Viscosity Flow", 0.45f) { speedMult(it) },
                ShaderParamSpec("Light", "Key Light Angle", 0.40f) { angleDeg(it, 0f, 360f) },
                ShaderParamSpec("Sheen", "Chrome Reflectivity", 0.65f) { pct(it) },
                ShaderParamSpec("Position", "Vertical Position", 0.50f) { offsetLabel(it) },
            ),
            agslSource = MaterialShaderWallpapers.FERROFLUID_AGSL,
            drawFallback = MaterialShaderWallpapers::drawFerrofluidFallback,
        ),

        // 4. Pulsar — Rotating Neutron Star & Dipole Magnetic Field
        WallpaperPreset.LIVE_PULSAR to ShaderWallpaperSpec(
            preset = WallpaperPreset.LIVE_PULSAR,
            palettes = listOf(
                ShaderPalette(
                    id = "crab_cyan",
                    label = "Crab Cyan",
                    swatchColor = 0xFF24D8FF.toInt(),
                    colorA = floatArrayOf(0.92f, 0.99f, 1.00f),
                    colorB = floatArrayOf(0.14f, 0.84f, 1.00f),
                    colorC = floatArrayOf(0.08f, 0.24f, 0.72f),
                ),
                ShaderPalette(
                    id = "magnetar",
                    label = "Magnetar",
                    swatchColor = 0xFFB050FF.toInt(),
                    colorA = floatArrayOf(0.98f, 0.92f, 1.00f),
                    colorB = floatArrayOf(0.68f, 0.30f, 1.00f),
                    colorC = floatArrayOf(1.00f, 0.24f, 0.68f),
                ),
                ShaderPalette(
                    id = "solar_beacon",
                    label = "Solar Flare",
                    swatchColor = 0xFFFFA828.toInt(),
                    colorA = floatArrayOf(1.00f, 0.97f, 0.86f),
                    colorB = floatArrayOf(1.00f, 0.64f, 0.16f),
                    colorC = floatArrayOf(0.64f, 0.14f, 0.04f),
                ),
                ShaderPalette(
                    id = "crimson_xray",
                    label = "X-Ray",
                    swatchColor = 0xFFFF3258.toInt(),
                    colorA = floatArrayOf(1.00f, 0.90f, 0.94f),
                    colorB = floatArrayOf(1.00f, 0.18f, 0.34f),
                    colorC = floatArrayOf(0.40f, 0.08f, 0.48f),
                ),
                ShaderPalette(
                    id = "emerald_pulse",
                    label = "Emerald",
                    swatchColor = 0xFF2AEBA4.toInt(),
                    colorA = floatArrayOf(0.92f, 1.00f, 0.96f),
                    colorB = floatArrayOf(0.16f, 0.92f, 0.64f),
                    colorC = floatArrayOf(0.04f, 0.34f, 0.42f),
                ),
            ),
            params = listOf(
                ShaderParamSpec("Size", "Core & Field Scale", 0.50f) { scalePct(it) },
                ShaderParamSpec("Tilt", "Jet Axis Angle", 0.36f) { angleDeg(it, -65f, 65f) },
                ShaderParamSpec("Spin", "Beacon Spin Rate", 0.50f) { speedMult(it) },
                ShaderParamSpec("Field", "Dipole Field Lines", 0.64f) { pct(it) },
                ShaderParamSpec("Glow", "Relativistic Glow", 0.60f) { pct(it) },
                ShaderParamSpec("Position", "Vertical Position", 0.50f) { offsetLabel(it) },
            ),
            agslSource = CosmicShaderWallpapers.PULSAR_AGSL,
            drawFallback = CosmicShaderWallpapers::drawPulsarFallback,
        ),

        // 5. Abyssal Glow — Bioluminescent Deep-Sea Jellyfish
        WallpaperPreset.LIVE_ABYSSAL_GLOW to ShaderWallpaperSpec(
            preset = WallpaperPreset.LIVE_ABYSSAL_GLOW,
            palettes = listOf(
                ShaderPalette(
                    id = "electric_cyan",
                    label = "Electric Cyan",
                    swatchColor = 0xFF20DEFF.toInt(),
                    colorA = floatArrayOf(0.92f, 1.00f, 1.00f),
                    colorB = floatArrayOf(0.12f, 0.86f, 1.00f),
                    colorC = floatArrayOf(0.12f, 0.30f, 0.92f),
                    bgColor = floatArrayOf(0.004f, 0.012f, 0.030f),
                ),
                ShaderPalette(
                    id = "moon_violet",
                    label = "Moon Jelly",
                    swatchColor = 0xFFB85CFF.toInt(),
                    colorA = floatArrayOf(0.98f, 0.94f, 1.00f),
                    colorB = floatArrayOf(0.72f, 0.36f, 1.00f),
                    colorC = floatArrayOf(1.00f, 0.30f, 0.72f),
                    bgColor = floatArrayOf(0.012f, 0.006f, 0.026f),
                ),
                ShaderPalette(
                    id = "coral_gold",
                    label = "Comb Gold",
                    swatchColor = 0xFFFF8838.toInt(),
                    colorA = floatArrayOf(1.00f, 0.96f, 0.86f),
                    colorB = floatArrayOf(1.00f, 0.54f, 0.22f),
                    colorC = floatArrayOf(0.84f, 0.16f, 0.36f),
                    bgColor = floatArrayOf(0.016f, 0.008f, 0.014f),
                ),
                ShaderPalette(
                    id = "ghost_white",
                    label = "Ghost Bell",
                    swatchColor = 0xFFAEDDF8.toInt(),
                    colorA = floatArrayOf(1.00f, 1.00f, 1.00f),
                    colorB = floatArrayOf(0.68f, 0.88f, 0.98f),
                    colorC = floatArrayOf(0.20f, 0.36f, 0.58f),
                    bgColor = floatArrayOf(0.006f, 0.010f, 0.020f),
                ),
                ShaderPalette(
                    id = "deep_emerald",
                    label = "Emerald Sea",
                    swatchColor = 0xFF24EAAC.toInt(),
                    colorA = floatArrayOf(0.90f, 1.00f, 0.96f),
                    colorB = floatArrayOf(0.14f, 0.92f, 0.66f),
                    colorC = floatArrayOf(0.06f, 0.44f, 0.62f),
                    bgColor = floatArrayOf(0.004f, 0.018f, 0.022f),
                ),
            ),
            params = listOf(
                ShaderParamSpec("Size", "Jellyfish Size", 0.52f) { scalePct(it) },
                ShaderParamSpec("Pulse", "Swimming Rhythm", 0.48f) { speedMult(it) },
                ShaderParamSpec("Filaments", "Trailing Tentacles", 0.64f) { pct(it) },
                ShaderParamSpec("Plankton", "Bioluminescent Dust", 0.52f) { pct(it) },
                ShaderParamSpec("Glow", "Bell Radiance", 0.62f) { pct(it) },
                ShaderParamSpec("Position", "Vertical Depth", 0.44f) { offsetLabel(it) },
            ),
            agslSource = MaterialShaderWallpapers.ABYSSAL_GLOW_AGSL,
            drawFallback = MaterialShaderWallpapers::drawAbyssalGlowFallback,
        ),

        // 8. Topo Pulse — Living Elevation Contours
        WallpaperPreset.LIVE_TOPO_PULSE to ShaderWallpaperSpec(
            preset = WallpaperPreset.LIVE_TOPO_PULSE,
            palettes = listOf(
                ShaderPalette(
                    id = "amber_radar",
                    label = "Amber Radar",
                    swatchColor = 0xFFFF8620.toInt(),
                    colorA = floatArrayOf(1.00f, 0.88f, 0.54f),
                    colorB = floatArrayOf(1.00f, 0.48f, 0.12f),
                    colorC = floatArrayOf(0.36f, 0.12f, 0.04f),
                    bgColor = floatArrayOf(0.018f, 0.018f, 0.022f),
                    isLight = false,
                ),
                ShaderPalette(
                    id = "arctic_cyan",
                    label = "Arctic Cyan",
                    swatchColor = 0xFF20D4FF.toInt(),
                    colorA = floatArrayOf(0.88f, 0.98f, 1.00f),
                    colorB = floatArrayOf(0.12f, 0.84f, 1.00f),
                    colorC = floatArrayOf(0.05f, 0.22f, 0.44f),
                    bgColor = floatArrayOf(0.014f, 0.022f, 0.038f),
                    isLight = false,
                ),
                ShaderPalette(
                    id = "mint_matrix",
                    label = "Mint Vector",
                    swatchColor = 0xFF24E48A.toInt(),
                    colorA = floatArrayOf(0.86f, 1.00f, 0.92f),
                    colorB = floatArrayOf(0.14f, 0.90f, 0.54f),
                    colorC = floatArrayOf(0.04f, 0.28f, 0.18f),
                    bgColor = floatArrayOf(0.010f, 0.022f, 0.018f),
                    isLight = false,
                ),
                ShaderPalette(
                    id = "obsidian_mono",
                    label = "Obsidian",
                    swatchColor = 0xFFA2A8B4.toInt(),
                    colorA = floatArrayOf(0.98f, 0.98f, 1.00f),
                    colorB = floatArrayOf(0.58f, 0.62f, 0.68f),
                    colorC = floatArrayOf(0.20f, 0.22f, 0.26f),
                    bgColor = floatArrayOf(0.014f, 0.014f, 0.018f),
                    isLight = false,
                ),
                ShaderPalette(
                    id = "paper_ink",
                    label = "Draft Paper",
                    swatchColor = 0xFFEAE6DC.toInt(),
                    colorA = floatArrayOf(0.90f, 0.34f, 0.20f),
                    colorB = floatArrayOf(0.20f, 0.38f, 0.72f),
                    colorC = floatArrayOf(0.42f, 0.45f, 0.52f),
                    bgColor = floatArrayOf(0.95f, 0.94f, 0.90f),
                    isLight = true,
                ),
            ),
            params = listOf(
                ShaderParamSpec("Density", "Contour Levels", 0.52f) { pct(it) },
                ShaderParamSpec("Relief", "Terrain Steepness", 0.55f) { pct(it) },
                ShaderParamSpec("Speed", "Terrain Wave Speed", 0.42f) { speedMult(it) },
                ShaderParamSpec("Weight", "Line Weight", 0.46f) { pct(it) },
                ShaderParamSpec("Pulse", "Elevation Lidar Wave", 0.62f) { pct(it) },
                ShaderParamSpec("Scale", "Map Zoom", 0.50f) { scalePct(it) },
            ),
            agslSource = MaterialShaderWallpapers.TOPO_PULSE_AGSL,
            drawFallback = MaterialShaderWallpapers::drawTopoPulseFallback,
        ),
    )

    fun specFor(preset: WallpaperPreset): ShaderWallpaperSpec? = allSpecs[preset]
}

/**
 * Persists per-preset [ShaderWallpaperConfig] inside [WeatherPrefs.prefs] so
 * [WeatherGlassWallpaperService] picks up live palette & slider edits immediately.
 */
object ShaderWallpaperPrefs {

    private fun key(preset: WallpaperPreset, field: String): String = "sw_${preset.id}_$field"

    fun load(context: Context, preset: WallpaperPreset): ShaderWallpaperConfig {
        val spec = ShaderWallpaperRegistry.specFor(preset)
            ?: return ShaderWallpaperConfig("", 0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f)
        val def = spec.defaultConfig()
        val p = WeatherPrefs.prefs(context)
        val rawPal = p.getString(key(preset, "pal"), def.paletteId)
        val resolvedPal = spec.resolvePalette(rawPal).id
        return ShaderWallpaperConfig(
            paletteId = resolvedPal,
            p1 = p.getFloat(key(preset, "p1"), def.p1),
            p2 = p.getFloat(key(preset, "p2"), def.p2),
            p3 = p.getFloat(key(preset, "p3"), def.p3),
            p4 = p.getFloat(key(preset, "p4"), def.p4),
            p5 = p.getFloat(key(preset, "p5"), def.p5),
            p6 = p.getFloat(key(preset, "p6"), def.p6),
        ).clamped()
    }

    fun loadAll(context: Context): Map<WallpaperPreset, ShaderWallpaperConfig> =
        ShaderWallpaperRegistry.allSpecs.keys.associateWith { load(context, it) }

    fun save(context: Context, preset: WallpaperPreset, config: ShaderWallpaperConfig) {
        val c = config.clamped()
        WeatherPrefs.prefs(context).edit()
            .putString(key(preset, "pal"), c.paletteId)
            .putFloat(key(preset, "p1"), c.p1)
            .putFloat(key(preset, "p2"), c.p2)
            .putFloat(key(preset, "p3"), c.p3)
            .putFloat(key(preset, "p4"), c.p4)
            .putFloat(key(preset, "p5"), c.p5)
            .putFloat(key(preset, "p6"), c.p6)
            .apply()
    }

    fun reset(context: Context, preset: WallpaperPreset): ShaderWallpaperConfig {
        val spec = ShaderWallpaperRegistry.specFor(preset)
            ?: return ShaderWallpaperConfig("", 0.5f, 0.5f, 0.5f, 0.5f, 0.5f, 0.5f)
        val def = spec.defaultConfig()
        save(context, preset, def)
        return def
    }
}

/**
 * Shared GPU AGSL [RuntimeShader] + Canvas fallback dispatcher for all procedural
 * shader wallpapers. Compiles each AGSL shader lazily per thread and isolates failures
 * per preset so a driver issue never disrupts other wallpapers.
 */
object ShaderWallpaperRenderer {
    private const val TAG = "ShaderWallpaperRenderer"

    private val failedPresets = ConcurrentHashMap<WallpaperPreset, Boolean>()

    private val shaderPaintLocal = object : ThreadLocal<Paint>() {
        override fun initialValue(): Paint = Paint(Paint.ANTI_ALIAS_FLAG)
    }

    fun draw(
        canvas: Canvas,
        preset: WallpaperPreset,
        width: Float,
        height: Float,
        timeSeconds: Float,
        config: ShaderWallpaperConfig? = null,
        pageOffset: Float = 0.5f,
        solarProgress: Float = 0.36f,
        weatherIntensity: Float = 0.58f,
        weatherWind: Float = 0.25f,
        isNight: Boolean = false,
    ) {
        if (width <= 1f || height <= 1f) return
        val spec = ShaderWallpaperRegistry.specFor(preset) ?: return
        val safeConfig = (config ?: spec.defaultConfig()).clamped()
        val palette = spec.resolvePalette(safeConfig.paletteId)
        val safePage = pageOffset.coerceIn(0f, 1f)
        val safeSolar = solarProgress.coerceIn(0f, 1f)
        val safeWeather = weatherIntensity.coerceIn(0f, 1f)
        val safeWind = weatherWind.coerceIn(0f, 1f)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            canvas.isHardwareAccelerated &&
            failedPresets[preset] != true
        ) {
            if (ShaderWallpaperApi33.draw(
                    canvas = canvas,
                    spec = spec,
                    width = width,
                    height = height,
                    timeSeconds = timeSeconds,
                    config = safeConfig,
                    palette = palette,
                    pageOffset = safePage,
                    weatherIntensity = safeWeather,
                    weatherWind = safeWind,
                    isNight = isNight,
                    paintLocal = shaderPaintLocal,
                )
            ) {
                return
            }
            failedPresets[preset] = true
        }
        spec.drawFallback(canvas, width, height, timeSeconds, safeConfig, palette, safePage, safeSolar)
    }

    /** Outlined into its own API 33 class so ART on API 31–32 never rejects ShaderWallpaperRenderer verification. */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private object ShaderWallpaperApi33 {
        private val runtimeShadersLocal = object : ThreadLocal<EnumMap<WallpaperPreset, RuntimeShader>>() {
            override fun initialValue(): EnumMap<WallpaperPreset, RuntimeShader> = EnumMap(WallpaperPreset::class.java)
        }

        fun draw(
            canvas: Canvas,
            spec: ShaderWallpaperSpec,
            width: Float,
            height: Float,
            timeSeconds: Float,
            config: ShaderWallpaperConfig,
            palette: ShaderPalette,
            pageOffset: Float,
            weatherIntensity: Float,
            weatherWind: Float,
            isNight: Boolean,
            paintLocal: ThreadLocal<Paint>,
        ): Boolean {
            return try {
                val map = runtimeShadersLocal.get()!!
                var shader = map[spec.preset]
                if (shader == null) {
                    shader = RuntimeShader(spec.agslSource)
                    map[spec.preset] = shader
                }
                shader.setFloatUniform("uResolution", width, height)
                shader.setFloatUniform("uTime", timeSeconds % 3600f)
                shader.setFloatUniform("uPageOffset", pageOffset)
                shader.setFloatUniform("uP1", config.p1)
                shader.setFloatUniform("uP2", config.p2)
                shader.setFloatUniform("uP3", config.p3)
                shader.setFloatUniform("uP4", config.p4)
                shader.setFloatUniform("uP5", config.p5)
                shader.setFloatUniform("uP6", config.p6)
                shader.setFloatUniform("uColorA", palette.colorA[0], palette.colorA[1], palette.colorA[2])
                shader.setFloatUniform("uColorB", palette.colorB[0], palette.colorB[1], palette.colorB[2])
                shader.setFloatUniform("uColorC", palette.colorC[0], palette.colorC[1], palette.colorC[2])
                shader.setFloatUniform("uBgColor", palette.bgColor[0], palette.bgColor[1], palette.bgColor[2])
                shader.setFloatUniform("uIsLight", if (palette.isLight) 1f else 0f)
                if (spec.usesWeatherUniforms) {
                    shader.setFloatUniform("uWeatherIntensity", weatherIntensity)
                    shader.setFloatUniform("uWeatherWind", weatherWind)
                    shader.setFloatUniform("uIsNight", if (isNight) 1f else 0f)
                }

                val paint = paintLocal.get()!!
                paint.shader = shader
                canvas.drawRect(0f, 0f, width, height, paint)
                true
            } catch (t: Throwable) {
                Log.w(TAG, "AGSL RuntimeShader failed for ${spec.preset.id}, using Canvas fallback", t)
                false
            }
        }
    }
}

// =============================================================================
// Shared Fallback Color & Star Helpers (used by Cosmic & Material fallbacks)
// =============================================================================

internal fun shaderRgbToColor(rgb: FloatArray): Int = Color.rgb(
    (rgb[0].coerceIn(0f, 1f) * 255f).toInt(),
    (rgb[1].coerceIn(0f, 1f) * 255f).toInt(),
    (rgb[2].coerceIn(0f, 1f) * 255f).toInt(),
)

internal fun shaderWithAlpha(color: Int, alpha: Int): Int =
    Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

internal fun shaderLerpRgb(a: FloatArray, b: FloatArray, t: Float): Int {
    val k = t.coerceIn(0f, 1f)
    return Color.rgb(
        ((a[0] + (b[0] - a[0]) * k).coerceIn(0f, 1f) * 255f).toInt(),
        ((a[1] + (b[1] - a[1]) * k).coerceIn(0f, 1f) * 255f).toInt(),
        ((a[2] + (b[2] - a[2]) * k).coerceIn(0f, 1f) * 255f).toInt(),
    )
}

internal fun shaderFract(x: Float): Float = x - floor(x)

internal fun drawFallbackStarfield(
    canvas: Canvas,
    w: Float,
    h: Float,
    density: Float,
    seed: Float = 1.0f,
    excludeCx: Float = -1000f,
    excludeCy: Float = -1000f,
    excludeRadius: Float = 0f,
) {
    if (density <= 0.02f) return
    val minDim = min(w, h)
    val count = (52f * density).toInt().coerceIn(8, 68)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    for (i in 0 until count) {
        val hx = shaderFract(sin(i * 127.1f + seed * 19.3f) * 43758.5453f)
        val hy = shaderFract(sin(i * 269.5f + seed * 37.7f) * 43758.5453f)
        val sx = hx * w
        val sy = hy * h
        if (excludeRadius > 0f) {
            val dx = sx - excludeCx
            val dy = sy - excludeCy
            if (sqrt(dx * dx + dy * dy) < excludeRadius) continue
        }
        val r = (minDim * (0.0013f + (i % 3) * 0.0005f)).coerceIn(0.7f, 2.3f)
        p.color = Color.argb((85 + (i * 41) % 145).coerceIn(60, 235), 226, 238, 255)
        canvas.drawCircle(sx, sy, r, p)
    }
}
