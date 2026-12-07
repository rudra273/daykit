package com.daykit.feature.wallpaper

import android.graphics.RuntimeShader
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ShaderWallpapersInstrumentedTest {

    @Test
    fun allTenAgslShadersCompileAndAcceptUniformsOnAndroid() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return

        for ((preset, spec) in ShaderWallpaperRegistry.allSpecs) {
            val shader = try {
                RuntimeShader(spec.agslSource)
            } catch (t: Throwable) {
                throw AssertionError("AGSL compilation failed for ${preset.id}: ${t.message}", t)
            }

            val cfg = spec.defaultConfig()
            val pal = spec.resolvePalette(cfg.paletteId)
            try {
                shader.setFloatUniform("uResolution", 1080f, 2400f)
                shader.setFloatUniform("uTime", 2.5f)
                shader.setFloatUniform("uPageOffset", 0.5f)
                shader.setFloatUniform("uP1", cfg.p1)
                shader.setFloatUniform("uP2", cfg.p2)
                shader.setFloatUniform("uP3", cfg.p3)
                shader.setFloatUniform("uP4", cfg.p4)
                shader.setFloatUniform("uP5", cfg.p5)
                shader.setFloatUniform("uP6", cfg.p6)
                shader.setFloatUniform("uColorA", pal.colorA[0], pal.colorA[1], pal.colorA[2])
                shader.setFloatUniform("uColorB", pal.colorB[0], pal.colorB[1], pal.colorB[2])
                shader.setFloatUniform("uColorC", pal.colorC[0], pal.colorC[1], pal.colorC[2])
                shader.setFloatUniform("uBgColor", pal.bgColor[0], pal.bgColor[1], pal.bgColor[2])
                shader.setFloatUniform("uIsLight", if (pal.isLight) 1f else 0f)
            } catch (t: Throwable) {
                throw AssertionError("AGSL uniform binding failed for ${preset.id}: ${t.message}", t)
            }
        }
    }

    @Test
    fun allTenFallbackRenderersProduceNonUniformBitmaps() {
        for ((preset, spec) in ShaderWallpaperRegistry.allSpecs) {
            val cfg = spec.defaultConfig()
            val bmp = LiquidGlassWallpaperRenderer.renderBitmap(
                preset = preset,
                width = 200,
                height = 132,
                timeSeconds = 1.8f,
                shaderConfig = cfg,
            )
            try {
                val pixels = IntArray(bmp.width * bmp.height)
                bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
                val distinctColors = pixels.toHashSet().size
                assertTrue(
                    "Fallback thumbnail for ${preset.id} should have rich color variation (found $distinctColors)",
                    distinctColors > 12,
                )
            } finally {
                bmp.recycle()
            }
        }
    }

    @Test
    fun shaderWallpaperPrefsRoundTripAndReset() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preset = WallpaperPreset.LIVE_CHROMA_TORUS
        val spec = ShaderWallpaperRegistry.specFor(preset)!!
        val original = ShaderWallpaperPrefs.load(context, preset)
        try {
            val custom = ShaderWallpaperConfig(
                paletteId = "frost_pearl",
                p1 = 0.72f,
                p2 = 0.34f,
                p3 = 0.88f,
                p4 = 0.91f,
                p5 = 0.25f,
                p6 = 0.64f,
            )
            ShaderWallpaperPrefs.save(context, preset, custom)
            val loaded = ShaderWallpaperPrefs.load(context, preset)
            assertEquals("frost_pearl", loaded.paletteId)
            assertEquals(0.72f, loaded.p1, 0.001f)
            assertEquals(0.34f, loaded.p2, 0.001f)
            assertEquals(0.88f, loaded.p3, 0.001f)
            assertEquals(0.91f, loaded.p4, 0.001f)
            assertEquals(0.25f, loaded.p5, 0.001f)
            assertEquals(0.64f, loaded.p6, 0.001f)

            val reset = ShaderWallpaperPrefs.reset(context, preset)
            assertEquals(spec.defaultConfig().paletteId, reset.paletteId)
            assertEquals(spec.defaultConfig().p1, reset.p1, 0.001f)
        } finally {
            ShaderWallpaperPrefs.save(context, preset, original)
        }
    }
}
