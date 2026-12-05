package com.daykit.feature.notifications.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID

/**
 * Local-first inbox for every notification DayKit creates.
 *
 * Notifications stay on-device inside the SQLCipher DB and are automatically
 * pruned after [RETENTION_MILLIS] (30 days) during startup warm-up.
 */
class NotificationRepository(
    private val dao: DayKitNotificationDao,
) {
    private val mutex = Mutex()

    fun observeActive(): Flow<List<DayKitNotificationEntity>> = dao.observeActive()

    fun observeUnreadCount(): Flow<Int> = dao.observeUnreadCount()

    /**
     * Records a notification in the in-app inbox. When [dedupeKey] matches an
     * existing non-dismissed row, that row is refreshed (timestamp + unread
     * state) rather than cluttering the feed with duplicates.
     */
    suspend fun record(
        source: NotificationSource,
        title: String,
        body: String,
        targetRoute: String,
        dedupeKey: String? = null,
        createdAtMillis: Long = System.currentTimeMillis(),
    ): DayKitNotificationEntity = mutex.withLock {
        val cleanTitle = title.trim()
        val cleanBody = body.trim()
        val existing = dedupeKey?.takeIf { it.isNotBlank() }?.let { dao.findActiveByDedupeKey(it) }
        val entity = if (existing != null) {
            existing.copy(
                source = source.storageKey,
                title = cleanTitle,
                body = cleanBody,
                targetRoute = targetRoute,
                createdAtMillis = createdAtMillis,
                readAtMillis = null,
                dismissedAtMillis = null,
            )
        } else {
            DayKitNotificationEntity(
                id = UUID.randomUUID().toString(),
                source = source.storageKey,
                title = cleanTitle,
                body = cleanBody,
                targetRoute = targetRoute,
                dedupeKey = dedupeKey?.takeIf { it.isNotBlank() },
                createdAtMillis = createdAtMillis,
            )
        }
        dao.upsert(entity)
        entity
    }

    suspend fun markRead(id: String, nowMillis: Long = System.currentTimeMillis()) {
        dao.markRead(id, nowMillis)
    }

    suspend fun markAllRead(nowMillis: Long = System.currentTimeMillis()) {
        dao.markAllRead(nowMillis)
    }

    suspend fun dismiss(id: String, nowMillis: Long = System.currentTimeMillis()) {
        dao.dismiss(id, nowMillis)
    }

    suspend fun clearAll(nowMillis: Long = System.currentTimeMillis()) {
        dao.dismissAll(nowMillis)
    }

    suspend fun purgeExpired(nowMillis: Long = System.currentTimeMillis()) {
        dao.purgeOlderThan(nowMillis - RETENTION_MILLIS)
    }

    companion object {
        const val RETENTION_DAYS = 30L
        const val RETENTION_MILLIS = RETENTION_DAYS * 24L * 60L * 60L * 1000L
    }
}
