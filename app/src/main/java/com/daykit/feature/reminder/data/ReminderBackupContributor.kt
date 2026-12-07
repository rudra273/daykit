package com.daykit.feature.reminder.data

import com.daykit.core.backup.BackupContributor
import com.daykit.core.backup.BackupToolKeys
import org.json.JSONArray
import org.json.JSONObject

class ReminderBackupContributor(
    private val repository: ReminderRepository,
    private val onImported: suspend () -> Unit = {},
) : BackupContributor {
    override val toolKey = BackupToolKeys.REMINDERS
    override val schemaVersion = 2

    override suspend fun exportJson(): JSONObject = JSONObject()
        .put("reminders", JSONArray().also { rows ->
            repository.exportForBackup().forEach { r ->
                rows.put(JSONObject().put("reminderId", r.reminderId).put("title", r.title)
                    .put("scheduledAtMillis", r.scheduledAtMillis).put("completed", r.completed)
                    .put("acknowledgedAtMillis", r.acknowledgedAtMillis ?: JSONObject.NULL)
                    .put("createdAtMillis", r.createdAtMillis).put("updatedAtMillis", r.updatedAtMillis)
                    .put("recurrenceRule", r.recurrence?.encode() ?: JSONObject.NULL)
                    .put("pendingOccurrenceMillis", r.pendingOccurrenceMillis ?: JSONObject.NULL)
                    .put("paused", r.paused)
                    .put("snoozedUntilMillis", r.snoozedUntilMillis ?: JSONObject.NULL))
            }
        })
        .put("occurrences", JSONArray().also { rows ->
            repository.exportOccurrencesForBackup().forEach { occ ->
                rows.put(
                    JSONObject()
                        .put("reminderId", occ.reminderId)
                        .put("occurrenceMillis", occ.occurrenceMillis)
                        .put("action", occ.action)
                        .put("actionAtMillis", occ.actionAtMillis),
                )
            }
        })

    override suspend fun importJson(payload: JSONObject) {
        val rows = payload.getJSONArray("reminders")
        val reminders = (0 until rows.length()).map { index ->
            val r = rows.getJSONObject(index)
            Reminder(
                reminderId = r.getString("reminderId"),
                title = r.getString("title"),
                scheduledAtMillis = r.getLong("scheduledAtMillis"),
                completed = r.optBoolean("completed", false),
                acknowledgedAtMillis = r.nullableLong("acknowledgedAtMillis"),
                createdAtMillis = r.getLong("createdAtMillis"),
                updatedAtMillis = r.getLong("updatedAtMillis"),
                recurrence = if (r.isNull("recurrenceRule") || !r.has("recurrenceRule")) {
                    null
                } else {
                    runCatching { ReminderRecurrence.decode(r.getString("recurrenceRule")) }.getOrNull()
                },
                pendingOccurrenceMillis = r.nullableLong("pendingOccurrenceMillis"),
                paused = r.optBoolean("paused", false),
                snoozedUntilMillis = r.nullableLong("snoozedUntilMillis"),
            )
        }
        val occurrences = buildList {
            val occRows = payload.optJSONArray("occurrences") ?: return@buildList
            for (index in 0 until occRows.length()) {
                val occ = occRows.getJSONObject(index)
                val action = occ.optString("action")
                if (action.isBlank()) continue
                add(
                    ReminderOccurrenceEntity(
                        reminderId = occ.getString("reminderId"),
                        occurrenceMillis = occ.getLong("occurrenceMillis"),
                        action = action,
                        actionAtMillis = occ.getLong("actionAtMillis"),
                    ),
                )
            }
        }
        repository.importFromBackup(reminders, occurrences)
        onImported()
    }

    private fun JSONObject.nullableLong(key: String): Long? = if (!has(key) || isNull(key)) null else getLong(key)
}
