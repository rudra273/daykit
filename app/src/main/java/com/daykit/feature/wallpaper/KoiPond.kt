package com.daykit.feature.wallpaper

import android.graphics.*
import kotlin.math.*

/** A separate pair of articulated fish for each Studio preview and wallpaper engine. */
class KoiPond {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val paper = RadialGradient(0f,0f,920f,0xfffffdf1.toInt(),0xffd7cebb.toInt(),Shader.TileMode.CLAMP)
    private val fish = arrayOf(Fish(false),Fish(true))
    private var u = .5f
    private var v = .5f
    private var touched = -20f
    private var ripple = -20f
    private var last = -1f

    fun point(x: Float,y: Float,t: Float) {
        u = x.coerceIn(.08f,.92f)
        v = y.coerceIn(.1f,.9f)
        touched = t
        if (t-ripple > .45f) ripple = t
    }

    private inner class Fish(val black: Boolean) {
        var x = if (black) 203f else -203f
        var y = if (black) 80f else -80f
        var heading = if (black) 1.7f else -1.44f
        val sign = if (black) 1f else -1f
        val ink = if (black) 0xff20262a.toInt() else 0xffc53720.toInt()
        val fin = if (black) 0x96202b32.toInt() else 0x98d35030.toInt()

        fun steer(tx: Float,ty: Float,dt: Float) {
            val delta = atan2(ty-y,tx-x)-heading
            val turn = atan2(sin(delta),cos(delta))
            heading += turn.coerceIn(-2.4f*dt,2.4f*dt)
            val speed = min(176f,hypot(tx-x,ty-y)*1.6f)
            x += cos(heading)*speed*dt
            y += sin(heading)*speed*dt
        }

        fun paint(c: Canvas,t: Float) {
            c.save()
            c.translate(x,y)
            c.rotate(heading*180/PI.toFloat())
            val swim = t*3.5f+sign
            val bend = sin(swim)*29
            val end = sin(swim-1)*54
            for (side in -1..1 step 2) {
                c.save()
                c.scale(1f,side.toFloat())
                p.color = fin
                path.rewind()
                path.moveTo(-44f,27f)
                path.cubicTo(-56f,80f,-94f,83f+7*sin(swim),-122f,70f)
                path.quadTo(-94f,60f,-90f,29f)
                c.drawPath(path,p)
                path.rewind()
                path.moveTo(-216f,side*bend+8)
                path.cubicTo(-263f,side*end+22,-274f,side*end+63,-333f,side*end+57)
                path.quadTo(-300f,side*end+33,-291f,side*end)
                path.lineTo(-218f,side*bend-9)
                c.drawPath(path,p)
                p.strokeWidth = 1f
                for (j in 1..5) {
                    p.color = 0x70fff5df
                    path.rewind()
                    path.moveTo(-219f,side*bend)
                    path.quadTo(-278f,side*end+j*6,-289f-j*7,side*end+j*10)
                    p.style = Paint.Style.STROKE
                    c.drawPath(path,p)
                    p.style = Paint.Style.FILL
                }
                c.restore()
            }
            path.rewind()
            path.moveTo(9f,0f)
            path.cubicTo(5f,-41f,-64f,-59f,-132f,-35f)
            path.cubicTo(-181f,-19f+bend*.4f,-201f,bend-12,-233f,bend-10)
            path.lineTo(-233f,bend+10)
            path.cubicTo(-183f,bend+12,-166f,24f+bend*.4f,-128f,36f)
            path.cubicTo(-61f,58f,4f,41f,9f,0f)
            p.color = ink
            c.drawPath(path,p)
            c.save()
            c.clipPath(path)
            p.color = 0xfff6edda.toInt()
            for (j in 0..7) {
                val a = j*4f+sign
                c.drawCircle(-65f-j*16,30*cos(a),13f+10*sin(a)+8,p)
            }
            p.color = if (black) 0xffc93c23.toInt() else 0xff242425.toInt()
            c.drawCircle(-92f,17f,16f,p)
            c.drawCircle(-112f,26f,14f,p)
            p.color = 0x55fff4eb
            p.style = Paint.Style.STROKE
            for (j in 0..12) for (k in -4..4) {
                val a = -65f-j*10+(k%2)*5
                val b = k*10f
                c.drawArc(a,b,a+13,b+12,110f,140f,false,p)
            }
            c.restore()
            for (side in -1..1 step 2) {
                p.style = Paint.Style.STROKE
                p.color = ink
                p.strokeWidth = 1.8f
                path.rewind()
                path.moveTo(5f,side*10f)
                path.quadTo(20f,side*24f,-12f,side*41f)
                c.drawPath(path,p)
                p.style = Paint.Style.FILL
                p.color = 0xffffcd73.toInt()
                c.drawCircle(-24f,side*27f,5.6f,p)
                p.color = Color.BLACK
                c.drawCircle(-23f,side*27f,3.9f,p)
            }
            c.restore()
        }
    }

    fun draw(c: Canvas,w: Float,h: Float,t: Float,m: Set<SceneMotion>) {
        val scale = min(w/900,h/1240)
        val save = c.save()
        c.translate(w/2,h/2)
        c.scale(scale,scale)
        p.shader = paper
        p.alpha = 255
        c.drawPaint(p)
        p.shader = null
        val dt = (t-last).coerceIn(0f,.08f)
        last = t
        val tx = (u-.5f)*w/scale
        val ty = (v-.5f)*h/scale
        val follow = SceneMotion.FOLLOW in m && t-touched in 0f..3.8f
        val moving = SceneMotion.SWIM in m
        for (f in fish) {
            val angle = t*.47f + .96f
            if (follow) f.steer(tx+f.sign*40,ty+f.sign*36,dt)
            else if (moving) f.steer(257*cos(angle)*f.sign,360*sin(angle)*f.sign,dt)
        }
        if (SceneMotion.RIPPLE in m) {
            p.style = Paint.Style.STROKE
            for (i in 0..3) {
                val elapsed = t-ripple
                val tapped = elapsed in 0f..3.2f
                val age = (if (tapped) elapsed else t%5)-i*.36f
                if (age !in 0f..2.4f) continue
                p.color = Color.argb((90*(1-age/2.4f)).toInt(),75,90,89)
                p.strokeWidth = 2.2f
                c.drawCircle(if (tapped) tx else 0f,if (tapped) ty else 0f,age*134,p)
            }
            p.style = Paint.Style.FILL
        }
        for (f in fish) f.paint(c,if (moving || follow) t else 0f)
        if (SceneMotion.BLOSSOMS in m) for (i in 0..22) {
            c.save()
            c.translate((i*i*71+i*31)%863-430f+33*sin(i+t*.44f),(i*863+t*(9+i%9))%2200-1100)
            c.rotate(i*89f+t*18)
            p.color = if (i%4==0) 0xaec13825.toInt() else 0x95df8765.toInt()
            path.rewind()
            path.moveTo(0f,13f)
            path.cubicTo(-18f,-9f,-5f,-17f,0f,-10f)
            path.cubicTo(5f,-17f,15f,-9f,0f,13f)
            c.drawPath(path,p)
            c.restore()
        }
        c.restoreToCount(save)
    }
}
