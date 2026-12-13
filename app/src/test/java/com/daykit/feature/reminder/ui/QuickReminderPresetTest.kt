package com.daykit.feature.reminder.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class QuickReminderPresetTest {
    @Test
    fun computesOffsetsAndRollsTonightForwardWhenPast8Pm() {
        val afternoon = LocalDateTime.of(2026, 12, 13, 14, 10, 45)
        assertEquals(
            LocalDateTime.of(2026, 12, 13, 14, 25),
            computeQuickReminderTime(afternoon, QuickReminderPreset.In15Min),
        )
        assertEquals(
            LocalDateTime.of(2026, 12, 13, 15, 10),
            computeQuickReminderTime(afternoon, QuickReminderPreset.In1Hour),
        )
        assertEquals(
            LocalDateTime.of(2026, 12, 13, 20, 0),
            computeQuickReminderTime(afternoon, QuickReminderPreset.Tonight8Pm),
        )
        assertEquals(
            LocalDateTime.of(2026, 12, 14, 9, 0),
            computeQuickReminderTime(afternoon, QuickReminderPreset.Tomorrow9Am),
        )

        val lateNight = LocalDateTime.of(2026, 12, 13, 21, 30)
        assertEquals(
            LocalDateTime.of(2026, 12, 14, 20, 0),
            computeQuickReminderTime(lateNight, QuickReminderPreset.Tonight8Pm),
        )
    }
}
