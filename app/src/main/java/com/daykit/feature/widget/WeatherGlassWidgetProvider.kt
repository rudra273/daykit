package com.daykit.feature.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.widget.RemoteViews
import com.daykit.R
import com.daykit.feature.weather.WeatherCloudPuffCache
import com.daykit.feature.weather.WeatherGlassRenderer
import com.daykit.feature.weather.WeatherPrefs
import com.daykit.feature.weather.WeatherSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Non-exported receiver for Glass Weather Home Screen widget tap refreshes so third-party
 * apps cannot trigger weather sync broadcasts on the exported [WeatherGlassWidgetProvider].
 */
class WeatherWidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == WeatherGlassWidgetProvider.ACTION_REFRESH_WEATHER) {
            WeatherSyncWorker.enqueueImmediateSync(context.applicationContext)
        }
    }
}

/**
 * Transparent frosted-glass Weather Home Screen AppWidget.
 * Uses the shared [WeatherGlassRenderer] and [WeatherCloudPuffCache] off the main thread
 * so visual appearance matches Canvas previews and the Live Wallpaper 1:1.
 */
class WeatherGlassWidgetProvider : AppWidgetProvider() {

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WeatherSyncWorker.schedulePeriodicSync(context)
        WeatherSyncWorker.enqueueImmediateSync(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        val mgr = AppWidgetManager.getInstance(context)
        val solarIds = mgr.getAppWidgetIds(ComponentName(context, SolarArcWidgetProvider::class.java))
        if (solarIds.isEmpty()) {
            WeatherSyncWorker.cancelPeriodicSync(context)
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        WeatherSyncWorker.schedulePeriodicSync(context)
        val appCtx = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                renderAllBlocking(appCtx, manager, ids)
            } finally {
                pending.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action == Intent.ACTION_TIME_CHANGED ||
            action == Intent.ACTION_TIMEZONE_CHANGED ||
            action == Intent.ACTION_DATE_CHANGED
        ) {
            val appCtx = context.applicationContext
            val manager = AppWidgetManager.getInstance(appCtx)
            val ids = manager.getAppWidgetIds(ComponentName(appCtx, WeatherGlassWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                onUpdate(appCtx, manager, ids)
            }
        }
    }

    companion object {
        const val ACTION_REFRESH_WEATHER = "com.daykit.widget.WEATHER_GLASS_REFRESH"

        fun refreshAll(context: Context) {
            val appCtx = context.applicationContext
            val manager = AppWidgetManager.getInstance(appCtx)
            val ids = manager.getAppWidgetIds(ComponentName(appCtx, WeatherGlassWidgetProvider::class.java))
            if (ids.isEmpty()) return
            CoroutineScope(Dispatchers.Default).launch {
                renderAllBlocking(appCtx, manager, ids)
            }
        }

        private fun renderAllBlocking(context: Context, manager: AppWidgetManager, ids: IntArray) {
            val snapshot = WeatherPrefs.loadSnapshot(context)
            val useFahrenheit = WeatherPrefs.useFahrenheit(context)
            val puffs = WeatherCloudPuffCache.getOrCreateBlocking()

            val sizePx = 440
            val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(bmp)
                val inset = sizePx * 0.025f
                val cardRect = RectF(inset, inset, sizePx - inset, sizePx - inset)
                WeatherGlassRenderer().drawStaticCube(
                    canvas = canvas,
                    rect = cardRect,
                    snapshot = snapshot,
                    useFahrenheit = useFahrenheit,
                    transparentOverWallpaper = true,
                    puffs = puffs,
                )

                val refreshIntent = PendingIntent.getBroadcast(
                    context,
                    ACTION_REFRESH_WEATHER.hashCode(),
                    Intent(context, WeatherWidgetActionReceiver::class.java).apply {
                        action = ACTION_REFRESH_WEATHER
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                ids.forEach { id ->
                    val views = RemoteViews(context.packageName, R.layout.widget_weather_glass)
                    views.setImageViewBitmap(R.id.weather_glass_canvas, bmp)
                    views.setOnClickPendingIntent(R.id.weather_glass_root, refreshIntent)
                    manager.updateAppWidget(id, views)
                }
            } finally {
                bmp.recycle()
            }
        }
    }
}
