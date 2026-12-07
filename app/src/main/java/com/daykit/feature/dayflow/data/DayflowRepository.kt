package com.daykit.feature.dayflow.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.util.UUID

class DayflowRepository(private val dao: DayflowDao) {
    private val mutex = Mutex()

    // ── Days (Mood + Journal) ──

    fun observeDay(date: LocalDate): Flow<DayflowDayEntity?> = dao.observeDay(date.toString())
    fun observeAllDays(): Flow<List<DayflowDayEntity>> = dao.observeAllDays()
    fun observeMoodHistory(): Flow<List<DayflowDayEntity>> = dao.observeMoodHistory()
    fun observeJournalHistory(): Flow<List<DayflowDayEntity>> = dao.observeJournalHistory()

    suspend fun saveJournal(date: LocalDate, title: String, text: String) = mutex.withLock {
        val key = date.toString()
        dao.upsertDay(
            (dao.getDay(key) ?: DayflowDayEntity(key)).copy(
                journalTitle = title.trim(),
                journal = text.trim(),
                updatedAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun saveMood(date: LocalDate, emoji: String) = mutex.withLock {
        val key = date.toString()
        dao.upsertDay(
            (dao.getDay(key) ?: DayflowDayEntity(key)).copy(
                mood = emoji,
                updatedAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    // ── Daily Plan (Today / Tomorrow / any LocalDate) ──

    fun observePlanItemsForDate(date: LocalDate): Flow<List<DayflowPlanItemEntity>> =
        dao.observePlanItemsForDate(date.toString())

    fun observeAllPlanItems(): Flow<List<DayflowPlanItemEntity>> = dao.observeAllPlanItems()

    suspend fun addPlanItem(
        date: LocalDate,
        title: String,
        note: String = "",
        priority: Int = 0,
    ): DayflowPlanItemEntity = mutex.withLock {
        val trimmed = title.trim()
        require(trimmed.isNotEmpty()) { "Task title can't be empty" }
        val existing = dao.getPlanItemsForDate(date.toString())
        val nextOrder = (existing.maxOfOrNull { it.sortOrder } ?: -1) + 1
        val item = DayflowPlanItemEntity(
            id = UUID.randomUUID().toString(),
            date = date.toString(),
            title = trimmed,
            note = note.trim(),
            priority = priority.coerceIn(0, 1),
            completed = false,
            sortOrder = nextOrder,
            createdAtMillis = System.currentTimeMillis(),
            completedAtMillis = null,
        )
        dao.upsertPlanItem(item)
        item
    }

    suspend fun updatePlanItem(item: DayflowPlanItemEntity) = mutex.withLock {
        val trimmed = item.title.trim()
        require(trimmed.isNotEmpty()) { "Task title can't be empty" }
        dao.upsertPlanItem(
            item.copy(
                title = trimmed,
                note = item.note.trim(),
                priority = item.priority.coerceIn(0, 1),
            ),
        )
    }

    suspend fun togglePlanItem(id: String, completed: Boolean) = mutex.withLock {
        val existing = dao.getPlanItem(id) ?: return@withLock
        dao.upsertPlanItem(
            existing.copy(
                completed = completed,
                completedAtMillis = if (completed) System.currentTimeMillis() else null,
            ),
        )
    }

    suspend fun movePlanItemToDate(id: String, targetDate: LocalDate) = mutex.withLock {
        val existing = dao.getPlanItem(id) ?: return@withLock
        val targetItems = dao.getPlanItemsForDate(targetDate.toString())
        val nextOrder = (targetItems.maxOfOrNull { it.sortOrder } ?: -1) + 1
        dao.upsertPlanItem(
            existing.copy(
                date = targetDate.toString(),
                sortOrder = nextOrder,
            ),
        )
    }

    /** Moves all incomplete tasks from [fromDate] to [toDate] and returns how many moved. */
    suspend fun carryOverUnfinished(fromDate: LocalDate, toDate: LocalDate): Int = mutex.withLock {
        val pending = dao.getPlanItemsForDate(fromDate.toString()).filter { !it.completed }
        if (pending.isEmpty()) return@withLock 0
        val existingTarget = dao.getPlanItemsForDate(toDate.toString())
        var nextOrder = (existingTarget.maxOfOrNull { it.sortOrder } ?: -1) + 1
        pending.forEach { item ->
            dao.upsertPlanItem(
                item.copy(
                    date = toDate.toString(),
                    sortOrder = nextOrder++,
                ),
            )
        }
        pending.size
    }

    suspend fun deletePlanItem(id: String) = mutex.withLock {
        dao.deletePlanItem(id)
    }

    // ── Activity Trackers & Logs ──

    fun observeActivities(): Flow<List<ActivityDefinition>> =
        dao.observeActivities().map { stored -> ActivityCatalog.mergeWithStored(stored) }

    fun observeAllActivitiesCatalog(): Flow<List<ActivityDefinition>> =
        dao.observeActivities().map { stored -> ActivityCatalog.mergeAllWithStored(stored) }

    fun observeAllActivityLogs(): Flow<List<DayflowActivityLogEntity>> =
        dao.observeAllActivityLogs()

    fun observeActivityLogsForDate(date: LocalDate): Flow<List<DayflowActivityLogEntity>> =
        dao.observeActivityLogsForDate(date.toString())

    fun observeLogsForActivity(activityId: String): Flow<List<DayflowActivityLogEntity>> =
        dao.observeLogsForActivity(activityId)

    suspend fun saveCustomActivity(
        id: String? = null,
        name: String,
        category: ActivityCategory,
        inputType: ActivityInputType,
        iconKey: String,
        colorKey: String,
        unit: String = "",
        stepAmount: Double = 1.0,
        dailyGoal: Double? = null,
        pinned: Boolean = false,
    ): DayflowActivityEntity = mutex.withLock {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Activity name can't be empty" }
        val existing = id?.let { target -> dao.getActivities().firstOrNull { it.id == target } }
        val entity = DayflowActivityEntity(
            id = id ?: "custom_${UUID.randomUUID()}",
            name = trimmed,
            category = category.storageKey,
            inputType = inputType.storageKey,
            iconKey = iconKey,
            colorKey = colorKey,
            unit = unit.trim(),
            stepAmount = stepAmount.takeIf { it > 0.0 } ?: 1.0,
            dailyGoal = dailyGoal?.takeIf { it > 0.0 },
            pinned = pinned,
            archived = false,
            createdAtMillis = existing?.createdAtMillis ?: System.currentTimeMillis(),
        )
        dao.upsertActivity(entity)
        entity
    }

    suspend fun setActivityPinned(activity: ActivityDefinition, pinned: Boolean) = mutex.withLock {
        val existing = dao.getActivities().firstOrNull { it.id == activity.id }
        val entity = (existing ?: activity.toEntity()).copy(pinned = pinned, archived = false)
        dao.upsertActivity(entity)
    }

    suspend fun setActivityEnabled(activity: ActivityDefinition, enabled: Boolean) = mutex.withLock {
        val existing = dao.getActivities().firstOrNull { it.id == activity.id }
        val entity = (existing ?: activity.toEntity()).copy(
            archived = !enabled,
            pinned = if (enabled) (existing?.pinned ?: activity.pinned) else false,
        )
        dao.upsertActivity(entity)
    }

    suspend fun updateActivityGoal(activity: ActivityDefinition, dailyGoal: Double?, unit: String = activity.unit) = mutex.withLock {
        val existing = dao.getActivities().firstOrNull { it.id == activity.id }
        val entity = (existing ?: activity.toEntity()).copy(
            dailyGoal = dailyGoal?.takeIf { it > 0.0 },
            unit = unit.trim(),
            archived = false,
        )
        dao.upsertActivity(entity)
    }

    suspend fun deleteCustomActivity(activityId: String) = mutex.withLock {
        if (ActivityCatalog.builtInById(activityId) != null) {
            val base = ActivityCatalog.builtInById(activityId)!!
            dao.upsertActivity(base.toEntity().copy(archived = true, pinned = false))
        } else {
            dao.deleteLogsForActivity(activityId)
            dao.deleteActivity(activityId)
        }
    }

    suspend fun logActivity(
        activityId: String,
        date: LocalDate,
        value: Double? = null,
        secondaryValue: Double? = null,
        unit: String = "",
        tag: String = "",
        costMinor: Long? = null,
        note: String = "",
        loggedAtMillis: Long = System.currentTimeMillis(),
    ): DayflowActivityLogEntity = mutex.withLock {
        val entry = DayflowActivityLogEntity(
            id = UUID.randomUUID().toString(),
            activityId = activityId,
            date = date.toString(),
            loggedAtMillis = loggedAtMillis,
            value = value,
            secondaryValue = secondaryValue,
            unit = unit.trim(),
            tag = tag.trim(),
            costMinor = costMinor?.takeIf { it >= 0L },
            note = note.trim(),
        )
        dao.upsertActivityLog(entry)
        entry
    }

    /** Logs [spanDays] consecutive days starting on [startDate] (e.g. a past 4-day period). */
    suspend fun logActivityRange(
        activityId: String,
        startDate: LocalDate,
        spanDays: Int,
        value: Double? = null,
        secondaryValue: Double? = null,
        unit: String = "",
        tag: String = "",
        costMinor: Long? = null,
        note: String = "",
        loggedAtMillis: Long = System.currentTimeMillis(),
    ): List<DayflowActivityLogEntity> = mutex.withLock {
        val count = spanDays.coerceIn(1, 14)
        (0 until count).map { offset ->
            val entry = DayflowActivityLogEntity(
                id = UUID.randomUUID().toString(),
                activityId = activityId,
                date = startDate.plusDays(offset.toLong()).toString(),
                loggedAtMillis = loggedAtMillis + offset,
                value = value,
                secondaryValue = secondaryValue,
                unit = unit.trim(),
                tag = tag.trim(),
                costMinor = if (offset == 0) costMinor?.takeIf { it >= 0L } else null,
                note = note.trim(),
            )
            dao.upsertActivityLog(entry)
            entry
        }
    }

    suspend fun updateActivityLog(log: DayflowActivityLogEntity) = mutex.withLock {
        dao.upsertActivityLog(
            log.copy(
                unit = log.unit.trim(),
                tag = log.tag.trim(),
                note = log.note.trim(),
            ),
        )
    }

    suspend fun deleteActivityLog(id: String) = mutex.withLock {
        dao.deleteActivityLog(id)
    }

    // ── Pomodoro Sessions (surfaced in Focus Timer tab & home widget) ──

    fun observeSessions(): Flow<List<PomodoroSessionEntity>> = dao.observeSessions()

    suspend fun currentSession(): PomodoroSessionEntity? = mutex.withLock {
        normalize(dao.getActiveSession())
    }

    suspend fun start(
        kind: String,
        durationMillis: Long? = null,
        minimalMode: Boolean = false,
        label: String = "",
    ): PomodoroSessionEntity = mutex.withLock {
        val active = normalize(dao.getActiveSession())
        require(active == null) { "Finish the current focus session first" }
        val now = System.currentTimeMillis()
        val planned = (durationMillis ?: if (kind == "break") DEFAULT_BREAK_DURATION_MILLIS else DEFAULT_WORK_DURATION_MILLIS)
            .coerceAtLeast(0L)
        val session = if (planned == 0L) {
            PomodoroSessionEntity(
                id = UUID.randomUUID().toString(),
                kind = kind,
                startedAtMillis = now,
                endAtMillis = now,
                remainingMillis = 0L,
                state = "running",
                finishedAtMillis = null,
                durationMillis = 0L,
                minimalMode = minimalMode,
                label = label.trim(),
            )
        } else {
            PomodoroSessionEntity(
                id = UUID.randomUUID().toString(),
                kind = kind,
                startedAtMillis = now,
                endAtMillis = now + planned,
                remainingMillis = planned,
                state = "running",
                finishedAtMillis = null,
                durationMillis = planned,
                minimalMode = minimalMode,
                label = label.trim(),
            )
        }
        dao.upsertSession(session)
        session
    }

    suspend fun pause(): PomodoroSessionEntity? = mutex.withLock {
        val current = normalize(dao.getActiveSession()) ?: return@withLock null
        if (current.state != "running") return@withLock current
        val now = System.currentTimeMillis()
        val updated = if (current.durationMillis <= 0L) {
            val anchor = if (current.endAtMillis > 0L) current.endAtMillis else current.startedAtMillis
            current.copy(
                state = "paused",
                remainingMillis = (now - anchor).coerceAtLeast(0L),
            )
        } else {
            current.copy(
                state = "paused",
                remainingMillis = (current.endAtMillis - now).coerceAtLeast(0L),
            )
        }
        dao.upsertSession(updated)
        updated
    }

    suspend fun resume(): PomodoroSessionEntity? = mutex.withLock {
        val current = normalize(dao.getActiveSession()) ?: return@withLock null
        if (current.state != "paused") return@withLock current
        val now = System.currentTimeMillis()
        val updated = if (current.durationMillis <= 0L) {
            current.copy(
                state = "running",
                endAtMillis = now - current.remainingMillis.coerceAtLeast(0L),
            )
        } else {
            current.copy(
                state = "running",
                endAtMillis = now + current.remainingMillis.coerceAtLeast(0L),
            )
        }
        dao.upsertSession(updated)
        updated
    }

    suspend fun stop(markOpenEndedCompleted: Boolean = false): PomodoroSessionEntity? = mutex.withLock {
        val current = normalize(dao.getActiveSession()) ?: return@withLock null
        val now = System.currentTimeMillis()
        val updated = if (current.durationMillis <= 0L) {
            val elapsed = sessionElapsedMillis(current, now)
            val finalState = if (markOpenEndedCompleted || elapsed >= 60_000L) "completed" else "stopped"
            current.copy(state = finalState, remainingMillis = elapsed, finishedAtMillis = now)
        } else {
            val remaining = if (current.state == "running") {
                (current.endAtMillis - now).coerceAtLeast(0L)
            } else {
                current.remainingMillis
            }
            current.copy(state = "stopped", remainingMillis = remaining, finishedAtMillis = now)
        }
        dao.upsertSession(updated)
        updated
    }

    /** Marks a specific running session completed (e.g., when a timed Minimal Mode expires in the background). */
    suspend fun completeSessionById(
        sessionId: String,
        finishedAtMillis: Long = System.currentTimeMillis(),
    ): PomodoroSessionEntity? = mutex.withLock {
        val current = dao.getActiveSession() ?: return@withLock null
        if (current.id != sessionId) return@withLock null
        val updated = if (current.durationMillis <= 0L) {
            current.copy(
                state = "completed",
                remainingMillis = sessionElapsedMillis(current, finishedAtMillis),
                finishedAtMillis = finishedAtMillis,
            )
        } else {
            current.copy(
                state = "completed",
                remainingMillis = 0L,
                finishedAtMillis = finishedAtMillis,
            )
        }
        dao.upsertSession(updated)
        updated
    }

    private suspend fun normalize(session: PomodoroSessionEntity?): PomodoroSessionEntity? {
        if (session == null) return null
        if (session.durationMillis > 0L && session.state == "running" && System.currentTimeMillis() >= session.endAtMillis) {
            dao.upsertSession(
                session.copy(
                    state = "completed",
                    remainingMillis = 0,
                    finishedAtMillis = session.endAtMillis,
                ),
            )
            return null
        }
        return session
    }

    // ── Backup export / import ──

    suspend fun exportDays() = dao.getDays()
    suspend fun exportSessions() = dao.getSessions()
    suspend fun exportPlanItems() = dao.getAllPlanItems()
    suspend fun exportActivities() = dao.getActivities()
    suspend fun exportActivityLogs() = dao.getAllActivityLogs()

    suspend fun importDay(day: DayflowDayEntity) = dao.upsertDay(day)
    suspend fun importSession(session: PomodoroSessionEntity) = mutex.withLock {
        val now = System.currentTimeMillis()
        val isActive = session.state == "running" || session.state == "paused"
        val normalized = when {
            !isActive -> session
            session.state == "running" && session.durationMillis > 0L && now >= session.endAtMillis -> {
                session.copy(
                    state = "completed",
                    remainingMillis = 0L,
                    finishedAtMillis = session.endAtMillis,
                )
            }
            // Minimal Focus sessions depend on live FocusModeStore/AppMonitorService state; never leave them stranded on restore.
            session.minimalMode -> {
                session.copy(
                    state = "stopped",
                    finishedAtMillis = now,
                )
            }
            else -> {
                val existingActive = normalize(dao.getActiveSession())
                if (existingActive != null && existingActive.id != session.id) {
                    if (existingActive.startedAtMillis >= session.startedAtMillis) {
                        session.copy(state = "stopped", finishedAtMillis = now)
                    } else {
                        dao.upsertSession(existingActive.copy(state = "stopped", finishedAtMillis = now))
                        session
                    }
                } else {
                    session
                }
            }
        }
        dao.upsertSession(normalized)
    }
    suspend fun importPlanItem(item: DayflowPlanItemEntity) = dao.upsertPlanItem(item)
    suspend fun importActivity(activity: DayflowActivityEntity) = dao.upsertActivity(activity)
    suspend fun importActivityLog(log: DayflowActivityLogEntity) = dao.upsertActivityLog(log)
}
