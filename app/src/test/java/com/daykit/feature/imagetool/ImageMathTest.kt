package com.daykit.feature.imagetool

import com.daykit.feature.imagetool.domain.CropRect
import com.daykit.feature.imagetool.domain.ImageMath
import com.daykit.feature.imagetool.domain.ImageMetadataFormatter
import com.daykit.feature.imagetool.domain.OutputFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ImageMathTest {
    @Test
    fun fitWithin_neverUpscales() {
        assertEquals(800 to 600, ImageMath.fitWithin(800, 600, 2048))
        assertEquals(800 to 600, ImageMath.fitWithin(800, 600, null))
    }

    @Test
    fun fitWithin_scalesLongestEdge() {
        assertEquals(1000 to 500, ImageMath.fitWithin(4000, 2000, 1000))
        assertEquals(500 to 1000, ImageMath.fitWithin(2000, 4000, 1000))
    }

    @Test
    fun searchQuality_returnsHighestQualityUnderTarget() {
        // size == quality * 10 bytes
        assertEquals(50, ImageMath.searchQuality(500) { it * 10L })
        assertEquals(100, ImageMath.searchQuality(5000) { it * 10L })
    }

    @Test
    fun searchQuality_nullWhenUnreachable() {
        assertNull(ImageMath.searchQuality(10) { it * 10L })
    }

    @Test
    fun formatSize_picksUnit() {
        assertEquals("512 B", ImageMath.formatSize(512))
        assertEquals("200 KB", ImageMath.formatSize(200 * 1024L))
        assertEquals("1.50 MB", ImageMath.formatSize(1_572_864))
    }

    @Test
    fun croppedSize_appliesFractions() {
        assertEquals(1000 to 500, ImageMath.croppedSize(2000, 1000, CropRect(0f, 0f, 0.5f, 0.5f)))
        assertEquals(500 to 250, ImageMath.croppedSize(2000, 1000, CropRect(0.25f, 0.25f, 0.5f, 0.5f)))
        assertEquals(2000 to 1000, ImageMath.croppedSize(2000, 1000, null))
    }

    @Test
    fun decodeScale_targetsCroppedRegion() {
        val crop = CropRect(0f, 0f, 0.5f, 0.5f) // 2000x1000 -> 1000x500
        assertEquals(0.5f, ImageMath.decodeScale(2000, 1000, crop, 500), 0.001f)
        assertEquals(1f, ImageMath.decodeScale(2000, 1000, crop, 4000), 0.001f)
        assertEquals(1f, ImageMath.decodeScale(2000, 1000, crop, null), 0.001f)
    }

    @Test
    fun normalizeRotationAndOrientedSize() {
        assertEquals(0, ImageMath.normalizeRotation(0))
        assertEquals(90, ImageMath.normalizeRotation(90))
        assertEquals(270, ImageMath.normalizeRotation(-90))
        assertEquals(180, ImageMath.normalizeRotation(540))

        assertEquals(2000 to 1000, ImageMath.orientedSize(2000, 1000, 0))
        assertEquals(1000 to 2000, ImageMath.orientedSize(2000, 1000, 90))
        assertEquals(2000 to 1000, ImageMath.orientedSize(2000, 1000, 180))
        assertEquals(1000 to 2000, ImageMath.orientedSize(2000, 1000, 270))
    }

    @Test
    fun savingsPercentAndOutputFileName() {
        assertNull(ImageMath.savingsPercent(0L, 100L))
        assertEquals(95, ImageMath.savingsPercent(4_000_000L, 200_000L))
        assertEquals(-25, ImageMath.savingsPercent(1000L, 1250L))

        assertEquals("vacation_1-daykit.webp", ImageMath.outputFileName("vacation 1.jpg", OutputFormat.WEBP))
        assertEquals("image-daykit.png", ImageMath.outputFileName("...", OutputFormat.PNG))
    }

    @Test
    fun metadataFormatterDeduplicatesMakeAndFormatsExifDate() {
        assertEquals("Google Pixel 9", ImageMetadataFormatter.cameraLabel("Google", "Google Pixel 9"))
        assertEquals("Samsung SM-S928B", ImageMetadataFormatter.cameraLabel("Samsung", "SM-S928B"))
        assertNull(ImageMetadataFormatter.cameraLabel("  ", null))

        assertEquals("2026-12-13 10:15", ImageMetadataFormatter.formatExifDate("2026:12:13 10:15:22"))
        assertNull(ImageMetadataFormatter.formatExifDate(" "))
    }
}
