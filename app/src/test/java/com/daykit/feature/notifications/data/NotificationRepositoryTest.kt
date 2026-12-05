package com.daykit.feature.notifications.data

import com.daykit.navigation.Routes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class NotificationRepositoryTest {
    private class FakeDao : DayKitNotificationDao {
        private val rows = MutableStateFlow<List<DayKitNotificationEntity>>(emptyList())

        override fun observeActive(): Flow<List<DayKitNotificationEntity>> =
            rows.map { list -> list.filter { it.dismissedAtMillis == null }.sortedByDescending { it.createdAtMillis } }

        override fun observeUnreadCount(): Flow<Int> =
            rows.map { list -> list.count { it.dismissedAtMillis == null && it.readAtMillis == null } }

        override suspend fun findActiveByDedupeKey(dedupeKey: String): DayKitNotificationEntity? =
            rows.value
                .filter { it.dedupeKey == dedupeKey && it.dismissedAtMillis == null }
                .maxByOrNull { it.createdAtMillis }

        override suspend fun upsert(entity: DayKitNotificationEntity) {
            rows.value = rows.value.filterNot { it.id == entity.id } + entity
        }

        override suspend fun markRead(id: String, readAtMillis: Long) {
            rows.value = rows.value.map {
                if (it.id == id && it.readAtMillis == null) it.copy(readAtMillis = readAtMillis) else it
            }
        }

        override suspend fun markAllRead(readAtMillis: Long) {
            rows.value = rows.value.map {
                if (it.dismissedAtMillis == null && it.readAtMillis == null) it.copy(readAtMillis = readAtMillis) else it
            }
        }

        override suspend fun dismiss(id: String, dismissedAtMillis: Long) {
            rows.value = rows.value.map {
                if (it.id == id) it.copy(dismissedAtMillis = dismissedAtMillis, readAtMillis = it.readAtMillis ?: dismissedAtMillis) else it
            }
        }

        override suspend fun dismissAll(dismissedAtMillis: Long) {
            rows.value = rows.value.map {
                if (it.dismissedAtMillis == null) it.copy(dismissedAtMillis = dismissedAtMillis, readAtMillis = it.readAtMillis ?: dismissedAtMillis) else it
            }
        }

        override suspend fun purgeOlderThan(cutoffMillis: Long) {
            rows.value = rows.value.filter { it.createdAtMillis >= cutoffMillis }
        }
    }

    @Test fun recordDedupesByKeyAndTracksReadDismissAndPurge() = runBlocking {
        val dao = FakeDao()
        val repo = NotificationRepository(dao)
        val t0 = 1_000_000_000L

        val first = repo.record(
            source = NotificationSource.Reminder,
            title = "Pay rent",
            body = "Due now",
            targetRoute = Routes.TOOL_REMINDERS,
            dedupeKey = "rem:1",
            createdAtMillis = t0,
        )
        repo.markRead(first.id, nowMillis = t0 + 1_000L)
        assertEquals(0, repo.observeUnreadCount().first())

        // Recording again with the same dedupeKey refreshes existing row & restores unread.
        val refreshed = repo.record(
            source = NotificationSource.Reminder,
            title = "Pay rent",
            body = "Still due",
            targetRoute = Routes.TOOL_REMINDERS,
            dedupeKey = "rem:1",
            createdAtMillis = t0 + 5_000L,
        )
        assertEquals(first.id, refreshed.id)
        assertEquals(1, repo.observeActive().first().size)
        assertEquals(1, repo.observeUnreadCount().first())

        val focusAlert = repo.record(
            source = NotificationSource.Focus,
            title = "Minimal Focus complete",
            body = "25 min focused",
            targetRoute = Routes.TOOL_FOCUS_TIMER,
            createdAtMillis = t0 + 10_000L,
        )
        assertEquals(2, repo.observeUnreadCount().first())

        repo.markAllRead(nowMillis = t0 + 12_000L)
        assertEquals(0, repo.observeUnreadCount().first())

        repo.dismiss(focusAlert.id, nowMillis = t0 + 15_000L)
        assertEquals(1, repo.observeActive().first().size)

        // Purge everything older than 30 days.
        repo.purgeExpired(nowMillis = t0 + NotificationRepository.RETENTION_MILLIS + 60_000L)
        assertEquals(0, repo.observeActive().first().size)
        assertNotNull(NotificationSource.fromStorageKey("focus"))
    }
}
