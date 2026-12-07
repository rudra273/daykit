package com.daykit.feature.weather

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Vector weather icons shared across the Canvas gallery, Weather Studio,
 * Home Screen Widget, and Live Wallpaper Service.
 */
object WeatherIcons {

    /**
     * Draws the appropriate weather condition glyph centered in `[cx, cy]` within [size].
     * When [elapsedSec] is non-negative (live mode), rain/snow drops drift smoothly;
     * pass `-1f` for deterministic static widgets.
     */
    fun drawConditionIcon(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        size: Float,
        kind: WeatherVisualKind,
        isNight: Boolean,
        windStrength: Float = 0.25f,
        elapsedSec: Float = -1f,
        alpha: Float = 1f,
    ) {
        val a = alpha.coerceIn(0f, 1f)
        if (a <= 0.01f) return
        when (kind) {
            WeatherVisualKind.CLEAR -> {
                if (isNight) drawMoon(canvas, cx, cy, size, a)
                else drawSun(canvas, cx, cy, size, a)
            }
            WeatherVisualKind.PARTLY_CLOUDY -> {
                // Sun or moon peeking behind upper-right of cloud
                if (isNight) {
                    drawMoon(canvas, cx + size * 0.14f, cy - size * 0.16f, size * 0.62f, a)
                } else {
                    drawSun(canvas, cx + size * 0.14f, cy - size * 0.16f, size * 0.62f, a)
                }
                drawCloudBody(canvas, cx - size * 0.04f, cy + size * 0.14f, size * 0.88f, a)
            }
            WeatherVisualKind.CLOUDY -> {
                drawCloudBody(canvas, cx, cy + size * 0.06f, size * 0.96f, a)
            }
            WeatherVisualKind.FOG -> {
                drawCloudBody(canvas, cx, cy - size * 0.04f, size * 0.84f, a * 0.92f)
                drawFogLines(canvas, cx, cy + size * 0.24f, size, a)
            }
            WeatherVisualKind.SNOW -> {
                drawCloudBody(canvas, cx, cy - size * 0.06f, size * 0.90f, a)
                drawSnowDots(canvas, cx, cy + size * 0.14f, size, windStrength, elapsedSec, a)
            }
            WeatherVisualKind.THUNDERSTORM -> {
                drawCloudBody(canvas, cx, cy - size * 0.08f, size * 0.92f, a)
                drawLightningBolt(canvas, cx, cy + size * 0.16f, size, a)
            }
            WeatherVisualKind.DRIZZLE,
            WeatherVisualKind.RAIN,
            WeatherVisualKind.HEAVY_RAIN,
            -> {
                drawCloudBody(canvas, cx, cy - size * 0.06f, size * 0.92f, a)
                val heavy = kind == WeatherVisualKind.HEAVY_RAIN
                val drizzle = kind == WeatherVisualKind.DRIZZLE
                drawRainStreaks(
                    canvas = canvas,
                    cx = cx,
                    baseY = cy + size * 0.10f,
                    size = size,
                    dropCount = if (drizzle) 3 else 4,
                    intensity = if (heavy) 0.95f else if (drizzle) 0.35f else 0.70f,
                    windStrength = windStrength,
                    elapsedSec = elapsedSec,
                    alpha = a,
                )
            }
        }
    }

    /** Static sun (no rotating rays). [size] is the icon box size. */
    fun drawSun(canvas: Canvas, cx: Float, cy: Float, size: Float, alpha: Float = 1f) {
        if (size <= 1f) return
        val a = alpha.coerceIn(0f, 1f)
        val glowR = (size * 0.6f).coerceAtLeast(1f)
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, glowR,
                Color.argb((115 * a).toInt(), 255, 202, 40),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cx, cy, glowR, glow)
        val sunPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((255 * a).toInt(), 255, 184, 28)
            strokeCap = Paint.Cap.ROUND
            strokeWidth = size * 0.09f
        }
        for (i in 0 until 8) {
            val ang = i * (PI.toFloat() / 4f)
            canvas.drawLine(
                cx + cos(ang) * size * 0.34f,
                cy + sin(ang) * size * 0.34f,
                cx + cos(ang) * size * 0.47f,
                cy + sin(ang) * size * 0.47f,
                sunPaint,
            )
        }
        canvas.drawCircle(cx, cy, size * 0.24f, sunPaint)
    }

    /** Static crescent moon with a soft glow. [size] is the icon box size. */
    fun drawMoon(canvas: Canvas, cx: Float, cy: Float, size: Float, alpha: Float = 1f) {
        if (size <= 1f) return
        val a = alpha.coerceIn(0f, 1f)
        val r = size * 0.36f
        val glowR = (size * 0.62f).coerceAtLeast(1f)
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, glowR,
                Color.argb((80 * a).toInt(), 220, 228, 255),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawCircle(cx, cy, glowR, glow)

        val moon = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }
        val bite = Path().apply { addCircle(cx + r * 0.55f, cy - r * 0.38f, r * 0.86f, Path.Direction.CW) }
        moon.op(bite, Path.Op.DIFFERENCE)
        val moonPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((255 * a).toInt(), 246, 242, 222)
        }
        canvas.drawPath(moon, moonPaint)
    }

    private fun drawCloudBody(canvas: Canvas, cx: Float, baseBottom: Float, size: Float, alpha: Float) {
        val left = cx - size * 0.5f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((255 * alpha).toInt(), 255, 255, 255)
        }
        canvas.drawCircle(left + size * 0.27f, baseBottom - size * 0.14f, size * 0.16f, p)
        canvas.drawCircle(left + size * 0.48f, baseBottom - size * 0.22f, size * 0.23f, p)
        canvas.drawCircle(left + size * 0.70f, baseBottom - size * 0.15f, size * 0.17f, p)
        canvas.drawRoundRect(
            left + size * 0.14f,
            baseBottom - size * 0.24f,
            left + size * 0.83f,
            baseBottom,
            size * 0.12f,
            size * 0.12f,
            p,
        )
    }

    private fun drawFogLines(canvas: Canvas, cx: Float, topY: Float, size: Float, alpha: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((215 * alpha).toInt(), 230, 240, 255)
            strokeCap = Paint.Cap.ROUND
            strokeWidth = (size * 0.068f).coerceAtLeast(1.4f)
        }
        val w1 = size * 0.36f
        val w2 = size * 0.28f
        canvas.drawLine(cx - w1, topY, cx + w1, topY, p)
        p.alpha = (165 * alpha).toInt()
        canvas.drawLine(cx - w2, topY + size * 0.13f, cx + w2 * 1.1f, topY + size * 0.13f, p)
    }

    private fun drawSnowDots(
        canvas: Canvas,
        cx: Float,
        topY: Float,
        size: Float,
        windStrength: Float,
        elapsedSec: Float,
        alpha: Float,
    ) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        val left = cx - size * 0.28f
        val span = size * 0.56f
        val r = (size * 0.055f).coerceAtLeast(1.4f)
        for (i in 0 until 4) {
            val frac = i / 3f
            val baseX = left + span * frac
            val phase = if (elapsedSec >= 0f) ((elapsedSec * 0.75f + i * 0.27f) % 1f) else (i % 2) * 0.45f
            val sway = sin((phase * 2f * PI.toFloat()) + i) * size * 0.04f + (windStrength - 0.2f) * size * 0.05f
            val y = topY + phase * size * 0.24f
            val dotAlpha = if (elapsedSec >= 0f) sin(phase * PI.toFloat()).coerceIn(0.3f, 1f) else 0.92f
            p.alpha = (dotAlpha * alpha * 255f).toInt()
            canvas.drawCircle(baseX + sway, y, r, p)
        }
    }

    private fun drawLightningBolt(canvas: Canvas, cx: Float, topY: Float, size: Float, alpha: Float) {
        val bolt = Path().apply {
            moveTo(cx + size * 0.04f, topY - size * 0.06f)
            lineTo(cx - size * 0.12f, topY + size * 0.12f)
            lineTo(cx + size * 0.01f, topY + size * 0.12f)
            lineTo(cx - size * 0.07f, topY + size * 0.30f)
            lineTo(cx + size * 0.14f, topY + size * 0.07f)
            lineTo(cx + size * 0.01f, topY + size * 0.07f)
            close()
        }
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb((255 * alpha).toInt(), 255, 224, 92)
        }
        canvas.drawPath(bolt, p)
    }

    private fun drawRainStreaks(
        canvas: Canvas,
        cx: Float,
        baseY: Float,
        size: Float,
        dropCount: Int,
        intensity: Float,
        windStrength: Float,
        elapsedSec: Float,
        alpha: Float,
    ) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = (size * (0.068f + 0.014f * intensity)).coerceAtLeast(1.4f)
        }
        val dashLen = size * (0.10f + 0.08f * intensity)
        val slant = dashLen * (0.14f + 0.22f * windStrength)
        val speed = 1.6f + 2.0f * intensity
        val spanLeft = cx - size * 0.26f
        val spanW = size * 0.50f
        for (i in 0 until dropCount) {
            val frac = if (dropCount == 1) 0.5f else i.toFloat() / (dropCount - 1)
            val x = spanLeft + spanW * frac
            val phase = if (elapsedSec >= 0f) ((elapsedSec * speed + i * 0.31f) % 1f) else (i % 2) * 0.35f
            val y = baseY + phase * size * 0.18f
            val dropAlpha = if (elapsedSec >= 0f) sin(phase * PI.toFloat()).coerceIn(0.25f, 1f) else 0.92f
            p.alpha = (dropAlpha * alpha * 255f).toInt()
            canvas.drawLine(x, y, x - slant, y + dashLen, p)
        }
    }
}
