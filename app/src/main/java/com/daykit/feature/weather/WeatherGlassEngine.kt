package com.daykit.feature.weather

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Process-wide cache of procedural FBM volumetric cloud puff bitmaps.
 * Generated lazily (and ideally warmed up off the main thread via [warmUp]) so neither
 * Compose screens, Live Wallpaper engines, nor Home Screen widgets stall on FBM noise loops.
 */
object WeatherCloudPuffCache {
    @Volatile
    private var cached: List<Bitmap>? = null
    private val lock = Any()

    fun getOrNull(): List<Bitmap>? = cached?.takeIf { list -> list.all { !it.isRecycled } }

    fun getOrCreateBlocking(): List<Bitmap> {
        getOrNull()?.let { return it }
        synchronized(lock) {
            getOrNull()?.let { return it }
            val built = listOf(101, 277, 509).map { seed -> createProceduralCloudPuff(96, seed) }
            cached = built
            return built
        }
    }

    suspend fun warmUp(): List<Bitmap> {
        getOrNull()?.let { return it }
        return withContext(Dispatchers.Default) { getOrCreateBlocking() }
    }

    private fun createProceduralCloudPuff(size: Int, seed: Int): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(size * size)
        val half = size * 0.5f
        for (y in 0 until size) {
            val ny = (y - half) / half
            for (x in 0 until size) {
                val nx = (x - half) / half
                val dist = sqrt(nx * nx + ny * ny)
                if (dist >= 1f) continue

                val fx = (x.toFloat() / size) * 4.0f
                val fy = (y.toFloat() / size) * 4.0f
                val fbm = valueNoise2D(fx, fy, seed) * 0.56f +
                    valueNoise2D(fx * 2.0f + 11.3f, fy * 2.0f + 7.1f, seed + 17) * 0.28f +
                    valueNoise2D(fx * 4.0f + 23.7f, fy * 4.0f + 19.4f, seed + 43) * 0.16f

                val radial = smoothstep(1.0f, 0.18f, dist)
                val density = ((radial * (0.58f + 0.72f * fbm)) - 0.14f).coerceIn(0f, 1f)
                val alpha = (density * density * 255f).toInt().coerceIn(0, 255)
                pixels[y * size + x] = (alpha shl 24) or 0x00FFFFFF
            }
        }
        bmp.setPixels(pixels, 0, size, 0, 0, size, size)
        return bmp
    }

    private fun valueNoise2D(x: Float, y: Float, seed: Int): Float {
        val xi = floor(x).toInt()
        val yi = floor(y).toInt()
        val xf = x - xi
        val yf = y - yi
        val u = xf * xf * (3f - 2f * xf)
        val v = yf * yf * (3f - 2f * yf)
        val a = hash2D(xi, yi, seed)
        val b = hash2D(xi + 1, yi, seed)
        val c = hash2D(xi, yi + 1, seed)
        val d = hash2D(xi + 1, yi + 1, seed)
        val x1 = a + (b - a) * u
        val x2 = c + (d - c) * u
        return x1 + (x2 - x1) * v
    }

    private fun hash2D(x: Int, y: Int, seed: Int): Float {
        var h = x * 374761393 + y * 668265263 + seed * 1442695041
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0x7FFFFFFF).toFloat() / 0x7FFFFFFF.toFloat()
    }
}

/**
 * Shared 60fps zero-allocation atmospheric weather physics engine (clouds, rain/snow,
 * floor-contour splashes, ripples, condensation beads, and distant thunderstorm flashes).
 */
class WeatherPhysicsEngine(
    maxRaindrops: Int = 160,
    maxSplashes: Int = 220,
    maxRipples: Int = 30,
) {
    class CloudPuff(
        var x: Float,
        val y: Float,
        val scaleX: Float,
        val scaleY: Float,
        val speed: Float,
        val layer: Int,
        val variant: Int,
        val minIntensity: Float,
        val alphaScale: Float,
        val bobSpeed: Float,
        val phase: Float,
    )

    class PrecipDrop {
        var active = false
        var x = 0f
        var y = 0f
        var spawnY = 0f
        var vx = 0f
        var vy = 0f
        var length = 22f
        var thickness = 1.6f
        var alpha = 0.7f
        var depth = 1f
        var phase = 0f
    }

    class SplashParticle {
        var active = false
        var x = 0f
        var y = 0f
        var vx = 0f
        var vy = 0f
        var radius = 1.6f
        var alpha = 0.85f
        var age = 0f
        var maxAge = 0.45f
        var bounced = false
    }

    class ImpactRipple {
        var active = false
        var x = 0f
        var y = 0f
        var age = 0f
        var maxAge = 0.25f
        var maxRadius = 10f
    }

    class FloorBead(
        val normX: Float,
        val heightOffset: Float,
        val radius: Float,
        val alpha: Float,
        val minIntensity: Float,
        val shimmerSpeed: Float,
        val phase: Float,
    )

    private val rng = Random(42)

    var width = 600f
        private set
    var height = 600f
        private set
    var cornerRadius = 120f
        private set
    var elapsed = 0f
        private set
    var lightningFlash = 0f
        private set

    val clouds: Array<CloudPuff>
    val drops = Array(maxRaindrops) { PrecipDrop() }
    val splashes = Array(maxSplashes) { SplashParticle() }
    val ripples = Array(maxRipples) { ImpactRipple() }
    val beads: Array<FloorBead>

    private var spawnAcc = 0f
    private var ambientAcc = 0f
    private var splashCursor = 0
    private var rippleCursor = 0
    private var nextLightningAt = 3.2f

    init {
        val list = mutableListOf<CloudPuff>()
        val underbellySpecs = arrayOf(
            floatArrayOf(0.18f, 0.22f, 0.34f, 0.22f, 0.20f),
            floatArrayOf(0.46f, 0.24f, 0.38f, 0.24f, 0.16f),
            floatArrayOf(0.74f, 0.23f, 0.36f, 0.24f, 0.06f),
            floatArrayOf(0.95f, 0.20f, 0.32f, 0.22f, 0.26f),
            floatArrayOf(0.32f, 0.29f, 0.34f, 0.20f, 0.45f),
            floatArrayOf(0.64f, 0.30f, 0.36f, 0.21f, 0.40f),
        )
        underbellySpecs.forEachIndexed { idx, s ->
            list += CloudPuff(
                x = s[0], y = s[1], scaleX = s[2], scaleY = s[3],
                speed = 0.014f + (idx % 3) * 0.005f, layer = 0, variant = idx,
                minIntensity = s[4], alphaScale = 0.92f,
                bobSpeed = 0.45f + (idx % 4) * 0.12f, phase = idx * 1.3f,
            )
        }

        val midSpecs = arrayOf(
            floatArrayOf(0.14f, 0.12f, 0.32f, 0.22f, 0.22f),
            floatArrayOf(0.38f, 0.14f, 0.35f, 0.23f, 0.18f),
            floatArrayOf(0.62f, 0.15f, 0.34f, 0.24f, 0.04f),
            floatArrayOf(0.80f, 0.17f, 0.32f, 0.23f, 0.04f),
            floatArrayOf(0.98f, 0.13f, 0.30f, 0.21f, 0.28f),
            floatArrayOf(0.55f, 0.21f, 0.35f, 0.22f, 0.32f),
        )
        midSpecs.forEachIndexed { idx, s ->
            list += CloudPuff(
                x = s[0], y = s[1], scaleX = s[2], scaleY = s[3],
                speed = 0.019f + (idx % 3) * 0.006f, layer = 1, variant = idx + 1,
                minIntensity = s[4], alphaScale = 0.90f,
                bobSpeed = 0.55f + (idx % 3) * 0.14f, phase = idx * 0.9f + 0.4f,
            )
        }

        val topSpecs = arrayOf(
            floatArrayOf(0.54f, 0.14f, 0.22f, 0.17f, 0.03f),
            floatArrayOf(0.69f, 0.11f, 0.26f, 0.20f, 0.03f),
            floatArrayOf(0.81f, 0.15f, 0.21f, 0.16f, 0.05f),
            floatArrayOf(0.22f, 0.08f, 0.28f, 0.19f, 0.20f),
            floatArrayOf(0.44f, 0.07f, 0.30f, 0.19f, 0.25f),
        )
        topSpecs.forEachIndexed { idx, s ->
            list += CloudPuff(
                x = s[0], y = s[1], scaleX = s[2], scaleY = s[3],
                speed = 0.024f + (idx % 3) * 0.007f, layer = 2, variant = idx + 2,
                minIntensity = s[4], alphaScale = 0.96f,
                bobSpeed = 0.65f + (idx % 3) * 0.15f, phase = idx * 1.7f,
            )
        }
        clouds = list.toTypedArray()

        beads = Array(84) { i ->
            val bias = rng.nextFloat() * rng.nextFloat()
            FloorBead(
                normX = 0.06f + rng.nextFloat() * 0.88f,
                heightOffset = 3f + bias * 42f,
                radius = 1.1f + rng.nextFloat() * 2.2f,
                alpha = 0.35f + rng.nextFloat() * 0.60f,
                minIntensity = 0.18f + (i.toFloat() / 84f) * 0.60f,
                shimmerSpeed = 2.0f + rng.nextFloat() * 4.2f,
                phase = rng.nextFloat() * (PI.toFloat() * 2f),
            )
        }
    }

    fun updateBounds(w: Float, h: Float, r: Float) {
        width = w.coerceAtLeast(1f)
        height = h.coerceAtLeast(1f)
        cornerRadius = r.coerceIn(1f, min(w, h) * 0.5f)
    }

    fun bottomFloorY(x: Float): Float {
        val r = cornerRadius
        val cx = x.coerceIn(0f, width)
        return when {
            cx < r -> {
                val dx = r - cx
                height - r + sqrt((r * r - dx * dx).coerceAtLeast(0f))
            }
            cx > width - r -> {
                val dx = cx - (width - r)
                height - r + sqrt((r * r - dx * dx).coerceAtLeast(0f))
            }
            else -> height
        }
    }

    fun step(
        dt: Float,
        intensity: Float,
        windStrength: Float,
        kind: WeatherVisualKind = WeatherApiClient.intensityToVisualKind(intensity),
    ) {
        elapsed += dt
        val isSnow = kind == WeatherVisualKind.SNOW
        val isStorm = kind == WeatherVisualKind.THUNDERSTORM
        val hasPrecip = isSnow || kind == WeatherVisualKind.DRIZZLE ||
            kind == WeatherVisualKind.RAIN || kind == WeatherVisualKind.HEAVY_RAIN || isStorm
        val rainFactor = if (hasPrecip) smoothstep(0.08f, 1.0f, intensity.coerceAtLeast(if (isSnow) 0.45f else 0f)) else 0f

        // Occasional distant lightning flash during thunderstorms
        if (isStorm) {
            if (elapsed >= nextLightningAt) {
                lightningFlash = 0.72f + rng.nextFloat() * 0.28f
                nextLightningAt = elapsed + 2.6f + rng.nextFloat() * 4.5f
            } else {
                lightningFlash = (lightningFlash - dt * 4.2f).coerceAtLeast(0f)
            }
        } else {
            lightningFlash = 0f
        }

        val drift = 0.35f + windStrength * 2.5f
        for (i in clouds.indices) {
            val c = clouds[i]
            c.x += c.speed * drift * dt
            if (c.x > 1.38f) c.x -= 1.76f
        }

        if (rainFactor > 0.01f) {
            val rate = if (isSnow) {
                lerpF(18f, 75f, rainFactor)
            } else {
                lerpF(14f, 220f, rainFactor * rainFactor * 0.65f + rainFactor * 0.35f)
            }
            spawnAcc += rate * dt
            val count = spawnAcc.toInt().coerceAtMost(12)
            spawnAcc -= count
            repeat(count) { spawnDrop(rainFactor, windStrength, isSnow) }

            if (!isSnow) {
                val ambRate = lerpF(4f, 54f, rainFactor * rainFactor)
                ambientAcc += ambRate * dt
                val ambCount = ambientAcc.toInt().coerceAtMost(4)
                ambientAcc -= ambCount
                repeat(ambCount) {
                    val rx = width * (0.08f + rng.nextFloat() * 0.84f)
                    spawnSplash(rx, bottomFloorY(rx) - 2f, rainFactor, windStrength, isAmbient = true)
                }
            }
        } else {
            spawnAcc = 0f
            ambientAcc = 0f
        }

        for (i in drops.indices) {
            val d = drops[i]
            if (!d.active) continue
            if (isSnow) {
                val sway = sin(elapsed * 2.2f + d.phase) * width * 0.06f
                d.x += (d.vx + sway) * dt
                d.y += d.vy * dt
            } else {
                val targetVx = (windStrength * 1.15f - 0.10f) * d.vy * 0.42f
                d.vx += (targetVx - d.vx) * (dt * 7f).coerceAtMost(1f)
                d.x += d.vx * dt
                d.y += d.vy * dt
            }

            if (d.x < -width * 0.25f || d.x > width * 1.25f) {
                d.active = false
                continue
            }
            val floorY = bottomFloorY(d.x)
            if (d.y >= floorY - 2f) {
                d.active = false
                if (!isSnow && rainFactor > 0.05f && d.x in 4f..(width - 4f)) {
                    val burst = if (rainFactor < 0.35f) 1 else if (rainFactor < 0.7f) 2 else 3
                    repeat(burst) { spawnSplash(d.x, floorY - 2f, rainFactor, windStrength, false, d.depth) }
                    if (d.depth > 0.62f && rng.nextFloat() < 0.4f) {
                        val rip = ripples[rippleCursor++ % ripples.size]
                        rip.active = true
                        rip.x = d.x
                        rip.y = floorY - 2f
                        rip.age = 0f
                        rip.maxAge = 0.20f + rng.nextFloat() * 0.14f
                        rip.maxRadius = 8f + rng.nextFloat() * 11f * rainFactor
                    }
                }
            }
        }

        val gravity = height * 1.18f
        val windPush = (windStrength - 0.15f) * width * 0.45f
        for (i in splashes.indices) {
            val p = splashes[i]
            if (!p.active) continue
            p.age += dt
            if (p.age >= p.maxAge) {
                p.active = false
                continue
            }
            p.vx += (windPush * 0.35f - p.vx * 1.4f) * dt
            p.vy += gravity * dt
            p.x += p.vx * dt
            p.y += p.vy * dt
            val floorY = bottomFloorY(p.x)
            if (p.y >= floorY - p.radius) {
                p.y = floorY - p.radius
                if (!p.bounced && p.vy > 45f) {
                    p.vy = -p.vy * 0.30f
                    p.vx *= 0.65f
                    p.bounced = true
                } else {
                    p.vy = 0f
                    p.vx *= 0.85f
                }
            }
        }

        for (i in ripples.indices) {
            val r = ripples[i]
            if (!r.active) continue
            r.age += dt
            if (r.age >= r.maxAge) r.active = false
        }
    }

    private fun spawnDrop(rainFactor: Float, wind: Float, isSnow: Boolean) {
        val drop = drops.firstOrNull { !it.active } ?: return
        val depth = 0.35f + rng.nextFloat() * 0.65f
        if (isSnow) {
            val vy = height * lerpF(0.14f, 0.32f, depth)
            val vx = (wind - 0.18f) * width * 0.22f
            drop.active = true
            drop.x = rng.nextFloat() * width
            drop.y = height * (0.04f + rng.nextFloat() * 0.18f)
            drop.spawnY = drop.y
            drop.vx = vx
            drop.vy = vy
            drop.depth = depth
            drop.length = 0f
            drop.thickness = (height * 0.0045f + height * 0.0065f * depth).coerceIn(1.8f, 6.5f)
            drop.alpha = 0.45f + 0.50f * depth
            drop.phase = rng.nextFloat() * (PI.toFloat() * 2f)
        } else {
            val vy = height * lerpF(0.95f, 1.85f, rainFactor) * (0.62f + 0.56f * depth)
            val vx = (wind * 1.15f - 0.10f) * vy * 0.42f
            val upwind = max(0f, vx / vy * height * 0.85f)
            drop.active = true
            drop.x = rng.nextFloat() * (width + upwind * 1.2f) - upwind
            drop.y = height * (0.04f + rng.nextFloat() * 0.19f)
            drop.spawnY = drop.y
            drop.vx = vx
            drop.vy = vy
            drop.depth = depth
            drop.length = height * lerpF(0.036f, 0.088f, rainFactor) * (0.55f + 0.65f * depth)
            drop.thickness = lerpF(1.3f, 2.7f, rainFactor) * (0.55f + 0.60f * depth)
            drop.alpha = (0.30f + 0.62f * depth) * lerpF(0.55f, 1.0f, rainFactor)
            drop.phase = 0f
        }
    }

    private fun spawnSplash(
        x: Float,
        y: Float,
        rainFactor: Float,
        wind: Float,
        isAmbient: Boolean,
        depth: Float = 0.7f,
    ) {
        val p = splashes[splashCursor++ % splashes.size]
        val scale = if (isAmbient) 0.55f else 1.0f
        p.active = true
        p.x = x + (rng.nextFloat() * 6f - 3f)
        p.y = y - rng.nextFloat() * 3f
        p.vx = width * lerpF(0.10f, 0.24f, rainFactor) * (rng.nextFloat() * 2f - 1f) * scale +
            (wind - 0.15f) * width * 0.16f
        p.vy = -height * lerpF(0.14f, 0.42f, rainFactor) * (0.45f + rng.nextFloat() * 0.85f) * scale
        p.radius = lerpF(1.3f, 2.8f, rng.nextFloat()) * (0.65f + 0.45f * depth)
        p.alpha = 0.48f + rng.nextFloat() * 0.48f
        p.age = 0f
        p.maxAge = (0.24f + rng.nextFloat() * 0.36f) * lerpF(0.8f, 1.25f, rainFactor)
        p.bounced = false
    }
}

/**
 * Unified, low-allocation Android Canvas renderer for the Glass Weather Cube.
 * Used identically by:
 *  - Canvas -> Daily Widgets gallery preview card
 *  - Canvas -> Weather Glass Studio (60fps live physics)
 *  - Canvas -> Wallpaper Studio preview slot
 *  - WeatherGlassWallpaperService (60fps live wallpaper)
 *  - WeatherGlassWidgetProvider (Home Screen AppWidget)
 */
class WeatherGlassRenderer {
    private val sansMedium: Typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val sansBold: Typeface = Typeface.create("sans-serif", Typeface.BOLD)
    private val sansSemiBold: Typeface = Typeface.create("sans-serif", Typeface.BOLD)

    private val skyPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val sunGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val veilPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cloudPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val mistPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val streakPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.4f
    }
    private val innerGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tempRect = RectF()
    private val clipPath = Path()

    private var cachedBlurSize = -1f
    private var cachedBlurFilter: BlurMaskFilter? = null
    private var lastCloudColor = Int.MIN_VALUE
    private var lastCloudFilter: PorterDuffColorFilter? = null

    /** Draws the atmospheric sky, clouds, precipitation, and frosted glass optics into `[0, 0, s, s]`. */
    fun drawLiveBackdropAndAtmosphere(
        canvas: Canvas,
        s: Float,
        cornerRadius: Float,
        intensity: Float,
        kind: WeatherVisualKind,
        isNight: Boolean,
        engine: WeatherPhysicsEngine,
        puffs: List<Bitmap>?,
        transparentOverWallpaper: Boolean,
    ) {
        val t = intensity.coerceIn(0f, 1f)
        drawSky(canvas, s, t, kind, isNight, transparentOverWallpaper, engine.lightningFlash)
        if (!puffs.isNullOrEmpty()) {
            drawLiveClouds(canvas, s, t, kind, isNight, engine, puffs)
        }
        if (kind == WeatherVisualKind.FOG) {
            drawFogLayers(canvas, s, isNight, engine.elapsed)
        }
        drawLivePrecipitation(canvas, s, t, kind, engine)
        drawGlassOptics(canvas, s, cornerRadius, t)
    }

    /** Draws city, temperature, condition icon, label, and H/L inside `[0, 0, s, s]`. */
    fun drawTextAndIcon(
        canvas: Canvas,
        s: Float,
        city: String,
        tempText: String,
        conditionLabel: String,
        highLowText: String,
        kind: WeatherVisualKind,
        isNight: Boolean,
        windStrength: Float,
        elapsedSec: Float,
    ) {
        val padX = s * 0.11f
        val shadowR = s * 0.02f
        val shadowDy = s * 0.008f
        val shadowColor = Color.argb(95, 0, 0, 0)

        textPaint.setShadowLayer(shadowR, 0f, shadowDy, shadowColor)
        textPaint.color = Color.argb(242, 255, 255, 255)
        textPaint.textSize = s * 0.078f
        textPaint.typeface = sansMedium
        canvas.drawText(ellipsize(city, textPaint, s - padX * 2f), padX, s * 0.205f, textPaint)

        textPaint.color = Color.WHITE
        textPaint.textSize = s * 0.212f
        textPaint.typeface = sansSemiBold
        canvas.drawText(tempText, padX - s * 0.008f, s * 0.415f, textPaint)

        val iconSize = s * 0.138f
        val iconCx = padX + iconSize * 0.46f
        val iconCy = s * 0.545f + iconSize * 0.48f
        WeatherIcons.drawConditionIcon(
            canvas = canvas,
            cx = iconCx,
            cy = iconCy,
            size = iconSize,
            kind = kind,
            isNight = isNight,
            windStrength = windStrength,
            elapsedSec = elapsedSec,
        )

        textPaint.color = Color.WHITE
        textPaint.textSize = s * 0.082f
        textPaint.typeface = sansBold
        canvas.drawText(ellipsize(conditionLabel, textPaint, s - padX * 2f), padX, s * 0.775f, textPaint)

        textPaint.color = Color.argb(232, 255, 255, 255)
        textPaint.textSize = s * 0.068f
        textPaint.typeface = sansMedium
        canvas.drawText(highLowText, padX, s * 0.885f, textPaint)
    }

    /**
     * Draws a complete, deterministic static Glass Weather Cube inside [rect]
     * (used by Home Screen widget, Daily Gallery card, and Wallpaper Studio preview).
     */
    fun drawStaticCube(
        canvas: Canvas,
        rect: RectF,
        snapshot: WeatherSnapshot,
        useFahrenheit: Boolean,
        transparentOverWallpaper: Boolean,
        puffs: List<Bitmap>? = WeatherCloudPuffCache.getOrNull(),
        nowMillis: Long = System.currentTimeMillis(),
    ) {
        val s = min(rect.width(), rect.height())
        if (s <= 1f) return
        val cr = s * 0.22f
        val t = snapshot.intensity.coerceIn(0f, 1f)
        val wind = snapshot.windStrength.coerceIn(0f, 1f)
        val kind = snapshot.visualKind
        val isNight = snapshot.isNight(nowMillis)

        canvas.save()
        clipPath.reset()
        clipPath.addRoundRect(rect.left, rect.top, rect.left + s, rect.top + s, cr, cr, Path.Direction.CW)
        canvas.clipPath(clipPath)
        canvas.translate(rect.left, rect.top)

        drawSky(canvas, s, t, kind, isNight, transparentOverWallpaper, lightningFlash = 0f)
        if (!puffs.isNullOrEmpty()) {
            drawStaticClouds(canvas, s, t, kind, isNight, puffs)
        }
        if (kind == WeatherVisualKind.FOG) {
            drawFogLayers(canvas, s, isNight, elapsed = 0f)
        }
        drawStaticPrecipitation(canvas, s, cr, t, wind, kind)
        drawGlassOptics(canvas, s, cr, t)

        val unit = snapshot.unitSymbol(useFahrenheit)
        drawTextAndIcon(
            canvas = canvas,
            s = s,
            city = snapshot.city,
            tempText = "${snapshot.displayTemp(useFahrenheit)}$unit",
            conditionLabel = snapshot.conditionLabel,
            highLowText = "H:${snapshot.displayHigh(useFahrenheit)}°  L:${snapshot.displayLow(useFahrenheit)}°",
            kind = kind,
            isNight = isNight,
            windStrength = wind,
            elapsedSec = -1f,
        )
        canvas.restore()
    }

    private fun drawSky(
        canvas: Canvas,
        s: Float,
        t: Float,
        kind: WeatherVisualKind,
        isNight: Boolean,
        transparent: Boolean,
        lightningFlash: Float,
    ) {
        val skyTop = if (isNight) {
            when {
                t < 0.35f -> lerpColor(0xFF0E1B3A.toInt(), 0xFF172235.toInt(), t / 0.35f)
                else -> lerpColor(0xFF172235.toInt(), 0xFF090D14.toInt(), (t - 0.35f) / 0.65f)
            }
        } else {
            when (kind) {
                WeatherVisualKind.SNOW -> 0xFF5D7694.toInt()
                WeatherVisualKind.FOG -> 0xFF7B8B9C.toInt()
                else -> when {
                    t < 0.33f -> lerpColor(0xFF3E9BFF.toInt(), 0xFF6B7987.toInt(), t / 0.33f)
                    t < 0.66f -> lerpColor(0xFF6B7987.toInt(), 0xFF28313B.toInt(), (t - 0.33f) / 0.33f)
                    else -> lerpColor(0xFF28313B.toInt(), 0xFF10151C.toInt(), (t - 0.66f) / 0.34f)
                }
            }
        }

        val topAlpha = if (transparent) lerpF(0.32f, 0.76f, t) else lerpF(0.84f, 0.94f, t)
        val midAlpha = if (transparent) lerpF(0.14f, 0.44f, t) else lerpF(0.74f, 0.88f, t)
        val botAlpha = if (transparent) lerpF(0.14f, 0.36f, t) else lerpF(0.68f, 0.84f, t)
        val midColor = if (isNight) 0xFF0C1322.toInt() else lerpColor(0xFF1E4C80.toInt(), 0xFF10161F.toInt(), t)
        val botColor = if (isNight) 0xFF111B30.toInt() else lerpColor(0xFF264970.toInt(), 0xFF0C1118.toInt(), t)
        val rimMist = if (isNight) 0xFF7D9AC8.toInt() else 0xFFD8E4F0.toInt()

        skyPaint.shader = LinearGradient(
            0f, 0f, 0f, s,
            intArrayOf(
                withAlpha(skyTop, (topAlpha * 255).toInt()),
                withAlpha(midColor, (midAlpha * 255).toInt()),
                withAlpha(botColor, (botAlpha * 255).toInt()),
                withAlpha(rimMist, (lerpF(0.08f, 0.25f, t) * 255).toInt()),
            ),
            floatArrayOf(0f, 0.42f, 0.80f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, s, s, skyPaint)

        // Clear sky accent: sunlit radial halo by day, crisp subtle stars by night
        val clearFactor = 1f - smoothstep(0.0f, 0.32f, t)
        if (clearFactor > 0.02f) {
            if (isNight) {
                for (i in STAR_COORDS.indices) {
                    val st = STAR_COORDS[i]
                    dotPaint.color = Color.argb((st[2] * clearFactor * 220f).toInt().coerceIn(0, 255), 232, 240, 255)
                    canvas.drawCircle(st[0] * s, st[1] * s, (s * st[3]).coerceAtLeast(1f), dotPaint)
                }
            } else {
                sunGlowPaint.shader = RadialGradient(
                    s * 0.76f, s * 0.16f, (s * 0.72f).coerceAtLeast(1f),
                    intArrayOf(
                        Color.argb((0.36f * clearFactor * 255).toInt(), 156, 220, 255),
                        Color.argb((0.14f * clearFactor * 255).toInt(), 76, 163, 255),
                        Color.TRANSPARENT,
                    ),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP,
                )
                canvas.drawRect(0f, 0f, s, s, sunGlowPaint)
            }
        }

        // Subtle lightning illumination on storm flash
        if (lightningFlash > 0.01f) {
            veilPaint.color = Color.argb((lightningFlash * 95f).toInt().coerceIn(0, 120), 220, 236, 255)
            canvas.drawRect(0f, 0f, s, s, veilPaint)
        } else if (transparent) {
            veilPaint.color = Color.argb((lerpF(0.11f, 0.06f, t) * 255).toInt(), 255, 255, 255)
            canvas.drawRect(0f, 0f, s, s, veilPaint)
        }
    }

    private fun drawLiveClouds(
        canvas: Canvas,
        s: Float,
        t: Float,
        kind: WeatherVisualKind,
        isNight: Boolean,
        engine: WeatherPhysicsEngine,
        puffs: List<Bitmap>,
    ) {
        val effectiveT = when (kind) {
            WeatherVisualKind.SNOW -> max(t, 0.45f)
            WeatherVisualKind.FOG -> max(t, 0.35f)
            WeatherVisualKind.PARTLY_CLOUDY -> max(t, 0.16f)
            WeatherVisualKind.CLOUDY -> max(t, 0.28f)
            else -> t
        }
        val (highlight, mid, shadow) = cloudPalette(effectiveT, isNight, kind == WeatherVisualKind.SNOW)
        for (i in engine.clouds.indices) {
            val c = engine.clouds[i]
            val vis = smoothstep(c.minIntensity - 0.14f, c.minIntensity + 0.18f, effectiveT)
            if (vis <= 0.01f) continue

            val bmp = puffs[c.variant % puffs.size]
            val color = when (c.layer) {
                0 -> shadow
                1 -> mid
                else -> highlight
            }
            val alpha = when (c.layer) {
                0 -> lerpF(0.28f, 0.86f, effectiveT)
                1 -> lerpF(0.72f, 0.84f, effectiveT)
                else -> lerpF(0.90f, 0.66f, effectiveT)
            } * c.alphaScale * vis

            val cx = c.x * s
            val cy = (c.y + sin(engine.elapsed * c.bobSpeed + c.phase) * 0.009f) * s
            val rx = c.scaleX * s * lerpF(0.88f, 1.16f, effectiveT)
            val ry = c.scaleY * s * lerpF(0.86f, 1.14f, effectiveT)

            tempRect.set(cx - rx, cy - ry, cx + rx, cy + ry)
            applyCloudTint(color, alpha)
            canvas.drawBitmap(bmp, null, tempRect, cloudPaint)
        }
    }

    private fun drawStaticClouds(
        canvas: Canvas,
        s: Float,
        t: Float,
        kind: WeatherVisualKind,
        isNight: Boolean,
        puffs: List<Bitmap>,
    ) {
        val effectiveT = when (kind) {
            WeatherVisualKind.SNOW -> max(t, 0.45f)
            WeatherVisualKind.FOG -> max(t, 0.35f)
            WeatherVisualKind.PARTLY_CLOUDY -> max(t, 0.16f)
            WeatherVisualKind.CLOUDY -> max(t, 0.28f)
            else -> t
        }
        val (highlight, mid, shadow) = cloudPalette(effectiveT, isNight, kind == WeatherVisualKind.SNOW)
        for (i in STATIC_CLOUDS.indices) {
            val c = STATIC_CLOUDS[i]
            val vis = smoothstep(c[5] - 0.12f, c[5] + 0.18f, effectiveT)
            if (vis <= 0.01f) continue
            val layer = c[4].toInt()
            val color = when (layer) {
                0 -> shadow
                1 -> mid
                else -> highlight
            }
            val alpha = when (layer) {
                0 -> lerpF(0.25f, 0.86f, effectiveT)
                1 -> lerpF(0.72f, 0.84f, effectiveT)
                else -> lerpF(0.92f, 0.65f, effectiveT)
            } * vis
            val cx = c[0] * s
            val cy = c[1] * s
            val rx = c[2] * s * lerpF(0.90f, 1.14f, effectiveT)
            val ry = c[3] * s * lerpF(0.90f, 1.14f, effectiveT)
            tempRect.set(cx - rx, cy - ry, cx + rx, cy + ry)
            applyCloudTint(color, alpha)
            canvas.drawBitmap(puffs[i % puffs.size], null, tempRect, cloudPaint)
        }
    }

    private fun drawFogLayers(canvas: Canvas, s: Float, isNight: Boolean, elapsed: Float) {
        val fogBase = if (isNight) 0xFF9EB0C8.toInt() else 0xFFEBF2FA.toInt()
        val shift = sin(elapsed * 0.35f) * s * 0.04f
        mistPaint.shader = LinearGradient(
            0f, s * 0.22f + shift, 0f, s,
            intArrayOf(
                Color.TRANSPARENT,
                withAlpha(fogBase, if (isNight) 58 else 96),
                withAlpha(fogBase, if (isNight) 72 else 118),
                withAlpha(fogBase, if (isNight) 45 else 82),
            ),
            floatArrayOf(0f, 0.38f, 0.72f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, s * 0.20f, s, s, mistPaint)
    }

    private fun drawLivePrecipitation(
        canvas: Canvas,
        s: Float,
        t: Float,
        kind: WeatherVisualKind,
        engine: WeatherPhysicsEngine,
    ) {
        val isSnow = kind == WeatherVisualKind.SNOW
        val rainFactor = if (isSnow) 0.75f else smoothstep(0.08f, 1.0f, t)
        if (rainFactor <= 0.005f) return

        val mistH = s * lerpF(0.10f, 0.24f, rainFactor)
        mistPaint.shader = LinearGradient(
            0f, s - mistH, 0f, s,
            Color.TRANSPARENT,
            Color.argb((0.22f * rainFactor * 255).toInt(), 255, 255, 255),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, s - mistH, s, s, mistPaint)

        if (isSnow) {
            for (i in engine.drops.indices) {
                val flake = engine.drops[i]
                if (!flake.active) continue
                val emerge = smoothstep(flake.spawnY, flake.spawnY + s * 0.08f, flake.y)
                val alpha = (flake.alpha * emerge).coerceIn(0f, 0.95f)
                if (alpha <= 0.01f) continue
                dotPaint.color = Color.argb((alpha * 255).toInt(), 248, 252, 255)
                canvas.drawCircle(flake.x, flake.y, flake.thickness, dotPaint)
            }
            return
        }

        for (i in engine.drops.indices) {
            val drop = engine.drops[i]
            if (!drop.active) continue
            val emerge = smoothstep(drop.spawnY, drop.spawnY + s * 0.09f, drop.y)
            val alpha = (drop.alpha * emerge * rainFactor).coerceIn(0f, 0.92f)
            if (alpha <= 0.01f) continue

            val speed = hypot(drop.vx.toDouble(), drop.vy.toDouble()).toFloat().coerceAtLeast(1f)
            val tailX = drop.x - (drop.vx / speed) * drop.length
            val tailY = drop.y - (drop.vy / speed) * drop.length

            streakPaint.color = Color.argb((alpha * 0.42f * 255).toInt(), 242, 247, 255)
            streakPaint.strokeWidth = drop.thickness * 1.45f
            canvas.drawLine(tailX, tailY, drop.x, drop.y, streakPaint)

            streakPaint.color = Color.argb((alpha * 0.92f * 255).toInt(), 255, 255, 255)
            streakPaint.strokeWidth = drop.thickness
            canvas.drawLine(lerpF(tailX, drop.x, 0.45f), lerpF(tailY, drop.y, 0.45f), drop.x, drop.y, streakPaint)
        }

        for (i in engine.ripples.indices) {
            val rip = engine.ripples[i]
            if (!rip.active) continue
            val frac = (rip.age / rip.maxAge).coerceIn(0f, 1f)
            val alpha = ((1f - frac) * 0.55f * rainFactor * 255).toInt().coerceIn(0, 160)
            val rx = lerpF(2.2f, rip.maxRadius, frac)
            val ry = rx * 0.34f
            ripplePaint.color = Color.argb(alpha, 255, 255, 255)
            canvas.drawOval(rip.x - rx, rip.y - ry, rip.x + rx, rip.y + ry, ripplePaint)
        }

        for (i in engine.splashes.indices) {
            val p = engine.splashes[i]
            if (!p.active) continue
            val frac = (p.age / p.maxAge).coerceIn(0f, 1f)
            val alpha = ((1f - frac * frac) * p.alpha * rainFactor).coerceIn(0f, 0.95f)
            if (alpha <= 0.01f) continue
            dotPaint.color = Color.argb((alpha * 255).toInt(), 255, 255, 255)
            canvas.drawCircle(p.x, p.y, p.radius, dotPaint)
        }

        for (i in engine.beads.indices) {
            val b = engine.beads[i]
            val vis = smoothstep(b.minIntensity, b.minIntensity + 0.25f, t)
            if (vis <= 0.01f) continue
            val shimmer = 0.62f + 0.38f * sin(engine.elapsed * b.shimmerSpeed + b.phase)
            val x = b.normX * s
            val y = engine.bottomFloorY(x) - b.heightOffset * lerpF(0.45f, 1.35f, rainFactor)
            val alpha = (b.alpha * shimmer * vis).coerceIn(0f, 0.92f)
            dotPaint.color = Color.argb((alpha * 255).toInt(), 255, 255, 255)
            canvas.drawCircle(x, y, b.radius * lerpF(0.75f, 1.15f, rainFactor), dotPaint)
        }
    }

    private fun drawStaticPrecipitation(
        canvas: Canvas,
        s: Float,
        cornerRadius: Float,
        t: Float,
        wind: Float,
        kind: WeatherVisualKind,
    ) {
        val isSnow = kind == WeatherVisualKind.SNOW
        val hasPrecip = isSnow || kind == WeatherVisualKind.DRIZZLE ||
            kind == WeatherVisualKind.RAIN || kind == WeatherVisualKind.HEAVY_RAIN ||
            kind == WeatherVisualKind.THUNDERSTORM
        if (!hasPrecip) return

        val rainFactor = if (isSnow) 0.75f else smoothstep(0.08f, 1.0f, t)
        if (rainFactor <= 0.01f) return
        val rng = Random(77)

        val mistH = s * lerpF(0.10f, 0.24f, rainFactor)
        mistPaint.shader = LinearGradient(
            0f, s - mistH, 0f, s,
            Color.TRANSPARENT,
            Color.argb((0.22f * rainFactor * 255).toInt(), 255, 255, 255),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, s - mistH, s, s, mistPaint)

        if (isSnow) {
            for (i in 0 until 54) {
                val depth = 0.35f + rng.nextFloat() * 0.65f
                val x = rng.nextFloat() * s
                val y = s * (0.14f + rng.nextFloat() * 0.80f)
                val r = (s * 0.0045f + s * 0.006f * depth).coerceIn(1.5f, 5.5f)
                dotPaint.color = Color.argb(((0.45f + 0.50f * depth) * 255).toInt(), 248, 252, 255)
                canvas.drawCircle(x, y, r, dotPaint)
            }
            return
        }

        val dropCount = lerpF(14f, 84f, rainFactor).roundToInt()
        val slantRatio = (wind * 1.1f - 0.08f) * 0.42f
        val norm = hypot(slantRatio.toDouble(), 1.0).toFloat()
        for (i in 0 until dropCount) {
            val depth = 0.35f + rng.nextFloat() * 0.65f
            val x = rng.nextFloat() * s
            val y = s * (0.14f + rng.nextFloat() * 0.80f)
            val len = s * lerpF(0.04f, 0.09f, rainFactor) * (0.55f + 0.65f * depth)
            val dx = (slantRatio / norm) * len
            val dy = (1f / norm) * len
            val alpha = ((0.28f + 0.60f * depth) * rainFactor * 255).toInt().coerceIn(0, 235)
            streakPaint.color = Color.argb(alpha, 244, 249, 255)
            streakPaint.strokeWidth = lerpF(1.3f, 2.8f, rainFactor) * (0.55f + 0.55f * depth)
            canvas.drawLine(x - dx, y - dy, x, y, streakPaint)
        }

        val splashCount = lerpF(16f, 96f, rainFactor).roundToInt()
        for (i in 0 until splashCount) {
            val localX = s * (0.06f + rng.nextFloat() * 0.88f)
            val floorY = when {
                localX < cornerRadius -> {
                    val dx = cornerRadius - localX
                    s - cornerRadius + sqrt((cornerRadius * cornerRadius - dx * dx).coerceAtLeast(0f))
                }
                localX > s - cornerRadius -> {
                    val dx = localX - (s - cornerRadius)
                    s - cornerRadius + sqrt((cornerRadius * cornerRadius - dx * dx).coerceAtLeast(0f))
                }
                else -> s
            }
            val bias = rng.nextFloat() * rng.nextFloat()
            val y = floorY - (4f + bias * s * lerpF(0.06f, 0.15f, rainFactor))
            val r = (1.4f + rng.nextFloat() * 2.8f) * lerpF(0.75f, 1.15f, rainFactor)
            val alpha = ((0.35f + rng.nextFloat() * 0.60f) * rainFactor * 255).toInt().coerceIn(0, 240)
            dotPaint.color = Color.argb(alpha, 255, 255, 255)
            canvas.drawCircle(localX, y, r, dotPaint)
        }
    }

    private fun drawGlassOptics(canvas: Canvas, s: Float, cr: Float, t: Float) {
        val blurRadius = (s * 0.045f).coerceAtLeast(1f)
        if (kotlin.math.abs(cachedBlurSize - blurRadius) > 0.5f) {
            cachedBlurSize = blurRadius
            cachedBlurFilter = BlurMaskFilter(blurRadius, BlurMaskFilter.Blur.NORMAL)
        }
        innerGlowPaint.strokeWidth = s * 0.055f
        innerGlowPaint.color = Color.argb((lerpF(0.26f, 0.20f, t) * 255).toInt(), 255, 255, 255)
        innerGlowPaint.maskFilter = cachedBlurFilter
        canvas.drawRoundRect(0f, 0f, s, s, cr, cr, innerGlowPaint)

        rimPaint.strokeWidth = (s * 0.0085f).coerceIn(1.4f, 3.6f)
        rimPaint.shader = LinearGradient(
            0f, 0f, s, s,
            intArrayOf(
                Color.argb(190, 255, 255, 255),
                Color.argb(58, 255, 255, 255),
                Color.argb(148, 255, 255, 255),
            ),
            floatArrayOf(0f, 0.5f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawRoundRect(0f, 0f, s, s, cr, cr, rimPaint)
    }

    private fun applyCloudTint(color: Int, alpha: Float) {
        if (color != lastCloudColor || lastCloudFilter == null) {
            lastCloudColor = color
            lastCloudFilter = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
        }
        cloudPaint.colorFilter = lastCloudFilter
        cloudPaint.alpha = (alpha.coerceIn(0f, 1f) * 255f).toInt()
    }

    private fun cloudPalette(t: Float, isNight: Boolean, isSnow: Boolean): Triple<Int, Int, Int> {
        if (isSnow) {
            return if (isNight) {
                Triple(0xFF9EB0C6.toInt(), 0xFF47576C.toInt(), 0xFF1A2433.toInt())
            } else {
                Triple(0xFFF4F8FC.toInt(), 0xFFB8C7D8.toInt(), 0xFF6B7F94.toInt())
            }
        }
        if (isNight) {
            return Triple(
                lerpColor(0xFF8FA4C2.toInt(), 0xFF5A6778.toInt(), t),
                lerpColor(0xFF3A4960.toInt(), 0xFF1A222D.toInt(), t),
                lerpColor(0xFF162033.toInt(), 0xFF070A0F.toInt(), t),
            )
        }
        return Triple(
            lerpColor(0xFFFFFFFF.toInt(), 0xFF9AA4AF.toInt(), t),
            lerpColor(0xFFE9EEF5.toInt(), 0xFF1D232A.toInt(), t),
            lerpColor(0xFF9EB0C4.toInt(), 0xFF070A0E.toInt(), t),
        )
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText("${text.substring(0, end)}…") > maxWidth) {
            end--
        }
        return "${text.substring(0, end)}…"
    }

    private companion object {
        // (xFrac, yFrac, brightness, radiusFrac)
        val STAR_COORDS = arrayOf(
            floatArrayOf(0.68f, 0.14f, 0.90f, 0.0055f),
            floatArrayOf(0.84f, 0.22f, 0.72f, 0.0042f),
            floatArrayOf(0.56f, 0.26f, 0.58f, 0.0038f),
            floatArrayOf(0.78f, 0.34f, 0.85f, 0.0050f),
            floatArrayOf(0.89f, 0.44f, 0.62f, 0.0036f),
            floatArrayOf(0.64f, 0.48f, 0.55f, 0.0035f),
            floatArrayOf(0.45f, 0.16f, 0.48f, 0.0034f),
            floatArrayOf(0.72f, 0.58f, 0.68f, 0.0042f),
            floatArrayOf(0.86f, 0.66f, 0.52f, 0.0034f),
        )

        // (x, y, rx, ry, layer, minT)
        val STATIC_CLOUDS = arrayOf(
            floatArrayOf(0.24f, 0.22f, 0.34f, 0.22f, 0f, 0.20f),
            floatArrayOf(0.54f, 0.25f, 0.38f, 0.24f, 0f, 0.14f),
            floatArrayOf(0.78f, 0.23f, 0.34f, 0.23f, 0f, 0.04f),
            floatArrayOf(0.20f, 0.12f, 0.32f, 0.22f, 1f, 0.20f),
            floatArrayOf(0.48f, 0.15f, 0.36f, 0.23f, 1f, 0.15f),
            floatArrayOf(0.72f, 0.16f, 0.34f, 0.23f, 1f, 0.04f),
            floatArrayOf(0.56f, 0.14f, 0.22f, 0.17f, 2f, 0.03f),
            floatArrayOf(0.71f, 0.11f, 0.26f, 0.20f, 2f, 0.03f),
            floatArrayOf(0.83f, 0.15f, 0.20f, 0.16f, 2f, 0.05f),
            floatArrayOf(0.32f, 0.08f, 0.28f, 0.18f, 2f, 0.22f),
        )
    }
}

internal fun lerpF(a: Float, b: Float, t: Float): Float = a + (b - a) * t.coerceIn(0f, 1f)

internal fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val v = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return v * v * (3f - 2f * v)
}

internal fun lerpColor(c1: Int, c2: Int, t: Float): Int {
    val f = t.coerceIn(0f, 1f)
    val a = lerpF(Color.alpha(c1).toFloat(), Color.alpha(c2).toFloat(), f).roundToInt()
    val r = lerpF(Color.red(c1).toFloat(), Color.red(c2).toFloat(), f).roundToInt()
    val g = lerpF(Color.green(c1).toFloat(), Color.green(c2).toFloat(), f).roundToInt()
    val b = lerpF(Color.blue(c1).toFloat(), Color.blue(c2).toFloat(), f).roundToInt()
    return Color.argb(a, r, g, b)
}

internal fun withAlpha(color: Int, alpha: Int): Int =
    Color.argb(alpha.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))
