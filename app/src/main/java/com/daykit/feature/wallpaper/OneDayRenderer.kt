package com.daykit.feature.wallpaper

import android.graphics.*
import java.time.Instant
import java.time.ZoneId
import kotlin.math.*

/** One set of drawing tools per rendering thread, shared across frames. */
internal class OneDayRenderer private constructor() {
    companion object {
        private val local = ThreadLocal.withInitial { OneDayRenderer() }
        fun draw(c: Canvas, w: Float, h: Float, t: Float, now: Long) =
            local.get()!!.render(c, w, h, t, now)
    }

    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val serif = Typeface.create("serif", Typeface.ITALIC)
    private val label = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private var minute = Long.MIN_VALUE
    private lateinit var scene: Scene
    private lateinit var lines: List<String>
    private lateinit var caption: String
    private var progress = 0f
    private var light = 0
    private var haze = 0
    private val ink = 0xff080d19.toInt()
    private lateinit var sky: Shader
    private lateinit var glow: Shader

    private fun prepare(now: Long) {
        val tick = Math.floorDiv(now, 60000L)
        if (tick == minute) return
        minute = tick
        val date = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
        val poster = OneDay.on(date)
        scene = poster.scene
        caption = "DAY  " + date.dayOfYear.toString().padStart(3, '0') + "   /   " + date.lengthOfYear()
        progress = date.dayOfYear.toFloat() / date.lengthOfYear()
        p.typeface = serif
        p.textSize = 26f
        p.letterSpacing = 0f
        lines = buildList {
            var row = ""
            for (word in poster.quote.split(' ')) {
                val next = if (row.isEmpty()) word else "$row $word"
                if (p.measureText(next) > 330f) {
                    add(row)
                    row = word
                } else row = next
            }
            add(row)
        }
        val (sun, mist) = when (scene) {
            Scene.Grove, Scene.Bridge, Scene.Tide -> 0xffbaf4ce to 0xff237574
            Scene.City, Scene.Lanterns, Scene.Stairs -> 0xffffb694 to 0xffaa4357
            Scene.Prism, Scene.Constellation, Scene.Orbit -> 0xffedcaff to 0xff6453ae
            Scene.Summit, Scene.Sail, Scene.Pendulum -> 0xffbbecfe to 0xff326194
            else -> 0xffffdf98 to 0xffc4623c
        }
        light = sun.toInt()
        haze = mist.toInt()
        sky = LinearGradient(0f,-260f,0f,90f,ink,haze,Shader.TileMode.CLAMP)
        glow = RadialGradient(0f,0f,158f,light and 0xffffff or 0x66000000,light and 0xffffff,Shader.TileMode.CLAMP)
    }

    private fun render(c: Canvas, w: Float, h: Float, t: Float, now: Long) {
        if (w <= 0f || h <= 0f || !w.isFinite() || !h.isFinite()) return
        prepare(now)
        c.drawColor(ink)
        c.save()
        val scale = min(w / 400f, h / 660f)
        if (scale <= 0f || !scale.isFinite()) {
            c.restore()
            return
        }
        c.translate(w / 2, h * .63f)
        c.scale(scale,scale)
        val edge = (w / scale / 2).coerceIn(1f, 2000f)
        val base = (h / scale * .37f + 2).coerceIn(1f, 4000f)
        val wave = sin(t * .55f)
        p.shader = sky
        p.alpha = 255
        c.drawRect(-edge,-260f,edge,base,p)
        p.shader = glow
        c.drawCircle(0f,0f,158f,p)
        p.shader = null
        for (i in 1..65) {
            p.color = light
            p.alpha = (94 + 65*sin(i*3f+t)).toInt()
            c.drawCircle(((i*137)%401-200).toFloat(), -(i*71%227).toFloat(), if(i%5==0) 1f else .55f,p)
        }
        fun disc(x: Float,y: Float,r: Float,color: Int) {
            p.color = color
            c.drawCircle(x,y,r,p)
        }
        fun line(x: Float,y: Float,a: Float,b: Float,color: Int,weight: Float = 1f) {
            p.color = color
            p.strokeWidth = weight
            c.drawLine(x,y,a,b,p)
        }
        val abstractSky = scene == Scene.Orbit || scene == Scene.Prism ||
            scene == Scene.Pendulum || scene == Scene.Constellation
        if (!abstractSky) {
            val x = when(scene) {
                Scene.Summit, Scene.Sail, Scene.Bridge -> -50f
                Scene.Grove, Scene.Stairs, Scene.City -> 54f
                else -> 0f
            }
            disc(x, 8f + wave*2, if(scene==Scene.Dawn) 68f else 38f,light)
        }
        // Overlapping contours fade to black below the horizon.
        for (layer in 0..3) {
            path.rewind()
            path.moveTo(-edge,base)
            var x = -edge
            while (x < edge+5) {
                val u = x*.026f + layer*4
                val y = when (scene) {
                    Scene.Tide, Scene.Sail -> 30 + layer*14 + sin(u*2+t+layer)*3
                    Scene.Dunes -> 47 + layer*27 + sin(u*.67f+t*.08f)*29
                    Scene.Summit -> 28 + layer*38 - 74*abs(sin(u*.7f)) + 4*sin(u*8)
                    else -> 48 + layer*22 + sin(u*.61f)*12 + cos(u*1.4f)*5
                }
                path.lineTo(x,y)
                x += 4f
            }
            path.lineTo(edge+5,base)
            p.color = ink
            p.alpha = if(layer==3) 255 else 83+layer*35
            c.drawPath(path,p)
        }
        when(scene) {
            Scene.Summit, Scene.Dunes, Scene.Dawn -> {
                for(i in 0..4) {
                    val x = 72f+i*14+12*sin(t*.2f)
                    val y = -40f+sin(i*2f)*9
                    val lift = 3*sin(t*2+i)-2
                    line(x-5,y+lift,x,y,ink,1.5f)
                    line(x,y,x+5,y+lift,ink,1.5f)
                }
            }
            Scene.Tide, Scene.Sail -> {
                for(i in 1..38) {
                    val x = (i*37%71)-35f+sin(i+t)*5
                    val y = 36+i*2.6f+sin(t+i)
                    line(x,y,x+12+sin(t+i)*9,y,light and 0xffffff or 0x77000000)
                }
                if(scene==Scene.Sail) {
                    c.save()
                    c.translate(39f,49+wave*3)
                    c.rotate(3*wave)
                    path.rewind()
                    path.moveTo(0f,0f)
                    path.lineTo(0f,-58f)
                    path.lineTo(29f,0f)
                    p.color=light
                    c.drawPath(path,p)
                    line(-3f,-60f,-3f,5f,ink,2f)
                    line(-19f,5f,34f,5f,ink,6f)
                    c.restore()
                }
            }
            Scene.Grove -> for(i in -8..8) {
                val x = i*27f
                val y = 35f - (i*i*23%77)
                line(x,130f,x+wave*3,y,ink,4f)
                for(j in 1..14) {
                    val a = x+wave*3
                    line(a,y+j*5,a-j*1.45f,y+j*6+5,ink,6f)
                    line(a,y+j*5,a+j*1.45f,y+j*6+5,ink,6f)
                }
            }
            Scene.Stairs -> for(i in 0..13) {
                val x = 100f-i*20
                val y = 9f+i*11
                p.color=ink
                c.drawRect(x,y,x+21,145f,p)
                line(x,y,x+20,y,light,1.5f+sin(t+i))
            }
            Scene.City -> for(i in -10..10) {
                val x = i*21f
                val y = 67f-abs(i*47%89)
                p.color=ink
                c.drawRect(x,y,x+20,140f,p)
                for(j in 0..15) {
                    if (y + 6 + j*5 > 108) break
                    if ((i+j)%3==0) line(x+4+j%2*8,y+6+j*5,x+8+j%2*8,y+6+j*5,light,1.3f+sin(t+i+j))
                }
            }
            Scene.Orbit -> {
                disc(0f,0f,32f,light)
                disc(7f,2f,28f,ink)
                for(i in 1..3) {
                    c.rotate(-18f)
                    p.style=Paint.Style.STROKE
                    p.color=light
                    p.strokeWidth=.75f
                    val r = 48f+i*24
                    c.drawOval(-r,-r*.45f,r,r*.45f,p)
                    p.style=Paint.Style.FILL
                    disc(r*cos(t/i),r*.45f*sin(t/i),4f,light)
                }
                c.rotate(54f)
            }
            Scene.Road -> for(i in 0..100) {
                val f=i/100f
                val x=sin(f*7)*f*56
                val y=48+f*135
                line(x-f*47,y,x+f*47,y,ink,3f)
                if ((i - (t*10 % 15) + 15) % 15 < 7) disc(x,y,2*f,light)
            }
            Scene.Constellation -> {
                var x=-134f
                var y=0f
                for(i in 0..7) {
                    val a=i*38f-134
                    val b=sin(i*2.3f)*32
                    line(x,y,a,b,light)
                    disc(a,b,4+sin(i+t),light)
                    x=a
                    y=b
                }
            }
            Scene.Prism -> {
                for(i in -2..2) {
                    val x=i*32f
                    val a=x*.62f+wave*6
                    line(x,0f,0f,66f,light)
                    line(x,0f,a,-32f,light)
                    line(x,0f,-a,-32f,light,.5f)
                }
                line(-64f,0f,64f,0f,light)
                line(-40+wave*6,-32f,40+wave*6,-32f,light)
            }
            Scene.Pendulum -> {
                val a=.68f*sin(t*1.8f)
                line(-63f,-64f,63f,-64f,light)
                line(0f,-64f,108*sin(a),108*cos(a)-64,light)
                disc(108*sin(a),108*cos(a)-64,15f,light)
            }
            Scene.Lanterns -> for(i in 1..17) {
                val x=(i*71%374)-187f+wave*4
                val d=(i*53+t*7)%180
                val y=95-d
                p.color=light
                p.alpha=(min(1f,min(d,180-d)/30)*255).toInt()
                c.drawRoundRect(x-4,y-6,x+4,y+6,2f,2f,p)
            }
            Scene.Bridge -> {
                line(-edge,58f,edge,58f,ink,6f)
                for (side in -1..1 step 2) {
                    val tower = side * 118f
                    line(tower, -78f, tower, 140f, ink, 6f)
                    line(tower, -78f, tower * 1.8f, 58f, ink, 2f)
                    disc(tower, -80f, 2f, light)
                }
                for(i in -11..11) {
                    val x=i*10f
                    val y=48-x*x*.009f
                    line(x,y,x,58f,ink)
                    line(x,y,x+10,48-(x+10)*(x+10)*.009f,ink,2f)
                }
                disc(129*sin(t*.3f),52f,3f,light)
            }
        }
        p.textAlign=Paint.Align.CENTER
        p.typeface=serif
        p.textSize=26f
        p.color=0xfffff6ea.toInt()
        val center = -h/scale*.27f
        lines.forEachIndexed { i, row ->
            c.drawText(row,0f,center+9+(i-(lines.size-1)*.5f)*33,p)
        }
        p.typeface=label
        p.textSize=10f
        p.letterSpacing=.22f
        p.color=light
        val top=center-lines.size*16-30
        c.drawText(caption,0f,top,p)
        p.letterSpacing=0f
        line(-45f,top+12,45f,top+12,0x44ffffff)
        line(-45f,top+12,-45+90*progress,top+12,light)
        c.restore()
    }
}
