package com.daykit.feature.focus.data

import com.daykit.feature.focus.ui.circularTickDistance
import com.daykit.feature.focus.ui.generateConstellationNodes
import com.daykit.feature.focus.ui.generateDialTargets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class FocusModeLogicTest {
    private val base = 1_000_000L

    @Test fun timedSessionTransitionsThroughRunningQuickPeekAndExpired() {
        val timed = FocusModeSnapshot(
            active = true,
            sessionId = "s1",
            label = "Study",
            startedAtMillis = base,
            endAtMillis = base + 30 * 60_000L,
            durationMillis = 30 * 60_000L,
            quickPeekUntilMillis = 0L,
        )

        assertTrue(timed.isRunning(base + 5 * 60_000L))
        assertTrue(timed.isEnforcing(base + 5 * 60_000L))
        assertFalse(timed.isExpired(base + 5 * 60_000L))
        assertEquals(25 * 60_000L, timed.remainingMillis(base + 5 * 60_000L))

        val peeking = timed.copy(quickPeekUntilMillis = base + 10 * 60_000L)
        assertTrue(peeking.isRunning(base + 7 * 60_000L))
        assertTrue(peeking.isQuickPeeking(base + 7 * 60_000L))
        assertFalse(peeking.isEnforcing(base + 7 * 60_000L))
        assertTrue(peeking.isEnforcing(base + 11 * 60_000L))

        assertTrue(timed.isExpired(base + 30 * 60_000L))
        assertFalse(timed.isRunning(base + 30 * 60_000L))
        assertFalse(timed.isEnforcing(base + 30 * 60_000L))
    }

    @Test fun openEndedSessionNeverAutoExpiresAndTracksElapsed() {
        val open = FocusModeSnapshot(
            active = true,
            sessionId = "open1",
            startedAtMillis = base,
            endAtMillis = 0L,
            durationMillis = 0L,
        )

        assertTrue(open.isOpenEnded)
        assertTrue(open.isRunning(base + 5 * 60 * 60_000L))
        assertTrue(open.isEnforcing(base + 5 * 60 * 60_000L))
        assertFalse(open.isExpired(base + 5 * 60 * 60_000L))
        assertEquals(5 * 60 * 60_000L, open.elapsedMillis(base + 5 * 60 * 60_000L))
    }

    @Test fun minimalRedirectAllowsEssentialLauncherDaykitAndUserAllowedApps() {
        val essential = setOf("com.android.dialer", "com.android.emergency", "com.android.systemui")
        val launchers = setOf("com.sec.android.app.launcher")
        val allowed = setOf("com.spotify.music")

        assertFalse(
            FocusEssentialPackages.shouldRedirectToMinimalScreen(
                foregroundPackage = "com.daykit",
                daykitPackage = "com.daykit",
                allowedPackages = allowed,
                essentialPackages = essential,
                launcherPackages = launchers,
                isFocusModeEnforcing = true,
            ),
        )
        assertFalse(
            FocusEssentialPackages.shouldRedirectToMinimalScreen(
                foregroundPackage = "com.android.emergency",
                daykitPackage = "com.daykit",
                allowedPackages = allowed,
                essentialPackages = essential,
                launcherPackages = launchers,
                isFocusModeEnforcing = true,
            ),
        )
        assertFalse(
            FocusEssentialPackages.shouldRedirectToMinimalScreen(
                foregroundPackage = "com.spotify.music",
                daykitPackage = "com.daykit",
                allowedPackages = allowed,
                essentialPackages = essential,
                launcherPackages = launchers,
                isFocusModeEnforcing = true,
            ),
        )
        assertFalse(
            FocusEssentialPackages.shouldRedirectToMinimalScreen(
                foregroundPackage = "com.sec.android.app.launcher",
                daykitPackage = "com.daykit",
                allowedPackages = allowed,
                essentialPackages = essential,
                launcherPackages = launchers,
                isFocusModeEnforcing = true,
            ),
        )
        assertTrue(
            FocusEssentialPackages.shouldRedirectToMinimalScreen(
                foregroundPackage = "com.instagram.android",
                daykitPackage = "com.daykit",
                allowedPackages = allowed,
                essentialPackages = essential,
                launcherPackages = launchers,
                isFocusModeEnforcing = true,
            ),
        )
        assertFalse(
            FocusEssentialPackages.shouldRedirectToMinimalScreen(
                foregroundPackage = "com.instagram.android",
                daykitPackage = "com.daykit",
                allowedPackages = allowed,
                essentialPackages = essential,
                launcherPackages = launchers,
                isFocusModeEnforcing = false,
            ),
        )
    }

    @Test fun dialTargetsAndCircularDistanceAreWellSpaced() {
        val targets = generateDialTargets(seed = 42L)
        assertEquals(3, targets.size)
        targets.forEach { assertTrue(it in 0 until 60) }
        assertTrue(circularTickDistance(targets[0].toFloat(), targets[1].toFloat()) >= 14f)
        assertTrue(circularTickDistance(targets[1].toFloat(), targets[2].toFloat()) >= 14f)
        assertEquals(2f, circularTickDistance(59f, 1f), 0.001f)
    }

    @Test fun constellationNodesStayInBoundsAndWellSeparated() {
        val nodes = generateConstellationNodes(seed = 99L)
        assertEquals(5, nodes.size)
        assertEquals(listOf(1, 2, 3, 4, 5), nodes.map { it.number })
        nodes.forEach {
            assertTrue(it.xFraction in 0.14f..0.86f)
            assertTrue(it.yFraction in 0.14f..0.86f)
        }
        for (i in nodes.indices) {
            for (j in i + 1 until nodes.size) {
                val dist = hypot(
                    (nodes[i].xFraction - nodes[j].xFraction).toDouble(),
                    (nodes[i].yFraction - nodes[j].yFraction).toDouble(),
                )
                assertTrue("Nodes $i and $j overlapped ($dist)", dist >= 0.25)
            }
        }
    }
}
