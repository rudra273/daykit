package com.daykit.feature.canvas.ui

import android.content.ContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import com.daykit.feature.wallpaper.SceneMotion
import com.daykit.feature.wallpaper.VelvetEffect
import com.daykit.feature.wallpaper.WallpaperPreset
import com.daykit.feature.weather.WeatherPrefs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class WallpaperDraftTest {
    private val context = object : ContextWrapper(InstrumentationRegistry.getInstrumentation().targetContext) {
        override fun getApplicationContext() = this
        override fun getSharedPreferences(name: String, mode: Int) =
            baseContext.getSharedPreferences("preview_test_$name", mode)
        override fun getFilesDir() = File(cacheDir, "preview_test").apply { mkdirs() }
    }

    @Test fun sceneEditsOnlyPublishOnApply() {
        val prefs = WeatherPrefs.prefs(context)
        prefs.edit().clear().apply()
        for ((preset,options) in SceneMotion.groups) {
            val before = prefs.all
            val draft = WallpaperDraft(context,preset.id)
            val motion = setOf(options.first())
            draft.scenes.value = draft.scenes.value + (preset to motion)
            assertEquals(before,prefs.all)
            assertTrue(draft.publish())
            assertEquals(motion,SceneMotion.load(context,preset))
        }
    }

    @Test fun retiredPresetsDoNotExposeSavedPhotos() {
        for (id in listOf("live_manga", "live_behind_screen", "live_other_side")) {
            assertNull(WallpaperPreset.fromId(id))
            WeatherPrefs.setWallpaperPreset(context, id)
            assertEquals(WallpaperPreset.LIVE_ONE_DAY, WallpaperDraft(context, null).preset.value)
        }
        WeatherPrefs.setWallpaperPreset(context, null)
        assertNull(WallpaperDraft(context, null).preset.value)
    }

    @Test fun previewAndBackLeaveLiveSettingsAlone() {
        val prefs = WeatherPrefs.prefs(context)
        prefs.edit().clear().apply()
        WeatherPrefs.setWallpaperPreset(context, WallpaperPreset.LIVE_ONE_DAY.id)
        val original = prefs.all
        WallpaperPreset.entries.forEach { item ->
            val draft = WallpaperDraft(context, item.id)
            assertEquals(item, draft.preset.value)
            draft.firstPage.value = !draft.firstPage.value
            draft.dim.floatValue = .4f
            draft.slots.value = emptyList()
            draft.velvet.value = emptySet()
            draft.preset.value = WallpaperPreset.LIVE_BLACK_HOLE
            draft.discard()
            assertEquals(original, prefs.all)
        }
        val next = WallpaperDraft(context, WallpaperPreset.LIVE_VELVET.id)
        next.velvet.value = setOf(VelvetEffect.BLINK)
        assertEquals(original, prefs.all)
        assertTrue(next.publish())
        assertEquals(WallpaperPreset.LIVE_VELVET.id, WeatherPrefs.wallpaperPresetId(context))
        assertEquals(next.velvet.value, VelvetEffect.load(context))
    }

    @Test fun photoReplacementAndRemovalWaitForApply() = runBlocking {
        val original = WeatherPrefs.wallpaperPhotoFile(context)
        original.writeText("existing photo")
        val sample = File(context.filesDir, "sample.png")
        sample.outputStream().use {
            Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        val draft = WallpaperDraft(context, "")
        assertTrue(draft.pick(Uri.fromFile(sample)))
        val staged = draft.photoFile
        assertEquals("existing photo", original.readText())
        draft.discard()
        assertFalse(staged.exists())
        assertEquals("existing photo", original.readText())
        assertTrue(draft.pick(Uri.fromFile(sample)))
        assertTrue(draft.publish())
        assertTrue(original.length() > 100)
        draft.removePhoto()
        assertTrue(original.exists())
        assertTrue(draft.publish())
        assertFalse(original.exists())
    }
}
