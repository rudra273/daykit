package com.daykit.feature.dailywidgets

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import com.daykit.DayKitApplication
import com.daykit.core.util.TimeFormat
import com.daykit.feature.habit.data.HabitKind
import com.daykit.feature.weather.WeatherPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.SimpleTimeZone
import java.util.UUID

enum class DailyWidgetStyle(val label: String) {
    LIQUID_GLASS("Liquid Glass"),
    SOLID("Solid"),
}

enum class WidgetSurfaceTheme(val id: String, val label: String) {
    AUTO("auto", "Auto"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    fun resolveDark(defaultDark: Boolean): Boolean = when (this) {
        AUTO -> defaultDark
        LIGHT -> false
        DARK -> true
    }

    companion object {
        fun fromId(id: String?): WidgetSurfaceTheme =
            entries.firstOrNull { it.id == id } ?: AUTO
    }
}

enum class DailyWidgetType(
    val id: String,
    val title: String,
    val subtitle: String,
    val style: DailyWidgetStyle,
    val sizeLabel: String,
    /** width / height ratio */
    val aspectRatio: Float,
    /** default width as fraction of wallpaper screen width */
    val defaultWidthFraction: Float,
) {
    GLASS_WEATHER(
        id = "glass_weather",
        title = "Glass Weather",
        subtitle = "Live atmospheric clouds, rain, snow & sky",
        style = DailyWidgetStyle.LIQUID_GLASS,
        sizeLabel = "2 × 2",
        aspectRatio = 1.0f,
        defaultWidthFraction = 0.62f,
    ),
    SOLAR_ARC(
        id = "solar_arc",
        title = "Solar Arc",
        subtitle = "Sunrise & sunset horizon curve",
        style = DailyWidgetStyle.LIQUID_GLASS,
        sizeLabel = "2 × 2 · 4 × 2",
        aspectRatio = 1.0f,
        defaultWidthFraction = 0.62f,
    ),
    RADIAL_DIAL_CLOCK(
        id = "radial_clock",
        title = "Radial Dial Clock",
        subtitle = "Curved hour dial with glowing arc",
        style = DailyWidgetStyle.LIQUID_GLASS,
        sizeLabel = "4 × 2",
        aspectRatio = 1.92f,
        defaultWidthFraction = 0.88f,
    ),
    LIQUID_GLASS_CLOCK(
        id = "glass_clock",
        title = "Liquid 7-Seg Clock",
        subtitle = "Refractive frosted glass digital clock",
        style = DailyWidgetStyle.LIQUID_GLASS,
        sizeLabel = "4 × 2",
        aspectRatio = 2.15f,
        defaultWidthFraction = 0.88f,
    ),
    STEPS_BAR_CHART(
        id = "steps_chart",
        title = "Run & Walk Tracker",
        subtitle = "Start/stop session steps, km & history",
        style = DailyWidgetStyle.SOLID,
        sizeLabel = "4 × 2",
        aspectRatio = 1.72f,
        defaultWidthFraction = 0.88f,
    ),
    BENTO_BATTERY(
        id = "bento_battery",
        title = "Batteries",
        subtitle = "Minimalist power, charging & thermal bars",
        style = DailyWidgetStyle.SOLID,
        sizeLabel = "2 × 2",
        aspectRatio = 1.0f,
        defaultWidthFraction = 0.56f,
    ),
    BENTO_AGENDA(
        id = "bento_agenda",
        title = "Day Agenda",
        subtitle = "Today's reminders, routines & habits",
        style = DailyWidgetStyle.SOLID,
        sizeLabel = "4 × 2",
        aspectRatio = 1.96f,
        defaultWidthFraction = 0.88f,
    );

    companion object {
        fun fromId(id: String): DailyWidgetType? = entries.firstOrNull { it.id == id }
    }
}

data class WallpaperWidgetSlot(
    val uid: String = UUID.randomUUID().toString().take(8),
    val type: DailyWidgetType,
    val centerX: Float = 0.50f,
    val centerY: Float = 0.28f,
    val widthFraction: Float = type.defaultWidthFraction,
    val aspectRatioOverride: Float? = null,
    val surfaceTheme: WidgetSurfaceTheme = WidgetSurfaceTheme.AUTO,
) {
    val effectiveAspectRatio: Float
        get() = aspectRatioOverride ?: type.aspectRatio
}

/**
 * Persists multi-widget wallpaper placements inside [WeatherPrefs.prefs] so
 * [com.daykit.feature.wallpaper.WeatherGlassWallpaperService] picks up changes immediately.
 */
object WallpaperLayoutPrefs {
    private const val KEY_SLOTS_JSON = "wallpaper_widget_slots_json"

    fun loadSlots(context: Context): List<WallpaperWidgetSlot> {
        val prefs = WeatherPrefs.prefs(context)
        val raw = prefs.getString(KEY_SLOTS_JSON, null)
        if (raw == null) {
            return if (WeatherPrefs.wallpaperWeatherEnabled(context)) {
                listOf(
                    WallpaperWidgetSlot(
                        uid = "weather_default",
                        type = DailyWidgetType.GLASS_WEATHER,
                        centerX = WeatherPrefs.wallpaperCubeX(context),
                        centerY = WeatherPrefs.wallpaperCubeY(context),
                        widthFraction = WeatherPrefs.wallpaperCubeScale(context),
                    ),
                )
            } else {
                emptyList()
            }
        }
        return parseSlotsJson(raw)
    }

    fun saveSlots(context: Context, slots: List<WallpaperWidgetSlot>) {
        WeatherPrefs.prefs(context).edit()
            .putString(KEY_SLOTS_JSON, encodeSlotsJson(slots))
            .apply()
    }

    internal fun encodeSlotsJson(slots: List<WallpaperWidgetSlot>): String {
        val arr = JSONArray()
        for (slot in slots) {
            val obj = JSONObject()
                .put("uid", slot.uid)
                .put("type", slot.type.id)
                .put("cx", slot.centerX.coerceIn(0.10f, 0.90f))
                .put("cy", slot.centerY.coerceIn(0.08f, 0.92f))
                .put("wf", slot.widthFraction.coerceIn(0.32f, 0.94f))
            if (slot.aspectRatioOverride != null) {
                obj.put("ar", slot.aspectRatioOverride.coerceIn(0.75f, 2.4f))
            }
            if (slot.surfaceTheme != WidgetSurfaceTheme.AUTO) {
                obj.put("theme", slot.surfaceTheme.id)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    internal fun parseSlotsJson(raw: String): List<WallpaperWidgetSlot> = runCatching {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val type = DailyWidgetType.fromId(obj.optString("type")) ?: continue
                val arOverride = if (obj.has("ar")) {
                    obj.optDouble("ar", Double.NaN).takeIf { !it.isNaN() }?.toFloat()?.coerceIn(0.75f, 2.4f)
                } else {
                    null
                }
                add(
                    WallpaperWidgetSlot(
                        uid = obj.optString("uid", "w_$i"),
                        type = type,
                        centerX = obj.optDouble("cx", 0.5).toFloat().coerceIn(0.10f, 0.90f),
                        centerY = obj.optDouble("cy", 0.3).toFloat().coerceIn(0.08f, 0.92f),
                        widthFraction = obj.optDouble("wf", type.defaultWidthFraction.toDouble())
                            .toFloat()
                            .coerceIn(0.32f, 0.94f),
                        aspectRatioOverride = arOverride,
                        surfaceTheme = WidgetSurfaceTheme.fromId(obj.optString("theme", "")),
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())
}

data class SolarArcState(
    val sunriseText: String,
    val sunsetText: String,
    /** 0.0..1.0 across the full 24h day where 0.25 = sunrise, 0.50 = solar noon, 0.75 = sunset */
    val curveProgress: Float,
    val isDaytime: Boolean,
)

data class StepRunSession(
    val id: String,
    val startMillis: Long,
    val endMillis: Long,
    val steps: Int,
    val isActive: Boolean = false,
) {
    val distanceKm: Float get() = steps * 0.00076f
    val durationMinutes: Int get() = (((endMillis - startMillis).coerceAtLeast(0L)) / 60_000L).toInt()
}

data class StepsChartState(
    val isRunning: Boolean,
    val selectedIndex: Int,
    val sessions: List<StepRunSession>,
    val totalSlots: Int = 7,
) {
    val selectedSession: StepRunSession?
        get() = sessions.getOrNull(selectedIndex) ?: sessions.lastOrNull()
}

data class BatteryState(
    val levelPercent: Int,
    val isCharging: Boolean,
    val temperatureC: Float,
    val statusLabel: String,
    val detailLabel: String,
    val detailValue: String,
    val detailFraction: Float,
)

data class AgendaEventItem(
    val time: String,
    val title: String,
    val subtitle: String,
    val badge: String? = null,
    val sortKeyMillis: Long = Long.MAX_VALUE,
)

data class AgendaState(
    val dayOfWeek: String,
    val dayOfMonth: String,
    val monthName: String,
    val eventCountLabel: String,
    val items: List<AgendaEventItem>,
)

object DailyWidgetDataProvider {
    @Volatile
    private var cachedAgenda: AgendaState? = null

    fun loadSolarArcState(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        use24Hour: Boolean = TimeFormat.is24Hour(),
    ): SolarArcState {
        val snapshot = WeatherPrefs.loadSnapshot(context)
        return computeSolarArcState(
            nowMillis = nowMillis,
            sunriseMillis = snapshot.sunriseMillis,
            sunsetMillis = snapshot.sunsetMillis,
            utcOffsetSeconds = snapshot.utcOffsetSeconds,
            use24Hour = use24Hour,
        )
    }

    /** Pure solar arc calculation, honoring the selected city's UTC offset and user's 12/24h preference. */
    fun computeSolarArcState(
        nowMillis: Long,
        sunriseMillis: Long,
        sunsetMillis: Long,
        utcOffsetSeconds: Int? = null,
        use24Hour: Boolean = true,
    ): SolarArcState {
        val tz = if (utcOffsetSeconds != null) {
            SimpleTimeZone(utcOffsetSeconds * 1000, "CityTZ")
        } else {
            Calendar.getInstance().timeZone
        }
        val cal = Calendar.getInstance(tz).apply { timeInMillis = nowMillis }
        val nowMinutes = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

        val (riseMinutes, setMinutes, riseLabel, setLabel) = if (sunriseMillis > 0L && sunsetMillis > 0L) {
            val rCal = Calendar.getInstance(tz).apply { timeInMillis = sunriseMillis }
            val sCal = Calendar.getInstance(tz).apply { timeInMillis = sunsetMillis }
            val rH = rCal.get(Calendar.HOUR_OF_DAY)
            val rM = rCal.get(Calendar.MINUTE)
            val sH = sCal.get(Calendar.HOUR_OF_DAY)
            val sM = sCal.get(Calendar.MINUTE)
            Quad(
                rH * 60 + rM,
                sH * 60 + sM,
                TimeFormat.format(rH, rM, use24Hour),
                TimeFormat.format(sH, sM, use24Hour),
            )
        } else {
            Quad(
                6 * 60 + 28,
                18 * 60 + 19,
                TimeFormat.format(6, 28, use24Hour),
                TimeFormat.format(18, 19, use24Hour),
            )
        }

        val isDay = nowMinutes in riseMinutes until setMinutes
        val curveProgress = if (isDay) {
            val daySpan = (setMinutes - riseMinutes).coerceAtLeast(60).toFloat()
            0.25f + ((nowMinutes - riseMinutes) / daySpan).coerceIn(0f, 1f) * 0.50f
        } else {
            val nightSpan = (1440 - (setMinutes - riseMinutes)).coerceAtLeast(60).toFloat()
            val nightElapsed = if (nowMinutes >= setMinutes) {
                nowMinutes - setMinutes
            } else {
                (1440 - setMinutes) + nowMinutes
            }
            val frac = (nightElapsed / nightSpan).coerceIn(0f, 1f)
            if (frac < 0.5f) {
                0.75f + frac * 0.50f
            } else {
                (frac - 0.5f) * 0.50f
            }
        }.coerceIn(0.04f, 0.96f)

        return SolarArcState(
            sunriseText = riseLabel,
            sunsetText = setLabel,
            curveProgress = curveProgress,
            isDaytime = isDay,
        )
    }

    fun loadBatteryState(context: Context): BatteryState {
        val intent = runCatching {
            context.applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else 0
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL ||
            plugged != 0
        val tempTenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 300) ?: 300
        val tempC = tempTenths / 10f
        val health = intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_GOOD)
            ?: BatteryManager.BATTERY_HEALTH_GOOD
        val voltageMv = intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0

        val sourceLabel = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC Power"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> null
        }

        val statusLabel = when {
            status == BatteryManager.BATTERY_STATUS_FULL -> "Full"
            charging -> sourceLabel ?: "Charging"
            pct <= 20 -> "Low"
            else -> "On Battery"
        }

        val (healthLabel, healthFrac) = when (health) {
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Hot" to 0.35f
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold" to 0.50f
            BatteryManager.BATTERY_HEALTH_DEAD,
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE,
            -> "Check" to 0.25f
            else -> "Good" to 1.0f
        }

        val detailLabel = if (charging && sourceLabel != null) "Power" else "Health"
        val detailValue = if (charging && sourceLabel != null) {
            if (voltageMv > 1000) String.format(Locale.US, "%.2fV", voltageMv / 1000f) else sourceLabel
        } else {
            healthLabel
        }
        val detailFraction = if (charging && voltageMv > 1000) {
            ((voltageMv - 3200f) / 1300f).coerceIn(0.25f, 1f)
        } else {
            healthFrac
        }

        return BatteryState(
            levelPercent = pct,
            isCharging = charging,
            temperatureC = tempC,
            statusLabel = statusLabel,
            detailLabel = detailLabel,
            detailValue = detailValue,
            detailFraction = detailFraction,
        )
    }

    fun loadStepsState(context: Context, nowMillis: Long = System.currentTimeMillis()): StepsChartState =
        DeviceStepCounter.loadSessionState(context, nowMillis)

    /**
     * Fast synchronous read of the latest cached real agenda (or plain-prefs Focus routines
     * before the first async DB load finishes). Never returns hardcoded placeholder events.
     */
    fun loadAgendaState(
        context: Context? = null,
        nowMillis: Long = System.currentTimeMillis(),
        use24Hour: Boolean = TimeFormat.is24Hour(),
    ): AgendaState {
        cachedAgenda?.let { cached ->
            val currentDom = SimpleDateFormat("d", Locale.getDefault()).format(Date(nowMillis))
            if (cached.dayOfMonth == currentDom) return cached
        }
        val items = if (context != null) {
            loadFocusRoutineItems(context, nowMillis, use24Hour)
        } else {
            emptyList()
        }
        return buildAgendaState(nowMillis, items)
    }

    /**
     * Loads real today's agenda from DayKit's Reminders, armed Focus Routines, and active
     * build Habits on [Dispatchers.IO], updating the in-memory cache for fast redraws.
     */
    suspend fun loadAgendaStateAsync(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        use24Hour: Boolean = TimeFormat.is24Hour(),
    ): AgendaState = withContext(Dispatchers.IO) {
        val items = mutableListOf<AgendaEventItem>()
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        val endOfDayMillis = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

        // 1. Armed Focus Routines (plain prefs — always available even before DB unlock)
        items += loadFocusRoutineItems(context, nowMillis, use24Hour)

        // 2. Upcoming / overdue Reminders & incomplete build Habits (Room — readable when locked)
        val container = (context.applicationContext as? DayKitApplication)?.container
        if (container != null) {
            runCatching {
                val reminders = container.database.reminderDao().getPendingReminders()
                val timeFmt = SimpleDateFormat(TimeFormat.pattern(use24Hour), Locale.getDefault())
                for (r in reminders) {
                    val due = r.snoozedUntilMillis ?: r.pendingOccurrenceMillis ?: r.scheduledAtMillis
                    if (due < endOfDayMillis) {
                        val isOverdue = due < nowMillis
                        val badge = when {
                            r.snoozedUntilMillis != null -> "snoozed"
                            isOverdue -> "overdue"
                            else -> null
                        }
                        items += AgendaEventItem(
                            time = timeFmt.format(Date(due)),
                            title = r.title,
                            subtitle = if (isOverdue) "Reminder · Overdue" else "Reminder",
                            badge = badge,
                            sortKeyMillis = due,
                        )
                    }
                }
            }

            runCatching {
                val habits = container.database.habitDao().getAllHabits()
                val todayStr = today.toString()
                val completedHabitIds = container.database.habitDao().getAllLogs()
                    .filter { it.date == todayStr && it.completed && !it.relapse }
                    .mapTo(mutableSetOf()) { it.habitId }
                val pendingHabits = habits.filter {
                    it.active && it.kind == HabitKind.Build.name && it.habitId !in completedHabitIds
                }
                for (h in pendingHabits.take(3)) {
                    val timeText = if (h.reminderEnabled) {
                        TimeFormat.format(h.reminderHour, h.reminderMinute, use24Hour)
                    } else {
                        "Today"
                    }
                    val sortMs = if (h.reminderEnabled) {
                        today.atTime(h.reminderHour.coerceIn(0, 23), h.reminderMinute.coerceIn(0, 59))
                            .atZone(zone).toInstant().toEpochMilli()
                    } else {
                        endOfDayMillis - 1L
                    }
                    items += AgendaEventItem(
                        time = timeText,
                        title = h.name,
                        subtitle = "Habit · Daily check-in",
                        badge = null,
                        sortKeyMillis = sortMs,
                    )
                }
            }
        }

        val sorted = items.sortedBy { it.sortKeyMillis }.mapIndexed { idx, item ->
            if (idx == 0 && item.badge == null) item.copy(badge = "up next") else item
        }
        val state = buildAgendaState(nowMillis, sorted)
        cachedAgenda = state
        state
    }

    private fun loadFocusRoutineItems(
        context: Context,
        nowMillis: Long,
        use24Hour: Boolean,
    ): List<AgendaEventItem> {
        val container = (context.applicationContext as? DayKitApplication)?.container ?: return emptyList()
        val zone = ZoneId.systemDefault()
        val endOfDayMillis = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
            .plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val timeFmt = SimpleDateFormat(TimeFormat.pattern(use24Hour), Locale.getDefault())

        return runCatching {
            container.focusScheduleCache.getArmed()
                .filter { it.endMillis > nowMillis && it.startMillis < endOfDayMillis }
                .map { armed ->
                    val isLive = nowMillis in armed.startMillis until armed.endMillis
                    val mins = ((armed.endMillis - armed.startMillis) / 60_000L).coerceAtLeast(1L)
                    AgendaEventItem(
                        time = timeFmt.format(Date(armed.startMillis)),
                        title = armed.label.ifBlank { "Focus routine" },
                        subtitle = "Focus · ${mins}m${if (armed.strict) " · Strict" else ""}",
                        badge = if (isLive) "live" else null,
                        sortKeyMillis = armed.startMillis,
                    )
                }
        }.getOrDefault(emptyList())
    }

    internal fun buildAgendaState(nowMillis: Long, items: List<AgendaEventItem>): AgendaState {
        val date = Date(nowMillis)
        val dow = SimpleDateFormat("EEEE", Locale.getDefault()).format(date)
        val dom = SimpleDateFormat("d", Locale.getDefault()).format(date)
        val month = SimpleDateFormat("MMMM", Locale.getDefault()).format(date)
        val countLabel = when (items.size) {
            0 -> "All clear today"
            1 -> "1 item today"
            else -> "${items.size} items today"
        }
        return AgendaState(
            dayOfWeek = dow,
            dayOfMonth = dom,
            monthName = month,
            eventCountLabel = countLabel,
            items = items,
        )
    }

    fun clearCache() {
        cachedAgenda = null
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
