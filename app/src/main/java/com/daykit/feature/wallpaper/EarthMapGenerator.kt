package com.daykit.feature.wallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Color
import android.graphics.Shader
import android.os.Build
import android.util.Log
import com.daykit.R

/**
 * Loaded NASA Earth equirectangular satellite texture atlas:
 *  - [dayBitmap] / [dayShader]: NASA Blue Marble cloud-free daytime Earth (`2048 × 1024`).
 *  - [nightBitmap] / [nightShader]: NASA Black Marble 2016 VIIRS nighttime Earth (`2048 × 1024`).
 *  - [cloudsBitmap] / [cloudsShader]: NASA Blue Marble global satellite cloud deck (`1024 × 512`).
 *
 * Compact `512 × 256` fallback pixel arrays are lazily generated only when software rendering
 * (swatch thumbnails or API 31–32 devices) runs, keeping GPU-only live wallpaper heap lean.
 */
internal class EarthTextureSet(
    val width: Int,
    val height: Int,
    val cloudWidth: Int,
    val cloudHeight: Int,
    val dayBitmap: Bitmap,
    val nightBitmap: Bitmap,
    val cloudsBitmap: Bitmap,
    val dayShader: BitmapShader,
    val nightShader: BitmapShader,
    val cloudsShader: BitmapShader,
    val isNasaImagery: Boolean,
) {
    val fallbackW: Int = 512
    val fallbackH: Int = 256

    val dayFallbackPixels: IntArray by lazy { downsamplePixels(dayBitmap, fallbackW, fallbackH) }
    val nightFallbackPixels: IntArray by lazy { downsamplePixels(nightBitmap, fallbackW, fallbackH) }
    val cloudsFallbackPixels: IntArray by lazy { downsamplePixels(cloudsBitmap, fallbackW, fallbackH) }

    private fun downsamplePixels(src: Bitmap, tw: Int, th: Int): IntArray {
        val scaled = if (src.width == tw && src.height == th) {
            src
        } else {
            Bitmap.createScaledBitmap(src, tw, th, true)
        }
        val arr = IntArray(tw * th)
        scaled.getPixels(arr, 0, tw, 0, 0, tw, th)
        if (scaled !== src) scaled.recycle()
        return arr
    }
}

/**
 * Lazily decodes and caches official public-domain NASA Blue Marble (Day), NASA Black Marble 2016
 * (Night city lights), and NASA Blue Marble Global Clouds from `res/drawable-nodpi/`.
 */
internal object EarthMapGenerator {
    private const val TAG = "EarthMapGenerator"

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var cached: EarthTextureSet? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun getOrCreate(context: Context? = null): EarthTextureSet {
        if (context != null && appContext == null) {
            appContext = context.applicationContext
        }
        cached?.let { return it }
        return synchronized(this) {
            cached ?: loadTextureSet(context ?: appContext).also { cached = it }
        }
    }

    private fun decodeNoDpiBitmap(context: Context, resId: Int): Bitmap? {
        val opts = BitmapFactory.Options().apply {
            inScaled = false
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return runCatching {
            BitmapFactory.decodeResource(context.resources, resId, opts)
        }.onFailure {
            Log.w(TAG, "Failed to decode NASA Earth resource $resId", it)
        }.getOrNull()
    }

    private fun makeEarthShader(bitmap: Bitmap): BitmapShader =
        BitmapShader(bitmap, Shader.TileMode.REPEAT, Shader.TileMode.CLAMP).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                filterMode = BitmapShader.FILTER_MODE_LINEAR
            }
        }

    private fun loadTextureSet(context: Context?): EarthTextureSet {
        val dayBmp = context?.let { decodeNoDpiBitmap(it, R.drawable.earth_nasa_day) }
        val nightBmp = context?.let { decodeNoDpiBitmap(it, R.drawable.earth_nasa_night) }
        val cloudsBmp = context?.let { decodeNoDpiBitmap(it, R.drawable.earth_nasa_clouds) }

        if (dayBmp != null && nightBmp != null && cloudsBmp != null) {
            return EarthTextureSet(
                width = dayBmp.width,
                height = dayBmp.height,
                cloudWidth = cloudsBmp.width,
                cloudHeight = cloudsBmp.height,
                dayBitmap = dayBmp,
                nightBitmap = nightBmp,
                cloudsBitmap = cloudsBmp,
                dayShader = makeEarthShader(dayBmp),
                nightShader = makeEarthShader(nightBmp),
                cloudsShader = makeEarthShader(cloudsBmp),
                isNasaImagery = true,
            )
        }

        // Recycle any partial decodes and return a minimal safe fallback (only for headless/missing context)
        dayBmp?.recycle()
        nightBmp?.recycle()
        cloudsBmp?.recycle()
        return buildMinimalFallback()
    }

    private fun buildMinimalFallback(): EarthTextureSet {
        val w = 64
        val h = 32
        val day = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(12, 34, 78)) }
        val night = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(4, 6, 14)) }
        val clouds = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLACK) }
        return EarthTextureSet(
            width = w,
            height = h,
            cloudWidth = w,
            cloudHeight = h,
            dayBitmap = day,
            nightBitmap = night,
            cloudsBitmap = clouds,
            dayShader = makeEarthShader(day),
            nightShader = makeEarthShader(night),
            cloudsShader = makeEarthShader(clouds),
            isNasaImagery = false,
        )
    }
}
