package com.daykit.feature.focus.data

import java.time.LocalDateTime
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Owns focus schedules. Room holds the definitions; every write re-projects the
 * next occurrence of each enabled schedule into [FocusScheduleCache] so
 * enforcement keeps working while the encrypted DB is locked.
 *
 * Arming the actual alarms is the caller's job (`FocusScheduleScheduler`) — this
 * class stays free of Android alarm APIs so the projection logic remains
 * testable and the repository has no service dependency.
 */
class FocusScheduleRepository(
    private val dao: FocusScheduleDao,
    private val groupDao: FocusGroupDao,
    private val cache: FocusScheduleCache,
) {
    fun observeSchedules(): Flow<List<FocusSchedule>> =
        dao.observeSchedules().map { rows -> rows.map { it.toSchedule() } }

    suspend fun getEnabledSchedules(): List<FocusSchedule> =
        dao.getEnabledSchedules().map { it.toSchedule() }

    suspend fun getSchedule(scheduleId: String): FocusSchedule? =
        dao.getSchedule(scheduleId)?.toSchedule()

    suspend fun saveSchedule(
        scheduleId: String? = null,
        groupId: String,
        label: String,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        daysMask: Int,
        strict: Boolean,
        enabled: Boolean = true,
    ): String {
        val now = System.currentTimeMillis()
        val id = scheduleId ?: UUID.randomUUID().toString()
        val existing = scheduleId?.let { dao.getSchedule(it) }
        dao.upsertSchedule(
            FocusScheduleEntity(
                id = existing?.id ?: 0,
                scheduleId = id,
                groupId = groupId,
                label = label.trim(),
                startHour = startHour.coerceIn(0, 23),
                startMinute = startMinute.coerceIn(0, 59),
                endHour = endHour.coerceIn(0, 23),
                endMinute = endMinute.coerceIn(0, 59),
                daysMask = daysMask and FocusRecurrence.EVERY_DAY_MASK,
                strict = strict,
                enabled = enabled,
                createdAtMillis = existing?.createdAtMillis ?: now,
                updatedAtMillis = now,
            ),
        )
        return id
    }

    fun hasLiveStrictWindow(scheduleId: String, nowMillis: Long = System.currentTimeMillis()): Boolean =
        cache.getArmed().any {
            it.scheduleId == scheduleId && it.strict && nowMillis in it.startMillis until it.endMillis
        }

    fun hasLiveStrictWindowForGroup(groupId: String, nowMillis: Long = System.currentTimeMillis()): Boolean =
        cache.getArmed().any {
            it.groupId == groupId && it.strict && nowMillis in it.startMillis until it.endMillis
        }

    suspend fun setEnabled(scheduleId: String, enabled: Boolean) {
        if (!enabled && hasLiveStrictWindow(scheduleId)) return
        dao.setEnabled(scheduleId, enabled, System.currentTimeMillis())
    }

    suspend fun deleteSchedule(scheduleId: String) {
        if (hasLiveStrictWindow(scheduleId)) return
        dao.deleteSchedule(scheduleId)
    }

    suspend fun deleteSchedulesForGroup(groupId: String) {
        if (hasLiveStrictWindowForGroup(groupId)) return
        dao.deleteSchedulesForGroup(groupId)
    }

    /**
     * Recomputes the prefs projection from the current Room state and returns
     * the armed occurrences, newest arming first.
     *
     * A currently-running window is preserved while its routine remains enabled
     * (or always if strict — strict routines cannot be cancelled mid-session).
     * Disabled or deleted flexible routines are dropped immediately.
     */
    suspend fun reproject(now: LocalDateTime = LocalDateTime.now()): List<ArmedSchedule> {
        val nowMillis = FocusRecurrence.toEpochMillis(now)
        val enabledSchedules = dao.getEnabledSchedules()
        val enabledIds = enabledSchedules.map { it.scheduleId }.toSet()

        val live = cache.getArmed().filter { armed ->
            nowMillis in armed.startMillis until armed.endMillis &&
                (armed.strict || armed.scheduleId in enabledIds)
        }
        val liveIds = live.map { it.scheduleId }.toSet()

        val groups = groupDao.getGroups().associateBy { it.groupId }
        val upcoming = enabledSchedules.mapNotNull { entity ->
            if (entity.scheduleId in liveIds) return@mapNotNull null
            val group = groups[entity.groupId] ?: return@mapNotNull null
            val packages = group.toGroup().packageNames
            if (packages.isEmpty()) return@mapNotNull null

            val activePair = FocusRecurrence.activeWindow(
                now = now,
                daysMask = entity.daysMask,
                startHour = entity.startHour,
                startMinute = entity.startMinute,
                endHour = entity.endHour,
                endMinute = entity.endMinute,
            )?.takeIf { (activeStart, _) ->
                !cache.isEndedEarly(entity.scheduleId, FocusRecurrence.toEpochMillis(activeStart))
            }

            val (start, end) = activePair ?: run {
                val nextStart = FocusRecurrence.nextStart(
                    now = now,
                    daysMask = entity.daysMask,
                    startHour = entity.startHour,
                    startMinute = entity.startMinute,
                ) ?: return@mapNotNull null
                nextStart to FocusRecurrence.endFor(nextStart, entity.endHour, entity.endMinute)
            }

            val startMillis = FocusRecurrence.toEpochMillis(start)
            val endMillis = FocusRecurrence.toEpochMillis(end)
            // Guard against DST spring-forward collapsing a short window to zero/negative length.
            if (endMillis <= startMillis) return@mapNotNull null

            ArmedSchedule(
                scheduleId = entity.scheduleId,
                groupId = entity.groupId,
                label = entity.label.ifBlank { group.name },
                packageNames = packages,
                startMillis = startMillis,
                endMillis = endMillis,
                strict = entity.strict,
            )
        }

        val armed = live + upcoming
        cache.putArmed(armed)
        return armed
    }

    /** Packages blocked right now by a scheduled session → the session blocking them. */
    fun activeWindows(nowMillis: Long = System.currentTimeMillis()): Map<String, ArmedSchedule> =
        cache.activeWindows(nowMillis)

    fun armedSchedules(): List<ArmedSchedule> = cache.getArmed()

    /**
     * Ends a live Normal session early. Strict sessions are rejected — that is
     * the whole point of the mode, and this is the guard that enforces it at the
     * data layer rather than trusting the UI to hide the button.
     */
    fun endSessionEarly(scheduleId: String, startMillis: Long): Boolean {
        val target = cache.getArmed().firstOrNull {
            it.scheduleId == scheduleId && it.startMillis == startMillis
        } ?: return false
        if (target.strict) return false
        cache.markEndedEarly(scheduleId, startMillis)
        return true
    }
}
