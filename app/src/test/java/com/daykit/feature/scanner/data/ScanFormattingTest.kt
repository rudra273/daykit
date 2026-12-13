package com.daykit.feature.scanner.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

class ScanFormattingTest {
    @Test
    fun defaultFileNameUsesHumanReadableTimestamp() {
        val millis = ZonedDateTime.of(2026, 12, 13, 9, 5, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()
        assertEquals("Scan_2026-12-13_09-05.pdf", ScanFormatting.defaultFileName(millis, "pdf", ZoneOffset.UTC))
        assertEquals("Scan_2026-12-13_09-05.jpg", ScanFormatting.defaultFileName(millis, ".JPG", ZoneOffset.UTC))
    }

    @Test
    fun sanitizeFileNameCleansIllegalCharsAndEnforcesExtension() {
        assertEquals("Receipt_2026.pdf", ScanFormatting.sanitizeFileName("Receipt/2026", "Scan", "pdf"))
        assertEquals("Tax_Form.pdf", ScanFormatting.sanitizeFileName("Tax:Form.PDF", "Scan", "pdf"))
        assertEquals("Scan.pdf", ScanFormatting.sanitizeFileName("...", "Scan", "pdf"))
        assertEquals("Scan.pdf", ScanFormatting.sanitizeFileName("   ", "Scan", "pdf"))
        assertEquals("My_Doc.pdf", ScanFormatting.sanitizeFileName("..My*Doc", "Scan", "pdf"))
    }

    @Test
    fun formatFileSizeAndPagesHandleEdgeCases() {
        assertEquals("0 B", ScanFormatting.formatFileSize(-5L))
        assertEquals("512 B", ScanFormatting.formatFileSize(512L))
        assertEquals("2 KB", ScanFormatting.formatFileSize(2048L))
        assertEquals("1.50 MB", ScanFormatting.formatFileSize(1_572_864L))

        assertEquals("1 page", ScanFormatting.formatPageCount(0))
        assertEquals("1 page", ScanFormatting.formatPageCount(1))
        assertEquals("12 pages", ScanFormatting.formatPageCount(12))
    }

    @Test
    fun indexRoundTripPreservesMetadataAndSkipsMalformedEntries() {
        val original = listOf(
            ScannedDocument(
                id = "a1",
                displayName = "Invoice.pdf",
                storedFileName = "a1.pdf",
                pageCount = 3,
                sizeBytes = 245_760L,
                createdAtMillis = 1_700_000_000_000L,
            ),
            ScannedDocument(
                id = "b2",
                displayName = "ID_Card.pdf",
                storedFileName = "b2.pdf",
                pageCount = 1,
                sizeBytes = 82_100L,
                createdAtMillis = 1_700_000_050_000L,
            ),
        )
        val json = ScanFormatting.serializeIndex(original)
        val parsed = ScanFormatting.parseIndex(json)
        assertEquals(original, parsed)

        assertTrue(ScanFormatting.parseIndex("not-json").isEmpty())
        assertTrue(ScanFormatting.parseIndex("").isEmpty())
    }
}
