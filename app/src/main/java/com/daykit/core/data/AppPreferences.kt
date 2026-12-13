package com.daykit.core.data

import android.content.Context
import android.content.SharedPreferences
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.core.content.edit
import com.daykit.core.designsystem.PREF_APP_PREFS
import java.time.DayOfWeek
import java.time.temporal.WeekFields
import java.util.Locale

/** How long a value copied from Key Store stays on the clipboard. 0 = never cleared. */
object ClipboardClear {
    const val DEFAULT_SECONDS = 30
    val OPTIONS_SECONDS = listOf(15, 30, 60, 120, 0)

    fun sanitize(seconds: Int): Int = if (seconds in OPTIONS_SECONDS) seconds else DEFAULT_SECONDS

    fun label(seconds: Int): String = when (seconds) {
        0 -> "Never"
        60 -> "After 1 minute"
        120 -> "After 2 minutes"
        else -> "After $seconds seconds"
    }
}

/**
 * When an app unlocked through App Lock needs the PIN again. Ordered from
 * strictest to most relaxed so "is this a weakening?" is an ordinal compare.
 */
enum class AppLockRelock(val label: String, val awayMillis: Long) {
    OnLeave("When I leave the app", 0L),
    OneMinute("1 minute after leaving", 60_000L),
    FiveMinutes("5 minutes after leaving", 5 * 60_000L),
    ScreenOff("When the screen turns off", Long.MAX_VALUE),
}

enum class WeekStart(val label: String) {
    Monday("Monday"),
    Sunday("Sunday"),
    System("Device default"),
}

enum class TimeFormatPreference(val label: String) {
    System("Device default"),
    Hour12("12-hour (1:30 PM)"),
    Hour24("24-hour (13:30)"),
}

enum class StartTab(val label: String) {
    Home("Home"),
    Today("Today"),
    Custom("Pinned tab"),
}

/** Tool shown in the customizable 4th bottom-navigation tab. */
enum class CustomNavTab(val label: String, val navLabel: String) {
    Focus("Focus", "Focus"),
    Habits("Habits", "Habits"),
    Dayflow("Dayflow", "Dayflow"),
    Expenses("Expenses", "Expenses"),
    Reminders("Reminders", "Reminders"),
    Notes("Notes", "Notes"),
    KeyStore("Key Store", "Keys"),
    FileVault("File Vault", "Vault"),
    AppLock("App Lock", "App Lock"),
    DeviceManager("Device Manager", "Device"),
    DnsManager("DNS Manager", "DNS"),
    Canvas("Canvas", "Canvas"),
}

enum class HomeCardSize(val label: String) {
    Compact("Compact"),
    Default("Default"),
    Large("Large"),
}

object HomeColumns {
    const val DEFAULT = 2
    val OPTIONS = listOf(1, 2, 3, 4)

    fun sanitize(columns: Int): Int = if (columns in OPTIONS) columns else DEFAULT
}

object ReminderSnooze {
    const val DEFAULT_MINUTES = 10
    val OPTIONS_MINUTES = listOf(5, 10, 15, 30)

    fun sanitize(minutes: Int): Int = if (minutes in OPTIONS_MINUTES) minutes else DEFAULT_MINUTES
}

/**
 * Non-secret app preferences in the same plain [SharedPreferences] file as the
 * theme and haptics, so formatters, receivers and services read them
 * synchronously without touching Keystore or SQLCipher.
 *
 * [init] runs in `DayKitApplication.onCreate`. Before that (plain JVM tests) the
 * getters return their defaults, which keeps pure helpers testable.
 */
object AppPreferences {
    const val KEY_CLIPBOARD_CLEAR_SECONDS = "clipboard_clear_seconds"
    const val KEY_APP_LOCK_RELOCK = "app_lock_relock"
    const val KEY_HIDE_IN_RECENTS = "hide_in_recents"
    const val KEY_CURRENCY = "currency_code"
    const val KEY_WEEK_START = "week_start"
    const val KEY_TIME_FORMAT = "time_format"
    const val KEY_SNOOZE_MINUTES = "reminder_snooze_minutes"
    const val KEY_REMINDER_FULL_SCREEN = "reminder_full_screen"
    const val KEY_NOTIFY_FOCUS_SESSION = "notify_focus_session"
    const val KEY_NOTIFY_FOCUS_LIMITS = "notify_focus_limits"
    const val KEY_NOTIFY_BACKUP_STATUS = "notify_backup_status"
    const val KEY_NOTIFY_FRONT_CAMERA = "notify_front_camera"
    const val KEY_PERMISSIONS_ONBOARDING_DONE = "permissions_onboarding_done"
    const val KEY_DISMISSED_BILL_OCCURRENCES = "expense_dismissed_bills"
    const val KEY_START_TAB = "start_tab"
    const val KEY_CUSTOM_NAV_TAB = "custom_nav_tab"
    const val KEY_HOME_HIDDEN_TOOLS = "home_hidden_tools"
    const val KEY_HOME_TOOL_ORDER = "home_tool_order"
    const val KEY_HOME_CARD_SIZE = "home_card_size"
    const val KEY_HOME_COLUMNS = "home_columns"
    const val KEY_HOME_SHOW_BANNERS = "home_show_banners"
    const val KEY_KEYSTORE_INTRO_SEEN = "keystore_intro_seen"
    const val KEY_UTILS_TOUR_COMPLETED = "utils_tour_completed_v2"
    const val KEY_TOUR_BANNER_DISMISSED = "tour_banner_dismissed_v2"
    const val KEY_DISMISSED_HOME_BANNERS = "dismissed_home_banners_v2"
    const val KEY_USED_TOOL_ROUTES = "used_tool_routes"
    const val KEY_DEVICE_MANAGER_FOLDER_URI = "device_manager_folder_uri"
    const val KEY_DEVICE_MANAGER_FOLDER_NAME = "device_manager_folder_name"
    const val KEY_DNS_CUSTOM_HOSTS = "dns_custom_hosts"
    const val KEY_EDITOR_RECENT_FILES = "editor_recent_files"
    const val KEY_EDITOR_FONT_SIZE = "editor_font_size"
    const val KEY_EDITOR_FONT_FAMILY = "editor_font_family"

    /** Existing data was entered in rupees, so INR stays the default rather than the locale's. */
    const val DEFAULT_CURRENCY = "INR"

    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    private val prefs: SharedPreferences?
        get() = appContext?.getSharedPreferences(PREF_APP_PREFS, Context.MODE_PRIVATE)

    // ── Security ──

    var clipboardClearSeconds: Int
        get() = ClipboardClear.sanitize(
            prefs?.getInt(KEY_CLIPBOARD_CLEAR_SECONDS, ClipboardClear.DEFAULT_SECONDS)
                ?: ClipboardClear.DEFAULT_SECONDS,
        )
        set(value) = edit { putInt(KEY_CLIPBOARD_CLEAR_SECONDS, ClipboardClear.sanitize(value)) }

    var appLockRelock: AppLockRelock
        get() = enumOrDefault(prefs?.getString(KEY_APP_LOCK_RELOCK, null), AppLockRelock.OnLeave)
        set(value) = edit { putString(KEY_APP_LOCK_RELOCK, value.name) }

    var hideInRecents: Boolean
        get() = prefs?.getBoolean(KEY_HIDE_IN_RECENTS, false) ?: false
        set(value) = edit { putBoolean(KEY_HIDE_IN_RECENTS, value) }

    // ── General ──

    var currencyCode: String
        get() = prefs?.getString(KEY_CURRENCY, null)
            ?.takeIf { code -> runCatching { java.util.Currency.getInstance(code) }.isSuccess }
            ?: DEFAULT_CURRENCY
        set(value) = edit { putString(KEY_CURRENCY, value) }

    var weekStart: WeekStart
        get() = enumOrDefault(prefs?.getString(KEY_WEEK_START, null), WeekStart.Monday)
        set(value) = edit { putString(KEY_WEEK_START, value.name) }

    /** The resolved first day of the week, following the device locale for [WeekStart.System]. */
    fun firstDayOfWeek(): DayOfWeek = when (weekStart) {
        WeekStart.Monday -> DayOfWeek.MONDAY
        WeekStart.Sunday -> DayOfWeek.SUNDAY
        WeekStart.System -> systemFirstDayOfWeek()
    }

    fun systemFirstDayOfWeek(): DayOfWeek = WeekFields.of(Locale.getDefault()).firstDayOfWeek

    var timeFormat: TimeFormatPreference
        get() = enumOrDefault(prefs?.getString(KEY_TIME_FORMAT, null), TimeFormatPreference.System)
        set(value) = edit { putString(KEY_TIME_FORMAT, value.name) }

    /** Whether times render as 13:30. Defaults to 12-hour when no context is available. */
    fun is24Hour(): Boolean = when (timeFormat) {
        TimeFormatPreference.Hour12 -> false
        TimeFormatPreference.Hour24 -> true
        TimeFormatPreference.System -> systemIs24Hour()
    }

    fun systemIs24Hour(): Boolean = appContext?.let(DateFormat::is24HourFormat) ?: false

    var startTab: StartTab
        get() = enumOrDefault(prefs?.getString(KEY_START_TAB, null), StartTab.Home)
        set(value) = edit { putString(KEY_START_TAB, value.name) }

    var customNavTab: CustomNavTab
        get() = enumOrDefault(prefs?.getString(KEY_CUSTOM_NAV_TAB, null), CustomNavTab.Focus)
        set(value) = edit { putString(KEY_CUSTOM_NAV_TAB, value.name) }

    // ── Reminders ──

    var snoozeMinutes: Int
        get() = ReminderSnooze.sanitize(
            prefs?.getInt(KEY_SNOOZE_MINUTES, ReminderSnooze.DEFAULT_MINUTES) ?: ReminderSnooze.DEFAULT_MINUTES,
        )
        set(value) = edit { putInt(KEY_SNOOZE_MINUTES, ReminderSnooze.sanitize(value)) }

    var reminderFullScreen: Boolean
        get() = prefs?.getBoolean(KEY_REMINDER_FULL_SCREEN, true) ?: true
        set(value) = edit { putBoolean(KEY_REMINDER_FULL_SCREEN, value) }

    // ── DayKit Alerts ──

    var notifyFocusSession: Boolean
        get() = prefs?.getBoolean(KEY_NOTIFY_FOCUS_SESSION, true) ?: true
        set(value) = edit { putBoolean(KEY_NOTIFY_FOCUS_SESSION, value) }

    var notifyFocusLimits: Boolean
        get() = prefs?.getBoolean(KEY_NOTIFY_FOCUS_LIMITS, true) ?: true
        set(value) = edit { putBoolean(KEY_NOTIFY_FOCUS_LIMITS, value) }

    var notifyBackupStatus: Boolean
        get() = prefs?.getBoolean(KEY_NOTIFY_BACKUP_STATUS, true) ?: true
        set(value) = edit { putBoolean(KEY_NOTIFY_BACKUP_STATUS, value) }

    /** Opt-in: prompts to turn on Event Light when the front camera opens. Off by default. */
    var notifyFrontCamera: Boolean
        get() = prefs?.getBoolean(KEY_NOTIFY_FRONT_CAMERA, false) ?: false
        set(value) = edit { putBoolean(KEY_NOTIFY_FRONT_CAMERA, value) }

    /** True once the user finished or skipped the optional permissions step in onboarding. */
    var permissionsOnboardingDone: Boolean
        get() = prefs?.getBoolean(KEY_PERMISSIONS_ONBOARDING_DONE, false) ?: false
        set(value) = edit { putBoolean(KEY_PERMISSIONS_ONBOARDING_DONE, value) }

    fun isBillOccurrenceDismissed(monthKey: String, billId: String): Boolean {
        val token = "$monthKey:$billId"
        return prefs?.getStringSet(KEY_DISMISSED_BILL_OCCURRENCES, null)?.contains(token) == true
    }

    fun markBillOccurrenceDismissed(monthKey: String, billId: String) {
        val current = prefs?.getStringSet(KEY_DISMISSED_BILL_OCCURRENCES, null)?.toMutableSet() ?: mutableSetOf()
        current.add("$monthKey:$billId")
        edit { putStringSet(KEY_DISMISSED_BILL_OCCURRENCES, current) }
    }

    /** Clears every non-secret preference. Part of a full data reset. */
    fun clearAll() {
        prefs?.edit(commit = true) { clear() }
    }

    // ── Home ──

    var homeHiddenTools: Set<String>
        get() = prefs?.getStringSet(KEY_HOME_HIDDEN_TOOLS, null)?.toSet() ?: emptySet()
        set(value) = edit { putStringSet(KEY_HOME_HIDDEN_TOOLS, value.toSet()) }

    /** Routes in the user's order. Tools missing from it keep their catalog position. */
    var homeToolOrder: List<String>
        get() = prefs?.getString(KEY_HOME_TOOL_ORDER, null)
            ?.split(',')
            ?.filter { it.isNotBlank() }
            ?: emptyList()
        set(value) = edit { putString(KEY_HOME_TOOL_ORDER, value.joinToString(",")) }

    var homeCardSize: HomeCardSize
        get() = enumOrDefault(prefs?.getString(KEY_HOME_CARD_SIZE, null), HomeCardSize.Default)
        set(value) = edit { putString(KEY_HOME_CARD_SIZE, value.name) }

    var homeColumns: Int
        get() = HomeColumns.sanitize(prefs?.getInt(KEY_HOME_COLUMNS, HomeColumns.DEFAULT) ?: HomeColumns.DEFAULT)
        set(value) = edit { putInt(KEY_HOME_COLUMNS, HomeColumns.sanitize(value)) }

    var homeShowBanners: Boolean
        get() = prefs?.getBoolean(KEY_HOME_SHOW_BANNERS, true) ?: true
        set(value) = edit { putBoolean(KEY_HOME_SHOW_BANNERS, value) }

    fun resetHomeLayout() = edit {
        remove(KEY_HOME_HIDDEN_TOOLS)
        remove(KEY_HOME_TOOL_ORDER)
        remove(KEY_HOME_CARD_SIZE)
        remove(KEY_HOME_COLUMNS)
        remove(KEY_HOME_SHOW_BANNERS)
    }

    // ── Onboarding tips, Tour & Discovery banners ──

    /** True once the user saw or dismissed the first-time security intro in Key Store. */
    var keyStoreIntroSeen: Boolean
        get() = prefs?.getBoolean(KEY_KEYSTORE_INTRO_SEEN, false) ?: false
        set(value) = edit { putBoolean(KEY_KEYSTORE_INTRO_SEEN, value) }

    /** True once the user completed or skipped the interactive Tour of Utils. */
    var utilsTourCompleted: Boolean
        get() = prefs?.getBoolean(KEY_UTILS_TOUR_COMPLETED, false) ?: false
        set(value) = edit { putBoolean(KEY_UTILS_TOUR_COMPLETED, value) }

    /** True once the user dismissed the Home Tour guide banner. */
    var tourBannerDismissed: Boolean
        get() = prefs?.getBoolean(KEY_TOUR_BANNER_DISMISSED, false) ?: false
        set(value) = edit { putBoolean(KEY_TOUR_BANNER_DISMISSED, value) }

    /** IDs of Home feature banners the user explicitly dismissed or skipped. */
    var dismissedHomeBanners: Set<String>
        get() = prefs?.getStringSet(KEY_DISMISSED_HOME_BANNERS, null)?.toSet() ?: emptySet()
        set(value) = edit { putStringSet(KEY_DISMISSED_HOME_BANNERS, value.toSet()) }

    fun dismissHomeBanner(bannerId: String) {
        val next = dismissedHomeBanners + bannerId
        dismissedHomeBanners = next
    }

    /** Tool routes the user has opened (used alongside real DB counts for dynamic Home banners). */
    var usedToolRoutes: Set<String>
        get() = prefs?.getStringSet(KEY_USED_TOOL_ROUTES, null)?.toSet() ?: emptySet()
        set(value) = edit { putStringSet(KEY_USED_TOOL_ROUTES, value.toSet()) }

    fun markToolUsed(route: String) {
        if (route in usedToolRoutes) return
        usedToolRoutes = usedToolRoutes + route
    }

    /** Restores dismissed Home spotlight tips and the Tour guide card. */
    fun resetHomeDiscoveryBanners() = edit {
        remove(KEY_UTILS_TOUR_COMPLETED)
        remove(KEY_TOUR_BANNER_DISMISSED)
        remove(KEY_DISMISSED_HOME_BANNERS)
    }

    // ── Device Manager ──

    /** Persisted SAF tree URI for the last scanned folder in Device Manager. */
    var deviceManagerFolderUri: String?
        get() = prefs?.getString(KEY_DEVICE_MANAGER_FOLDER_URI, null)?.takeIf { it.isNotBlank() }
        set(value) = edit {
            if (value.isNullOrBlank()) remove(KEY_DEVICE_MANAGER_FOLDER_URI)
            else putString(KEY_DEVICE_MANAGER_FOLDER_URI, value)
        }

    var deviceManagerFolderName: String?
        get() = prefs?.getString(KEY_DEVICE_MANAGER_FOLDER_NAME, null)?.takeIf { it.isNotBlank() }
        set(value) = edit {
            if (value.isNullOrBlank()) remove(KEY_DEVICE_MANAGER_FOLDER_NAME)
            else putString(KEY_DEVICE_MANAGER_FOLDER_NAME, value)
        }

    fun clearDeviceManagerFolder() = edit {
        remove(KEY_DEVICE_MANAGER_FOLDER_URI)
        remove(KEY_DEVICE_MANAGER_FOLDER_NAME)
    }

    // ── DNS Manager ──

    /** JSON-encoded list of user-bookmarked Private DNS hostnames. */
    var dnsCustomHostsJson: String
        get() = prefs?.getString(KEY_DNS_CUSTOM_HOSTS, null).orEmpty()
        set(value) = edit {
            if (value.isBlank()) remove(KEY_DNS_CUSTOM_HOSTS)
            else putString(KEY_DNS_CUSTOM_HOSTS, value)
        }

    // ── Editor ──

    var editorRecentFilesJson: String
        get() = prefs?.getString(KEY_EDITOR_RECENT_FILES, null).orEmpty()
        set(value) = edit {
            if (value.isBlank()) remove(KEY_EDITOR_RECENT_FILES)
            else putString(KEY_EDITOR_RECENT_FILES, value)
        }

    var editorFontSizeName: String
        get() = prefs?.getString(KEY_EDITOR_FONT_SIZE, null).orEmpty()
        set(value) = edit { putString(KEY_EDITOR_FONT_SIZE, value) }

    var editorFontFamilyName: String
        get() = prefs?.getString(KEY_EDITOR_FONT_FAMILY, null).orEmpty()
        set(value) = edit { putString(KEY_EDITOR_FONT_FAMILY, value) }

    /**
     * Compose state for [read] that updates whenever one of [keys] changes,
     * wherever the change was made.
     */
    @Composable
    fun <T> rememberPreference(vararg keys: String, read: () -> T): State<T> {
        val state = remember { mutableStateOf(read()) }
        val target = prefs
        DisposableEffect(target) {
            val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
                if (key == null || key in keys) state.value = read()
            }
            target?.registerOnSharedPreferenceChangeListener(listener)
            onDispose { target?.unregisterOnSharedPreferenceChangeListener(listener) }
        }
        return state
    }

    /** Registers [listener] for the process lifetime; used by app-scoped mirrors. */
    fun registerListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        prefs?.registerOnSharedPreferenceChangeListener(listener)
    }

    private inline fun edit(crossinline block: SharedPreferences.Editor.() -> Unit) {
        prefs?.edit { block() }
    }

    private inline fun <reified E : Enum<E>> enumOrDefault(name: String?, default: E): E =
        name?.let { stored -> enumValues<E>().firstOrNull { it.name == stored } } ?: default
}
