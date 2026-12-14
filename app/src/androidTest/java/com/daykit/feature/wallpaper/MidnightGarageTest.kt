package com.daykit.feature.wallpaper

import android.graphics.*
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Test

class MidnightGarageTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private fun frame(time: Float, effects: Set<GarageEffect>) =
        LiquidGlassWallpaperRenderer.renderBitmap(WallpaperPreset.LIVE_MIDNIGHT_GARAGE,
            420,910,timeSeconds = time,context = context,garageEffects = effects)

    @Test fun frontLighting() {
        val still = frame(0f,emptySet())
        assertTrue(still.sameAs(frame(9f,emptySet())))
        for (effect in GarageEffect.entries) {
            val at = if (effect == GarageEffect.SWEEP) .28f else .85f
            assertFalse(effect.name,frame(at,setOf(effect)).sameAs(frame(4f,setOf(effect))))
        }
        val bright = frame(.85f,GarageEffect.defaults)
        assertTrue(Bitmap.createBitmap(still,130,530,110,32).sameAs(Bitmap.createBitmap(bright,130,530,110,32)))
        val sheet = Bitmap.createBitmap(840,910,Bitmap.Config.ARGB_8888)
        val c = Canvas(sheet)
        c.drawBitmap(still,0f,0f,null)
        c.drawBitmap(bright,420f,0f,null)
        context.cacheDir.resolve("garage.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG,100,it) }
    }
}
