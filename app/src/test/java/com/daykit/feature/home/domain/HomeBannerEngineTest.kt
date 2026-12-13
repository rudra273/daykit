package com.daykit.feature.home.domain

import com.daykit.navigation.Routes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeBannerEngineTest {
    @Test
    fun freshUser_includesAllUnusedFeaturesAndTourWithoutDuplicates() {
        val deck = HomeBannerEngine.buildDeck(
            usage = HomeUsageSnapshot(),
            hiddenToolRoutes = emptySet(),
            utilsTourCompleted = false,
        )

        assertEquals(HomeBannerEngine.catalog.size + 1, deck.size)
        assertEquals("feature_keystore", deck[0].id)
        assertEquals(HomeBannerTier.BestFeature, deck[0].tier)
        assertEquals(HomeBannerEngine.TOUR_BANNER_ID, deck[1].id)
        assertEquals(SpotlightAction.OpenTour, deck[1].action)
        assertEquals("feature_focus", deck[2].id)
        // Image Tool, File Vault (beta), and DNS Manager banners are excluded.
        assertTrue(deck.none { it.route == Routes.TOOL_IMAGE })
        assertTrue(deck.none { it.route == Routes.TOOL_FILEVAULT })
        assertTrue(deck.none { it.route == Routes.TOOL_DNS })
        // All 5 visual styles are represented across the catalog.
        assertEquals(SpotlightCardStyle.entries.toSet(), deck.map { it.style }.toSet())
        // No duplicate routes across unused + evergreen.
        val routes = deck.mapNotNull { it.route }
        assertEquals(routes.size, routes.toSet().size)
    }

    @Test
    fun loadingUsage_showsOnlyTourCardWhenEligibleSoFeatureCardsNeverFlicker() {
        val withTour = HomeBannerEngine.buildDeck(
            usage = null,
            hiddenToolRoutes = emptySet(),
            utilsTourCompleted = false,
        )
        val withoutTour = HomeBannerEngine.buildDeck(
            usage = null,
            hiddenToolRoutes = emptySet(),
            utilsTourCompleted = true,
        )

        assertEquals(listOf(HomeBannerEngine.TOUR_BANNER_ID), withTour.map { it.id })
        assertTrue(withoutTour.isEmpty())
    }

    @Test
    fun tourCardDropsWhenCompleted() {
        val deck = HomeBannerEngine.buildDeck(
            usage = HomeUsageSnapshot(),
            hiddenToolRoutes = emptySet(),
            utilsTourCompleted = true,
        )

        assertTrue(deck.none { it.id == HomeBannerEngine.TOUR_BANNER_ID })
        assertEquals("feature_keystore", deck[0].id)
        assertEquals("feature_focus", deck[1].id)
        assertEquals("feature_auto_backup", deck[2].id)
    }

    @Test
    fun startingToUseNonEvergreenFeature_removesItWhileFocusStaysAsEvergreen() {
        val deck = HomeBannerEngine.buildDeck(
            usage = HomeUsageSnapshot(
                hasKeyStoreEntries = true,
                hasFocusActivity = true,
            ),
            hiddenToolRoutes = emptySet(),
            utilsTourCompleted = true,
        )

        assertTrue(deck.none { it.route == Routes.TOOL_KEYSTORE })
        assertEquals("feature_auto_backup", deck.first().id)
        assertTrue(deck.any { it.id == "evergreen_focus" })
    }

    @Test
    fun hiddenTools_areExcludedFromBothCatalogAndEvergreen() {
        val deck = HomeBannerEngine.buildDeck(
            usage = HomeUsageSnapshot(hasKeyStoreEntries = true),
            hiddenToolRoutes = setOf(Routes.TOOL_FOCUS),
            utilsTourCompleted = true,
        )

        assertEquals("feature_auto_backup", deck.first().id)
        assertTrue(deck.none { it.route == Routes.TOOL_FOCUS })
    }

    @Test
    fun whenAllToolsUsed_alwaysShowsThreeEvergreenBanners() {
        val allUsed = HomeUsageSnapshot(
            hasKeyStoreEntries = true,
            hasFocusActivity = true,
            hasBackupConfigured = true,
            hasLockedApps = true,
            hasDayflowActivity = true,
            hasSecureNotes = true,
            hasVaultFiles = true,
            hasHabits = true,
            hasExpenses = true,
            hasReminders = true,
            openedToolRoutes = setOf(
                Routes.TOOL_CANVAS,
                Routes.TOOL_SCANNER,
                Routes.TOOL_DEVICE_MANAGER,
                Routes.TOOL_DNS,
                Routes.TOOL_EVENTLIGHT,
            ),
        )

        val deck = HomeBannerEngine.buildDeck(
            usage = allUsed,
            hiddenToolRoutes = emptySet(),
            utilsTourCompleted = true,
        )

        assertEquals(
            listOf("evergreen_canvas", "evergreen_focus", "evergreen_device"),
            deck.map { it.id },
        )
        assertEquals(
            listOf(
                SpotlightCardStyle.LinearBento,
                SpotlightCardStyle.VibrantGlass,
                SpotlightCardStyle.Tonal,
            ),
            deck.map { it.style },
        )
    }

    @Test
    fun unusedToolsPlusAlwaysOnThree_canBeMoreThanThreeWithoutDuplicateRoutes() {
        val someUnused = HomeUsageSnapshot(
            hasKeyStoreEntries = true,
            hasFocusActivity = true,
            hasBackupConfigured = true,
            hasLockedApps = true,
            hasDayflowActivity = true,
            hasSecureNotes = false,
            hasVaultFiles = false,
            hasHabits = true,
            hasExpenses = true,
            hasReminders = false,
            openedToolRoutes = setOf(
                Routes.TOOL_CANVAS,
                Routes.TOOL_SCANNER,
                Routes.TOOL_DEVICE_MANAGER,
                Routes.TOOL_DNS,
                Routes.TOOL_EVENTLIGHT,
            ),
        )

        val deck = HomeBannerEngine.buildDeck(
            usage = someUnused,
            hiddenToolRoutes = emptySet(),
            utilsTourCompleted = true,
        )

        // 2 unused tools (Notes, Reminders; File Vault excluded) + 3 always-on (Canvas, Focus, Device Manager) = 5
        assertEquals(
            listOf("try_notes", "try_reminders", "evergreen_canvas", "evergreen_focus", "evergreen_device"),
            deck.map { it.id },
        )
        val routes = deck.mapNotNull { it.route }
        assertEquals(routes.size, routes.toSet().size)
    }

    @Test
    fun everyCatalogAndEvergreenRouteIsValidAndUnique() {
        val ids = HomeBannerEngine.catalog.map { it.id } + HomeBannerEngine.evergreenCatalog.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        HomeBannerEngine.catalog.forEach { spec ->
            assertTrue("Unknown route ${spec.route}", spec.route in Routes.ALL_VALID)
            assertTrue("Unknown targetRoute ${spec.targetRoute}", spec.targetRoute in Routes.ALL_VALID)
        }
        HomeBannerEngine.evergreenCatalog.forEach { card ->
            assertTrue("Unknown route ${card.route}", card.route in Routes.ALL_VALID)
            val action = card.action
            if (action is SpotlightAction.OpenRoute) {
                assertTrue("Unknown action route ${action.route}", action.route in Routes.ALL_VALID)
            }
        }
    }

    @Test
    fun doomscrollingBannersOpenFocusShortsTab() {
        val featureFocus = HomeBannerEngine.catalog.first { it.id == "feature_focus" }.toCard()
        val evergreenFocus = HomeBannerEngine.evergreenCatalog.first { it.id == "evergreen_focus" }

        assertEquals(SpotlightAction.OpenRoute(Routes.TOOL_FOCUS_SHORTS), featureFocus.action)
        assertEquals(SpotlightAction.OpenRoute(Routes.TOOL_FOCUS_SHORTS), evergreenFocus.action)
    }
}
