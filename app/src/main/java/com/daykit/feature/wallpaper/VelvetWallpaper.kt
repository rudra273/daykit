package com.daykit.feature.wallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import com.daykit.R
import com.daykit.feature.weather.WeatherPrefs
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

enum class VelvetEffect(val key: String, val label: String) {
    HAIR("hair", "Hair sway"),
    BREATH("breath", "Breathing"),
    BLINK("blink", "Blinking"),
    GLOW("glow", "Eye glow"),
    JEWELRY("jewelry", "Jewelry"),
    PETALS("petals", "Petals");

    companion object {
        val defaults = setOf(HAIR, BREATH, BLINK)
        private const val KEY = "wallpaper_velvet_effects"

        fun load(context: Context): Set<VelvetEffect> {
            val keys = WeatherPrefs.prefs(context).getStringSet(KEY, null) ?: return defaults
            return entries.filterTo(mutableSetOf()) { it.key in keys }
        }

        fun save(context: Context, effects: Set<VelvetEffect>) {
            WeatherPrefs.prefs(context).edit().putStringSet(KEY, effects.map { it.key }.toSet()).apply()
        }
    }
}

/** The background is never part of the animated mesh. Coordinates are in artwork pixels. */
internal object VelvetWallpaper {
    private const val W = 941f
    private const val H = 1672f
    private const val COLS = 40
    private const val ROWS = 76
    private const val TAU = (2 * PI).toFloat()
    private val blinks = floatArrayOf(53f, 164f, 176f, 298f, 386f)

    private class Layers(
        val moon: Bitmap,
        val character: Bitmap,
        val eyes: Bitmap,
    )

    private fun decodeLayer(context: Context, id: Int): Bitmap? {
        val options = BitmapFactory.Options().apply { inPremultiplied = false }
        return BitmapFactory.decodeResource(context.resources, id, options)?.apply {
            setPremultiplied(true)
        }
    }

    @Volatile private var layers: Layers? = null
    @Volatile private var cachedThumb: Bitmap? = null

    private fun fullSize(context: Context): Layers? = layers ?: synchronized(this) {
        layers ?: run {
            val app = context.applicationContext
            val moon = BitmapFactory.decodeResource(app.resources, R.drawable.velvet_moon) ?: return@run null
            val character = decodeLayer(app, R.drawable.velvet_character) ?: return@run null
            val eyes = decodeLayer(app, R.drawable.velvet_blinks) ?: return@run null
            Layers(moon, character, eyes).also { layers = it }
        }
    }

    private fun thumbBitmap(context: Context): Bitmap? = cachedThumb ?: synchronized(this) {
        cachedThumb ?: BitmapFactory.decodeResource(
            context.applicationContext.resources,
            R.drawable.velvet_thumb,
        )?.also { cachedThumb = it }
    }

    private class Tools {
        val vertices = FloatArray((COLS + 1) * (ROWS + 1) * 2)
        val bitmap = Paint(Paint.FILTER_BITMAP_FLAG)
        val source = Rect()
        val dest = RectF()
        val ink = Paint(Paint.ANTI_ALIAS_FLAG)
        val light = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(0f, 0f, 1f, 0xffff281e.toInt(), 0x00ff281e, Shader.TileMode.CLAMP)
        }
        val petal = Path().apply {
            moveTo(-16f, -5f)
            quadTo(-5f, -13f, 16f, -2f)
            lineTo(12f, 1f)
            lineTo(17f, 4f)
            quadTo(-4f, 14f, -16f, -5f)
        }
    }

    private val tools = object : ThreadLocal<Tools>() {
        override fun initialValue() = Tools()
    }

    private fun ease(value: Float): Float {
        val x = value.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    private fun band(x: Float, low: Float, high: Float, fade: Float) =
        ease((x - low) / fade) * ease((high - x) / fade)

    // Five hand-aligned stages. Close faster than we open, with a double blink near 5.5s.
    internal fun blinkStage(seconds: Float): Int {
        val frame = (seconds % 14f) * 30f
        for (start in blinks) {
            val dt = frame - start
            if (dt in -3.5f..6f) return (5 * ease((dt + 3.5f) / 3.5f) * ease((6f - dt) / 5f)).roundToInt()
        }
        return 0
    }

    fun draw(context: Context, canvas: Canvas, width: Float, height: Float, seconds: Float,
             effects: Set<VelvetEffect>, thumbnail: Boolean) {
        val pen = tools.get()!!
        // Keep the exact original gallery render without decoding both full-size layers.
        if (thumbnail && width == 220f && height == 340f) {
            val thumb = thumbBitmap(context) ?: return
            pen.dest.set(0f, 0f, width, height)
            canvas.drawBitmap(thumb, null, pen.dest, pen.bitmap)
            return
        }
        val art = fullSize(context) ?: return
        val scale = max(width / W, height / H)
        val save = canvas.save()
        canvas.clipRect(0f, 0f, width, height)
        canvas.translate((width - W * scale) / 2, (height - H * scale) * .23f)
        canvas.scale(scale, scale)
        pen.dest.set(0f, 0f, W, H)
        canvas.drawBitmap(art.moon, null, pen.dest, pen.bitmap)
        val t = seconds % 14f / 14f
        val a = t * TAU
        val breath = if (VelvetEffect.BREATH in effects) .84f * sin(3*a - .25f) + .16f * sin(6*a - .85f) else 0f
        val hair = VelvetEffect.HAIR in effects
        if (thumbnail || (!hair && breath == 0f)) {
            canvas.drawBitmap(art.character, null, pen.dest, pen.bitmap)
        } else {
            pose(pen.vertices, a, breath, hair)
            canvas.drawBitmapMesh(art.character, COLS, ROWS, pen.vertices, 0, null, 0, pen.bitmap)
        }
        if (!thumbnail) {
            val stage = if (VelvetEffect.BLINK in effects) blinkStage(seconds) else 0
            val lift = 1.45f * breath
            if (stage > 0) pen.blink(canvas, art.eyes, (stage - 1) * 152, lift)
            if (VelvetEffect.GLOW in effects && stage == 0) {
                pen.light.alpha = (137 + 70 * cos(3*a)).roundToInt()
                pen.glow(canvas, 361f, 194f, 41f)
                pen.glow(canvas, 681f, 139f, 41f)
                pen.glow(canvas, 541f, 416f - lift, 13f)
                pen.glow(canvas, 453f, 439f - lift, 13f)
            }
            if (VelvetEffect.JEWELRY in effects) {
                pen.spark(canvas, 558f, 690f - 5.6f * breath, 2*a - 1f)
                pen.spark(canvas, 633f, 563f - 2.5f * breath, 2*a - 2f)
                pen.spark(canvas, 423f, 598f - 3.5f * breath, 2*a - 4f)
            }
            if (VelvetEffect.PETALS in effects) pen.petals(canvas, t)
        }
        canvas.restoreToCount(save)
    }

    private fun pose(vertices: FloatArray, a: Float, breath: Float, hair: Boolean) {
        var i = 0
        for (row in 0..ROWS) {
            val y = H * row / ROWS
            val ribs = breath * .009f * band(y, 550f, 1270f, 270f)
            val lift = breath * (1.45f * band(y, 265f, 900f, 110f) + 4.6f * band(y, 490f, 1120f, 220f))
            val tail = if (hair) band(y, 302f, 1140f, 230f) *
                (9*sin(4*a-y*.009f) + 5*sin(2*a-y*.006f) + 2*sin(7*a-y*.015f)) else 0f
            val lock = if (hair) band(y, 310f, 716f, 155f) * 6*sin(4*a-y*.013f) else 0f
            val side = if (hair) band(y, 338f, 722f, 140f) * 5*sin(4*a-y*.017f) else 0f
            val back = 325f - 113f * ease((y-490f)/135f)
            for (col in 0..COLS) {
                val x = W * col / COLS
                val sway = tail * band(x, 46f, back, 69f)
                vertices[i++] = x + sway + (x-498f)*ribs +
                    lock * band(x, 280f, 415f, 55f) + side * band(x, 602f, 716f, 46f)
                vertices[i++] = y - lift - .28f*sway
            }
        }
    }

    private fun Tools.blink(canvas: Canvas, atlas: Bitmap, row: Int, lift: Float) {
        fun patch(u: Int, v: Int, w: Int, h: Int, x: Float, y: Float) {
            source.set(u, row + v, u + w, row + v + h)
            dest.set(x, y, x + w, y + h)
            canvas.drawBitmap(atlas, source, dest, bitmap)
        }
        patch(0, 0, 184, 96, 270f, 128f)
        patch(188, 0, 222, 122, 592f, 54f)
        patch(0, 100, 52, 43, 428f, 411f - lift)
        patch(56, 100, 63, 43, 515f, 389f - lift)
    }

    private fun Tools.glow(canvas: Canvas, x: Float, y: Float, r: Float) {
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(r, r * .44f)
        canvas.drawCircle(0f, 0f, 1f, light)
        canvas.restore()
    }

    private fun Tools.spark(canvas: Canvas, x: Float, y: Float, phase: Float) {
        val flash = ease((cos(phase) - .92f) / .08f)
        if (flash == 0f) return
        ink.color = Color.WHITE
        ink.alpha = (220 * flash).roundToInt()
        ink.strokeWidth = 1.5f
        val r = 16 * flash
        canvas.drawLine(x-r, y, x+r, y, ink)
        canvas.drawLine(x, y-r, x, y+r, ink)
        canvas.drawCircle(x, y, 3 * flash, ink)
    }

    private fun Tools.petals(canvas: Canvas, t: Float) {
        ink.color = 0xffec284a.toInt()
        for (i in 0..28) {
            val f = (i * .618034f + t * (1 + i % 2)) % 1f
            val x = (i * 347 % 941) + 76 * sin(f * TAU + i)
            val y = f * 1772 - 50
            val angle = f * TAU * 3 + i
            val size = .38f + (i % 8) * .09f
            ink.alpha = if (x in 400f..610f && y in 355f..570f) 75 else 190
            canvas.save()
            canvas.translate(x, y)
            canvas.rotate(45 * sin(angle) + i * 77)
            canvas.scale(size, size * (.16f + .84f * abs(cos(angle))))
            canvas.drawPath(petal, ink)
            canvas.restore()
        }
    }
}
