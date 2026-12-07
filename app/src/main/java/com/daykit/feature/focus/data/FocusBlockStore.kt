package com.daykit.feature.focus.data

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

/**
 * Persists "focus blocks": a self-imposed timed lock on an app. While a block is
 * active the app cannot be opened even with the correct PIN — the timer must
 * expire first. Stored in SharedPreferences (not the in-memory session manager)
 * so a block survives process death, screen-off session resets, and reboot.
 *
 * Deliberately separate from App Lock's `LockedPackageCache`: a focus block is
 * independent of whether an app is PIN-locked, so a timer can exist on an app
 * the user has not added to the regular locked set.
 */
class FocusBlockStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private data class StoredBlock(
        val block: FocusBlock,
        val elapsedUntilMillis: Long,
        val bootCount: Int,
    )

    private fun currentBootCount(): Int = runCatching {
        Settings.Global.getInt(appContext.contentResolver, Settings.Global.BOOT_COUNT, -1)
    }.getOrDefault(-1)

    private fun elapsedNow(): Long = runCatching { SystemClock.elapsedRealtime() }.getOrDefault(0L)

    /**
     * Returns the currently-active blocks, dropping any that have already
     * expired. Expired entries are also pruned from storage on read so the file
     * does not accumulate stale records. Uses monotonic elapsedRealtime paired
     * with BOOT_COUNT during the same boot so advancing the device clock cannot
     * bypass an active focus block.
     */
    fun getActiveBlocks(nowMillis: Long = System.currentTimeMillis()): List<FocusBlock> {
        val all = readAllStored()
        val boot = currentBootCount()
        val elapsed = elapsedNow()
        val surviving = mutableListOf<StoredBlock>()
        val result = mutableListOf<FocusBlock>()
        for (entry in all) {
            val sameBootMonotonic = boot >= 0 && entry.bootCount == boot && entry.elapsedUntilMillis > 0L && elapsed > 0L
            if (sameBootMonotonic) {
                val remaining = entry.elapsedUntilMillis - elapsed
                if (remaining > 0L) {
                    surviving.add(entry)
                    result.add(entry.block.copy(lockUntilMillis = nowMillis + remaining))
                }
            } else if (entry.block.lockUntilMillis > nowMillis) {
                surviving.add(entry)
                result.add(entry.block)
            }
        }
        if (surviving.size != all.size) {
            writeAllStored(surviving)
        }
        return result
    }

    fun activePackages(nowMillis: Long = System.currentTimeMillis()): Set<String> {
        return getActiveBlocks(nowMillis).map { it.packageName }.toSet()
    }

    /** Expiry timestamp for one package if it still has an active block, else null. */
    fun lockUntil(packageName: String, nowMillis: Long = System.currentTimeMillis()): Long? {
        return getActiveBlocks(nowMillis).firstOrNull { it.packageName == packageName }?.lockUntilMillis
    }

    /** Starts (or replaces) a focus block for a package, ending at [lockUntilMillis]. */
    fun startBlock(packageName: String, label: String, lockUntilMillis: Long) {
        val now = System.currentTimeMillis()
        val boot = currentBootCount()
        val elapsed = elapsedNow()
        val duration = (lockUntilMillis - now).coerceAtLeast(0L)
        val elapsedUntil = if (boot >= 0 && elapsed > 0L && duration > 0L) elapsed + duration else 0L
        val updated = readAllStored()
            .filterNot { it.block.packageName == packageName }
            .filter {
                val sameBoot = boot >= 0 && it.bootCount == boot && it.elapsedUntilMillis > 0L && elapsed > 0L
                if (sameBoot) it.elapsedUntilMillis > elapsed else it.block.lockUntilMillis > now
            }
            .toMutableList()
        updated.add(
            StoredBlock(
                block = FocusBlock(packageName, label, lockUntilMillis, startedAtMillis = now),
                elapsedUntilMillis = elapsedUntil,
                bootCount = if (elapsedUntil > 0L) boot else -1,
            ),
        )
        writeAllStored(updated)
    }

    /**
     * Merges [blocks] into the store, keeping the later expiry when a package is
     * present in both. Used by backup import; expired entries are dropped rather
     * than resurrected, so restoring an old backup can't re-block an app whose
     * timer already ran out.
     */
    fun mergeBlocks(blocks: List<FocusBlock>, nowMillis: Long = System.currentTimeMillis()) {
        val boot = currentBootCount()
        val elapsed = elapsedNow()
        val incoming = blocks.filter { it.lockUntilMillis > nowMillis }
        if (incoming.isEmpty()) return
        val byPackage = readAllStored()
            .filter {
                val sameBoot = boot >= 0 && it.bootCount == boot && it.elapsedUntilMillis > 0L && elapsed > 0L
                if (sameBoot) it.elapsedUntilMillis > elapsed else it.block.lockUntilMillis > nowMillis
            }
            .associateBy { it.block.packageName }
            .toMutableMap()
        incoming.forEach { block ->
            val existing = byPackage[block.packageName]
            if (existing == null || block.lockUntilMillis > existing.block.lockUntilMillis) {
                val duration = (block.lockUntilMillis - nowMillis).coerceAtLeast(0L)
                val elapsedUntil = if (boot >= 0 && elapsed > 0L && duration > 0L) elapsed + duration else 0L
                byPackage[block.packageName] = StoredBlock(
                    block = block,
                    elapsedUntilMillis = elapsedUntil,
                    bootCount = if (elapsedUntil > 0L) boot else -1,
                )
            }
        }
        writeAllStored(byPackage.values.toList())
    }

    private fun readAllStored(): List<StoredBlock> {
        val raw = prefs.getString(KEY_BLOCKS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            List(array.length()) { index ->
                val item = array.getJSONObject(index)
                StoredBlock(
                    block = FocusBlock(
                        packageName = item.getString(KEY_PACKAGE_NAME),
                        label = item.optString(KEY_LABEL, item.getString(KEY_PACKAGE_NAME)),
                        lockUntilMillis = item.optLong(KEY_LOCK_UNTIL, 0L),
                        startedAtMillis = item.optLong(KEY_STARTED_AT, 0L),
                    ),
                    elapsedUntilMillis = item.optLong(KEY_ELAPSED_UNTIL, 0L),
                    bootCount = item.optInt(KEY_BOOT_COUNT, -1),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun writeAllStored(blocks: List<StoredBlock>) {
        val array = JSONArray()
        blocks
            .distinctBy { it.block.packageName }
            .forEach { entry ->
                array.put(
                    JSONObject()
                        .put(KEY_PACKAGE_NAME, entry.block.packageName)
                        .put(KEY_LABEL, entry.block.label)
                        .put(KEY_LOCK_UNTIL, entry.block.lockUntilMillis)
                        .put(KEY_STARTED_AT, entry.block.startedAtMillis)
                        .put(KEY_ELAPSED_UNTIL, entry.elapsedUntilMillis)
                        .put(KEY_BOOT_COUNT, entry.bootCount),
                )
            }
        prefs.edit(commit = true) {
            putString(KEY_BLOCKS, array.toString())
        }
    }

    /**
     * Drops every focus block. Committed synchronously for the same reason as
     * App Lock's `LockedPackageCache.clear` — the monitor service reads this
     * directly.
     */
    fun clear() {
        prefs.edit(commit = true) { clear() }
    }

    private companion object {
        const val PREFS_NAME = "app_lock_focus_blocks"
        const val KEY_BLOCKS = "blocks"
        const val KEY_PACKAGE_NAME = "packageName"
        const val KEY_LABEL = "label"
        const val KEY_LOCK_UNTIL = "lockUntilMillis"
        const val KEY_STARTED_AT = "startedAtMillis"
        const val KEY_ELAPSED_UNTIL = "elapsedUntilMillis"
        const val KEY_BOOT_COUNT = "bootCount"
    }
}

data class FocusBlock(
    val packageName: String,
    val label: String,
    val lockUntilMillis: Long,
    /** When the block began; 0 for blocks stored before this was recorded. */
    val startedAtMillis: Long = 0L,
) {
    /**
     * Share of the block still to wait, 1 → 0 as the unlock approaches. A block
     * with no recorded start can't be measured, so it reads as a full ring.
     */
    fun remainingFraction(nowMillis: Long): Float {
        val remaining = (lockUntilMillis - nowMillis).coerceAtLeast(0L)
        if (remaining == 0L) return 0f
        val span = lockUntilMillis - startedAtMillis
        if (startedAtMillis <= 0L || span <= 0L) return 1f
        return (remaining.toFloat() / span).coerceIn(0f, 1f)
    }
}
