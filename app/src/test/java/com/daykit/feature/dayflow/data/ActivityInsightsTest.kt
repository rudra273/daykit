package com.daykit.feature.dayflow.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ActivityInsightsTest {
    private val today = LocalDate.of(2026, 12, 5)

    @Test
    fun formatRelativeDaysHandlesRecentAndOlderDates() {
        assertEquals("Today", ActivityInsights.formatRelativeDays(today, today))
        assertEquals("Yesterday", ActivityInsights.formatRelativeDays(today.minusDays(1), today))
        assertEquals("Tomorrow", ActivityInsights.formatRelativeDays(today.plusDays(1), today))
        assertEquals("14 days ago", ActivityInsights.formatRelativeDays(today.minusDays(14), today))
        assertEquals("3 months ago", ActivityInsights.formatRelativeDays(today.minusDays(95), today))
        assertEquals("1 year ago", ActivityInsights.formatRelativeDays(today.minusDays(400), today))
    }

    @Test
    fun averageIntervalDaysIgnoresDuplicateDaysAndNeedsTwoDates() {
        assertNull(ActivityInsights.averageIntervalDays(emptyList()))
        assertNull(ActivityInsights.averageIntervalDays(listOf(today, today)))
        val dates = listOf(
            today.minusDays(60),
            today.minusDays(60),
            today.minusDays(32),
            today,
        )
        // Gaps: 28 and 32 -> average 30
        assertEquals(30, ActivityInsights.averageIntervalDays(dates))
    }

    @Test
    fun classifiesBloodPressurePerAhaThresholds() {
        assertEquals(BloodPressureLevel.Normal, ActivityInsights.classifyBloodPressure(118, 76))
        assertEquals(BloodPressureLevel.Elevated, ActivityInsights.classifyBloodPressure(125, 78))
        assertEquals(BloodPressureLevel.HighStage1, ActivityInsights.classifyBloodPressure(132, 79))
        assertEquals(BloodPressureLevel.HighStage1, ActivityInsights.classifyBloodPressure(118, 84))
        assertEquals(BloodPressureLevel.HighStage2, ActivityInsights.classifyBloodPressure(145, 82))
        assertEquals(BloodPressureLevel.HighStage2, ActivityInsights.classifyBloodPressure(126, 92))
    }

    @Test
    fun cycleSummaryComputesEpisodesAverageLengthAndNextPrediction() {
        val logs = listOf(
            // Cycle 1: Oct 10..13
            periodLog("2026-10-10"),
            periodLog("2026-10-11"),
            periodLog("2026-10-12"),
            // Cycle 2: Nov 9..12 (30-day cycle)
            periodLog("2026-11-09"),
            periodLog("2026-11-10"),
            periodLog("2026-11-12"),
        )
        val summary = ActivityInsights.computeCycleSummary(logs, today)
        assertNotNull(summary)
        summary!!
        assertEquals(LocalDate.of(2026, 11, 9), summary.lastStartDate)
        assertEquals(30, summary.averageCycleLength)
        assertEquals(27, summary.cycleDay)
        assertFalse(summary.isOnPeriod)
        assertNull(summary.periodDay)
        assertEquals(LocalDate.of(2026, 12, 9), summary.predictedNextStart)
        assertEquals(4, summary.daysUntilNext)
        assertEquals(2, summary.trackedCycles)
    }

    @Test
    fun cycleSummaryDetectsActivePeriodDay() {
        val logs = listOf(
            periodLog(today.minusDays(2).toString()),
            periodLog(today.minusDays(1).toString()),
            periodLog(today.toString()),
        )
        val summary = ActivityInsights.computeCycleSummary(logs, today)!!
        assertTrue(summary.isOnPeriod)
        assertEquals(3, summary.periodDay)
        assertEquals(3, summary.cycleDay)
        assertEquals(ActivityInsights.DEFAULT_CYCLE_LENGTH_DAYS, summary.averageCycleLength)
    }

    @Test
    fun formatLogSummaryAdaptsByTrackerType() {
        val money: (Long) -> String = { "₹${it / 100}" }
        val bp = ActivityCatalog.builtInById(ActivityCatalog.ID_BLOOD_PRESSURE)!!
        val bpLog = DayflowActivityLogEntity("1", bp.id, today.toString(), 1L, value = 122.0, secondaryValue = 78.0, tag = "Resting")
        assertEquals("122/78 mmHg · Elevated · Resting", ActivityInsights.formatLogSummary(bp, bpLog, money))

        val run = ActivityCatalog.builtInById(ActivityCatalog.ID_RUNNING)!!
        val runLog = DayflowActivityLogEntity("2", run.id, today.toString(), 1L, value = 35.0, secondaryValue = 5.5, tag = "Easy run")
        assertEquals("35 min · 5.5 km · Easy run", ActivityInsights.formatLogSummary(run, runLog, money))

        val car = ActivityCatalog.builtInById(ActivityCatalog.ID_VEHICLE_SERVICE)!!
        val carLog = DayflowActivityLogEntity("3", car.id, today.toString(), 1L, secondaryValue = 42500.0, tag = "Oil change", costMinor = 350000L)
        assertEquals("Oil change · 42500 km · ₹3500", ActivityInsights.formatLogSummary(car, carLog, money))
    }

    @Test
    fun trackerStatusLineShowsWaterDailyGoalAndPeriodicInterval() {
        val water = ActivityCatalog.builtInById(ActivityCatalog.ID_WATER)!!
        val waterLogs = listOf(
            DayflowActivityLogEntity("w1", water.id, today.toString(), 1L, value = 250.0, unit = "ml"),
            DayflowActivityLogEntity("w2", water.id, today.toString(), 2L, value = 500.0, unit = "ml"),
        )
        assertEquals(
            "750 / 2500 ml today",
            ActivityInsights.trackerStatusLine(water, waterLogs, today) { "" },
        )

        val haircut = ActivityCatalog.builtInById(ActivityCatalog.ID_HAIRCUT)!!
        val haircutLogs = listOf(
            DayflowActivityLogEntity("h1", haircut.id, today.minusDays(44).toString(), 1L),
            DayflowActivityLogEntity("h2", haircut.id, today.minusDays(14).toString(), 2L),
        )
        assertEquals(
            "14 days ago · ~30d avg",
            ActivityInsights.trackerStatusLine(haircut, haircutLogs, today) { "" },
        )
    }

    @Test
    fun defaultsShowOnlyUsefulCoreTrackersAndKeepPeriodOff() {
        val defaultEnabled = ActivityCatalog.mergeWithStored(emptyList())
        val ids = defaultEnabled.map { it.id }.toSet()
        assertEquals(
            setOf(
                ActivityCatalog.ID_WATER,
                ActivityCatalog.ID_SLEEP,
                ActivityCatalog.ID_WALKING,
                ActivityCatalog.ID_GYM,
                ActivityCatalog.ID_HAIRCUT,
                ActivityCatalog.ID_READING,
                ActivityCatalog.ID_VEHICLE_SERVICE,
            ),
            ids,
        )
        assertFalse(ActivityCatalog.ID_PERIOD in ids)
        assertFalse(ActivityCatalog.ID_BLOOD_PRESSURE in ids)
        assertFalse(ActivityCatalog.ID_SHAVING in ids)
    }

    @Test
    fun catalogMergeEnablesOptInTrackersDisablesDefaultsAndAppendsCustom() {
        val stored = listOf(
            DayflowActivityEntity(
                id = ActivityCatalog.ID_WATER,
                name = "Hydration",
                category = ActivityCategory.BodyVitals.storageKey,
                inputType = ActivityInputType.Counter.storageKey,
                iconKey = "water_drop",
                colorKey = "cyan",
                unit = "ml",
                stepAmount = 250.0,
                dailyGoal = 3000.0,
                pinned = false,
                archived = false,
            ),
            DayflowActivityEntity(
                id = ActivityCatalog.ID_GYM,
                name = "Gym & Fitness",
                category = ActivityCategory.Fitness.storageKey,
                inputType = ActivityInputType.Duration.storageKey,
                iconKey = "gym",
                colorKey = "red",
                archived = true,
            ),
            DayflowActivityEntity(
                id = ActivityCatalog.ID_PERIOD,
                name = "Period & Cycle",
                category = ActivityCategory.BodyVitals.storageKey,
                inputType = ActivityInputType.Cycle.storageKey,
                iconKey = "cycle",
                colorKey = "pink",
                archived = false,
            ),
            DayflowActivityEntity(
                id = "custom_1",
                name = "Guitar Practice",
                category = ActivityCategory.Custom.storageKey,
                inputType = ActivityInputType.Duration.storageKey,
                iconKey = "music",
                colorKey = "purple",
                unit = "min",
                pinned = true,
                createdAtMillis = 100L,
            ),
        )
        val merged = ActivityCatalog.mergeWithStored(stored)
        val water = merged.first { it.id == ActivityCatalog.ID_WATER }
        assertEquals("Hydration", water.name)
        assertEquals(3000.0, water.dailyGoal)
        assertFalse(water.pinned)
        assertTrue(merged.none { it.id == ActivityCatalog.ID_GYM })
        assertTrue(merged.any { it.id == ActivityCatalog.ID_PERIOD })
        val custom = merged.firstOrNull { it.id == "custom_1" }
        assertNotNull(custom)
        assertFalse(custom!!.isBuiltIn)
        assertTrue(custom.pinned)

        // mergeAllWithStored still retains disabled trackers for Manage Trackers & history lookup
        val fullCatalog = ActivityCatalog.mergeAllWithStored(stored)
        val gym = fullCatalog.first { it.id == ActivityCatalog.ID_GYM }
        assertFalse(gym.enabled)
    }

    @Test
    fun formatNumberUsesDotDecimalInCommaLocalesAndGuardsNonFiniteValues() {
        val original = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.GERMANY)
            assertEquals("7.5", ActivityInsights.formatNumber(7.5))
            assertEquals("7", ActivityInsights.formatNumber(7.0))
            assertEquals("0", ActivityInsights.formatNumber(Double.NaN))
            assertEquals("0", ActivityInsights.formatNumber(Double.POSITIVE_INFINITY))
            assertEquals("0", ActivityInsights.formatNumber(Double.NEGATIVE_INFINITY))
        } finally {
            java.util.Locale.setDefault(original)
        }
    }

    private fun periodLog(date: String) = DayflowActivityLogEntity(
        id = "p_$date",
        activityId = ActivityCatalog.ID_PERIOD,
        date = date,
        loggedAtMillis = 1L,
        tag = "Medium",
    )
}
