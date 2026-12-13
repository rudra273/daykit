package com.daykit.feature.home.domain

import com.daykit.navigation.Routes

/** Priority tier rendered as a tracked uppercase eyebrow on flagship/tour spotlight cards. */
enum class HomeBannerTier(val eyebrow: String?) {
    BestFeature("BEST FEATURE"),
    Tour("30-SEC TOUR"),
    TryTool(null),
}

/** Curated visual presentation matched to each tool's personality. */
enum class SpotlightCardStyle {
    ApplePoster,
    LinearBento,
    VibrantGlass,
    Tonal,
    SplitEditorial,
}

/** Visual artwork motif drawn inside the spotlight card. */
enum class SpotlightArt {
    KeyStore,
    Focus,
    AutoBackup,
    Tour,
    AppLock,
    Dayflow,
    Notes,
    FileVault,
    Habits,
    Expenses,
    Canvas,
    Scanner,
    ImageTool,
    Reminders,
    DeviceManager,
    Dns,
    EventLight,
}

/** Action taken when the user taps a spotlight card. */
sealed interface SpotlightAction {
    data class OpenRoute(val route: String) : SpotlightAction
    data object OpenTour : SpotlightAction
}

/**
 * Snapshot of which DayKit features the user has already started using.
 * Data-backed tools rely on actual saved items so peeking doesn't hide a helpful
 * spotlight prematurely; stateless utilities rely on [openedToolRoutes].
 */
data class HomeUsageSnapshot(
    val hasKeyStoreEntries: Boolean = false,
    val hasFocusActivity: Boolean = false,
    val hasBackupConfigured: Boolean = false,
    val hasLockedApps: Boolean = false,
    val hasDayflowActivity: Boolean = false,
    val hasSecureNotes: Boolean = false,
    val hasVaultFiles: Boolean = false,
    val hasHabits: Boolean = false,
    val hasExpenses: Boolean = false,
    val hasReminders: Boolean = false,
    val openedToolRoutes: Set<String> = emptySet(),
)

/** One resolved card inside the Home Spotlight carousel deck. */
data class HomeSpotlightCard(
    val id: String,
    val route: String?,
    val tier: HomeBannerTier,
    val style: SpotlightCardStyle,
    val title: String,
    val subtitle: String,
    val ctaLabel: String,
    val art: SpotlightArt,
    val action: SpotlightAction,
)

/** Internal specification for a usage-aware feature/utility spotlight. */
data class HomeFeatureBannerSpec(
    val id: String,
    val route: String,
    val targetRoute: String = route,
    val tier: HomeBannerTier,
    val style: SpotlightCardStyle,
    val title: String,
    val subtitle: String,
    val ctaLabel: String,
    val art: SpotlightArt,
    val isAlreadyUsing: (HomeUsageSnapshot) -> Boolean,
) {
    fun toCard(): HomeSpotlightCard = HomeSpotlightCard(
        id = id,
        route = route,
        tier = tier,
        style = style,
        title = title,
        subtitle = subtitle,
        ctaLabel = ctaLabel,
        art = art,
        action = SpotlightAction.OpenRoute(targetRoute),
    )
}

/**
 * Pure selector for the Home Spotlight carousel deck.
 *
 * Always includes the 3 core evergreen banners (Canvas wallpapers, Focus / Shorts Blocker,
 * and Device Manager) plus any remaining unused tool spotlights and the 30-sec Tour card
 * until the user adopts each tool or finishes the tour — deduplicated by route.
 */
object HomeBannerEngine {
    const val TOUR_BANNER_ID = "home_tour_guide"

    val tourCard: HomeSpotlightCard = HomeSpotlightCard(
        id = TOUR_BANNER_ID,
        route = null,
        tier = HomeBannerTier.Tour,
        style = SpotlightCardStyle.ApplePoster,
        title = "16 tools, zero clutter",
        subtitle = "Take a 30-second tour to discover everything in DayKit.",
        ctaLabel = "Start tour",
        art = SpotlightArt.Tour,
        action = SpotlightAction.OpenTour,
    )

    val catalog: List<HomeFeatureBannerSpec> = listOf(
        HomeFeatureBannerSpec(
            id = "feature_keystore",
            route = Routes.TOOL_KEYSTORE,
            tier = HomeBannerTier.BestFeature,
            style = SpotlightCardStyle.ApplePoster,
            title = "Passwords in chat?",
            subtitle = "Lock logins, cards & recovery codes offline in AES-256.",
            ctaLabel = "Open Key Store",
            art = SpotlightArt.KeyStore,
            isAlreadyUsing = { it.hasKeyStoreEntries },
        ),
        HomeFeatureBannerSpec(
            id = "feature_focus",
            route = Routes.TOOL_FOCUS,
            targetRoute = Routes.TOOL_FOCUS_SHORTS,
            tier = HomeBannerTier.BestFeature,
            style = SpotlightCardStyle.VibrantGlass,
            title = "Doomscrolling again?",
            subtitle = "Limit your Reels & Shorts, or lock distractions out.",
            ctaLabel = "Try Focus",
            art = SpotlightArt.Focus,
            isAlreadyUsing = { it.hasFocusActivity },
        ),
        HomeFeatureBannerSpec(
            id = "feature_auto_backup",
            route = Routes.SETTINGS_BACKUP,
            tier = HomeBannerTier.BestFeature,
            style = SpotlightCardStyle.SplitEditorial,
            title = "Lost phone? Stay safe",
            subtitle = "Turn on zero-knowledge Drive backup in 3 quick steps.",
            ctaLabel = "Set up backup",
            art = SpotlightArt.AutoBackup,
            isAlreadyUsing = { it.hasBackupConfigured },
        ),
        HomeFeatureBannerSpec(
            id = "feature_applock",
            route = Routes.TOOL_APPLOCK,
            tier = HomeBannerTier.BestFeature,
            style = SpotlightCardStyle.ApplePoster,
            title = "Lending your phone?",
            subtitle = "Keep chats, gallery & banking locked behind your PIN.",
            ctaLabel = "Set up App Lock",
            art = SpotlightArt.AppLock,
            isAlreadyUsing = { it.hasLockedApps },
        ),
        HomeFeatureBannerSpec(
            id = "feature_dayflow",
            route = Routes.TOOL_DAYFLOW,
            tier = HomeBannerTier.BestFeature,
            style = SpotlightCardStyle.LinearBento,
            title = "Wake up with a plan",
            subtitle = "Map tomorrow tonight, log your mood & daily flow.",
            ctaLabel = "Try Dayflow",
            art = SpotlightArt.Dayflow,
            isAlreadyUsing = { it.hasDayflowActivity },
        ),
        HomeFeatureBannerSpec(
            id = "try_notes",
            route = Routes.TOOL_NOTES,
            tier = HomeBannerTier.TryTool,
            style = SpotlightCardStyle.Tonal,
            title = "For your eyes only",
            subtitle = "Write private notes & photos locked by your master key.",
            ctaLabel = "Open Notes",
            art = SpotlightArt.Notes,
            isAlreadyUsing = { it.hasSecureNotes },
        ),
        HomeFeatureBannerSpec(
            id = "try_habits",
            route = Routes.TOOL_HABITS,
            tier = HomeBannerTier.TryTool,
            style = SpotlightCardStyle.LinearBento,
            title = "Don't break the chain",
            subtitle = "Build daily streaks with one-tap home screen widgets.",
            ctaLabel = "Start a habit",
            art = SpotlightArt.Habits,
            isAlreadyUsing = { it.hasHabits },
        ),
        HomeFeatureBannerSpec(
            id = "try_expenses",
            route = Routes.TOOL_EXPENSES,
            tier = HomeBannerTier.TryTool,
            style = SpotlightCardStyle.SplitEditorial,
            title = "Where'd it all go?",
            subtitle = "Track spending & bills privately — no bank login.",
            ctaLabel = "Track expenses",
            art = SpotlightArt.Expenses,
            isAlreadyUsing = { it.hasExpenses },
        ),
        HomeFeatureBannerSpec(
            id = "try_canvas",
            route = Routes.TOOL_CANVAS,
            tier = HomeBannerTier.TryTool,
            style = SpotlightCardStyle.LinearBento,
            title = "Bored of this look?",
            subtitle = "Try live Orbital Horizon scenes & glass home widgets.",
            ctaLabel = "Try new wallpapers",
            art = SpotlightArt.Canvas,
            isAlreadyUsing = { Routes.TOOL_CANVAS in it.openedToolRoutes },
        ),
        HomeFeatureBannerSpec(
            id = "try_scanner",
            route = Routes.TOOL_SCANNER,
            tier = HomeBannerTier.TryTool,
            style = SpotlightCardStyle.Tonal,
            title = "Need a quick scan?",
            subtitle = "Scan receipts, bills & IDs offline — never uploaded.",
            ctaLabel = "Scan a doc",
            art = SpotlightArt.Scanner,
            isAlreadyUsing = { Routes.TOOL_SCANNER in it.openedToolRoutes },
        ),
        HomeFeatureBannerSpec(
            id = "try_reminders",
            route = Routes.TOOL_REMINDERS,
            tier = HomeBannerTier.TryTool,
            style = SpotlightCardStyle.SplitEditorial,
            title = "Never miss a thing",
            subtitle = "Recurring tasks & full-screen alarms that stay local.",
            ctaLabel = "Add reminder",
            art = SpotlightArt.Reminders,
            isAlreadyUsing = { it.hasReminders },
        ),
        HomeFeatureBannerSpec(
            id = "try_device_manager",
            route = Routes.TOOL_DEVICE_MANAGER,
            tier = HomeBannerTier.TryTool,
            style = SpotlightCardStyle.Tonal,
            title = "Storage running low?",
            subtitle = "Spot largest files, sleepy apps & battery drain fast.",
            ctaLabel = "Inspect device",
            art = SpotlightArt.DeviceManager,
            isAlreadyUsing = { Routes.TOOL_DEVICE_MANAGER in it.openedToolRoutes },
        ),
        HomeFeatureBannerSpec(
            id = "try_eventlight",
            route = Routes.TOOL_EVENTLIGHT,
            tier = HomeBannerTier.TryTool,
            style = SpotlightCardStyle.VibrantGlass,
            title = "Dim video call?",
            subtitle = "Turn your screen edge into a soft custom ring light.",
            ctaLabel = "Try Event Light",
            art = SpotlightArt.EventLight,
            isAlreadyUsing = { Routes.TOOL_EVENTLIGHT in it.openedToolRoutes },
        ),
    )

    /**
     * Always-relevant banners kept in rotation even when a user uses every tool,
     * each styled with a complementary visual language.
     */
    val evergreenCatalog: List<HomeSpotlightCard> = listOf(
        HomeSpotlightCard(
            id = "evergreen_canvas",
            route = Routes.TOOL_CANVAS,
            tier = HomeBannerTier.TryTool,
            style = SpotlightCardStyle.LinearBento,
            title = "Want a fresh look?",
            subtitle = "Try new live Orbital Horizon wallpapers & glass widgets.",
            ctaLabel = "Try new wallpapers",
            art = SpotlightArt.Canvas,
            action = SpotlightAction.OpenRoute(Routes.TOOL_CANVAS),
        ),
        HomeSpotlightCard(
            id = "evergreen_focus",
            route = Routes.TOOL_FOCUS,
            tier = HomeBannerTier.TryTool,
            style = SpotlightCardStyle.VibrantGlass,
            title = "Doomscrolling again?",
            subtitle = "Limit your Reels & Shorts, or start a strict lock-in.",
            ctaLabel = "Open Focus",
            art = SpotlightArt.Focus,
            action = SpotlightAction.OpenRoute(Routes.TOOL_FOCUS_SHORTS),
        ),
        HomeSpotlightCard(
            id = "evergreen_device",
            route = Routes.TOOL_DEVICE_MANAGER,
            tier = HomeBannerTier.TryTool,
            style = SpotlightCardStyle.Tonal,
            title = "Storage running low?",
            subtitle = "Check largest files, unused apps & battery health.",
            ctaLabel = "Inspect device",
            art = SpotlightArt.DeviceManager,
            action = SpotlightAction.OpenRoute(Routes.TOOL_DEVICE_MANAGER),
        ),
    )

    /**
     * Produces the ordered carousel deck: unused flagship & utility banners + the 30-sec
     * Tour (until finished) + the 3 always-on banners (Canvas, Focus, Device Manager),
     * deduplicated by route and respecting [hiddenToolRoutes].
     *
     * When [usage] is null (still unlocking/loading), shows the Tour card if eligible
     * so usage-dependent feature banners never flicker before DB reads settle.
     */
    fun buildDeck(
        usage: HomeUsageSnapshot?,
        hiddenToolRoutes: Set<String>,
        utilsTourCompleted: Boolean,
    ): List<HomeSpotlightCard> {
        val showTour = !utilsTourCompleted
        if (usage == null) {
            return if (showTour) listOf(tourCard) else emptyList()
        }

        val availableFeatures = catalog
            .filter { spec ->
                spec.route !in hiddenToolRoutes && !spec.isAlreadyUsing(usage)
            }
            .map { it.toCard() }

        return buildList {
            if (availableFeatures.isNotEmpty()) {
                add(availableFeatures.first())
            }
            if (showTour) {
                add(tourCard)
            }
            availableFeatures.drop(1).forEach { card ->
                add(card)
            }
            val includedRoutes = mapNotNull { it.route }.toSet()
            evergreenCatalog
                .filter { card ->
                    val route = card.route
                    route != null && route !in hiddenToolRoutes && route !in includedRoutes
                }
                .forEach { card ->
                    add(card)
                }
        }
    }
}
