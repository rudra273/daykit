package com.daykit.feature.notifications.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Categorizes which DayKit feature produced a notification so the inbox can
 * color-code rows, filter cleanly, and deep-link to the right tool.
 */
enum class NotificationSource(
    val storageKey: String,
    val label: String,
) {
    Reminder("reminder", "Reminders"),
    Focus("focus", "Focus"),
    Habit("habit", "Habits"),
    Security("security", "Security"),
    Backup("backup", "Backup"),
    System("system", "System"),
    ;

    companion object {
        fun fromStorageKey(key: String?): NotificationSource =
            entries.firstOrNull { it.storageKey == key } ?: System
    }
}

/**
 * A single logged DayKit notification stored inside the SQLCipher database.
 *
 * Privacy invariant: never store secret Key Store names, vault filenames, or
 * private note contents here — Key Store expiry entries keep the exact same
 * generic copy used in Android's system notification.
 */
@Entity(
    tableName = "daykit_notifications",
    indices = [
        Index(value = ["createdAtMillis"]),
        Index(value = ["readAtMillis"]),
        Index(value = ["dedupeKey"]),
    ],
)
data class DayKitNotificationEntity(
    @PrimaryKey val id: String,
    val source: String,
    val title: String,
    val body: String,
    val targetRoute: String,
    val dedupeKey: String? = null,
    val createdAtMillis: Long,
    val readAtMillis: Long? = null,
    val dismissedAtMillis: Long? = null,
)
