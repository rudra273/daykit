package com.daykit.feature.notifications.data

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface DayKitNotificationDao {
    @Query(
        "SELECT * FROM daykit_notifications " +
            "WHERE dismissedAtMillis IS NULL " +
            "ORDER BY createdAtMillis DESC " +
            "LIMIT 250",
    )
    fun observeActive(): Flow<List<DayKitNotificationEntity>>

    @Query(
        "SELECT COUNT(*) FROM daykit_notifications " +
            "WHERE dismissedAtMillis IS NULL AND readAtMillis IS NULL",
    )
    fun observeUnreadCount(): Flow<Int>

    @Query(
        "SELECT * FROM daykit_notifications " +
            "WHERE dedupeKey = :dedupeKey AND dismissedAtMillis IS NULL " +
            "ORDER BY createdAtMillis DESC LIMIT 1",
    )
    suspend fun findActiveByDedupeKey(dedupeKey: String): DayKitNotificationEntity?

    @Upsert
    suspend fun upsert(entity: DayKitNotificationEntity)

    @Query("UPDATE daykit_notifications SET readAtMillis = :readAtMillis WHERE id = :id AND readAtMillis IS NULL")
    suspend fun markRead(id: String, readAtMillis: Long)

    @Query(
        "UPDATE daykit_notifications SET readAtMillis = :readAtMillis " +
            "WHERE dismissedAtMillis IS NULL AND readAtMillis IS NULL",
    )
    suspend fun markAllRead(readAtMillis: Long)

    @Query(
        "UPDATE daykit_notifications SET dismissedAtMillis = :dismissedAtMillis, " +
            "readAtMillis = COALESCE(readAtMillis, :dismissedAtMillis) " +
            "WHERE id = :id",
    )
    suspend fun dismiss(id: String, dismissedAtMillis: Long)

    @Query(
        "UPDATE daykit_notifications SET dismissedAtMillis = :dismissedAtMillis, " +
            "readAtMillis = COALESCE(readAtMillis, :dismissedAtMillis) " +
            "WHERE dismissedAtMillis IS NULL",
    )
    suspend fun dismissAll(dismissedAtMillis: Long)

    @Query("DELETE FROM daykit_notifications WHERE createdAtMillis < :cutoffMillis")
    suspend fun purgeOlderThan(cutoffMillis: Long)
}
