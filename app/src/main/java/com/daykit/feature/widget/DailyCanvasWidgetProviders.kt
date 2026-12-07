package com.daykit.feature.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.os.Bundle
import android.widget.RemoteViews
import com.daykit.MainActivity
import com.daykit.R
import com.daykit.feature.dailywidgets.AgendaState
import com.daykit.feature.dailywidgets.DailyWidgetDataProvider
import com.daykit.feature.dailywidgets.DailyWidgetRenderer
import com.daykit.feature.dailywidgets.DailyWidgetType
import com.daykit.feature.dailywidgets.DeviceStepCounter
import com.daykit.feature.weather.WeatherSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Shared base [AppWidgetProvider] that renders any [DailyWidgetType] via [DailyWidgetRenderer]
 * into a Binder-safe bitmap and binds it to [R.layout.widget_canvas_bitmap].
 *
 * Uses non-wakeup [AlarmManager.RTC] minute scheduling (never wakes Doze or requires
 * `SCHEDULE_EXACT_ALARM`) so clock widgets stay accurate while the screen is on with minimal battery impact.
 */
/**
 * Non-exported receiver for internal clock minute ticks and refresh intents so external apps
 * cannot spam canvas widget redraws via the exported [AppWidgetProvider]s.
 */
class DailyCanvasWidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != BaseDailyCanvasWidgetProvider.ACTION_CLOCK_MINUTE_TICK &&
            action != BaseDailyCanvasWidgetProvider.ACTION_REFRESH
        ) return
        val ordinal = intent.getIntExtra(BaseDailyCanvasWidgetProvider.EXTRA_WIDGET_TYPE, -1)
        val type = DailyWidgetType.entries.getOrNull(ordinal) ?: return
        val appCtx = context.applicationContext
        val mgr = AppWidgetManager.getInstance(appCtx)
        val provider: BaseDailyCanvasWidgetProvider = when (type) {
            DailyWidgetType.SOLAR_ARC -> SolarArcWidgetProvider()
            DailyWidgetType.RADIAL_DIAL_CLOCK -> RadialClockWidgetProvider()
            DailyWidgetType.LIQUID_GLASS_CLOCK -> GlassClockWidgetProvider()
            DailyWidgetType.STEPS_BAR_CHART -> StepsChartWidgetProvider()
            DailyWidgetType.BENTO_BATTERY -> BatteryBentoWidgetProvider()
            DailyWidgetType.BENTO_AGENDA -> AgendaBentoWidgetProvider()
            DailyWidgetType.GLASS_WEATHER -> return
        }
        val ids = mgr.getAppWidgetIds(ComponentName(appCtx, provider::class.java))
        if (ids.isNotEmpty()) {
            provider.onUpdate(appCtx, mgr, ids)
        } else if (type == DailyWidgetType.RADIAL_DIAL_CLOCK || type == DailyWidgetType.LIQUID_GLASS_CLOCK) {
            provider.cancelMinuteTickPublic(appCtx)
        }
    }
}

abstract class BaseDailyCanvasWidgetProvider(
    private val widgetType: DailyWidgetType,
    private val bitmapWidth: Int,
    private val bitmapHeight: Int,
    private val supportsDynamicAspect: Boolean = false,
    private val ticksEveryMinute: Boolean = false,
) : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        if (ticksEveryMinute) {
            scheduleNextMinuteTick(context)
        }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        if (ticksEveryMinute) {
            cancelMinuteTick(context)
        }
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        for (id in appWidgetIds) {
            renderAndPush(context, appWidgetManager, id)
        }
        if (ticksEveryMinute && appWidgetIds.isNotEmpty()) {
            scheduleNextMinuteTick(context)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        if (supportsDynamicAspect) {
            renderAndPush(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED ||
            action == Intent.ACTION_DATE_CHANGED ||
            action == Intent.ACTION_BOOT_COMPLETED ||
            action == Intent.ACTION_MY_PACKAGE_REPLACED ||
            action == Intent.ACTION_BATTERY_CHANGED ||
            action == Intent.ACTION_POWER_CONNECTED ||
            action == Intent.ACTION_POWER_DISCONNECTED
        ) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, this::class.java))
            if (ids.isNotEmpty()) {
                onUpdate(context, mgr, ids)
            } else if (ticksEveryMinute) {
                cancelMinuteTick(context)
            }
        }
    }

    protected fun minuteTickPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context.applicationContext, DailyCanvasWidgetActionReceiver::class.java).apply {
            action = ACTION_CLOCK_MINUTE_TICK
            putExtra(EXTRA_WIDGET_TYPE, widgetType.ordinal)
        }
        return PendingIntent.getBroadcast(
            context.applicationContext,
            widgetType.ordinal + 900,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    protected fun scheduleNextMinuteTick(context: Context) {
        val alarm = context.applicationContext.getSystemService(AlarmManager::class.java) ?: return
        val now = System.currentTimeMillis()
        val nextMinuteMillis = ((now / 60_000L) + 1L) * 60_000L + 150L
        val pi = minuteTickPendingIntent(context)
        // Non-wakeup RTC alarm: fires promptly when interactive, respects Doze when asleep,
        // and never needs SCHEDULE_EXACT_ALARM.
        runCatching {
            alarm.set(AlarmManager.RTC, nextMinuteMillis, pi)
        }
    }

    internal fun cancelMinuteTickPublic(context: Context) = cancelMinuteTick(context)

    protected fun cancelMinuteTick(context: Context) {
        val alarm = context.applicationContext.getSystemService(AlarmManager::class.java) ?: return
        runCatching { alarm.cancel(minuteTickPendingIntent(context)) }
    }

    protected open fun renderAndPush(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
    ) {
        val (renderW, renderH) = resolveBitmapSize(manager, appWidgetId)
        val bmp = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bmp)
            val pad = 8f
            val rect = RectF(pad, pad, renderW - pad, renderH - pad)
            val isDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES

            when (widgetType) {
                DailyWidgetType.SOLAR_ARC -> {
                    val state = DailyWidgetDataProvider.loadSolarArcState(context)
                    DailyWidgetRenderer.drawSolarArc(canvas, rect, state, overWallpaperBlur = false)
                }
                DailyWidgetType.RADIAL_DIAL_CLOCK -> {
                    DailyWidgetRenderer.drawRadialDialClock(canvas, rect, overWallpaperBlur = false)
                }
                DailyWidgetType.LIQUID_GLASS_CLOCK -> {
                    DailyWidgetRenderer.drawLiquidGlassClock(canvas, rect, overWallpaperBlur = false)
                }
                DailyWidgetType.STEPS_BAR_CHART -> {
                    val state = DailyWidgetDataProvider.loadStepsState(context)
                    DailyWidgetRenderer.drawStepsBarChart(canvas, rect, state)
                }
                DailyWidgetType.BENTO_BATTERY -> {
                    val state = DailyWidgetDataProvider.loadBatteryState(context)
                    DailyWidgetRenderer.drawBentoBattery(canvas, rect, state, darkSurface = isDark)
                }
                DailyWidgetType.BENTO_AGENDA -> {
                    val state = DailyWidgetDataProvider.loadAgendaState(context)
                    DailyWidgetRenderer.drawBentoAgenda(canvas, rect, state, darkSurface = isDark)
                }
                DailyWidgetType.GLASS_WEATHER -> Unit
            }

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pi = PendingIntent.getActivity(
                context,
                widgetType.ordinal + 500,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val views = RemoteViews(context.packageName, R.layout.widget_canvas_bitmap).apply {
                setImageViewBitmap(R.id.daily_widget_canvas, bmp)
                setOnClickPendingIntent(R.id.daily_widget_root, pi)
            }
            manager.updateAppWidget(appWidgetId, views)
        } finally {
            bmp.recycle()
        }
    }

    protected fun resolveBitmapSize(manager: AppWidgetManager, appWidgetId: Int): Pair<Int, Int> {
        val rawPair = if (!supportsDynamicAspect) {
            bitmapWidth to bitmapHeight
        } else {
            val opts = runCatching { manager.getAppWidgetOptions(appWidgetId) }.getOrNull()
            val minW = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
            val minH = opts?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) ?: 0
            if (minW <= 0 || minH <= 0) {
                bitmapWidth to bitmapHeight
            } else {
                val aspect = (minW.toFloat() / minH.toFloat()).coerceIn(0.80f, 2.50f)
                val basePx = 500
                if (aspect >= 1f) {
                    (basePx * aspect).roundToInt().coerceIn(480, 860) to basePx
                } else {
                    basePx to (basePx / aspect).roundToInt().coerceIn(480, 720)
                }
            }
        }
        return clampToBinderSafeBudget(rawPair.first, rawPair.second)
    }

    companion object {
        const val ACTION_REFRESH = "com.daykit.feature.widget.ACTION_REFRESH_DAILY_WIDGET"
        const val ACTION_CLOCK_MINUTE_TICK = "com.daykit.feature.widget.ACTION_CLOCK_MINUTE_TICK"
        const val EXTRA_WIDGET_TYPE = "extra_widget_type"

        // Keep ARGB_8888 bitmaps safely under ~800 KB so RemoteViews Binder IPC stays below the 1 MB limit.
        private const val MAX_BITMAP_PIXELS = 200_000

        internal fun clampToBinderSafeBudget(width: Int, height: Int): Pair<Int, Int> {
            val safeW = width.coerceAtLeast(120)
            val safeH = height.coerceAtLeast(120)
            val pixels = safeW.toLong() * safeH.toLong()
            if (pixels <= MAX_BITMAP_PIXELS) return safeW to safeH
            val scale = sqrt(MAX_BITMAP_PIXELS.toDouble() / pixels.toDouble())
            return (safeW * scale).toInt().coerceAtLeast(120) to
                (safeH * scale).toInt().coerceAtLeast(120)
        }

        fun providerClassFor(type: DailyWidgetType): Class<*> = when (type) {
            DailyWidgetType.GLASS_WEATHER -> WeatherGlassWidgetProvider::class.java
            DailyWidgetType.SOLAR_ARC -> SolarArcWidgetProvider::class.java
            DailyWidgetType.RADIAL_DIAL_CLOCK -> RadialClockWidgetProvider::class.java
            DailyWidgetType.LIQUID_GLASS_CLOCK -> GlassClockWidgetProvider::class.java
            DailyWidgetType.STEPS_BAR_CHART -> StepsChartWidgetProvider::class.java
            DailyWidgetType.BENTO_BATTERY -> BatteryBentoWidgetProvider::class.java
            DailyWidgetType.BENTO_AGENDA -> AgendaBentoWidgetProvider::class.java
        }
    }
}

class SolarArcWidgetProvider : BaseDailyCanvasWidgetProvider(
    widgetType = DailyWidgetType.SOLAR_ARC,
    bitmapWidth = 520,
    bitmapHeight = 520,
    supportsDynamicAspect = true,
) {
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WeatherSyncWorker.reconcileSchedule(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        WeatherSyncWorker.reconcileSchedule(context)
    }

    companion object {
        fun refreshAll(context: Context) {
            val appCtx = context.applicationContext
            val mgr = AppWidgetManager.getInstance(appCtx)
            val ids = mgr.getAppWidgetIds(ComponentName(appCtx, SolarArcWidgetProvider::class.java))
            if (ids.isEmpty()) return
            SolarArcWidgetProvider().onUpdate(appCtx, mgr, ids)
        }
    }
}

class RadialClockWidgetProvider : BaseDailyCanvasWidgetProvider(
    widgetType = DailyWidgetType.RADIAL_DIAL_CLOCK,
    bitmapWidth = 760,
    bitmapHeight = 396,
    ticksEveryMinute = true,
)

class GlassClockWidgetProvider : BaseDailyCanvasWidgetProvider(
    widgetType = DailyWidgetType.LIQUID_GLASS_CLOCK,
    bitmapWidth = 780,
    bitmapHeight = 364,
    ticksEveryMinute = true,
)

/**
 * Non-exported receiver for interactive Steps widget clicks and active-session ticks so
 * third-party apps cannot toggle step sessions or launch DayKit via the exported AppWidgetProvider.
 */
class StepsWidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val appCtx = context.applicationContext
        when (intent.action) {
            StepsChartWidgetProvider.ACTION_TOGGLE_SESSION -> {
                if (!DeviceStepCounter.hasPermission(appCtx)) {
                    val open = Intent(appCtx, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    appCtx.startActivity(open)
                    return
                }
                val pending = goAsync()
                if (DeviceStepCounter.isRunning(appCtx)) {
                    StepsChartWidgetProvider.cancelSessionTick(appCtx)
                    DeviceStepCounter.stopSession(appCtx) {
                        try {
                            StepsChartWidgetProvider.renderAll(appCtx)
                        } finally {
                            pending.finish()
                        }
                    }
                } else {
                    DeviceStepCounter.startSession(appCtx) {
                        try {
                            StepsChartWidgetProvider.scheduleSessionTick(appCtx)
                            StepsChartWidgetProvider.renderAll(appCtx)
                        } finally {
                            pending.finish()
                        }
                    }
                }
            }

            StepsChartWidgetProvider.ACTION_SELECT_BAR -> {
                val barIndex = intent.getIntExtra(StepsChartWidgetProvider.EXTRA_BAR_INDEX, -1)
                if (barIndex >= 0) {
                    DeviceStepCounter.selectBar(appCtx, barIndex)
                    StepsChartWidgetProvider.renderAll(appCtx)
                }
            }

            StepsChartWidgetProvider.ACTION_SESSION_TICK -> {
                val mgr = AppWidgetManager.getInstance(appCtx)
                val ids = mgr.getAppWidgetIds(ComponentName(appCtx, StepsChartWidgetProvider::class.java))
                if (ids.isEmpty() || !DeviceStepCounter.isRunning(appCtx)) {
                    StepsChartWidgetProvider.cancelSessionTick(appCtx)
                    return
                }
                val pending = goAsync()
                DeviceStepCounter.syncActiveSessionOneShot(appCtx, timeoutMs = 1500L) {
                    try {
                        StepsChartWidgetProvider.renderAll(appCtx)
                        if (DeviceStepCounter.isRunning(appCtx)) {
                            StepsChartWidgetProvider.scheduleSessionTick(appCtx)
                        }
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }
}

class StepsChartWidgetProvider : BaseDailyCanvasWidgetProvider(
    widgetType = DailyWidgetType.STEPS_BAR_CHART,
    bitmapWidth = 740,
    bitmapHeight = 430,
    supportsDynamicAspect = true,
) {
    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelSessionTick(context)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val appCtx = context.applicationContext
        if (DeviceStepCounter.isRunning(appCtx)) {
            scheduleSessionTick(appCtx)
            val pending = goAsync()
            DeviceStepCounter.syncActiveSessionOneShot(appCtx, timeoutMs = 1500L) {
                try {
                    for (id in appWidgetIds) {
                        renderStepsWidget(appCtx, appWidgetManager, id)
                    }
                } finally {
                    pending.finish()
                }
            }
        } else {
            cancelSessionTick(appCtx)
            for (id in appWidgetIds) {
                renderStepsWidget(appCtx, appWidgetManager, id)
            }
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        renderStepsWidget(context.applicationContext, appWidgetManager, appWidgetId)
    }

    private fun renderStepsWidget(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
    ) {
        val (renderW, renderH) = resolveBitmapSize(manager, appWidgetId)
        val bmp = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bmp)
            val pad = 8f
            val rect = RectF(pad, pad, renderW - pad, renderH - pad)
            val state = DailyWidgetDataProvider.loadStepsState(context)
            DailyWidgetRenderer.drawStepsBarChart(canvas, rect, state)

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPi = PendingIntent.getActivity(
                context,
                710,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            // When ACTIVITY_RECOGNITION is missing, launch MainActivity directly via Activity PendingIntent
            // so Android 14+ BAL restrictions do not silently block opening the app from a broadcast.
            val togglePi = if (!DeviceStepCounter.hasPermission(context)) {
                openPi
            } else {
                PendingIntent.getBroadcast(
                    context,
                    711,
                    Intent(context, StepsWidgetActionReceiver::class.java).apply {
                        action = ACTION_TOGGLE_SESSION
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }

            val barViewIds = intArrayOf(
                R.id.steps_bar_hit_0,
                R.id.steps_bar_hit_1,
                R.id.steps_bar_hit_2,
                R.id.steps_bar_hit_3,
                R.id.steps_bar_hit_4,
                R.id.steps_bar_hit_5,
                R.id.steps_bar_hit_6,
            )

            val views = RemoteViews(context.packageName, R.layout.widget_steps_session).apply {
                setImageViewBitmap(R.id.steps_widget_canvas, bmp)
                setOnClickPendingIntent(R.id.steps_hit_open, openPi)
                setOnClickPendingIntent(R.id.steps_hit_toggle, togglePi)
                barViewIds.forEachIndexed { index, viewId ->
                    val barPi = PendingIntent.getBroadcast(
                        context,
                        720 + index,
                        Intent(context, StepsWidgetActionReceiver::class.java).apply {
                            action = ACTION_SELECT_BAR
                            putExtra(EXTRA_BAR_INDEX, index)
                        },
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    setOnClickPendingIntent(viewId, barPi)
                }
            }
            manager.updateAppWidget(appWidgetId, views)
        } finally {
            bmp.recycle()
        }
    }

    companion object {
        const val ACTION_TOGGLE_SESSION = "com.daykit.feature.widget.ACTION_STEPS_TOGGLE_SESSION"
        const val ACTION_SELECT_BAR = "com.daykit.feature.widget.ACTION_STEPS_SELECT_BAR"
        const val ACTION_SESSION_TICK = "com.daykit.feature.widget.ACTION_STEPS_SESSION_TICK"
        const val EXTRA_BAR_INDEX = "extra_bar_index"

        private fun sessionTickPi(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context.applicationContext,
            712,
            Intent(context.applicationContext, StepsWidgetActionReceiver::class.java).apply {
                action = ACTION_SESSION_TICK
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        fun scheduleSessionTick(context: Context) {
            val alarm = context.applicationContext.getSystemService(AlarmManager::class.java) ?: return
            val nextAt = System.currentTimeMillis() + 60_000L
            runCatching {
                alarm.set(AlarmManager.RTC, nextAt, sessionTickPi(context))
            }
        }

        fun cancelSessionTick(context: Context) {
            val alarm = context.applicationContext.getSystemService(AlarmManager::class.java) ?: return
            runCatching { alarm.cancel(sessionTickPi(context)) }
        }

        internal fun renderAll(context: Context) {
            val appCtx = context.applicationContext
            val mgr = AppWidgetManager.getInstance(appCtx)
            val ids = mgr.getAppWidgetIds(ComponentName(appCtx, StepsChartWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val provider = StepsChartWidgetProvider()
            for (id in ids) {
                provider.renderStepsWidget(appCtx, mgr, id)
            }
        }

        fun refreshAll(context: Context) {
            renderAll(context)
        }
    }
}

class BatteryBentoWidgetProvider : BaseDailyCanvasWidgetProvider(
    widgetType = DailyWidgetType.BENTO_BATTERY,
    bitmapWidth = 500,
    bitmapHeight = 500,
)

class AgendaBentoWidgetProvider : BaseDailyCanvasWidgetProvider(
    widgetType = DailyWidgetType.BENTO_AGENDA,
    bitmapWidth = 760,
    bitmapHeight = 390,
) {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        if (appWidgetIds.isEmpty()) return
        val appCtx = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val state = DailyWidgetDataProvider.loadAgendaStateAsync(appCtx)
                for (id in appWidgetIds) {
                    pushAgenda(appCtx, appWidgetManager, id, state)
                }
            } finally {
                pending.finish()
            }
        }
    }

    private fun pushAgenda(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        state: AgendaState,
    ) {
        val (renderW, renderH) = resolveBitmapSize(manager, appWidgetId)
        val bmp = Bitmap.createBitmap(renderW, renderH, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bmp)
            val pad = 8f
            val rect = RectF(pad, pad, renderW - pad, renderH - pad)
            val isDark = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            DailyWidgetRenderer.drawBentoAgenda(canvas, rect, state, darkSurface = isDark)

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pi = PendingIntent.getActivity(
                context,
                DailyWidgetType.BENTO_AGENDA.ordinal + 500,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val views = RemoteViews(context.packageName, R.layout.widget_canvas_bitmap).apply {
                setImageViewBitmap(R.id.daily_widget_canvas, bmp)
                setOnClickPendingIntent(R.id.daily_widget_root, pi)
            }
            manager.updateAppWidget(appWidgetId, views)
        } finally {
            bmp.recycle()
        }
    }

    companion object {
        fun refreshAll(context: Context) {
            val appCtx = context.applicationContext
            val mgr = AppWidgetManager.getInstance(appCtx)
            val ids = mgr.getAppWidgetIds(ComponentName(appCtx, AgendaBentoWidgetProvider::class.java))
            if (ids.isEmpty()) return
            CoroutineScope(Dispatchers.IO).launch {
                val state = DailyWidgetDataProvider.loadAgendaStateAsync(appCtx)
                val provider = AgendaBentoWidgetProvider()
                for (id in ids) {
                    provider.pushAgenda(appCtx, mgr, id, state)
                }
            }
        }
    }
}
