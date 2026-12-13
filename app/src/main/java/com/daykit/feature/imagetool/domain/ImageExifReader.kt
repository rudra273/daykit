package com.daykit.feature.imagetool.domain

import android.content.Context
import android.media.ExifInterface
import android.net.Uri

data class ImageMetadataSummary(
    val hasGps: Boolean,
    val camera: String?,
    val dateTaken: String?,
    val software: String?,
) {
    val hasAny: Boolean
        get() = hasGps || camera != null || dateTaken != null || software != null

    val tagCount: Int
        get() = listOf(hasGps, camera != null, dateTaken != null, software != null).count { it }
}

/** Pure metadata string helpers (JVM unit-testable). */
object ImageMetadataFormatter {
    fun cameraLabel(make: String?, model: String?): String? {
        val cleanMake = make?.trim()?.takeIf { it.isNotBlank() }
        val cleanModel = model?.trim()?.takeIf { it.isNotBlank() }
        return when {
            cleanMake != null && cleanModel != null -> {
                if (cleanModel.startsWith(cleanMake, ignoreCase = true)) cleanModel
                else "$cleanMake $cleanModel"
            }
            cleanModel != null -> cleanModel
            cleanMake != null -> cleanMake
            else -> null
        }
    }

    fun formatExifDate(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotBlank() } ?: return null
        // Typical EXIF format: "2026:12:13 10:15:22" -> "2026-12-13 10:15"
        val parts = trimmed.split(' ')
        if (parts.size >= 2 && parts[0].length == 10 && parts[0][4] == ':' && parts[0][7] == ':') {
            val date = parts[0].replace(':', '-')
            val time = parts[1].take(5)
            return "$date $time"
        }
        return trimmed
    }
}

object ImageExifReader {
    fun read(context: Context, uri: Uri): ImageMetadataSummary = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val exif = ExifInterface(stream)
            val lat = exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE)
            val lon = exif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE)
            val hasGps = !lat.isNullOrBlank() && !lon.isNullOrBlank()
            val camera = ImageMetadataFormatter.cameraLabel(
                make = exif.getAttribute(ExifInterface.TAG_MAKE),
                model = exif.getAttribute(ExifInterface.TAG_MODEL),
            )
            val dateTaken = ImageMetadataFormatter.formatExifDate(
                exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                    ?: exif.getAttribute(ExifInterface.TAG_DATETIME),
            )
            val software = exif.getAttribute(ExifInterface.TAG_SOFTWARE)?.trim()?.takeIf { it.isNotBlank() }
            ImageMetadataSummary(
                hasGps = hasGps,
                camera = camera,
                dateTaken = dateTaken,
                software = software,
            )
        }
    }.getOrNull() ?: ImageMetadataSummary(hasGps = false, camera = null, dateTaken = null, software = null)
}
