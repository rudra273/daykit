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
    fun allAgslShadersCompileAndAcceptUniformsOnAndroid() {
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
                if (spec.usesWeatherUniforms) {
                    shader.setFloatUniform("uWeatherIntensity", 0.62f)
                    shader.setFloatUniform("uWeatherWind", 0.25f)
                    shader.setFloatUniform("uIsNight", 1f)
                }
            } catch (t: Throwable) {
                throw AssertionError("AGSL uniform binding failed for ${preset.id}: ${t.message}", t)
            }
        }
    }

    @Test
    fun allFallbackRenderersProduceNonUniformBitmaps() {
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
        val preset = WallpaperPreset.LIVE_NEBULA_FORGE
        val spec = ShaderWallpaperRegistry.specFor(preset)!!
        val original = ShaderWallpaperPrefs.load(context, preset)
        try {
            val custom = ShaderWallpaperConfig(
                paletteId = "orion",
                p1 = 0.72f,
                p2 = 0.34f,
                p3 = 0.88f,
                p4 = 0.91f,
                p5 = 0.25f,
                p6 = 0.64f,
            )
            ShaderWallpaperPrefs.save(context, preset, custom)
            val loaded = ShaderWallpaperPrefs.load(context, preset)
            assertEquals("orion", loaded.paletteId)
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

    @Test
    fun orbitalHorizonAgslCompilesBindsEarthShadersRendersAndPersists() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val earthTex = EarthMapGenerator.getOrCreate(context)
        assertTrue("Expected real NASA satellite imagery to load", earthTex.isNasaImagery)
        assertEquals(2048, earthTex.width)
        assertEquals(1024, earthTex.height)
        assertEquals(1024, earthTex.cloudWidth)
        assertEquals(512, earthTex.cloudHeight)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val shader = try {
                RuntimeShader(OrbitalHorizonRenderer.ORBITAL_HORIZON_AGSL)
            } catch (t: Throwable) {
                throw AssertionError("Orbital Horizon AGSL compilation failed: ${t.message}", t)
            }
            val cfg = OrbitalHorizonConfig(countryId = "in", syncWithTime = false, manualMinutes = 600f)
            val frame = OrbitalHorizonRenderer.resolveFrame(cfg)
            try {
                shader.setInputShader("uEarthDay", earthTex.dayShader)
                shader.setInputShader("uEarthNight", earthTex.nightShader)
                shader.setInputShader("uEarthClouds", earthTex.cloudsShader)
                shader.setFloatUniform("uResolution", 1080f, 2400f)
                shader.setFloatUniform("uTexSize", earthTex.width.toFloat(), earthTex.height.toFloat())
                shader.setFloatUniform("uCloudSize", earthTex.cloudWidth.toFloat(), earthTex.cloudHeight.toFloat())
                shader.setFloatUniform("uTime", 2.5f)
                shader.setFloatUniform("uCamPos", frame.camera.camPos[0], frame.camera.camPos[1], frame.camera.camPos[2])
                shader.setFloatUniform("uCamFwd", frame.camera.camFwd[0], frame.camera.camFwd[1], frame.camera.camFwd[2])
                shader.setFloatUniform("uCamRight", frame.camera.camRight[0], frame.camera.camRight[1], frame.camera.camRight[2])
                shader.setFloatUniform("uCamUp", frame.camera.camUp[0], frame.camera.camUp[1], frame.camera.camUp[2])
                shader.setFloatUniform("uSunDir", frame.astro.sunDirEcef[0], frame.astro.sunDirEcef[1], frame.astro.sunDirEcef[2])
                shader.setFloatUniform("uMoonDir", frame.astro.moonDirEcef[0], frame.astro.moonDirEcef[1], frame.astro.moonDirEcef[2])
                shader.setFloatUniform("uGmst", frame.astro.gmstRad.toFloat())
                shader.setFloatUniform("uAtmosphere", cfg.atmosphere)
                shader.setFloatUniform("uClouds", cfg.clouds)
                shader.setFloatUniform("uStars", cfg.stars)
                shader.setFloatUniform("uAurora", cfg.aurora)
            } catch (t: Throwable) {
                throw AssertionError("Orbital Horizon AGSL uniform binding failed: ${t.message}", t)
            }
        }

        // Software fallback / thumbnail render produces rich variation using NASA imagery
        val bmp = LiquidGlassWallpaperRenderer.renderBitmap(
            preset = WallpaperPreset.LIVE_ORBITAL_HORIZON,
            width = 200,
            height = 132,
            orbitalConfig = OrbitalHorizonConfig(countryId = "in", syncWithTime = false, manualMinutes = 540f),
            context = context,
        )
        try {
            val pixels = IntArray(bmp.width * bmp.height)
            bmp.getPixels(pixels, 0, bmp.width, 0, 0, bmp.width, bmp.height)
            val distinctColors = pixels.toHashSet().size
            assertTrue("Orbital Horizon fallback should have rich Earth colors (found $distinctColors)", distinctColors > 24)
        } finally {
            bmp.recycle()
        }

        // Prefs round-trip and reset
        val original = OrbitalHorizonPrefs.load(context)
        try {
            val custom = OrbitalHorizonConfig(
                countryId = "jp",
                syncWithTime = false,
                manualMinutes = 1110f,
                atmosphere = 0.82f,
                clouds = 0.34f,
                altitude = 0.72f,
                stars = 0.91f,
                aurora = 0.45f,
                horizon = 0.62f,
            )
            OrbitalHorizonPrefs.save(context, custom)
            val loaded = OrbitalHorizonPrefs.load(context)
            assertEquals("jp", loaded.countryId)
            assertEquals(false, loaded.syncWithTime)
            assertEquals(1110f, loaded.manualMinutes, 0.1f)
            assertEquals(0.82f, loaded.atmosphere, 0.001f)
            assertEquals(0.34f, loaded.clouds, 0.001f)
            assertEquals(0.72f, loaded.altitude, 0.001f)
            assertEquals(0.91f, loaded.stars, 0.001f)
            assertEquals(0.45f, loaded.aurora, 0.001f)
            assertEquals(0.62f, loaded.horizon, 0.001f)

            val reset = OrbitalHorizonPrefs.reset(context)
            assertEquals(OrbitalCountries.AUTO_ID, reset.countryId)
            assertTrue(reset.syncWithTime)
        } finally {
            OrbitalHorizonPrefs.save(context, original)
        }
    }
}
