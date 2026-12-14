package com.daykit.feature.wallpaper

import android.content.Context
import android.graphics.*
import com.daykit.R
import com.daykit.feature.weather.WeatherPrefs
import kotlin.math.*

enum class GarageEffect(val label: String) {
    LIGHTS("Headlights"), SWEEP("LED sweep"), FLOOR("Reflections"), GARAGE("Garage lights");

    companion object {
        val defaults = entries.toSet()
        private const val KEY = "wallpaper_garage_effects"
        fun load(context: Context): Set<GarageEffect> {
            val saved = WeatherPrefs.prefs(context).getStringSet(KEY, null) ?: return defaults
            return entries.filterTo(mutableSetOf()) { it.name in saved }
        }
        fun save(context: Context, effects: Set<GarageEffect>) {
            WeatherPrefs.prefs(context).edit().putStringSet(KEY, effects.map { it.name }.toSet()).apply()
        }
    }
}

internal object MidnightGarage {
    @Volatile private var full: Bitmap? = null
    private fun artwork(context: Context, small: Boolean): Bitmap {
        if (small) return BitmapFactory.decodeResource(context.resources, R.drawable.midnight_garage,
            BitmapFactory.Options().apply { inSampleSize = 4 })
        return full ?: synchronized(this) {
            full ?: BitmapFactory.decodeResource(context.resources, R.drawable.midnight_garage).also { full = it }
        }
    }

    private val tools = ThreadLocal.withInitial { Brushes() }
    private class Brushes {
        val area = RectF(0f,0f,941f,1672f)
        val image = Paint(Paint.FILTER_BITMAP_FLAG)
        val pen = Paint(Paint.ANTI_ALIAS_FLAG)
        val fade = LinearGradient(0f,0f,0f,1672f,
            intArrayOf(Color.BLACK,Color.TRANSPARENT,Color.TRANSPARENT,Color.BLACK),
            floatArrayOf(0f,.09f,.91f,1f),Shader.TileMode.CLAMP)
        val red = RadialGradient(0f,0f,1f,0xffff001a.toInt(),0x00ff001a,Shader.TileMode.CLAMP)
        val silver = RadialGradient(0f,0f,1f,0xffdceaff.toInt(),0x00dceaff,Shader.TileMode.CLAMP)
        fun spot(c: Canvas, shader: Shader, x: Float, y: Float, w: Float, h: Float, opacity: Float) {
            if (opacity <= 0f) return
            c.save()
            c.translate(x,y)
            c.scale(w,h)
            pen.shader = shader
            pen.alpha = (opacity*255).roundToInt().coerceIn(0,255)
            c.drawCircle(0f,0f,1f,pen)
            pen.shader = null
            c.restore()
        }

        fun lamp(c: Canvas, x: Float, y: Float, power: Float) {
            spot(c,silver,x,y,104f,69f,.62f*power)
            spot(c,silver,x,y,193f,4f,.65f*power)
            spot(c,silver,x,y,29f,26f,power)
        }

        fun sweep(c: Canvas, t: Float) {
            for (i in 0..2) {
                val intensity = (1-abs(t-.15f-i*.13f)/.2f).coerceIn(0f,1f)
                if (intensity == 0f) continue
                for (side in 0..1) {
                    val x = if (side==0) 160f-i*12 else 635f+i*13
                    val y = if (side==0) 986f-i else 985f-i
                    spot(c,silver,x,y,21f,18f,intensity)
                }
            }
        }
    }

    fun draw(context: Context, c: Canvas, w: Float, h: Float, t: Float, effects: Set<GarageEffect>) {
        val b = tools.get()!!
        val save = c.save()
        c.drawColor(Color.BLACK)
        // Preserve both bumpers. Blend the ceiling and floor into the black screen edges.
        val scale = min(w/922f,h/1430f)
        c.translate((w-941*scale)/2,(h-1672*scale)/2)
        c.scale(scale,scale)
        c.clipRect(b.area)
        c.drawBitmap(artwork(context,w <= 240 && h <= 360),null,b.area,b.image)
        val cycle = t % 12f
        val pulse = max(0f,cos((cycle-.85f)*.5235988f)).pow(30)
        val power = .13f+.13f*sin(t*2).pow(2)+.72f*pulse
        if (GarageEffect.LIGHTS in effects) {
            b.lamp(c,114f,976f,power)
            b.lamp(c,699f,975f,power)
        }
        if (GarageEffect.SWEEP in effects) b.sweep(c,cycle)
        if (GarageEffect.FLOOR in effects) {
            for (x in 145..675 step 530) {
                b.spot(c,b.silver,x.toFloat(),1360f,105f,181f,.37f*power)
                for (i in 0..33) {
                    val y = 1234+i*9f
                    val shimmer = (.5f+.5f*sin(t*2.8f+i*51+x)).pow(3)
                    b.spot(c,b.silver,x+43*sin(i*21f),y,18f+i%6*6,4f,shimmer*(.27f+.58f*power))
                }
            }
        }
        if (GarageEffect.GARAGE in effects) {
            c.save()
            c.rotate(-9f,721f,528f)
            b.spot(c,b.silver,721f,528f,216f,58f,.18f+.08f*sin(t*2.2f))
            c.restore()
            b.spot(c,b.red,102f,774f,165f,90f,.24f+.15f*sin(t*1.4f))
            b.spot(c,b.red,867f,735f,156f,83f,.23f+.15f*cos(t*1.4f))
            val glint = max(0f,sin(t*1.0472f)).pow(4)
            b.spot(c,b.silver,374+42*cos(t*1.0472f),943-11*cos(t*1.0472f),63f,9f,.58f*glint)
        }
        b.pen.shader = b.fade
        b.pen.alpha = 255
        c.drawRect(b.area,b.pen)
        b.pen.shader = null
        c.restoreToCount(save)
    }
}
