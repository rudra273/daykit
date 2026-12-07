package com.daykit.feature.dayflow.data

import com.daykit.core.backup.BackupContributor
import com.daykit.core.backup.BackupToolKeys
import org.json.JSONArray
import org.json.JSONObject

class DayflowBackupContributor(
    private val repository: DayflowRepository,
    private val onImported: () -> Unit = {},
) : BackupContributor {
    override val toolKey = BackupToolKeys.DAYFLOW
    override val schemaVersion = 2

    override suspend fun exportJson(): JSONObject = JSONObject()
        .put("days", JSONArray().also { rows ->
            repository.exportDays().forEach { day ->
                rows.put(
                    JSONObject()
                        .put("date", day.date)
                        .put("journal", day.journal)
                        .put("journalTitle", day.journalTitle)
                        .put("mood", day.mood)
                        .put("updatedAtMillis", day.updatedAtMillis),
                )
            }
        })
        .put("sessions", JSONArray().also { rows ->
            repository.exportSessions().forEach { session ->
                rows.put(
                    JSONObject()
                        .put("id", session.id)
                        .put("kind", session.kind)
                        .put("startedAtMillis", session.startedAtMillis)
                        .put("endAtMillis", session.endAtMillis)
                        .put("remainingMillis", session.remainingMillis)
                        .put("state", session.state)
                        .put("finishedAtMillis", session.finishedAtMillis ?: JSONObject.NULL)
                        .put("durationMillis", session.durationMillis)
                        .put("minimalMode", session.minimalMode)
                        .put("label", session.label),
                )
            }
        })
        .put("planItems", JSONArray().also { rows ->
            repository.exportPlanItems().forEach { item ->
                rows.put(
                    JSONObject()
                        .put("id", item.id)
                        .put("date", item.date)
                        .put("title", item.title)
                        .put("note", item.note)
                        .put("priority", item.priority)
                        .put("completed", item.completed)
                        .put("sortOrder", item.sortOrder)
                        .put("createdAtMillis", item.createdAtMillis)
                        .put("completedAtMillis", item.completedAtMillis ?: JSONObject.NULL),
                )
            }
        })
        .put("activities", JSONArray().also { rows ->
            repository.exportActivities().forEach { activity ->
                rows.put(
                    JSONObject()
                        .put("id", activity.id)
                        .put("name", activity.name)
                        .put("category", activity.category)
                        .put("inputType", activity.inputType)
                        .put("iconKey", activity.iconKey)
                        .put("colorKey", activity.colorKey)
                        .put("unit", activity.unit)
                        .put("stepAmount", activity.stepAmount)
                        .put("dailyGoal", activity.dailyGoal ?: JSONObject.NULL)
                        .put("pinned", activity.pinned)
                        .put("archived", activity.archived)
                        .put("createdAtMillis", activity.createdAtMillis),
                )
            }
        })
        .put("activityLogs", JSONArray().also { rows ->
            repository.exportActivityLogs().forEach { log ->
                rows.put(
                    JSONObject()
                        .put("id", log.id)
                        .put("activityId", log.activityId)
                        .put("date", log.date)
                        .put("loggedAtMillis", log.loggedAtMillis)
                        .put("value", log.value ?: JSONObject.NULL)
                        .put("secondaryValue", log.secondaryValue ?: JSONObject.NULL)
                        .put("unit", log.unit)
                        .put("tag", log.tag)
                        .put("costMinor", log.costMinor ?: JSONObject.NULL)
                        .put("note", log.note),
                )
            }
        })

    override suspend fun importJson(payload: JSONObject) {
        val days = payload.optJSONArray("days")
        if (days != null) {
            for (i in 0 until days.length()) {
                val row = days.getJSONObject(i)
                repository.importDay(
                    DayflowDayEntity(
                        date = row.getString("date"),
                        journal = row.optString("journal"),
                        mood = row.optString("mood"),
                        updatedAtMillis = row.optLong("updatedAtMillis"),
                        journalTitle = row.optString("journalTitle"),
                    ),
                )
            }
        }
        val sessions = payload.optJSONArray("sessions")
        if (sessions != null) {
            for (i in 0 until sessions.length()) {
                val row = sessions.getJSONObject(i)
                val kind = row.getString("kind")
                val defaultDuration = if (kind == "break") DEFAULT_BREAK_DURATION_MILLIS else DEFAULT_WORK_DURATION_MILLIS
                repository.importSession(
                    PomodoroSessionEntity(
                        id = row.getString("id"),
                        kind = kind,
                        startedAtMillis = row.getLong("startedAtMillis"),
                        endAtMillis = row.getLong("endAtMillis"),
                        remainingMillis = row.getLong("remainingMillis"),
                        state = row.getString("state"),
                        finishedAtMillis = if (row.isNull("finishedAtMillis")) null else row.getLong("finishedAtMillis"),
                        durationMillis = row.optLong("durationMillis", defaultDuration),
                        minimalMode = row.optBoolean("minimalMode", false),
                        label = row.optString("label", ""),
                    ),
                )
            }
        }
        val planItems = payload.optJSONArray("planItems")
        if (planItems != null) {
            for (i in 0 until planItems.length()) {
                val row = planItems.getJSONObject(i)
                repository.importPlanItem(
                    DayflowPlanItemEntity(
                        id = row.getString("id"),
                        date = row.getString("date"),
                        title = row.getString("title"),
                        note = row.optString("note"),
                        priority = row.optInt("priority", 0),
                        completed = row.optBoolean("completed", false),
                        sortOrder = row.optInt("sortOrder", 0),
                        createdAtMillis = row.optLong("createdAtMillis", 0L),
                        completedAtMillis = if (row.isNull("completedAtMillis")) null else row.getLong("completedAtMillis"),
                    ),
                )
            }
        }
        val activities = payload.optJSONArray("activities")
        if (activities != null) {
            for (i in 0 until activities.length()) {
                val row = activities.getJSONObject(i)
                repository.importActivity(
                    DayflowActivityEntity(
                        id = row.getString("id"),
                        name = row.getString("name"),
                        category = row.getString("category"),
                        inputType = row.getString("inputType"),
                        iconKey = row.getString("iconKey"),
                        colorKey = row.getString("colorKey"),
                        unit = row.optString("unit"),
                        stepAmount = row.optDouble("stepAmount", 1.0).takeIf { it.isFinite() && it > 0.0 } ?: 1.0,
                        dailyGoal = if (row.isNull("dailyGoal")) null else row.optDouble("dailyGoal").takeIf { it.isFinite() && it > 0.0 },
                        pinned = row.optBoolean("pinned", false),
                        archived = row.optBoolean("archived", false),
                        createdAtMillis = row.optLong("createdAtMillis", 0L),
                    ),
                )
            }
        }
        val activityLogs = payload.optJSONArray("activityLogs")
        if (activityLogs != null) {
            for (i in 0 until activityLogs.length()) {
                val row = activityLogs.getJSONObject(i)
                repository.importActivityLog(
                    DayflowActivityLogEntity(
                        id = row.getString("id"),
                        activityId = row.getString("activityId"),
                        date = row.getString("date"),
                        loggedAtMillis = row.getLong("loggedAtMillis"),
                        value = if (row.isNull("value")) null else row.optDouble("value").takeIf { it.isFinite() },
                        secondaryValue = if (row.isNull("secondaryValue")) null else row.optDouble("secondaryValue").takeIf { it.isFinite() },
                        unit = row.optString("unit"),
                        tag = row.optString("tag"),
                        costMinor = if (row.isNull("costMinor")) null else row.getLong("costMinor"),
                        note = row.optString("note"),
                    ),
                )
            }
        }
        onImported()
    }
}
