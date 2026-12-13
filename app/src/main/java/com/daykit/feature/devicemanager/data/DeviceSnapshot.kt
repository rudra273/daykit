package com.daykit.feature.devicemanager.data

import android.app.ActivityManager
import android.app.usage.StorageStatsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import com.daykit.core.permissions.AppLockPermissionChecker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

enum class MetricLevel {
    Healthy,
    Warning,
    Critical,
}

enum class UsageWindow(val label: String) {
    Today("Today"),
    Week("7 days"),
    Month("30 days"),
}

enum class BatteryPlugged(val label: String) {
    Unplugged("On battery"),
    AC("AC charger"),
    USB("USB"),
    Wireless("Wireless"),
    Dock("Dock"),
}

enum class FileCategory(val label: String) {
    Video("Video"),
    Image("Image"),
    Audio("Audio"),
    Document("Document"),
    Archive("Archive"),
    App("APK"),
    Other("File"),
}

data class AppInsight(
    val name: String,
    val packageName: String,
    val lastUsed: Long,
    val bytes: Long?,
    val foregroundMillisToday: Long,
    val foregroundMillis7d: Long,
    val foregroundMillis30d: Long,
) {
    fun foregroundMillis(window: UsageWindow): Long = when (window) {
        UsageWindow.Today -> foregroundMillisToday
        UsageWindow.Week -> foregroundMillis7d
        UsageWindow.Month -> foregroundMillis30d
    }
}

data class FileInsight(
    val name: String,
    val bytes: Long,
    val path: String,
    /** A document URI within the folder the user explicitly selected. */
    val uri: Uri,
    val mimeType: String? = null,
    val category: FileCategory = DeviceMetrics.classifyFile(name, mimeType),
)

data class FolderScanResult(
    val folderName: String,
    val files: List<FileInsight>,
    val totalFilesScanned: Int,
    val totalBytesScanned: Long,
    val truncated: Boolean,
)

data class DeviceSnapshot(
    val usageAccess: Boolean,
    val installedAppCount: Int,
    val leastUsed: List<AppInsight>,
    val largestApps: List<AppInsight>,
    val mostUsedToday: List<AppInsight>,
    val mostUsed7d: List<AppInsight>,
    val mostUsed30d: List<AppInsight>,
    val batteryLevel: Int?,
    val batteryHealth: String,
    val batteryHealthLevel: MetricLevel,
    val charging: Boolean,
    val plugged: BatteryPlugged,
    val batteryTempTenthsC: Int?,
    val batteryVoltageMv: Int?,
    val storageTotal: Long,
    val storageFree: Long,
    val ramTotal: Long,
    val ramAvailable: Long,
    val ramLowMemory: Boolean,
) {
    val storageUsed: Long get() = (storageTotal - storageFree).coerceAtLeast(0L)
    val storageUsedFraction: Float get() = DeviceMetrics.ratio(storageUsed, storageTotal)
    val ramUsed: Long get() = (ramTotal - ramAvailable).coerceAtLeast(0L)
    val ramUsedFraction: Float get() = DeviceMetrics.ratio(ramUsed, ramTotal)

    fun mostUsedFor(window: UsageWindow): List<AppInsight> = when (window) {
        UsageWindow.Today -> mostUsedToday
        UsageWindow.Week -> mostUsed7d
        UsageWindow.Month -> mostUsed30d
    }
}

/** Pure, Android-free helpers for metrics, formatting, and classification so they can be JVM unit-tested. */
object DeviceMetrics {
    fun ratio(part: Long, total: Long): Float {
        if (total <= 0L || part <= 0L) return 0f
        return (part.toDouble() / total.toDouble()).toFloat().coerceIn(0f, 1f)
    }

    fun storageLevel(usedFraction: Float): MetricLevel = when {
        usedFraction >= 0.92f -> MetricLevel.Critical
        usedFraction >= 0.80f -> MetricLevel.Warning
        else -> MetricLevel.Healthy
    }

    fun ramLevel(usedFraction: Float, lowMemory: Boolean): MetricLevel = when {
        lowMemory || usedFraction >= 0.90f -> MetricLevel.Critical
        usedFraction >= 0.78f -> MetricLevel.Warning
        else -> MetricLevel.Healthy
    }

    fun batteryLevel(
        percent: Int?,
        charging: Boolean,
        healthLevel: MetricLevel,
    ): MetricLevel {
        if (healthLevel == MetricLevel.Critical) return MetricLevel.Critical
        if (percent == null) return healthLevel
        return when {
            !charging && percent <= 15 -> MetricLevel.Critical
            !charging && percent <= 25 -> MetricLevel.Warning
            healthLevel == MetricLevel.Warning -> MetricLevel.Warning
            else -> MetricLevel.Healthy
        }
    }

    fun formatDuration(millis: Long): String {
        if (millis <= 0L) return "0m"
        val totalMinutes = millis / 60_000L
        if (totalMinutes == 0L) return "< 1m"
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return when {
            hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
            hours > 0L -> "${hours}h"
            else -> "${minutes}m"
        }
    }

    fun formatTemperature(tenthsC: Int?): String? {
        if (tenthsC == null || tenthsC <= 0) return null
        return String.format(Locale.US, "%.1f°C", tenthsC / 10.0)
    }

    fun formatVoltage(millivolts: Int?): String? {
        if (millivolts == null || millivolts <= 0) return null
        return String.format(Locale.US, "%.2f V", millivolts / 1000.0)
    }

    fun classifyFile(name: String, mimeType: String?): FileCategory {
        val mime = mimeType?.lowercase(Locale.ROOT).orEmpty()
        when {
            mime.startsWith("video/") -> return FileCategory.Video
            mime.startsWith("image/") -> return FileCategory.Image
            mime.startsWith("audio/") -> return FileCategory.Audio
            mime == "application/vnd.android.package-archive" -> return FileCategory.App
            mime == "application/pdf" ||
                mime.startsWith("text/") ||
                mime.contains("word") ||
                mime.contains("spreadsheet") ||
                mime.contains("presentation") ||
                mime.contains("document") -> return FileCategory.Document
            mime.contains("zip") ||
                mime.contains("tar") ||
                mime.contains("gzip") ||
                mime.contains("rar") ||
                mime.contains("7z") ||
                mime.contains("compressed") -> return FileCategory.Archive
        }
        val ext = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when (ext) {
            "mp4", "mkv", "mov", "webm", "avi", "3gp", "m4v" -> FileCategory.Video
            "jpg", "jpeg", "png", "webp", "heic", "heif", "gif", "bmp", "dng", "raw" -> FileCategory.Image
            "mp3", "m4a", "wav", "flac", "ogg", "opus", "aac" -> FileCategory.Audio
            "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv", "json", "xml" -> FileCategory.Document
            "zip", "rar", "7z", "tar", "gz", "bz2", "xz", "iso" -> FileCategory.Archive
            "apk", "apks", "xapk", "aab" -> FileCategory.App
            else -> FileCategory.Other
        }
    }

    fun treeDisplayName(treeDocumentId: String?): String {
        if (treeDocumentId.isNullOrBlank()) return "Selected folder"
        val afterColon = treeDocumentId.substringAfter(':', treeDocumentId).trim('/')
        if (afterColon.isEmpty()) {
            return if (treeDocumentId.startsWith("primary", ignoreCase = true)) {
                "Internal storage"
            } else {
                treeDocumentId.substringBefore(':').ifBlank { "Selected folder" }
            }
        }
        return afterColon.substringAfterLast('/').ifBlank { afterColon }
    }
}

object DeviceReader {
    private const val DAY_MS = 24L * 60L * 60L * 1000L
    private const val MAX_SCAN_ENTRIES = 10_000

    suspend fun load(context: Context): DeviceSnapshot = withContext(Dispatchers.IO) {
        val usageAccess = AppLockPermissionChecker.hasUsageAccess(context)
        val pm = context.packageManager
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val now = System.currentTimeMillis()
        val startOfToday = LocalDate.now()
            .atStartOfDay(ZoneId.systemDefault())
            .toInstant()
            .toEpochMilli()

        val usageManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
        fun queryWindow(startMillis: Long) = if (usageAccess && usageManager != null) {
            runCatching { usageManager.queryAndAggregateUsageStats(startMillis, now) }
                .getOrDefault(emptyMap())
        } else {
            emptyMap()
        }

        // UsageStats retention varies by device. A 90-day window gives a useful ranking for least-used apps.
        val usage90d = queryWindow(now - 90L * DAY_MS)
        val usage30d = queryWindow(now - 30L * DAY_MS)
        val usage7d = queryWindow(now - 7L * DAY_MS)
        val usageToday = queryWindow(startOfToday)

        val storage = context.getSystemService(Context.STORAGE_STATS_SERVICE) as? StorageStatsManager
        val apps = pm.queryIntentActivities(launcher, PackageManager.MATCH_ALL)
            .distinctBy { it.activityInfo.packageName }
            .map { info ->
                currentCoroutineContext().ensureActive()
                val pkg = info.activityInfo.packageName
                val bytes = if (usageAccess && storage != null) {
                    runCatching {
                        val stats = storage.queryStatsForPackage(
                            StorageManager.UUID_DEFAULT,
                            pkg,
                            android.os.Process.myUserHandle(),
                        )
                        stats.appBytes + stats.dataBytes + stats.cacheBytes
                    }.getOrNull()
                } else {
                    null
                }
                AppInsight(
                    name = info.loadLabel(pm).toString(),
                    packageName = pkg,
                    lastUsed = usage90d[pkg]?.lastTimeUsed ?: 0L,
                    bytes = bytes,
                    foregroundMillisToday = usageToday[pkg]?.totalTimeInForeground ?: 0L,
                    foregroundMillis7d = usage7d[pkg]?.totalTimeInForeground ?: 0L,
                    foregroundMillis30d = usage30d[pkg]?.totalTimeInForeground ?: 0L,
                )
            }

        val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val rawHealth = battery?.getIntExtra(BatteryManager.EXTRA_HEALTH, -1) ?: -1
        val (healthLabel, healthLevel) = when (rawHealth) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good" to MetricLevel.Healthy
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheating" to MetricLevel.Critical
            BatteryManager.BATTERY_HEALTH_DEAD -> "Dead" to MetricLevel.Critical
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage" to MetricLevel.Critical
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold" to MetricLevel.Warning
            BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Failure reported" to MetricLevel.Critical
            else -> "Unavailable" to MetricLevel.Healthy
        }
        val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val status = battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val rawPlugged = battery?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val plugged = when {
            rawPlugged and BatteryManager.BATTERY_PLUGGED_AC != 0 -> BatteryPlugged.AC
            rawPlugged and BatteryManager.BATTERY_PLUGGED_USB != 0 -> BatteryPlugged.USB
            rawPlugged and BatteryManager.BATTERY_PLUGGED_WIRELESS != 0 -> BatteryPlugged.Wireless
            rawPlugged != 0 -> BatteryPlugged.Dock
            else -> BatteryPlugged.Unplugged
        }
        val tempTenths = battery?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1)?.takeIf { it > 0 }
        val voltageMv = battery?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)?.takeIf { it > 0 }

        val (storageTotal, storageFree) = runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            stat.totalBytes to stat.availableBytes
        }.getOrElse {
            val disk = Environment.getDataDirectory()
            disk.totalSpace to disk.freeSpace
        }

        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        val (ramTotal, ramAvailable, ramLow) = if (activityManager != null) {
            activityManager.getMemoryInfo(memInfo)
            Triple(memInfo.totalMem, memInfo.availMem, memInfo.lowMemory)
        } else {
            Triple(0L, 0L, false)
        }

        DeviceSnapshot(
            usageAccess = usageAccess,
            installedAppCount = apps.size,
            leastUsed = if (usageAccess) {
                apps.sortedWith(compareBy<AppInsight> { it.lastUsed }.thenBy { it.name })
            } else {
                emptyList()
            },
            largestApps = apps.filter { it.bytes != null }.sortedByDescending { it.bytes },
            mostUsedToday = if (usageAccess) {
                apps.filter { it.foregroundMillisToday > 0L }.sortedByDescending { it.foregroundMillisToday }
            } else {
                emptyList()
            },
            mostUsed7d = if (usageAccess) {
                apps.filter { it.foregroundMillis7d > 0L }.sortedByDescending { it.foregroundMillis7d }
            } else {
                emptyList()
            },
            mostUsed30d = if (usageAccess) {
                apps.filter { it.foregroundMillis30d > 0L }.sortedByDescending { it.foregroundMillis30d }
            } else {
                emptyList()
            },
            batteryLevel = if (level >= 0 && scale > 0) level * 100 / scale else null,
            batteryHealth = healthLabel,
            batteryHealthLevel = healthLevel,
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
            plugged = plugged,
            batteryTempTenthsC = tempTenths,
            batteryVoltageMv = voltageMv,
            storageTotal = storageTotal,
            storageFree = storageFree,
            ramTotal = ramTotal,
            ramAvailable = ramAvailable,
            ramLowMemory = ramLow,
        )
    }

    fun hasPersistedReadAccess(context: Context, tree: Uri): Boolean =
        context.contentResolver.persistedUriPermissions.any { it.uri == tree && it.isReadPermission }

    fun resolveTreeName(context: Context, tree: Uri): String {
        val treeId = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull()
        val queried = if (treeId != null) {
            runCatching {
                val docUri = DocumentsContract.buildDocumentUriUsingTree(tree, treeId)
                context.contentResolver.query(
                    docUri,
                    arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                    null,
                    null,
                    null,
                )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            }.getOrNull()
        } else {
            null
        }
        return queried?.takeIf { it.isNotBlank() } ?: DeviceMetrics.treeDisplayName(treeId)
    }

    suspend fun largestFiles(
        context: Context,
        tree: Uri,
        maxResults: Int = 50,
    ): FolderScanResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val root = DocumentsContract.getTreeDocumentId(tree)
        val folderName = resolveTreeName(context, tree)
        val pending = ArrayDeque<Pair<String, String>>()
        val visitedDirs = HashSet<String>()
        pending.add(root to "")
        visitedDirs.add(root)
        val found = mutableListOf<FileInsight>()
        var visited = 0
        var totalFiles = 0
        var totalBytes = 0L

        while (pending.isNotEmpty() && visited < MAX_SCAN_ENTRIES) {
            currentCoroutineContext().ensureActive()
            val (parent, path) = pending.removeFirst()
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent)
            runCatching {
                resolver.query(
                    children,
                    arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE,
                        DocumentsContract.Document.COLUMN_SIZE,
                    ),
                    null,
                    null,
                    null,
                )?.use { cursor ->
                    while (cursor.moveToNext() && visited < MAX_SCAN_ENTRIES) {
                        currentCoroutineContext().ensureActive()
                        visited++
                        val id = cursor.getString(0) ?: continue
                        val name = cursor.getString(1) ?: id
                        val type = cursor.getString(2)
                        val childPath = if (path.isEmpty()) name else "$path/$name"
                        if (type == DocumentsContract.Document.MIME_TYPE_DIR) {
                            if (visitedDirs.add(id)) pending.add(id to childPath)
                        } else if (!cursor.isNull(3)) {
                            val bytes = cursor.getLong(3).coerceAtLeast(0L)
                            totalFiles++
                            totalBytes += bytes
                            found.add(
                                FileInsight(
                                    name = name,
                                    bytes = bytes,
                                    path = childPath,
                                    uri = DocumentsContract.buildDocumentUriUsingTree(tree, id),
                                    mimeType = type,
                                    category = DeviceMetrics.classifyFile(name, type),
                                ),
                            )
                        }
                    }
                }
            }
        }
        FolderScanResult(
            folderName = folderName,
            files = found.sortedByDescending { it.bytes }.take(maxResults),
            totalFilesScanned = totalFiles,
            totalBytesScanned = totalBytes,
            truncated = visited >= MAX_SCAN_ENTRIES && pending.isNotEmpty(),
        )
    }
}
