package com.daykit.feature.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.RemoteViews
import com.daykit.DayKitApplication
import com.daykit.R
import com.daykit.feature.dayflow.data.DEFAULT_BREAK_DURATION_MILLIS
import com.daykit.feature.dayflow.data.DEFAULT_WORK_DURATION_MILLIS
import com.daykit.feature.dayflow.data.PomodoroSessionEntity
import com.daykit.feature.dayflow.data.sessionElapsedMillis
import com.daykit.feature.focus.service.FocusNotifier
import com.daykit.feature.focus.ui.FocusModeActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Non-exported receiver for Dayflow widget button clicks and timer alarms so third-party
 * apps cannot start/stop Pomodoro sessions or tamper with Minimal Focus Mode via the
 * exported [DayflowWidgetProvider].
 */
class DayflowWidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in setOf(
                DayflowWidgetProvider.ACTION_START,
                DayflowWidgetProvider.ACTION_BREAK,
                DayflowWidgetProvider.ACTION_PAUSE,
                DayflowWidgetProvider.ACTION_RESUME,
                DayflowWidgetProvider.ACTION_STOP,
                DayflowWidgetProvider.ACTION_FINISH,
                DayflowWidgetProvider.ACTION_TICK,
            )
        ) return
        val result = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val container = (context.applicationContext as DayKitApplication).container
                val repository = container.dayflowRepository
                when (action) {
                    DayflowWidgetProvider.ACTION_START -> repository.start("work")
                    DayflowWidgetProvider.ACTION_BREAK -> repository.start("break")
                    DayflowWidgetProvider.ACTION_PAUSE -> {
                        if (repository.currentSession()?.minimalMode != true) {
                            repository.pause()
                        }
                    }
                    DayflowWidgetProvider.ACTION_RESUME -> {
                        if (repository.currentSession()?.minimalMode != true) {
                            repository.resume()
                        }
                    }
                    DayflowWidgetProvider.ACTION_STOP -> {
                        if (repository.currentSession()?.minimalMode != true) {
                            repository.stop()
                        }
                    }
                    DayflowWidgetProvider.ACTION_FINISH -> {
                        val before = repository.exportSessions()
                            .firstOrNull { it.state == "running" && it.durationMillis > 0L && System.currentTimeMillis() >= it.endAtMillis }
                        repository.currentSession()
                        if (before != null) {
                            if (before.minimalMode) {
                                container.focusModeStore.stop()
                            }
                            if (before.kind == "work") {
                                FocusNotifier.notifySessionCompleted(
                                    context = context,
                                    sessionId = before.id,
                                    minutes = (before.durationMillis / 60_000L).coerceAtLeast(1L),
                                    minimalMode = before.minimalMode,
                                    label = before.label,
                                )
                            }
                        }
                    }
                }
                DayflowWidgetProvider.render(context, repository.currentSession())
            } catch (error: Exception) {
                Log.w("DayflowWidget", "Could not update Pomodoro", error)
            } finally {
                result.finish()
            }
        }
    }
}

class DayflowWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val result = goAsync()
        refreshAsync(context) { result.finish() }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelAlarms(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action !in setOf(
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED,
            )
        ) return
        val result = goAsync()
        refreshAsync(context) { result.finish() }
    }

    companion object {
        internal const val ACTION_START = "com.daykit.widget.DAYFLOW_START"
        internal const val ACTION_BREAK = "com.daykit.widget.DAYFLOW_BREAK"
        internal const val ACTION_PAUSE = "com.daykit.widget.DAYFLOW_PAUSE"
        internal const val ACTION_RESUME = "com.daykit.widget.DAYFLOW_RESUME"
        internal const val ACTION_STOP = "com.daykit.widget.DAYFLOW_STOP"
        internal const val ACTION_FINISH = "com.daykit.widget.DAYFLOW_FINISH"
        internal const val ACTION_TICK = "com.daykit.widget.DAYFLOW_TICK"
        private const val TICK_INTERVAL_MILLIS = 60_000L

        private fun action(context: Context, name: String): PendingIntent = PendingIntent.getBroadcast(
            context,
            name.hashCode(),
            Intent(context, DayflowWidgetActionReceiver::class.java).apply { action = name },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        private fun cancelAlarms(context: Context) {
            val alarm = context.getSystemService(AlarmManager::class.java) ?: return
            runCatching { alarm.cancel(action(context, ACTION_FINISH)) }
            runCatching { alarm.cancel(action(context, ACTION_TICK)) }
        }

        fun refreshAsync(context: Context, onDone: () -> Unit = {}) {
            val resultContext = context.applicationContext
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                try {
                    val repository = (resultContext as DayKitApplication).container.dayflowRepository
                    render(resultContext, repository.currentSession())
                } catch (error: Exception) {
                    Log.w("DayflowWidget", "Could not refresh Pomodoro", error)
                } finally {
                    onDone()
                }
            }
        }

        internal fun render(context: Context, session: PomodoroSessionEntity?) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, DayflowWidgetProvider::class.java))
            val alarm = context.getSystemService(AlarmManager::class.java)
            alarm?.let {
                runCatching { it.cancel(action(context, ACTION_FINISH)) }
                runCatching { it.cancel(action(context, ACTION_TICK)) }
            }
            if (alarm != null && session?.state == "running" && session.durationMillis > 0L && ids.isNotEmpty()) {
                val finishPi = action(context, ACTION_FINISH)
                val scheduledExact = if (alarm.canScheduleExactAlarms()) {
                    runCatching {
                        alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, session.endAtMillis, finishPi)
                        true
                    }.getOrDefault(false)
                } else {
                    false
                }
                if (!scheduledExact) {
                    runCatching {
                        alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, session.endAtMillis, finishPi)
                    }
                }
                if (session.endAtMillis - System.currentTimeMillis() > TICK_INTERVAL_MILLIS) {
                    runCatching {
                        alarm.set(
                            AlarmManager.ELAPSED_REALTIME,
                            SystemClock.elapsedRealtime() + TICK_INTERVAL_MILLIS,
                            action(context, ACTION_TICK),
                        )
                    }
                }
            }
            if (ids.isEmpty()) return
            val now = System.currentTimeMillis()
            val isOpenEnded = session != null && session.durationMillis <= 0L
            val duration = when {
                session == null -> DEFAULT_WORK_DURATION_MILLIS
                session.durationMillis > 0L -> session.durationMillis
                session.kind == "break" -> DEFAULT_BREAK_DURATION_MILLIS
                else -> DEFAULT_WORK_DURATION_MILLIS
            }
            val remaining = when {
                session == null -> duration
                isOpenEnded -> sessionElapsedMillis(session, now)
                session.state == "paused" -> session.remainingMillis
                session.state == "running" -> (session.endAtMillis - now).coerceAtLeast(0)
                else -> duration
            }
            val progress = if (isOpenEnded) 1f else (remaining.toFloat() / duration.coerceAtLeast(1L)).coerceIn(0f, 1f)
            val ring = progressRing(context, progress)
            val openMinimalIntent = PendingIntent.getActivity(
                context,
                "open_minimal".hashCode(),
                FocusModeActivity.intent(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            try {
                ids.forEach { id ->
                    val views = RemoteViews(context.packageName, R.layout.widget_dayflow)
                    views.setImageViewBitmap(R.id.dayflow_widget_ring, ring)
                    views.setTextViewText(
                        R.id.dayflow_widget_title,
                        when {
                            session?.kind == "break" -> "Break"
                            session?.minimalMode == true -> session.label.ifBlank { "Minimal Focus" }
                            !session?.label.isNullOrBlank() -> session?.label
                            else -> "Pomodoro"
                        },
                    )
                    if (session == null) {
                        views.setViewVisibility(R.id.dayflow_widget_timer, View.GONE)
                        views.setViewVisibility(R.id.dayflow_widget_ready_time, View.VISIBLE)
                        views.setTextViewText(R.id.dayflow_widget_ready_time, "25:00")
                        views.setTextViewText(R.id.dayflow_widget_status, "Ready to focus")
                        views.setTextViewText(R.id.dayflow_widget_primary, "Start 25m")
                        views.setTextViewText(R.id.dayflow_widget_secondary, "Break 5m")
                        views.setOnClickPendingIntent(R.id.dayflow_widget_primary, action(context, ACTION_START))
                        views.setOnClickPendingIntent(R.id.dayflow_widget_secondary, action(context, ACTION_BREAK))
                    } else {
                        views.setViewVisibility(R.id.dayflow_widget_timer, View.VISIBLE)
                        views.setViewVisibility(R.id.dayflow_widget_ready_time, View.GONE)
                        if (isOpenEnded) {
                            views.setChronometer(
                                R.id.dayflow_widget_timer,
                                SystemClock.elapsedRealtime() - remaining,
                                null,
                                session.state == "running",
                            )
                            views.setChronometerCountDown(R.id.dayflow_widget_timer, false)
                        } else {
                            views.setChronometer(
                                R.id.dayflow_widget_timer,
                                SystemClock.elapsedRealtime() + remaining,
                                null,
                                session.state == "running",
                            )
                            views.setChronometerCountDown(R.id.dayflow_widget_timer, true)
                        }
                        if (session.minimalMode) {
                            views.setTextViewText(R.id.dayflow_widget_status, "Minimal Screen active")
                            views.setTextViewText(R.id.dayflow_widget_primary, "Open")
                            views.setTextViewText(R.id.dayflow_widget_secondary, "Unlock")
                            views.setOnClickPendingIntent(R.id.dayflow_widget_primary, openMinimalIntent)
                            views.setOnClickPendingIntent(R.id.dayflow_widget_secondary, openMinimalIntent)
                        } else {
                            views.setTextViewText(
                                R.id.dayflow_widget_status,
                                if (session.state == "paused") "Paused" else "In progress",
                            )
                            views.setTextViewText(
                                R.id.dayflow_widget_primary,
                                if (session.state == "paused") "Resume" else "Pause",
                            )
                            views.setTextViewText(R.id.dayflow_widget_secondary, "Stop")
                            views.setOnClickPendingIntent(
                                R.id.dayflow_widget_primary,
                                action(context, if (session.state == "paused") ACTION_RESUME else ACTION_PAUSE),
                            )
                            views.setOnClickPendingIntent(R.id.dayflow_widget_secondary, action(context, ACTION_STOP))
                        }
                    }
                    manager.updateAppWidget(id, views)
                }
            } finally {
                ring.recycle()
            }
        }

        private fun progressRing(context: Context, progress: Float): Bitmap {
            val density = context.resources.displayMetrics.density
            val pixels = (112 * density).toInt().coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(pixels, pixels, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)

            val cx = pixels * 0.5f
            val cy = pixels * 0.5f
            val outerR = pixels * 0.47f
            val innerR = pixels * 0.37f
            val totalTicks = 60
            val activeTicks = (progress.coerceIn(0f, 1f) * totalTicks).toInt()

            val inactiveColor = context.getColor(R.color.divider)
            val activeColor = context.getColor(R.color.brand_primary)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeCap = Paint.Cap.ROUND
            }

            for (i in 0 until totalTicks) {
                val deg = -90.0 + i * (360.0 / totalTicks)
                val rad = Math.toRadians(deg)
                val isMajor = i % 5 == 0
                val isActive = i < activeTicks
                paint.color = if (isActive) activeColor else inactiveColor
                paint.strokeWidth = (if (isMajor) 2.2f else 1.5f) * density
                val rIn = if (isMajor) innerR - 2f * density else innerR
                canvas.drawLine(
                    cx + (kotlin.math.cos(rad) * rIn).toFloat(),
                    cy + (kotlin.math.sin(rad) * rIn).toFloat(),
                    cx + (kotlin.math.cos(rad) * outerR).toFloat(),
                    cy + (kotlin.math.sin(rad) * outerR).toFloat(),
                    paint,
                )
            }
            return bitmap
        }
    }
}

fun updateDayflowWidgets(context: Context) {
    val manager = AppWidgetManager.getInstance(context)
    val ids = manager.getAppWidgetIds(ComponentName(context, DayflowWidgetProvider::class.java))
    if (ids.isNotEmpty()) DayflowWidgetProvider.refreshAsync(context)
}
