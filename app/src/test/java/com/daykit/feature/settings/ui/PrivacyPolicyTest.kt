package com.daykit.feature.settings.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacyPolicyTest {
    @Test
    fun bundledPolicyHasUniqueSectionsAndPreservesAllText() {
        val source = File("src/main/res/raw/daykit_privacy.md").readText().trim()
        val parts = parsePolicy(source)
        assertEquals("DayKit Privacy Policy", parts.first().title)
        assertTrue(parts.first().paragraphs.first().startsWith("Updated "))
        assertTrue(parts.first().paragraphs.size > 1)
        assertEquals(parts.size, parts.distinctBy { it.title }.size)
        assertTrue(parts.all { it.title.isNotBlank() && it.paragraphs.isNotEmpty() })
        assertTrue(parts.any { it.title.contains("Accessibility") })
        assertTrue(parts.any { it.title.contains("deletion") })
        assertTrue(parts.any { it.title.contains("restore") })
        assertEquals(source, "# " + parts.joinToString("\n\n## ") {
            it.title + "\n\n" + it.paragraphs.joinToString("\n\n")
        })
        assertEquals(parts, parsePolicy(source.replace("\n", "\r\n")))
    }
}
