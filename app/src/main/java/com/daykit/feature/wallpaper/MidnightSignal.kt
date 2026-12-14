package com.daykit.feature.wallpaper

import android.content.Context
import android.graphics.*
import com.daykit.R
import com.daykit.feature.weather.WeatherPrefs
import kotlin.math.*

enum class SignalEffect(val label: String) {
    SYNC("Playback sync"), PULSE("Headphone glow"), WAVE("Waveform"),
    RAIN("Window rain"), CITY("City lights"), MIXER("Mixer LEDs");

    companion object {
        val defaults = entries.toSet()
        private const val KEY = "wallpaper_signal_effects"
        fun load(context: Context): Set<SignalEffect> {
            val saved = WeatherPrefs.prefs(context).getStringSet(KEY, null) ?: return defaults
            return entries.filterTo(mutableSetOf()) { it.name in saved }
        }
        fun save(context: Context, effects: Set<SignalEffect>) {
            WeatherPrefs.prefs(context).edit().putStringSet(KEY, effects.map { it.name }.toSet()).apply()
        }
    }
}

internal object MidnightSignal {
    @Volatile private var live: Bitmap? = null
    @Volatile private var idle: Bitmap? = null
    @Volatile private var thumbLive: Bitmap? = null

    private fun art(context: Context, playing: Boolean, thumbnail: Boolean): Bitmap? {
        val resources = context.applicationContext.resources
        if (thumbnail && playing) {
            return thumbLive ?: synchronized(this) {
                thumbLive ?: BitmapFactory.decodeResource(
                    resources,
                    R.drawable.midnight_signal,
                    BitmapFactory.Options().apply { inSampleSize = 4 },
                )?.also { thumbLive = it }
            }
        }
        if (playing) return live ?: synchronized(this) {
            live ?: BitmapFactory.decodeResource(resources, R.drawable.midnight_signal)?.also { live = it }
        }
        return idle ?: synchronized(this) {
            idle ?: BitmapFactory.decodeResource(resources, R.drawable.midnight_paused)?.also { idle = it }
        }
    }

    private class Tools {
        val bounds = RectF(0f,0f,941f,1672f)
        val image = Paint(Paint.FILTER_BITMAP_FLAG)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val pink = RadialGradient(0f,0f,1f,0xffffddff.toInt(),0x00ff007c,Shader.TileMode.CLAMP)
        val blue = RadialGradient(0f,0f,1f,0xffe8fcff.toInt(),0x003980ff,Shader.TileMode.CLAMP)
        val ring = RadialGradient(332f,706f,116f,
            intArrayOf(0x00ff0088,0x33ff0088,0xffff5acf.toInt(),0x00ff0088),
            floatArrayOf(0f,.38f,.61f,1f),Shader.TileMode.CLAMP)
        val spectrum = LinearGradient(196f,0f,744f,0f,
            intArrayOf(0xffff38a9.toInt(),0xfffbc5ff.toInt(),0xff4fbfff.toInt()),null,Shader.TileMode.CLAMP)

        fun light(c: Canvas, x: Float, y: Float, radius: Float, strength: Float, shader: Shader) {
            c.save()
            c.translate(x,y)
            c.scale(radius,radius)
            p.shader = shader
            p.alpha = (strength*255).toInt().coerceIn(0,255)
            c.drawCircle(0f,0f,1f,p)
            p.shader = null
            c.restore()
        }
    }

    fun draw(context: Context, c: Canvas, w: Float, h: Float, t: Float,
             effects: Set<SignalEffect>, playing: Boolean) {
        val bitmap = art(context, playing, thumbnail = w <= 240f && h <= 360f) ?: return
        val b = local.get()!!
        val save = c.save()
        c.drawColor(Color.BLACK)
        val scale = if (w > h) h/1672f else max(w/941f,h/1672f)
        c.translate((w-941*scale)/2,(h-1672*scale)/2)
        c.scale(scale,scale)
        c.drawBitmap(bitmap,null,b.bounds,b.image)
        val p = b.p
        // Playback selects the pose. All oscillators are visual only, with no audio capture.
        val beat = t*1.6f
        val kick = exp(-6f*(beat%1))
        if (playing && SignalEffect.PULSE in effects) {
            p.shader = b.ring
            p.alpha = (84+169*kick).toInt()
            c.drawCircle(332f,706f,116f,p)
            p.shader = null
            p.style = Paint.Style.STROKE
            p.strokeWidth = 2.5f
            p.color = Color.argb((178*(1-beat%1)).toInt(),255,112,198)
            c.drawCircle(332f,706f,74+24*(beat%1),p)
            p.style = Paint.Style.FILL
        }
        if (SignalEffect.WAVE in effects) {
            p.shader = b.spectrum
            for (i in -36..36) {
                val x = 470f+i*7.5f
                val envelope = 1-abs(i)/37f
                val signal = abs(sin(i*.38f+t*4.1f)*cos(t*2.2f-i*.17f))
                val amplitude = if (playing) 2+envelope*(7+signal*43+kick*26) else 1.7f
                p.alpha = ((if (playing) 235 else 105)*sqrt(envelope)).toInt()
                c.drawRoundRect(x-1.8f,310-amplitude,x+1.8f,310+amplitude,2f,2f,p)
            }
            p.shader = null
        }
        if (SignalEffect.RAIN in effects) {
            for (i in 0..38) {
                val x = if (i%4 == 0) 86f+(i*17%56) else 782f+(i*19%155)
                val k = (t*(.065f+.014f*(i%7))+i*.618f)%1
                val y = 455f+k*k*if (x < 200) 215f else 530f
                val alpha = (sin(k*PI).toFloat()*160).toInt().coerceIn(0,160)
                p.color = Color.argb(alpha/2,146,184,255)
                p.strokeWidth = .7f+i%3*.4f
                c.drawLine(x,y-18-i%6*7,x,y,p)
                p.color = Color.argb(alpha,195,228,255)
                c.drawOval(x-1.5f,y-4,x+1.5f,y+2,p)
            }
        }
        if (SignalEffect.CITY in effects) {
            val beacon = max(0f,cos(t*3)).pow(4)
            b.light(c,828f,598f,29f,beacon,b.pink)
            b.light(c,916f,747f,17f,1-beacon,b.pink)
            b.light(c,685f,734f,86f,.14f+.09f*sin(t*1.8f),b.blue)
            b.light(c,242f,883f,130f,.18f+.1f*sin(t*1.6f),b.pink)
        }
        if (playing && SignalEffect.MIXER in effects) {
            for (i in 0..8) {
                val x = 387f+i*56
                val y = 1639f-i*2+(i%3)*11
                b.light(c,x,y,34f,.18f+.75f*abs(sin(beat*PI.toFloat()+i)),if (i%2==0) b.blue else b.pink)
            }
        }
        c.restoreToCount(save)
    }
    private val local = ThreadLocal.withInitial { Tools() }
}
