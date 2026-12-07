package com.daykit.feature.applock.domain

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class InstalledAppProvider(
    private val context: Context,
) {
    @Volatile
    private var cachedApps: List<InstalledApp>? = null
    @Volatile
    private var cachedAtElapsedMs: Long = 0L

    fun invalidate() {
        cachedApps = null
        cachedAtElapsedMs = 0L
    }

    suspend fun loadLaunchableApps(forceRefresh: Boolean = false): List<InstalledApp> = withContext(Dispatchers.IO) {
        val now = runCatching { SystemClock.elapsedRealtime() }.getOrDefault(0L)
        if (!forceRefresh) {
            val current = cachedApps
            if (current != null && now - cachedAtElapsedMs < CACHE_TTL_MS) {
                return@withContext current
            }
        }

        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            .asSequence()
            .map { resolveInfo ->
                val label = resolveInfo.loadLabel(context.packageManager)?.toString().orEmpty()
                InstalledApp(
                    packageName = resolveInfo.activityInfo.packageName,
                    label = label.ifBlank { resolveInfo.activityInfo.packageName },
                    icon = runCatching { resolveInfo.loadIcon(context.packageManager) }.getOrNull(),
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
            .toList()
            .also {
                cachedApps = it
                cachedAtElapsedMs = now
            }
    }

    private companion object {
        const val CACHE_TTL_MS = 60_000L
    }
}
