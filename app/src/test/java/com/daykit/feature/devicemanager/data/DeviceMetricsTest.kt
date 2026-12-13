package com.daykit.feature.devicemanager.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeviceMetricsTest {
    @Test
    fun ratioHandlesZeroAndBounds() {
        assertEquals(0f, DeviceMetrics.ratio(50L, 0L), 0.0001f)
        assertEquals(0f, DeviceMetrics.ratio(-10L, 100L), 0.0001f)
        assertEquals(0.5f, DeviceMetrics.ratio(50L, 100L), 0.0001f)
        assertEquals(1f, DeviceMetrics.ratio(150L, 100L), 0.0001f)
    }

    @Test
    fun storageAndRamLevelsApplyThresholds() {
        assertEquals(MetricLevel.Healthy, DeviceMetrics.storageLevel(0.65f))
        assertEquals(MetricLevel.Warning, DeviceMetrics.storageLevel(0.82f))
        assertEquals(MetricLevel.Critical, DeviceMetrics.storageLevel(0.95f))

        assertEquals(MetricLevel.Healthy, DeviceMetrics.ramLevel(0.50f, lowMemory = false))
        assertEquals(MetricLevel.Warning, DeviceMetrics.ramLevel(0.80f, lowMemory = false))
        assertEquals(MetricLevel.Critical, DeviceMetrics.ramLevel(0.92f, lowMemory = false))
        assertEquals(MetricLevel.Critical, DeviceMetrics.ramLevel(0.40f, lowMemory = true))
    }

    @Test
    fun batteryLevelRespectsChargingAndHealth() {
        assertEquals(MetricLevel.Critical, DeviceMetrics.batteryLevel(10, charging = false, MetricLevel.Healthy))
        assertEquals(MetricLevel.Warning, DeviceMetrics.batteryLevel(20, charging = false, MetricLevel.Healthy))
        assertEquals(MetricLevel.Healthy, DeviceMetrics.batteryLevel(10, charging = true, MetricLevel.Healthy))
        assertEquals(MetricLevel.Critical, DeviceMetrics.batteryLevel(90, charging = true, MetricLevel.Critical))
        assertEquals(MetricLevel.Warning, DeviceMetrics.batteryLevel(90, charging = false, MetricLevel.Warning))
    }

    @Test
    fun formatDurationHandlesEdgeCases() {
        assertEquals("0m", DeviceMetrics.formatDuration(0L))
        assertEquals("< 1m", DeviceMetrics.formatDuration(30_000L))
        assertEquals("45m", DeviceMetrics.formatDuration(45 * 60_000L))
        assertEquals("2h", DeviceMetrics.formatDuration(120 * 60_000L))
        assertEquals("2h 15m", DeviceMetrics.formatDuration(135 * 60_000L))
    }

    @Test
    fun formatTemperatureAndVoltageRejectInvalidValues() {
        assertNull(DeviceMetrics.formatTemperature(null))
        assertNull(DeviceMetrics.formatTemperature(0))
        assertEquals("34.5°C", DeviceMetrics.formatTemperature(345))

        assertNull(DeviceMetrics.formatVoltage(null))
        assertNull(DeviceMetrics.formatVoltage(-1))
        assertEquals("4.18 V", DeviceMetrics.formatVoltage(4180))
    }

    @Test
    fun classifyFileUsesMimeThenExtension() {
        assertEquals(FileCategory.Video, DeviceMetrics.classifyFile("clip.bin", "video/mp4"))
        assertEquals(FileCategory.Image, DeviceMetrics.classifyFile("photo.heic", null))
        assertEquals(FileCategory.Audio, DeviceMetrics.classifyFile("track.flac", "application/octet-stream"))
        assertEquals(FileCategory.Document, DeviceMetrics.classifyFile("notes.pdf", "application/pdf"))
        assertEquals(FileCategory.Archive, DeviceMetrics.classifyFile("backup.zip", null))
        assertEquals(FileCategory.App, DeviceMetrics.classifyFile("release.apk", "application/vnd.android.package-archive"))
        assertEquals(FileCategory.Other, DeviceMetrics.classifyFile("blob.dat", null))
    }

    @Test
    fun treeDisplayNameParsesSafTreeIds() {
        assertEquals("Internal storage", DeviceMetrics.treeDisplayName("primary:"))
        assertEquals("Download", DeviceMetrics.treeDisplayName("primary:Download"))
        assertEquals("Camera", DeviceMetrics.treeDisplayName("primary:DCIM/Camera"))
        assertEquals("Selected folder", DeviceMetrics.treeDisplayName(null))
    }
}
