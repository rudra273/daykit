package com.daykit.feature.dayflow.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "dayflow_days")
data class DayflowDayEntity(
    @PrimaryKey val date: String,
    val journal: String = "",
    val mood: String = "",
    val updatedAtMillis: Long = 0,
    val journalTitle: String = "",
)

const val DEFAULT_WORK_DURATION_MILLIS = 25 * 60_000L
const val DEFAULT_BREAK_DURATION_MILLIS = 5 * 60_000L

@Entity(tableName = "dayflow_sessions")
data class PomodoroSessionEntity(
    @PrimaryKey val id: String,
    val kind: String,
    val startedAtMillis: Long,
    val endAtMillis: Long,
    val remainingMillis: Long,
    val state: String,
    val finishedAtMillis: Long? = null,
    /** Planned session duration in millis; 0 = open-ended focus session. */
    val durationMillis: Long = DEFAULT_WORK_DURATION_MILLIS,
    /** True when launched with Minimal Focus Mode screen enforcement. */
    val minimalMode: Boolean = false,
    /** Optional user focus label (e.g., "Deep Work", "Study"). */
    val label: String = "",
)

/** A date-scoped daily plan task (Today, Tomorrow, or any LocalDate). */
@Entity(
    tableName = "dayflow_plan_items",
    indices = [Index(value = ["date"])],
)
data class DayflowPlanItemEntity(
    @PrimaryKey val id: String,
    val date: String,
    val title: String,
    val note: String = "",
    val priority: Int = 0,
    val completed: Boolean = false,
    val sortOrder: Int = 0,
    val createdAtMillis: Long = 0L,
    val completedAtMillis: Long? = null,
)

/**
 * Custom activity tracker definition, or a user override (pin/goal/unit/archive)
 * layered on top of a built-in tracker from [ActivityCatalog].
 */
@Entity(tableName = "dayflow_activities")
data class DayflowActivityEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,
    val inputType: String,
    val iconKey: String,
    val colorKey: String,
    val unit: String = "",
    val stepAmount: Double = 1.0,
    val dailyGoal: Double? = null,
    val pinned: Boolean = false,
    val archived: Boolean = false,
    val createdAtMillis: Long = 0L,
)

/** One logged occurrence of an activity (daily wellness metric or periodic life event). */
@Entity(
    tableName = "dayflow_activity_logs",
    indices = [
        Index(value = ["date"]),
        Index(value = ["activityId"]),
        Index(value = ["loggedAtMillis"]),
    ],
)
data class DayflowActivityLogEntity(
    @PrimaryKey val id: String,
    val activityId: String,
    val date: String,
    val loggedAtMillis: Long,
    val value: Double? = null,
    val secondaryValue: Double? = null,
    val unit: String = "",
    val tag: String = "",
    val costMinor: Long? = null,
    val note: String = "",
)
