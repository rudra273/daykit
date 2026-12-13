package com.daykit.feature.imagetool.domain

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

enum class OutputFormat(val label: String, val extension: String, val mime: String, val lossy: Boolean) {
    JPEG("JPEG", "jpg", "image/jpeg", true),
    PNG("PNG", "png", "image/png", false),
    WEBP("WebP", "webp", "image/webp", true),
}

/** Crop window as fractions (0..1) of the transformed image, so it is independent of resolution. */
data class CropRect(val left: Float, val top: Float, val right: Float, val bottom: Float)

data class ImageOptions(
    val format: OutputFormat,
    /** Longest edge in px, or null to keep the original size. */
    val maxDimension: Int?,
    /** Desired maximum output size in bytes, or null to use [quality]. */
    val targetBytes: Long?,
    val crop: CropRect? = null,
    /** Manual lossy quality (5..100), used when [targetBytes] is null. */
    val quality: Int = ImageMath.DEFAULT_QUALITY,
    /** Clockwise rotation in 90-degree increments (0, 90, 180, 270). */
    val rotationDegrees: Int = 0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
)

data class ImageSource(val name: String, val width: Int, val height: Int, val bytes: Long)

class ProcessedImage(
    val bytes: ByteArray,
    val width: Int,
    val height: Int,
    val format: OutputFormat,
    /** False when a target size was requested but could not be reached. */
    val targetMet: Boolean,
)

/** Pure helpers, kept free of Android types so they can be unit-tested on the JVM. */
object ImageMath {
    const val DEFAULT_QUALITY = 92
    const val MIN_QUALITY = 5
    const val SHRINK_STEP = 0.85f
    const val MAX_SHRINKS = 12
    const val MIN_EDGE = 16

    fun normalizeRotation(degrees: Int): Int {
        val snapped = ((degrees % 360) + 360) % 360
        return when {
            snapped < 45 -> 0
            snapped < 135 -> 90
            snapped < 225 -> 180
            snapped < 315 -> 270
            else -> 0
        }
    }

    fun orientedSize(width: Int, height: Int, rotationDegrees: Int): Pair<Int, Int> {
        val rot = normalizeRotation(rotationDegrees)
        return if (rot == 90 || rot == 270) height to width else width to height
    }

    /** Scales (w, h) down so the longest edge is at most [maxDimension]; never upscales. */
    fun fitWithin(width: Int, height: Int, maxDimension: Int?): Pair<Int, Int> {
        if (maxDimension == null || max(width, height) <= maxDimension) return width to height
        val scale = maxDimension.toFloat() / max(width, height)
        return (width * scale).roundToInt().coerceAtLeast(1) to (height * scale).roundToInt().coerceAtLeast(1)
    }

    /** Pixel size of the [crop] window within a [width] x [height] image. */
    fun croppedSize(width: Int, height: Int, crop: CropRect?): Pair<Int, Int> {
        if (crop == null) return width to height
        return ((crop.right - crop.left) * width).roundToInt().coerceAtLeast(1) to
            ((crop.bottom - crop.top) * height).roundToInt().coerceAtLeast(1)
    }

    /**
     * Scale (<= 1) to decode the whole image at so the cropped region's longest edge is at most
     * [maxDimension]; decoding at this scale avoids holding a full-resolution bitmap.
     */
    fun decodeScale(width: Int, height: Int, crop: CropRect?, maxDimension: Int?): Float {
        val (cw, ch) = croppedSize(width, height, crop)
        val (fw, fh) = fitWithin(cw, ch, maxDimension)
        return minOf(fw.toFloat() / cw, fh.toFloat() / ch).coerceAtMost(1f)
    }

    /**
     * Highest quality in [MIN_QUALITY]..100 whose encoded size is <= [targetBytes], assuming
     * size grows with quality. Null when even [MIN_QUALITY] is too large.
     */
    fun searchQuality(targetBytes: Long, encodedSize: (Int) -> Long): Int? {
        if (encodedSize(100) <= targetBytes) return 100
        if (encodedSize(MIN_QUALITY) > targetBytes) return null
        var lo = MIN_QUALITY
        var hi = 100
        while (hi - lo > 1) {
            val mid = (lo + hi) / 2
            if (encodedSize(mid) <= targetBytes) lo = mid else hi = mid
        }
        return lo
    }

    /** Percentage saved (>0 means smaller, <0 means larger), or null if original size is unknown. */
    fun savingsPercent(originalBytes: Long, outputBytes: Long): Int? {
        if (originalBytes <= 0L || outputBytes < 0L) return null
        return (((originalBytes - outputBytes) * 100.0) / originalBytes).roundToInt()
    }

    fun outputFileName(sourceName: String, format: OutputFormat): String {
        val base = sourceName
            .substringBeforeLast('.')
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .trimStart('.')
            .ifBlank { "image" }
        return "$base-daykit.${format.extension}"
    }

    fun formatSize(bytes: Long): String = when {
        bytes >= 1_048_576 -> String.format(Locale.US, "%.2f MB", bytes / 1_048_576.0)
        bytes >= 1024 -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}

object ImageProcessor {
    fun readSource(context: Context, uri: Uri): ImageSource {
        var name = "image"
        var size = 0L
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(0)?.let { name = it }
                    if (!c.isNull(1)) size = c.getLong(1)
                }
            }
        var w = 0
        var h = 0
        // Header-only decode: reports post-rotation dimensions without allocating pixels.
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            w = info.size.width
            h = info.size.height
            decoder.setTargetSize(1, 1)
        }.recycle()
        return ImageSource(name, w, h, size)
    }

    /** Upright, downsampled copy with optional user rotation/flip applied for previews and crop editor. */
    fun loadPreview(
        context: Context,
        uri: Uri,
        maxEdge: Int = 1600,
        rotationDegrees: Int = 0,
        flipHorizontal: Boolean = false,
        flipVertical: Boolean = false,
    ): Bitmap {
        val decoded = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            val (w, h) = ImageMath.fitWithin(info.size.width, info.size.height, maxEdge)
            decoder.setTargetSize(w, h)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        return decoded.applyOrientationAndFlip(rotationDegrees, flipHorizontal, flipVertical)
    }

    /**
     * Decodes (applying EXIF rotation), applies user rotation/flip/crop/resize, and re-encodes.
     * Re-encoding writes only pixel data, so EXIF — GPS location, device model, timestamps —
     * never reaches the output.
     */
    fun process(context: Context, uri: Uri, options: ImageOptions): ProcessedImage {
        val crop = options.crop
        val rot = ImageMath.normalizeRotation(options.rotationDegrees)
        var bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            val (ow, oh) = ImageMath.orientedSize(info.size.width, info.size.height, rot)
            val scale = ImageMath.decodeScale(ow, oh, crop, options.maxDimension)
            decoder.setTargetSize(
                (info.size.width * scale).roundToInt().coerceAtLeast(1),
                (info.size.height * scale).roundToInt().coerceAtLeast(1),
            )
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        try {
            bitmap = bitmap.applyOrientationAndFlip(rot, options.flipHorizontal, options.flipVertical)

            if (crop != null) {
                val x = (crop.left * bitmap.width).roundToInt().coerceIn(0, bitmap.width - 1)
                val y = (crop.top * bitmap.height).roundToInt().coerceIn(0, bitmap.height - 1)
                val w = ((crop.right - crop.left) * bitmap.width).roundToInt().coerceIn(1, bitmap.width - x)
                val h = ((crop.bottom - crop.top) * bitmap.height).roundToInt().coerceIn(1, bitmap.height - y)
                val cropped = Bitmap.createBitmap(bitmap, x, y, w, h)
                if (cropped !== bitmap) bitmap.recycle()
                bitmap = cropped
            }
            if (options.format == OutputFormat.JPEG && bitmap.hasAlpha()) {
                val flattened = bitmap.flattenOnWhite()
                if (flattened !== bitmap) bitmap.recycle()
                bitmap = flattened
            }

            val target = options.targetBytes
            if (target == null) {
                val q = if (options.format.lossy) options.quality.coerceIn(ImageMath.MIN_QUALITY, 100) else 100
                return ProcessedImage(bitmap.encode(options.format, q), bitmap.width, bitmap.height, options.format, true)
            }

            var shrinks = 0
            while (true) {
                val quality = if (options.format.lossy) {
                    ImageMath.searchQuality(target) { bitmap.encode(options.format, it).size.toLong() }
                } else {
                    if (bitmap.encode(options.format, 100).size <= target) 100 else null
                }
                if (quality != null) {
                    return ProcessedImage(bitmap.encode(options.format, quality), bitmap.width, bitmap.height, options.format, true)
                }
                val nextW = (bitmap.width * ImageMath.SHRINK_STEP).roundToInt()
                val nextH = (bitmap.height * ImageMath.SHRINK_STEP).roundToInt()
                if (shrinks >= ImageMath.MAX_SHRINKS || nextW < ImageMath.MIN_EDGE || nextH < ImageMath.MIN_EDGE) {
                    val q = if (options.format.lossy) ImageMath.MIN_QUALITY else 100
                    return ProcessedImage(bitmap.encode(options.format, q), bitmap.width, bitmap.height, options.format, false)
                }
                val scaled = Bitmap.createScaledBitmap(bitmap, nextW, nextH, true)
                if (scaled !== bitmap) bitmap.recycle()
                bitmap = scaled
                shrinks++
            }
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }

    /** Saves encoded image bytes directly to `Pictures/DayKit` via MediaStore (zero permissions on API 31+). */
    fun saveToGallery(
        context: Context,
        fileName: String,
        mime: String,
        bytes: ByteArray,
    ): Uri? {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, mime)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/DayKit")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val dest = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
        val ok = runCatching {
            resolver.openOutputStream(dest)?.use { it.write(bytes) } ?: error("Cannot write gallery image")
        }.isSuccess
        return if (ok) {
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(dest, values, null, null)
            dest
        } else {
            resolver.delete(dest, null, null)
            null
        }
    }

    private fun Bitmap.applyOrientationAndFlip(
        rotationDegrees: Int,
        flipHorizontal: Boolean,
        flipVertical: Boolean,
    ): Bitmap {
        val rot = ImageMath.normalizeRotation(rotationDegrees)
        if (rot == 0 && !flipHorizontal && !flipVertical) return this
        val matrix = Matrix().apply {
            if (rot != 0) postRotate(rot.toFloat())
            if (flipHorizontal || flipVertical) {
                postScale(if (flipHorizontal) -1f else 1f, if (flipVertical) -1f else 1f)
            }
        }
        val transformed = Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
        if (transformed !== this) recycle()
        return transformed
    }

    private fun Bitmap.flattenOnWhite(): Bitmap {
        val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(out).apply {
            drawColor(Color.WHITE)
            drawBitmap(this@flattenOnWhite, 0f, 0f, null)
        }
        return out
    }

    private fun Bitmap.encode(format: OutputFormat, quality: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val compressFormat = when (format) {
            OutputFormat.JPEG -> Bitmap.CompressFormat.JPEG
            OutputFormat.PNG -> Bitmap.CompressFormat.PNG
            OutputFormat.WEBP -> Bitmap.CompressFormat.WEBP_LOSSY
        }
        compress(compressFormat, quality, out)
        return out.toByteArray()
    }
}
