package com.daykit.feature.wallpaper

import android.graphics.*
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class ScenicTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun frame(preset: WallpaperPreset, t: Float, m: Set<SceneMotion>, pond: KoiPond? = null) =
        LiquidGlassWallpaperRenderer.renderBitmap(preset,300,650,timeSeconds=t,context=context,
            sceneMotion=m,pond=pond)

    @Test fun fourPreviews() {
        val sheet = Bitmap.createBitmap(1200,650,Bitmap.Config.ARGB_8888)
        val c = Canvas(sheet)
        SceneMotion.groups.entries.forEachIndexed { i,(preset,options) ->
            assertEquals(preset,WallpaperPreset.fromId(preset.id))
            assertTrue(frame(preset,0f,emptySet()).sameAs(frame(preset,9f,emptySet())))
            val pond = KoiPond()
            if (preset == WallpaperPreset.LIVE_KOI) {
                repeat(72) { pond.draw(Canvas(),300f,650f,it/30f,options.toSet()) }
            }
            c.drawBitmap(frame(preset,2.4f,options.toSet(),pond),300f*i,0f,null)
        }
        context.cacheDir.resolve("scenes.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG,100,it) }
    }

    @Test fun isolatedMotion() {
        for ((preset,options) in SceneMotion.groups) {
            for (effect in options) {
                val pond = KoiPond()
                val start = frame(preset,0f,setOf(effect),pond)
                if (effect == SceneMotion.FOLLOW) pond.point(.28f,.21f,0f)
                val t = if (effect == SceneMotion.RIPPLE) 1f else 2.7f
                assertFalse(effect.name,start.sameAs(frame(preset,t,setOf(effect),pond)))
            }
        }
    }
}
