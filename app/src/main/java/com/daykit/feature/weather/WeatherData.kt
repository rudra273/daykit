package com.daykit.feature.weather

import android.Manifest
import android.annotation.SuppressLint
import android.app.WallpaperManager
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import android.util.Log
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.daykit.core.backup.BackupLimits
import com.daykit.feature.dailywidgets.DailyWidgetType
import com.daykit.feature.dailywidgets.WallpaperLayoutPrefs
import com.daykit.feature.wallpaper.WallpaperPreset
import com.daykit.feature.wallpaper.WeatherGlassWallpaperService
import com.daykit.feature.widget.SolarArcWidgetProvider
import com.daykit.feature.widget.WeatherGlassWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.resume
import kotlin.math.round
import kotlin.math.roundToInt

enum class WeatherVisualKind {
    CLEAR,
    PARTLY_CLOUDY,
    CLOUDY,
    FOG,
    DRIZZLE,
    RAIN,
    HEAVY_RAIN,
    SNOW,
    THUNDERSTORM,
}

data class WeatherSnapshot(
    val city: String = "Cupertino",
    val latitude: Double = 37.3230,
    val longitude: Double = -122.0322,
    val tempC: Float = 22.2f,
    val highC: Float = 22.2f,
    val lowC: Float = 12.8f,
    val windKmh: Float = 10f,
    val wmoCode: Int = 0,
    val intensity: Float = 0.0f,
    val windStrength: Float = 0.24f,
    val conditionLabel: String = "Clear",
    val updatedAtMillis: Long = 0L,
    val isLiveSynced: Boolean = false,
    /** Today's sunrise/sunset for the selected city (epoch millis, 0 = unknown). */
    val sunriseMillis: Long = 0L,
    val sunsetMillis: Long = 0L,
    /** Selected city's UTC offset in seconds from Open-Meteo (null = device timezone). */
    val utcOffsetSeconds: Int? = null,
) {
    val visualKind: WeatherVisualKind
        get() = WeatherApiClient.visualKindFor(wmoCode, intensity)

    /**
     * True when it's currently night at the selected city. Uses the synced sunrise/sunset
     * time-of-day (valid for following days too since it shifts only minutes per day);
     * falls back to the city/device clock (before 6 AM / after 6 PM) when not yet synced.
     */
    fun isNight(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (sunriseMillis > 0L && sunsetMillis > 0L) {
            val day = 86_400_000L
            val now = Math.floorMod(nowMillis, day)
            val rise = Math.floorMod(sunriseMillis, day)
            val set = Math.floorMod(sunsetMillis, day)
            val isDay = if (rise < set) now in rise until set else now >= rise || now < set
            return !isDay
        }
        val cal = java.util.Calendar.getInstance().apply {
            if (utcOffsetSeconds != null) {
                timeZone = java.util.SimpleTimeZone(utcOffsetSeconds * 1000, "CityTZ")
            }
            timeInMillis = nowMillis
        }
        val hour = cal.get(java.util.Calendar.HOUR_OF_DAY)
        return hour < 6 || hour >= 18
    }
    fun displayTemp(useFahrenheit: Boolean): Int =
        if (useFahrenheit) (tempC * 9f / 5f + 32f).roundToInt() else tempC.roundToInt()

    fun displayHigh(useFahrenheit: Boolean): Int =
        if (useFahrenheit) (highC * 9f / 5f + 32f).roundToInt() else highC.roundToInt()

    fun displayLow(useFahrenheit: Boolean): Int =
        if (useFahrenheit) (lowC * 9f / 5f + 32f).roundToInt() else lowC.roundToInt()

    fun unitSymbol(useFahrenheit: Boolean): String = if (useFahrenheit) "°F" else "°C"
}

data class CitySearchResult(
    val name: String,
    val admin1: String?,
    val country: String?,
    val latitude: Double,
    val longitude: Double,
) {
    val subtitle: String
        get() = listOfNotNull(admin1?.takeIf { it.isNotBlank() }, country?.takeIf { it.isNotBlank() })
            .joinToString(", ")
}

/**
 * Plain-prefs store shared across Canvas -> Daily Widgets, Home Screen Widget,
 * Live Wallpaper Service, and WorkManager sync worker.
 */
object WeatherPrefs {
    private const val PREFS_NAME = "daykit_weather_glass_widget"
    private const val KEY_CITY = "city"
    private const val KEY_LAT = "lat"
    private const val KEY_LON = "lon"
    private const val KEY_TEMP_C = "temp_c"
    private const val KEY_HIGH_C = "high_c"
    private const val KEY_LOW_C = "low_c"
    private const val KEY_WIND_KMH = "wind_kmh"
    private const val KEY_WMO_CODE = "wmo_code"
    private const val KEY_INTENSITY = "intensity"
    private const val KEY_WIND_STRENGTH = "wind_strength"
    private const val KEY_CONDITION_LABEL = "condition_label"
    private const val KEY_UPDATED_AT = "updated_at"
    private const val KEY_IS_LIVE = "is_live"
    private const val KEY_SUNRISE = "sunrise_millis"
    private const val KEY_SUNSET = "sunset_millis"
    private const val KEY_UTC_OFFSET_SECONDS = "utc_offset_seconds"
    private const val KEY_USE_FAHRENHEIT = "use_fahrenheit"
    private const val KEY_ONLY_FIRST_PAGE = "wallpaper_only_first_page"
    private const val KEY_WALLPAPER_DIM = "wallpaper_dim"
    private const val KEY_WALLPAPER_PHOTO_VERSION = "wallpaper_photo_version"
    private const val KEY_WALLPAPER_PRESET = "wallpaper_preset_id"
    private const val KEY_WALLPAPER_CUBE_X = "wallpaper_cube_x"
    private const val KEY_WALLPAPER_CUBE_Y = "wallpaper_cube_y"
    private const val KEY_WALLPAPER_CUBE_SCALE = "wallpaper_cube_scale"
    private const val KEY_WALLPAPER_WEATHER_ENABLED = "wallpaper_weather_enabled"

    private const val WALLPAPER_BG_FILENAME = "weather_live_wallpaper_bg.jpg"

    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSnapshot(context: Context): WeatherSnapshot {
        val p = prefs(context)
        return WeatherSnapshot(
            city = p.getString(KEY_CITY, "Cupertino") ?: "Cupertino",
            latitude = java.lang.Double.longBitsToDouble(
                p.getLong(KEY_LAT, java.lang.Double.doubleToRawLongBits(37.3230)),
            ),
            longitude = java.lang.Double.longBitsToDouble(
                p.getLong(KEY_LON, java.lang.Double.doubleToRawLongBits(-122.0322)),
            ),
            tempC = p.getFloat(KEY_TEMP_C, 22.2f),
            highC = p.getFloat(KEY_HIGH_C, 22.2f),
            lowC = p.getFloat(KEY_LOW_C, 12.8f),
            windKmh = p.getFloat(KEY_WIND_KMH, 10f),
            wmoCode = p.getInt(KEY_WMO_CODE, 0),
            intensity = p.getFloat(KEY_INTENSITY, 0.0f).coerceIn(0f, 1f),
            windStrength = p.getFloat(KEY_WIND_STRENGTH, 0.24f).coerceIn(0f, 1f),
            conditionLabel = p.getString(KEY_CONDITION_LABEL, "Clear") ?: "Clear",
            updatedAtMillis = p.getLong(KEY_UPDATED_AT, 0L),
            isLiveSynced = p.getBoolean(KEY_IS_LIVE, false),
            sunriseMillis = p.getLong(KEY_SUNRISE, 0L),
            sunsetMillis = p.getLong(KEY_SUNSET, 0L),
            utcOffsetSeconds = if (p.contains(KEY_UTC_OFFSET_SECONDS)) {
                p.getInt(KEY_UTC_OFFSET_SECONDS, Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }
            } else {
                null
            },
        )
    }

    fun saveSnapshot(context: Context, snapshot: WeatherSnapshot) {
        val safeLat = if (snapshot.latitude.isFinite()) {
            round(snapshot.latitude.coerceIn(-90.0, 90.0) * 100.0) / 100.0
        } else 37.32
        val safeLon = if (snapshot.longitude.isFinite()) {
            round(snapshot.longitude.coerceIn(-180.0, 180.0) * 100.0) / 100.0
        } else -122.03
        prefs(context).edit()
            .putString(KEY_CITY, snapshot.city)
            .putLong(KEY_LAT, java.lang.Double.doubleToRawLongBits(safeLat))
            .putLong(KEY_LON, java.lang.Double.doubleToRawLongBits(safeLon))
            .putFloat(KEY_TEMP_C, snapshot.tempC)
            .putFloat(KEY_HIGH_C, snapshot.highC)
            .putFloat(KEY_LOW_C, snapshot.lowC)
            .putFloat(KEY_WIND_KMH, snapshot.windKmh)
            .putInt(KEY_WMO_CODE, snapshot.wmoCode)
            .putFloat(KEY_INTENSITY, snapshot.intensity.coerceIn(0f, 1f))
            .putFloat(KEY_WIND_STRENGTH, snapshot.windStrength.coerceIn(0f, 1f))
            .putString(KEY_CONDITION_LABEL, snapshot.conditionLabel)
            .putLong(KEY_UPDATED_AT, snapshot.updatedAtMillis)
            .putBoolean(KEY_IS_LIVE, snapshot.isLiveSynced)
            .putLong(KEY_SUNRISE, snapshot.sunriseMillis)
            .putLong(KEY_SUNSET, snapshot.sunsetMillis)
            .apply {
                if (snapshot.utcOffsetSeconds != null) {
                    putInt(KEY_UTC_OFFSET_SECONDS, snapshot.utcOffsetSeconds)
                } else {
                    remove(KEY_UTC_OFFSET_SECONDS)
                }
            }
            .apply()
    }

    fun saveManualPreview(context: Context, intensity: Float, windStrength: Float) {
        prefs(context).edit()
            .putFloat(KEY_INTENSITY, intensity.coerceIn(0f, 1f))
            .putFloat(KEY_WIND_STRENGTH, windStrength.coerceIn(0f, 1f))
            .apply()
    }

    fun useFahrenheit(context: Context): Boolean {
        val p = prefs(context)
        if (!p.contains(KEY_USE_FAHRENHEIT)) {
            val country = Locale.getDefault().country
            return country in setOf("US", "LR", "MM")
        }
        return p.getBoolean(KEY_USE_FAHRENHEIT, false)
    }

    fun setUseFahrenheit(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_USE_FAHRENHEIT, value).apply()
    }

    fun onlyOnFirstPage(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ONLY_FIRST_PAGE, false)

    fun setOnlyOnFirstPage(context: Context, value: Boolean) {
        prefs(context).edit().putBoolean(KEY_ONLY_FIRST_PAGE, value).apply()
    }

    /** Optional dim scrim over custom user wallpaper photos (0.0..0.55). */
    fun wallpaperDim(context: Context): Float =
        prefs(context).getFloat(KEY_WALLPAPER_DIM, 0f).coerceIn(0f, 0.55f)

    fun setWallpaperDim(context: Context, dim: Float) {
        prefs(context).edit().putFloat(KEY_WALLPAPER_DIM, dim.coerceIn(0f, 0.55f)).apply()
    }

    /** Normalized horizontal center of the weather cube on the live wallpaper (0.0..1.0). */
    fun wallpaperCubeX(context: Context): Float =
        prefs(context).getFloat(KEY_WALLPAPER_CUBE_X, 0.50f).coerceIn(0.15f, 0.85f)

    /** Normalized vertical center of the weather cube on the live wallpaper (0.0..1.0). */
    fun wallpaperCubeY(context: Context): Float =
        prefs(context).getFloat(KEY_WALLPAPER_CUBE_Y, 0.28f).coerceIn(0.12f, 0.88f)

    /** Width of the weather cube as a fraction of screen width (0.35..0.92). */
    fun wallpaperCubeScale(context: Context): Float =
        prefs(context).getFloat(KEY_WALLPAPER_CUBE_SCALE, 0.68f).coerceIn(0.35f, 0.92f)

    fun saveWallpaperCubeLayout(context: Context, centerX: Float, centerY: Float, scale: Float) {
        prefs(context).edit()
            .putFloat(KEY_WALLPAPER_CUBE_X, centerX.coerceIn(0.15f, 0.85f))
            .putFloat(KEY_WALLPAPER_CUBE_Y, centerY.coerceIn(0.12f, 0.88f))
            .putFloat(KEY_WALLPAPER_CUBE_SCALE, scale.coerceIn(0.35f, 0.92f))
            .apply()
    }

    fun wallpaperWeatherEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_WALLPAPER_WEATHER_ENABLED, true)

    fun setWallpaperWeatherEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_WALLPAPER_WEATHER_ENABLED, enabled).apply()
    }

    fun wallpaperPhotoFile(context: Context): File =
        File(context.applicationContext.filesDir, WALLPAPER_BG_FILENAME)

    fun hasWallpaperPhoto(context: Context): Boolean {
        val file = wallpaperPhotoFile(context)
        return file.exists() && file.length() > 0L
    }

    fun wallpaperPhotoVersion(context: Context): Long =
        prefs(context).getLong(KEY_WALLPAPER_PHOTO_VERSION, 0L)

    fun wallpaperPresetId(context: Context): String? =
        prefs(context).getString(KEY_WALLPAPER_PRESET, null)?.takeIf { it.isNotBlank() }

    fun setWallpaperPreset(context: Context, presetId: String?) {
        prefs(context).edit()
            .apply {
                if (presetId.isNullOrBlank()) remove(KEY_WALLPAPER_PRESET)
                else putString(KEY_WALLPAPER_PRESET, presetId)
            }
            .putLong(KEY_WALLPAPER_PHOTO_VERSION, System.currentTimeMillis())
            .apply()
    }

    suspend fun importWallpaperPhoto(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val resolver = context.contentResolver

            // 1. Read EXIF orientation so portrait camera photos are never sideways
            val orientation = resolver.openInputStream(uri)?.use { stream ->
                runCatching {
                    ExifInterface(stream).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL,
                    )
                }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL

            // 2. Measure dimensions and compute a safe sample size (target <= 1440x2560)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext false

            var sample = 1
            while (bounds.outWidth / (sample * 2) >= 1440 || bounds.outHeight / (sample * 2) >= 2560) {
                sample *= 2
            }

            // 3. Decode downsampled bitmap and apply EXIF rotation/flip
            val decoded = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(
                    stream,
                    null,
                    BitmapFactory.Options().apply { inSampleSize = sample },
                )
            } ?: return@withContext false

            val oriented = applyExifTransform(decoded, orientation)
            if (oriented !== decoded) decoded.recycle()

            // 4. Write compressed JPEG atomically to avoid partial reads by WallpaperService
            val target = wallpaperPhotoFile(context)
            val tmp = File(target.parentFile, "${target.name}.tmp")
            var success = false
            try {
                val compressed = tmp.outputStream().use { out ->
                    oriented.compress(Bitmap.CompressFormat.JPEG, 90, out)
                }
                if (!compressed) return@withContext false
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
                success = true
            } finally {
                oriented.recycle()
                if (!success) runCatching { tmp.delete() }
            }

            prefs(context).edit()
                .remove(KEY_WALLPAPER_PRESET)
                .putLong(KEY_WALLPAPER_PHOTO_VERSION, System.currentTimeMillis())
                .apply()
            true
        }.getOrDefault(false)
    }

    private fun applyExifTransform(src: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return src
        }
        return runCatching {
            Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
        }.getOrDefault(src)
    }

    fun clearWallpaperPhoto(context: Context) {
        runCatching { wallpaperPhotoFile(context).delete() }
        prefs(context).edit()
            .putLong(KEY_WALLPAPER_PHOTO_VERSION, System.currentTimeMillis())
            .apply()
    }

    fun clearAll(context: Context) {
        runCatching { wallpaperPhotoFile(context).delete() }
        prefs(context).edit().clear().apply()
    }
}

/**
 * Zero-dependency Open-Meteo client (no API key, HTTPS).
 */
object WeatherApiClient {
    private const val TAG = "WeatherApiClient"
    private const val TIMEOUT_MS = 10_000
    private const val MAX_RESPONSE_BYTES = 64 * 1024 // 64 KiB cap protects against oversized/malicious responses
    private const val MAX_QUERY_LEN = 80

    suspend fun searchCities(query: String): List<CitySearchResult> = withContext(Dispatchers.IO) {
        val trimmed = query.trim().take(MAX_QUERY_LEN)
        if (trimmed.length < 2) return@withContext emptyList()
        runCatching {
            val encoded = URLEncoder.encode(trimmed, "UTF-8")
            val url = URL("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=6&language=en&format=json")
            val body = httpGet(url) ?: return@withContext emptyList()
            val root = JSONObject(body)
            val arr = root.optJSONArray("results") ?: return@withContext emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name").takeIf { it.isNotBlank() } ?: continue
                    val lat = obj.optDouble("latitude", Double.NaN)
                    val lon = obj.optDouble("longitude", Double.NaN)
                    if (!lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) continue
                    add(
                        CitySearchResult(
                            name = name,
                            admin1 = obj.optString("admin1").takeIf { it.isNotBlank() },
                            country = obj.optString("country").takeIf { it.isNotBlank() },
                            latitude = round(lat * 100.0) / 100.0,
                            longitude = round(lon * 100.0) / 100.0,
                        ),
                    )
                }
            }
        }.onFailure { Log.w(TAG, "City search failed", it) }.getOrDefault(emptyList())
    }

    suspend fun fetchLiveWeather(
        city: String,
        latitude: Double,
        longitude: Double,
    ): WeatherSnapshot? = withContext(Dispatchers.IO) {
        if (!latitude.isFinite() || !longitude.isFinite() ||
            latitude !in -90.0..90.0 || longitude !in -180.0..180.0
        ) {
            return@withContext null
        }
        // Round to 2 decimals (~1.1 km) for privacy — weather forecasts never need finer precision.
        val roundedLat = round(latitude * 100.0) / 100.0
        val roundedLon = round(longitude * 100.0) / 100.0
        val latStr = String.format(Locale.US, "%.2f", roundedLat)
        val lonStr = String.format(Locale.US, "%.2f", roundedLon)
        runCatching {
            val url = URL(
                "https://api.open-meteo.com/v1/forecast" +
                    "?latitude=$latStr&longitude=$lonStr" +
                    "&current=temperature_2m,weather_code,wind_speed_10m,precipitation" +
                    "&daily=temperature_2m_max,temperature_2m_min,sunrise,sunset" +
                    "&timezone=auto&timeformat=unixtime&forecast_days=1",
            )
            val body = httpGet(url) ?: return@withContext null
            val root = JSONObject(body)
            val current = root.optJSONObject("current") ?: return@withContext null
            val daily = root.optJSONObject("daily")

            val tempC = current.optDouble("temperature_2m", 20.0).toFloat()
            val wmoCode = current.optInt("weather_code", 0)
            val windKmh = current.optDouble("wind_speed_10m", 8.0).toFloat().coerceAtLeast(0f)
            val precipMm = current.optDouble("precipitation", 0.0).toFloat().coerceAtLeast(0f)

            val highC = daily?.optJSONArray("temperature_2m_max")?.optDouble(0, tempC.toDouble())?.toFloat() ?: tempC
            val lowC = daily?.optJSONArray("temperature_2m_min")?.optDouble(0, tempC.toDouble())?.toFloat() ?: tempC
            val sunriseMillis = (daily?.optJSONArray("sunrise")?.optLong(0, 0L) ?: 0L) * 1000L
            val sunsetMillis = (daily?.optJSONArray("sunset")?.optLong(0, 0L) ?: 0L) * 1000L
            val utcOffsetSeconds = if (root.has("utc_offset_seconds")) {
                root.optInt("utc_offset_seconds")
            } else {
                null
            }

            val (conditionLabel, intensity) = mapWmoToVisuals(wmoCode, precipMm)
            val windStrength = (windKmh / 48f).coerceIn(0.08f, 1.0f)

            WeatherSnapshot(
                city = city,
                latitude = roundedLat,
                longitude = roundedLon,
                tempC = tempC,
                highC = highC,
                lowC = lowC,
                windKmh = windKmh,
                wmoCode = wmoCode,
                intensity = intensity,
                windStrength = windStrength,
                conditionLabel = conditionLabel,
                updatedAtMillis = System.currentTimeMillis(),
                isLiveSynced = true,
                sunriseMillis = sunriseMillis,
                sunsetMillis = sunsetMillis,
                utcOffsetSeconds = utcOffsetSeconds,
            )
        }.onFailure { Log.w(TAG, "Live weather fetch failed", it) }.getOrNull()
    }

    fun visualKindFor(wmoCode: Int, intensity: Float): WeatherVisualKind = when (wmoCode) {
        0, 1 -> if (intensity >= 0.22f) intensityToVisualKind(intensity) else WeatherVisualKind.CLEAR
        2 -> if (intensity >= 0.22f) intensityToVisualKind(intensity) else WeatherVisualKind.PARTLY_CLOUDY
        3 -> if (intensity >= 0.25f) intensityToVisualKind(intensity) else WeatherVisualKind.CLOUDY
        45, 48 -> WeatherVisualKind.FOG
        51, 53, 55, 56, 57 -> WeatherVisualKind.DRIZZLE
        61, 63, 66, 80, 81 -> WeatherVisualKind.RAIN
        65, 67, 82 -> WeatherVisualKind.HEAVY_RAIN
        71, 73, 75, 77, 85, 86 -> WeatherVisualKind.SNOW
        95, 96, 99 -> WeatherVisualKind.THUNDERSTORM
        else -> intensityToVisualKind(intensity)
    }

    fun intensityToVisualKind(intensity: Float): WeatherVisualKind = when {
        intensity < 0.08f -> WeatherVisualKind.CLEAR
        intensity < 0.16f -> WeatherVisualKind.PARTLY_CLOUDY
        intensity < 0.24f -> WeatherVisualKind.CLOUDY
        intensity < 0.50f -> WeatherVisualKind.DRIZZLE
        intensity < 0.78f -> WeatherVisualKind.RAIN
        intensity < 0.94f -> WeatherVisualKind.HEAVY_RAIN
        else -> WeatherVisualKind.THUNDERSTORM
    }

    internal fun mapWmoToVisuals(wmoCode: Int, precipMm: Float): Pair<String, Float> {
        return when (wmoCode) {
            0 -> "Clear" to 0.0f
            1 -> "Mostly Clear" to 0.05f
            2 -> "Partly Cloudy" to 0.12f
            3 -> "Cloudy" to 0.19f
            45, 48 -> "Foggy" to 0.21f
            51, 56 -> "Light Drizzle" to 0.30f
            53, 55, 57 -> "Drizzle" to 0.42f
            61, 80 -> "Light Rain" to 0.56f
            63, 66, 81 -> "Rain" to 0.72f
            65, 67, 82 -> "Heavy Rain" to 0.92f
            71, 73, 75, 77, 85, 86 -> "Snow" to 0.62f
            95, 96, 99 -> "Thunderstorm" to 1.00f
            else -> when {
                precipMm >= 4.0f -> "Heavy Rain" to 0.94f
                precipMm >= 1.0f -> "Rain" to 0.68f
                precipMm > 0.05f -> "Drizzle" to 0.36f
                else -> "Clear" to 0.0f
            }
        }
    }

    private fun httpGet(url: URL): String? {
        require(url.protocol.equals("https", ignoreCase = true)) { "Weather requests must use HTTPS" }
        val conn = (url.openConnection() as? HttpsURLConnection ?: return null).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", "DayKit-Android")
        }
        return try {
            if (conn.responseCode in 200..299) {
                val bytes = conn.inputStream.use {
                    BackupLimits.readBounded(it, MAX_RESPONSE_BYTES, "Weather response exceeded 64 KB.")
                }
                bytes.toString(Charsets.UTF_8)
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }
}

/**
 * Native Android LocationManager + Geocoder city detector (city-level ACCESS_COARSE_LOCATION).
 */
object WeatherLocationHelper {
    fun hasCoarseLocationPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    suspend fun detectCurrentCity(context: Context): CitySearchResult? = withContext(Dispatchers.IO) {
        if (!hasCoarseLocationPermission(context)) return@withContext null
        val manager = context.getSystemService(LocationManager::class.java) ?: return@withContext null

        val location = requestFreshLocation(context, manager) ?: bestLastKnownLocation(manager)
            ?: return@withContext null

        val roundedLat = round(location.latitude.coerceIn(-90.0, 90.0) * 100.0) / 100.0
        val roundedLon = round(location.longitude.coerceIn(-180.0, 180.0) * 100.0) / 100.0
        val cityName = resolveCityName(context, roundedLat, roundedLon) ?: "My Location"
        CitySearchResult(
            name = cityName,
            admin1 = null,
            country = null,
            latitude = roundedLat,
            longitude = roundedLon,
        )
    }

    @SuppressLint("MissingPermission")
    private suspend fun requestFreshLocation(
        context: Context,
        manager: LocationManager,
    ): Location? {
        // Under ACCESS_COARSE_LOCATION prefer FUSED_PROVIDER (API 31+), falling back to NETWORK_PROVIDER.
        val provider = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                manager.isProviderEnabled(LocationManager.FUSED_PROVIDER) -> LocationManager.FUSED_PROVIDER
            manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            else -> return null
        }
        return withTimeoutOrNull(8_000L) {
            suspendCancellableCoroutine { cont ->
                val signal = CancellationSignal()
                cont.invokeOnCancellation { signal.cancel() }
                runCatching {
                    manager.getCurrentLocation(
                        provider,
                        signal,
                        context.mainExecutor,
                    ) { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                }.onFailure {
                    if (cont.isActive) cont.resume(null)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun bestLastKnownLocation(manager: LocationManager): Location? {
        val providers = runCatching { manager.getProviders(true) }.getOrDefault(emptyList())
        return providers.mapNotNull { runCatching { manager.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
    }

    @Suppress("DEPRECATION")
    private suspend fun resolveCityName(context: Context, lat: Double, lon: Double): String? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.getDefault())
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            withTimeoutOrNull(4_000L) {
                suspendCancellableCoroutine { cont ->
                    runCatching {
                        geocoder.getFromLocation(
                            lat,
                            lon,
                            1,
                            object : Geocoder.GeocodeListener {
                                override fun onGeocode(addresses: MutableList<android.location.Address>) {
                                    val addr = addresses.firstOrNull()
                                    val name = addr?.locality ?: addr?.subAdminArea ?: addr?.adminArea
                                    if (cont.isActive) cont.resume(name)
                                }

                                override fun onError(errorMessage: String?) {
                                    if (cont.isActive) cont.resume(null)
                                }
                            },
                        )
                    }.onFailure {
                        if (cont.isActive) cont.resume(null)
                    }
                }
            }
        } else {
            runCatching {
                val addr = geocoder.getFromLocation(lat, lon, 1)?.firstOrNull()
                addr?.locality ?: addr?.subAdminArea ?: addr?.adminArea
            }.getOrNull()
        }
    }
}

/**
 * Periodic + on-demand WorkManager job keeping the Weather Glass Widget and
 * Live Wallpaper synced to the user's real city weather.
 */
class WeatherSyncWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (!canSync(applicationContext)) return Result.success()

        val current = WeatherPrefs.loadSnapshot(applicationContext)
        val live = WeatherApiClient.fetchLiveWeather(
            city = current.city,
            latitude = current.latitude,
            longitude = current.longitude,
        ) ?: return if (runAttemptCount >= 3) Result.failure() else Result.retry()

        WeatherPrefs.saveSnapshot(applicationContext, live)
        WeatherGlassWidgetProvider.refreshAll(applicationContext)
        SolarArcWidgetProvider.refreshAll(applicationContext)
        return Result.success()
    }

    companion object {
        private const val PERIODIC_WORK_NAME = "daykit_weather_periodic_sync"
        private const val IMMEDIATE_WORK_NAME = "daykit_weather_immediate_sync"
        private var weatherWallpaperEngines = 0

        @Synchronized
        fun updateWallpaperUse(context: Context, inUse: Boolean) {
            weatherWallpaperEngines = (weatherWallpaperEngines + if (inUse) 1 else -1).coerceAtLeast(0)
            reconcileSchedule(context)
        }

        @Synchronized
        fun reconcileSchedule(context: Context) {
            if (!canSync(context)) return

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<WeatherSyncWorker>(45, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(PERIODIC_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        @Synchronized
        private fun canSync(context: Context): Boolean {
            if (hasWeatherConsumer(context)) return true
            val wm = WorkManager.getInstance(context.applicationContext)
            wm.cancelUniqueWork(PERIODIC_WORK_NAME)
            wm.cancelUniqueWork(IMMEDIATE_WORK_NAME)
            return false
        }

        private fun hasWeatherConsumer(context: Context): Boolean {
            if (weatherWallpaperEngines > 0) return true
            if (isOurWeatherLiveWallpaperActive(context)) return true
            val widgets = AppWidgetManager.getInstance(context)
            return widgets.getAppWidgetIds(ComponentName(context, WeatherGlassWidgetProvider::class.java)).isNotEmpty() ||
                widgets.getAppWidgetIds(ComponentName(context, SolarArcWidgetProvider::class.java)).isNotEmpty()
        }

        /**
         * Persisted fallback for live-wallpaper-only users so cold starts and WorkManager wakeups
         * before [WeatherGlassWallpaperService.Engine.onCreate] do not cancel periodic weather sync.
         */
        private fun isOurWeatherLiveWallpaperActive(context: Context): Boolean {
            val appCtx = context.applicationContext
            val isOurWallpaper = runCatching {
                val wm = WallpaperManager.getInstance(appCtx)
                val target = ComponentName(appCtx, WeatherGlassWallpaperService::class.java)
                val homeMatches = wm.wallpaperInfo?.component == target
                val lockMatches = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    wm.getWallpaperInfo(WallpaperManager.FLAG_LOCK)?.component == target
                } else {
                    false
                }
                homeMatches || lockMatches
            }.getOrDefault(false)
            if (!isOurWallpaper) return false
            val preset = WallpaperPreset.fromId(WeatherPrefs.wallpaperPresetId(appCtx))
            if (preset == WallpaperPreset.LIVE_ORBITAL_HORIZON) return true
            val slots = WallpaperLayoutPrefs.loadSlots(appCtx)
            return slots.any { it.type == DailyWidgetType.GLASS_WEATHER || it.type == DailyWidgetType.SOLAR_ARC }
        }

        @Synchronized
        fun enqueueImmediateSync(context: Context) {
            if (!hasWeatherConsumer(context)) return
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<WeatherSyncWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(
                    IMMEDIATE_WORK_NAME,
                    ExistingWorkPolicy.REPLACE,
                    request,
                )
        }
    }
}
