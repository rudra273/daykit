package com.daykit.feature.wallpaper

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.platform.app.InstrumentationRegistry
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class OneDayTest {
    @Test fun rotation() {
        val start = LocalDate.of(2024, 1, 1)
        val days = (0L..364L).map { OneDay.on(start.plusDays(it)) }
        assertEquals(365, days.map { it.quote }.distinct().size)
        assertEquals(15, days.map { it.scene }.distinct().size)
        assertEquals(days.first(), OneDay.on(start.plusDays(365)))
        assertTrue((days + days.first()).zipWithNext().all { (a,b) -> a.scene != b.scene })
    }

    @Test fun scenesAndMidnight() {
        val sheet = Bitmap.createBitmap(1000, 1200, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        fun frame(ms: Long, t: Float) = LiquidGlassWallpaperRenderer.renderBitmap(
            preset = WallpaperPreset.LIVE_ONE_DAY, width = 200, height = 400,
            nowUtcMillis = ms, timeSeconds = t,
        )
        for (i in 0..14) {
            val date = LocalDate.ofEpochDay(i.toLong())
            val ms = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            val still = frame(ms, 0f)
            assertTrue(still.sameAs(frame(ms + 3600000, 0f)))
            assertFalse(still.sameAs(frame(ms - 1, 0f)))
            assertFalse(still.sameAs(frame(ms, 2f)))
            canvas.drawBitmap(still, i%5*200f, i/5*400f, null)
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.cacheDir.resolve("one-day.png").outputStream().use {
            sheet.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
