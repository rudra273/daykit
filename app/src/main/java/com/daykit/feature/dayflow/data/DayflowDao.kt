package com.daykit.feature.dayflow.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface DayflowDao {
    // ── Days (Mood + Journal) ──

    @Query("SELECT * FROM dayflow_days WHERE date = :date LIMIT 1")
    fun observeDay(date: String): Flow<DayflowDayEntity?>

    @Query("SELECT * FROM dayflow_days ORDER BY date DESC")
    fun observeAllDays(): Flow<List<DayflowDayEntity>>

    @Query("SELECT * FROM dayflow_days WHERE mood != '' ORDER BY date DESC")
    fun observeMoodHistory(): Flow<List<DayflowDayEntity>>

    @Query("SELECT * FROM dayflow_days WHERE journal != '' OR journalTitle != '' ORDER BY date DESC")
    fun observeJournalHistory(): Flow<List<DayflowDayEntity>>

    @Query("SELECT * FROM dayflow_days WHERE date = :date LIMIT 1")
    suspend fun getDay(date: String): DayflowDayEntity?

    @Query("SELECT * FROM dayflow_days ORDER BY date DESC")
    suspend fun getDays(): List<DayflowDayEntity>

    @Upsert suspend fun upsertDay(day: DayflowDayEntity)

    // ── Pomodoro Sessions ──

    @Query("SELECT * FROM dayflow_sessions ORDER BY startedAtMillis DESC")
    fun observeSessions(): Flow<List<PomodoroSessionEntity>>

    @Query("SELECT * FROM dayflow_sessions ORDER BY startedAtMillis DESC")
    suspend fun getSessions(): List<PomodoroSessionEntity>

    @Query("SELECT * FROM dayflow_sessions WHERE state IN ('running', 'paused') ORDER BY startedAtMillis DESC LIMIT 1")
    suspend fun getActiveSession(): PomodoroSessionEntity?

    @Upsert suspend fun upsertSession(session: PomodoroSessionEntity)

    // ── Daily Plan Items ──

    @Query("SELECT * FROM dayflow_plan_items WHERE date = :date ORDER BY completed ASC, priority DESC, sortOrder ASC, createdAtMillis ASC")
    fun observePlanItemsForDate(date: String): Flow<List<DayflowPlanItemEntity>>

    @Query("SELECT * FROM dayflow_plan_items ORDER BY date ASC, completed ASC, priority DESC, sortOrder ASC, createdAtMillis ASC")
    fun observeAllPlanItems(): Flow<List<DayflowPlanItemEntity>>

    @Query("SELECT * FROM dayflow_plan_items WHERE date = :date ORDER BY sortOrder ASC, createdAtMillis ASC")
    suspend fun getPlanItemsForDate(date: String): List<DayflowPlanItemEntity>

    @Query("SELECT * FROM dayflow_plan_items WHERE id = :id LIMIT 1")
    suspend fun getPlanItem(id: String): DayflowPlanItemEntity?

    @Query("SELECT * FROM dayflow_plan_items ORDER BY date ASC, sortOrder ASC, createdAtMillis ASC")
    suspend fun getAllPlanItems(): List<DayflowPlanItemEntity>

    @Upsert suspend fun upsertPlanItem(item: DayflowPlanItemEntity)

    @Query("DELETE FROM dayflow_plan_items WHERE id = :id")
    suspend fun deletePlanItem(id: String)

    // ── Activity Trackers ──

    @Query("SELECT * FROM dayflow_activities ORDER BY createdAtMillis ASC")
    fun observeActivities(): Flow<List<DayflowActivityEntity>>

    @Query("SELECT * FROM dayflow_activities ORDER BY createdAtMillis ASC")
    suspend fun getActivities(): List<DayflowActivityEntity>

    @Upsert suspend fun upsertActivity(activity: DayflowActivityEntity)

    @Query("DELETE FROM dayflow_activities WHERE id = :id")
    suspend fun deleteActivity(id: String)

    // ── Activity Logs ──

    @Query("SELECT * FROM dayflow_activity_logs ORDER BY date DESC, loggedAtMillis DESC")
    fun observeAllActivityLogs(): Flow<List<DayflowActivityLogEntity>>

    @Query("SELECT * FROM dayflow_activity_logs WHERE date = :date ORDER BY loggedAtMillis DESC")
    fun observeActivityLogsForDate(date: String): Flow<List<DayflowActivityLogEntity>>

    @Query("SELECT * FROM dayflow_activity_logs WHERE activityId = :activityId ORDER BY date DESC, loggedAtMillis DESC")
    fun observeLogsForActivity(activityId: String): Flow<List<DayflowActivityLogEntity>>

    @Query("SELECT * FROM dayflow_activity_logs ORDER BY date DESC, loggedAtMillis DESC")
    suspend fun getAllActivityLogs(): List<DayflowActivityLogEntity>

    @Upsert suspend fun upsertActivityLog(log: DayflowActivityLogEntity)

    @Query("DELETE FROM dayflow_activity_logs WHERE id = :id")
    suspend fun deleteActivityLog(id: String)

    @Query("DELETE FROM dayflow_activity_logs WHERE activityId = :activityId")
    suspend fun deleteLogsForActivity(activityId: String)
}
