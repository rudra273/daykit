package com.daykit.feature.wallpaper

import android.graphics.Bitmap
import android.graphics.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class VelvetWallpaperTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun frame(t: Float, effects: Set<VelvetEffect>) =
        LiquidGlassWallpaperRenderer.renderBitmap(
            preset = WallpaperPreset.LIVE_VELVET,
            width = 941,
            height = 1672,
            timeSeconds = t,
            context = context,
            velvetEffects = effects,
        )

    private fun Bitmap.region(r: Rect): IntArray =
        IntArray(r.width() * r.height()).also {
            getPixels(it, 0, r.width(), r.left, r.top, r.width(), r.height())
        }

    @Test fun independentEffectsAndFixedMoon() {
        assertEquals(WallpaperPreset.LIVE_VELVET, WallpaperPreset.fromId("live_velvet"))
        val still = frame(0f, emptySet())
        assertTrue(still.sameAs(frame(6f, emptySet())))
        val moon = Rect(735, 510, 810, 690)
        val flowers = Rect(0, 280, 145, 450)
        for (effect in VelvetEffect.entries) {
            val time = when (effect) {
                VelvetEffect.BLINK -> 53f / 30f
                VelvetEffect.JEWELRY -> 1.11f
                else -> 1f
            }
            val active = frame(time, setOf(effect))
            assertFalse(effect.name, still.sameAs(active))
            if (effect != VelvetEffect.PETALS) {
                for (region in listOf(moon, flowers)) {
                    assertTrue(effect.name, still.region(region).contentEquals(active.region(region)))
                }
            }
            active.recycle()
        }
        val all = VelvetEffect.entries.toSet()
        assertTrue(frame(0f, all).sameAs(frame(14f, all)))
    }

    @Test fun doubleBlinkAffectsBothEyePanelsAndReopens() {
        val blink = setOf(VelvetEffect.BLINK)
        val open = frame(170f / 30f, blink)
        for (at in listOf(164, 176)) {
            val closed = frame(at / 30f, blink)
            for (region in listOf(Rect(310, 160, 410, 210), Rect(518, 402, 570, 428))) {
                assertFalse(open.region(region).contentEquals(closed.region(region)))
            }
        }
    }
}
