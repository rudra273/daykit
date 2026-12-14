package com.daykit.feature.wallpaper

import android.content.Context
import android.graphics.*
import com.daykit.R
import com.daykit.feature.weather.WeatherPrefs
import kotlin.math.*

enum class SceneMotion(val label: String) {
    EMBERS("Embers"), RAVENS("Ravens"), FOG("Valley mist"), MOON("Moonlight"),
    SWIM("Swim"), FOLLOW("Follow touch"), RIPPLE("Ripples"), BLOSSOMS("Petals"),
    DEPTH("Whale reveal"), RAYS("Sun rays"), JELLY("Jellyfish"), PLANKTON("Plankton"),
    CLOUDS("Clouds"), BIRDS("Birds"), LAKE("Lake shimmer"), CABIN("Cabin glow");

    companion object {
        val groups by lazy {
            mapOf(
                WallpaperPreset.LIVE_GHOST_SAMURAI to listOf(EMBERS,RAVENS,FOG,MOON),
                WallpaperPreset.LIVE_KOI to listOf(SWIM,FOLLOW,RIPPLE,BLOSSOMS),
                WallpaperPreset.LIVE_DEEP_BLUE to listOf(DEPTH,RAYS,JELLY,PLANKTON),
                WallpaperPreset.LIVE_SILENT_PEAKS to listOf(CLOUDS,BIRDS,LAKE,CABIN),
            )
        }

        fun load(context: Context, preset: WallpaperPreset?): Set<SceneMotion> {
            val options = groups[preset] ?: return emptySet()
            val saved = WeatherPrefs.prefs(context).getStringSet("wallpaper_motion_${preset?.id}", null)
            return options.filterTo(mutableSetOf()) { saved == null || it.name in saved }
        }

        fun save(context: Context, preset: WallpaperPreset, selected: Set<SceneMotion>) {
            WeatherPrefs.prefs(context).edit().putStringSet("wallpaper_motion_${preset.id}",
                selected.map { it.name }.toSet()).apply()
        }
    }
}

internal object ScenicWallpapers {
    private val brushes = ThreadLocal.withInitial { Brushes() }
    // Only retain the last full-size photographic layer. The gallery uses downsampled copies.
    @Volatile private var cached: Pair<Int, Bitmap>? = null
    private fun art(context: Context, id: Int, small: Boolean): Bitmap {
        if (small) return BitmapFactory.decodeResource(context.resources,id,
            BitmapFactory.Options().apply { inSampleSize = 4 })
        cached?.let { if (it.first == id) return it.second }
        return BitmapFactory.decodeResource(context.resources,id).also { cached = id to it }
    }

    fun draw(context: Context, c: Canvas, preset: WallpaperPreset, w: Float, h: Float, t: Float,
             motion: Set<SceneMotion>, pond: KoiPond?) {
        if (preset == WallpaperPreset.LIVE_KOI) {
            (pond ?: KoiPond()).draw(c,w,h,t,motion)
            return
        }
        val b = brushes.get()!!
        val save = c.save()
        val ocean = preset == WallpaperPreset.LIVE_DEEP_BLUE
        val peaks = preset == WallpaperPreset.LIVE_SILENT_PEAKS
        val id = when {
            ocean -> R.drawable.deep_blue
            peaks -> R.drawable.silent_peaks
            else -> R.drawable.ghost_samurai
        }
        val scale = if (w > h) h/1672f else if (ocean) min(w/928f,h/1490f) else max(w/941f,h/1672f)
        c.drawColor(Color.BLACK)
        c.translate((w-941*scale)/2,if (ocean && w<=h) 0f else (h-1672*scale)/2)
        c.scale(scale,scale)
        c.clipRect(b.area)
        c.drawBitmap(art(context,id,w<=240 && h<=360),null,b.area,b.image)
        when {
            ocean -> b.ocean(c,t,motion)
            peaks -> b.peaks(c,t,motion)
            else -> b.samurai(c,t,motion)
        }
        if (ocean) {
            b.p.shader = b.abyss
            b.p.alpha = 255
            c.drawRect(b.area,b.p)
            b.p.shader = null
        }
        c.restoreToCount(save)
    }

    private class Brushes {
        val area = RectF(0f,0f,941f,1672f)
        val image = Paint(Paint.FILTER_BITMAP_FLAG)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val path = Path()
        val glow = RadialGradient(0f,0f,1f,0xffffffff.toInt(),0x00ffffff,Shader.TileMode.CLAMP)
        val fire = RadialGradient(0f,0f,1f,0xffffe3a1.toInt(),0x00ff2400,Shader.TileMode.CLAMP)
        val cold = RadialGradient(0f,0f,1f,0xffbdffff.toInt(),0x0007cffa,Shader.TileMode.CLAMP)
        val rays = LinearGradient(0f,0f,0f,830f,0xffbfffff.toInt(),0x000bceee,Shader.TileMode.CLAMP)
        val abyss = LinearGradient(0f,1410f,0f,1672f,Color.TRANSPARENT,Color.BLACK,Shader.TileMode.CLAMP)
        val shade = LinearGradient(0f,60f,0f,640f,0x00000816,0xff000815.toInt(),Shader.TileMode.CLAMP)

        fun spot(c: Canvas, shader: Shader, x: Float, y: Float, rx: Float, ry: Float, alpha: Float) {
            c.save()
            c.translate(x,y)
            c.scale(rx,ry)
            p.shader = shader
            p.alpha = alpha.toInt().coerceIn(0,255)
            c.drawCircle(0f,0f,1f,p)
            p.shader = null
            c.restore()
        }

        fun flock(c: Canvas, t: Float, height: Float, size: Float) {
            for (i in 0..6) {
                val x = (t*54+298)%1520-70-i*41
                val y = height-abs(i-3)*19+sin(t*.8f+i)*11
                val s = size*(1-.08f*i)
                val wing = s*(sin(t*5+i*2)*.57f-.25f)
                path.rewind()
                path.moveTo(x-s,y+wing)
                path.quadTo(x-s*.4f,y+wing*.4f-4,x,y)
                path.quadTo(x+s*.4f,y+wing*.4f-4,x+s,y+wing)
                path.quadTo(x+s*.4f,y+wing*.5f,x,y+4)
                path.quadTo(x-s*.4f,y+wing*.5f,x-s,y+wing)
                p.color = 0xee141321.toInt()
                c.drawPath(path,p)
            }
        }

        fun mist(c: Canvas,t: Float,y: Float) {
            for (i in 0..27) {
                val x = (i*217+t*(8+i%4))%1370-214
                spot(c,glow,x,y+sin(i*14f+t*.15f)*28,118f+i%5*18,24f+i%6*5,22f)
            }
        }

        fun samurai(c: Canvas,t: Float,m: Set<SceneMotion>) {
            if (SceneMotion.MOON in m) spot(c,fire,467f,553f,292f,183f,35+26*sin(t*.66f))
            if (SceneMotion.RAVENS in m) flock(c,t,602f,23f)
            if (SceneMotion.FOG in m) {
                c.save()
                c.clipOutRect(305f,1000f,523f,1300f)
                mist(c,t,1223f)
                c.restore()
            }
            if (SceneMotion.EMBERS in m) for (i in 0..44) {
                val age = (i*.618f+t*(.048f+i%4*.012f))%1
                val x = (i*167+age*450)%987+13*sin(t+i)
                val y = 1630-1060*age
                val a = sin(PI.toFloat()*age)
                spot(c,fire,x,y,9f,10f,145*a)
                p.color = Color.argb((230*a).toInt(),255,76+i%7*14,27)
                p.strokeWidth = 1f+i%3
                c.drawLine(x,y,x+2,y-4,p)
            }
        }

        fun peaks(c: Canvas,t: Float,m: Set<SceneMotion>) {
            if (SceneMotion.CLOUDS in m) {
                mist(c,t,810f)
                mist(c,t*.7f,890f)
            }
            if (SceneMotion.BIRDS in m) flock(c,t,441f,15f)
            if (SceneMotion.CABIN in m) {
                val a = 114+40*sin(t*1.7f)+18*sin(t*3)
                spot(c,fire,206f,1044f,65f,55f,a)
                spot(c,fire,206f,1186f,34f,79f,a*.75f)
            }
            if (SceneMotion.LAKE in m) for (i in 0..93) {
                val x = 165f+i*137%596
                val y = 1194f+i*71%312
                val a = max(0f,sin(t*1.65f+i*37f))
                spot(c,fire,x+7*cos(t+i),y,10f+i%5*9,2.8f,a*118)
            }
        }

        fun ocean(c: Canvas,t: Float,m: Set<SceneMotion>) {
            if (SceneMotion.DEPTH in m) {
                p.shader = shade
                p.alpha = (215*max(0f,cos(t*.31f)).pow(3)).toInt()
                c.drawRect(area,p)
                p.shader = null
            }
            if (SceneMotion.RAYS in m) {
                p.shader = rays
                for (i in -4..4) {
                    val x = 344f+i*29
                    val dx = i*90+80*sin(t*.33f+i*.21f)
                    path.rewind()
                    path.moveTo(x,0f)
                    path.lineTo(x+dx,850f)
                    path.lineTo(x+dx+83,850f)
                    path.lineTo(x+9,0f)
                    p.alpha = (21+14*sin(t*.72f+i)).toInt()
                    c.drawPath(path,p)
                }
                p.shader = null
            }
            if (SceneMotion.PLANKTON in m) for (i in 1..96) {
                val x = i*317%940+21*sin(t*.52f+i)
                val y = 1600-(t*(13+i%17)+i*103)%1440
                val r = 2.5f+i%5
                spot(c,cold,x,y,r,r,101+80*sin(t+i))
            }
            if (SceneMotion.JELLY in m) for (i in 0..3) {
                val a = (i*.27f+t*.021f)%1
                val x = 183f+i*167+32*sin(t*.36f+i)
                val y = 1660-687*a
                val pulse = sin(t*2.4f+i)
                val alpha = sin(PI.toFloat()*a)
                c.save()
                c.translate(x,y)
                val s = .57f+i%3*.24f
                c.scale(s,s)
                spot(c,cold,0f,0f,72f,63f,117*alpha)
                p.style = Paint.Style.STROKE
                p.strokeWidth = 1.7f
                p.color = Color.argb((161*alpha).toInt(),128,241,255)
                for (j in -3..3) {
                    path.rewind()
                    path.moveTo(j*7f,0f)
                    path.cubicTo(j*8f+pulse*12,32f,j*8f-pulse*16,68f,j*9f+11*cos(t+j),118f-abs(j)*16)
                    c.drawPath(path,p)
                }
                val r = 36+6*pulse
                path.rewind()
                path.moveTo(-r,4f)
                path.cubicTo(-r,-43f,r,-43f,r,4f)
                path.quadTo(0f,-8f,-r,4f)
                c.drawPath(path,p)
                p.style = Paint.Style.FILL
                p.alpha = (98*alpha).toInt()
                c.drawPath(path,p)
                c.restore()
            }
        }
    }
}
