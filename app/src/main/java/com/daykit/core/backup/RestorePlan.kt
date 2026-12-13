package com.daykit.core.backup

import com.daykit.core.backup.BackupToolKeys as Keys
import com.daykit.core.data.DayKitDatabase
import com.daykit.feature.applock.data.LockedPackageCache
import com.daykit.feature.focus.data.FocusBlockStore
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

internal data class RestoreCount(val tool: String, val total: Int, val added: Int, val images: Int)

private class Rows(val name: String, val table: String, vararg val columns: String)
private val sections = mapOf(
    Keys.KEY_STORE to listOf(Rows("records", "key_store_entries", "entryId")),
    Keys.NOTES to listOf(Rows("records", "secure_notes", "noteId"), Rows("images", "secure_note_images", "imageId")),
    Keys.VAULT to listOf(Rows("files", "vault_files", "fileId")),
    Keys.HABITS to listOf(Rows("habits", "habits", "habitId"), Rows("logs", "habit_logs", "logId")),
    Keys.REMINDERS to listOf(Rows("reminders", "reminders", "reminderId"),
        Rows("occurrences", "reminder_occurrences", "reminderId", "occurrenceMillis")),
    Keys.EXPENSES to listOf(Rows("entries", "expense_entries", "entryId"), Rows("bills", "monthly_bills", "billId"),
        Rows("billAmounts", "monthly_bill_amounts", "changeId"), Rows("months", "expense_months", "monthKey")),
    Keys.DAYFLOW to listOf(Rows("days", "dayflow_days", "date"), Rows("sessions", "dayflow_sessions", "id"),
        Rows("planItems", "dayflow_plan_items", "id"), Rows("activities", "dayflow_activities", "id"),
        Rows("activityLogs", "dayflow_activity_logs", "id")),
    Keys.FOCUS to listOf(Rows("groups", "focus_groups", "groupId"), Rows("schedules", "focus_schedules", "scheduleId"),
        Rows("appLimits", "focus_app_limits", "packageName"), Rows("blocks", "", "packageName")),
    Keys.APP_LOCK to listOf(Rows("apps", "", "packageName")),
)

internal val optionalSettings = setOf(Keys.APP_PREFERENCES, Keys.EVENT_LIGHT)
private typealias Identity = List<String>
private fun Rows.index(payload: JSONObject): Map<Identity, JSONObject> {
    if (!payload.has(name)) return emptyMap()
    val array = payload.getJSONArray(name)
    return buildMap {
        for (i in 0 until array.length()) {
            val row = array.getJSONObject(i)
            val id = columns.map { require(!row.isNull(it)); row.getString(it).also { s -> require(s.isNotBlank()) } }
            require(put(id, row) == null)
        }
    }
}

private fun valueForComparison(value: Any) =
    if (value is Number) JSONObject.numberToString(value) else value.toString()

internal fun checkTrial(tool: String, input: JSONObject, output: JSONObject) {
    require(sections.getValue(tool).any { input.has(it.name) })
    val now = System.currentTimeMillis()
    for (rows in sections.getValue(tool)) {
        val expected = rows.index(input)
        val actual = rows.index(output)
        if (rows.name == "blocks") {
            require(expected.filterValues { it.getLong("lockUntilMillis") > now }.keys.all(actual::containsKey))
            continue
        }
        require(expected.keys == actual.keys) { "Incomplete trial restore" }
        for ((id, row) in expected) {
            val restored = actual.getValue(id)
            for (field in row.keys()) {
                // The repository closes expired or device-specific timer sessions.
                if (rows.name == "sessions" && field in setOf("state", "finishedAtMillis", "remainingMillis")) continue
                if (field == "usedCodes") {
                    fun codes(obj: JSONObject) = obj.getJSONArray("usedCodes").let { a -> (0 until a.length()).map(a::getString).toSet() }
                    require(codes(row) == codes(restored))
                } else if (row.isNull(field)) {
                    require(restored.isNull(field))
                } else {
                    require(valueForComparison(row.get(field)) == valueForComparison(restored.get(field))) {
                        "Trial content mismatch"
                    }
                }
            }
        }
    }
}

// Only hard-coded schema identifiers reach SQL. Include tombstones as well as live records.
private fun DayKitDatabase.ids(rows: Rows): Set<Identity> = buildSet {
    openHelper.readableDatabase.query("SELECT " + rows.columns.joinToString() + " FROM " + rows.table).use { cursor ->
        while (cursor.moveToNext()) add(rows.columns.indices.map { cursor.getString(it).orEmpty() })
    }
}

internal class RestorePlan(val payloads: Map<String, JSONObject>, val counts: List<RestoreCount>) {
    fun fingerprint(): ByteArray = MessageDigest.getInstance("SHA-256").digest(JSONObject(payloads).toString().toByteArray())
}

internal suspend fun DayKitDatabase.planRestore(tools: JSONObject, workspace: RestoreWorkspace): RestorePlan {
    val result = linkedMapOf<String, JSONObject>()
    val counts = mutableListOf<RestoreCount>()
    for (tool in tools.keys()) {
        val input = tools.getJSONObject(tool).getJSONObject("payload")
        if (tool in optionalSettings) {
            result[tool] = input
            counts += RestoreCount(tool, 0, 0, 0)
            continue
        }
        val output = JSONObject()
        var total = 0
        var added = 0
        val newNotes = mutableSetOf<String>()
        for (rows in sections.getValue(tool)) {
            if (!input.has(rows.name)) continue
            val incoming = rows.index(input)
            val local = when (rows.name) {
                "blocks" -> FocusBlockStore(workspace).getActiveBlocks().map { listOf(it.packageName) }.toSet()
                "apps" -> LockedPackageCache(workspace).getPackages().orEmpty().map { listOf(it) }.toSet()
                else -> ids(rows)
            }
            val alternate = when (rows.name) {
                "entries" -> Rows("", rows.table, "monthKey", "sourceBillId")
                "billAmounts" -> Rows("", rows.table, "billId", "effectiveMonthKey")
                else -> null
            }
            val occupied = alternate?.let { ids(it) }.orEmpty()
            val timerActive = rows.name == "sessions" && dayflowDao().getActiveSession() != null
            val missing = JSONArray()
            total += incoming.size
            for ((id, row) in incoming) {
                if (id in local) continue
                if (alternate != null && alternate.columns.none(row::isNull) &&
                    alternate.columns.map(row::getString) in occupied) continue
                if (timerActive && row.optString("state") in setOf("running", "paused")) continue
                if (rows.name == "blocks" && row.getLong("lockUntilMillis") <= System.currentTimeMillis()) continue
                if (tool == Keys.NOTES && rows.name == "records") newNotes += id.single()
                if (rows.name == "images" && row.getString("noteId") !in newNotes) continue
                missing.put(row)
                added++
            }
            output.put(rows.name, missing)
        }
        if (added > 0) result[tool] = output
        counts += RestoreCount(tool, total, added, input.optJSONArray("images")?.length() ?: 0)
    }
    return RestorePlan(result, counts)
}
