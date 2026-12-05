package com.daykit.core.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.daykit.feature.applock.data.LockedAppDao
import com.daykit.feature.applock.data.LockedAppEntity
import com.daykit.feature.expense.data.ExpenseDao
import com.daykit.feature.filelocker.data.VaultFileDao
import com.daykit.feature.filelocker.data.VaultFileEntity
import com.daykit.feature.focus.data.FocusAppLimitDao
import com.daykit.feature.focus.data.FocusAppLimitEntity
import com.daykit.feature.focus.data.FocusGroupDao
import com.daykit.feature.focus.data.FocusGroupEntity
import com.daykit.feature.focus.data.FocusScheduleDao
import com.daykit.feature.focus.data.FocusScheduleEntity
import com.daykit.feature.expense.data.ExpenseEntryEntity
import com.daykit.feature.expense.data.ExpenseMonthEntity
import com.daykit.feature.expense.data.MonthlyBillAmountEntity
import com.daykit.feature.expense.data.MonthlyBillEntity
import com.daykit.feature.habit.data.HabitDao
import com.daykit.feature.habit.data.HabitEntity
import com.daykit.feature.habit.data.HabitLogEntity
import com.daykit.feature.keystore.data.KeyStoreEntryDao
import com.daykit.feature.keystore.data.KeyStoreEntryEntity
import com.daykit.feature.notes.data.SecureNoteDao
import com.daykit.feature.notes.data.SecureNoteEntity
import com.daykit.feature.notes.data.SecureNoteImageEntity
import com.daykit.feature.reminder.data.ReminderDao
import com.daykit.feature.reminder.data.ReminderEntity
import com.daykit.feature.reminder.data.ReminderOccurrenceEntity
import com.daykit.feature.dayflow.data.DayflowActivityEntity
import com.daykit.feature.dayflow.data.DayflowActivityLogEntity
import com.daykit.feature.dayflow.data.DayflowDao
import com.daykit.feature.dayflow.data.DayflowDayEntity
import com.daykit.feature.dayflow.data.DayflowPlanItemEntity
import com.daykit.feature.dayflow.data.PomodoroSessionEntity
import com.daykit.feature.notifications.data.DayKitNotificationDao
import com.daykit.feature.notifications.data.DayKitNotificationEntity
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        LockedAppEntity::class,
        KeyStoreEntryEntity::class,
        SecureSettingEntity::class,
        ExpenseEntryEntity::class,
        MonthlyBillEntity::class,
        MonthlyBillAmountEntity::class,
        ExpenseMonthEntity::class,
        SecureNoteEntity::class,
        SecureNoteImageEntity::class,
        HabitEntity::class,
        HabitLogEntity::class,
        ReminderEntity::class,
        ReminderOccurrenceEntity::class,
        VaultFileEntity::class,
        FocusGroupEntity::class,
        FocusScheduleEntity::class,
        FocusAppLimitEntity::class,
        DayflowDayEntity::class,
        PomodoroSessionEntity::class,
        DayflowPlanItemEntity::class,
        DayflowActivityEntity::class,
        DayflowActivityLogEntity::class,
        DayKitNotificationEntity::class,
    ],
    version = 10,
    exportSchema = false,
)
abstract class DayKitDatabase : RoomDatabase() {
    abstract fun lockedAppDao(): LockedAppDao
    abstract fun keyStoreEntryDao(): KeyStoreEntryDao
    abstract fun secureSettingDao(): SecureSettingDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun secureNoteDao(): SecureNoteDao
    abstract fun habitDao(): HabitDao
    abstract fun reminderDao(): ReminderDao
    abstract fun vaultFileDao(): VaultFileDao
    abstract fun focusGroupDao(): FocusGroupDao
    abstract fun focusScheduleDao(): FocusScheduleDao
    abstract fun focusAppLimitDao(): FocusAppLimitDao
    abstract fun dayflowDao(): DayflowDao
    abstract fun dayKitNotificationDao(): DayKitNotificationDao

    companion object {
        fun create(
            context: Context,
            passphraseProvider: DatabasePassphraseProvider,
        ): DayKitDatabase {
            System.loadLibrary("sqlcipher")
            val factory = SupportOpenHelperFactory(passphraseProvider.getOrCreatePassphrase())
            return Room.databaseBuilder(
                context.applicationContext,
                DayKitDatabase::class.java,
                "daykit_secure.db",
            )
                .openHelperFactory(factory)
                .addMigrations(object : androidx.room.migration.Migration(1, 2) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL("ALTER TABLE reminders ADD COLUMN recurrenceRule TEXT")
                        db.execSQL("ALTER TABLE reminders ADD COLUMN pendingOccurrenceMillis INTEGER")
                    }
                })
                .addMigrations(object : androidx.room.migration.Migration(2, 3) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL("ALTER TABLE reminders ADD COLUMN paused INTEGER NOT NULL DEFAULT 0")
                        db.execSQL("ALTER TABLE reminders ADD COLUMN snoozedUntilMillis INTEGER")
                        db.execSQL("CREATE TABLE IF NOT EXISTS reminder_occurrences (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `reminderId` TEXT NOT NULL, `occurrenceMillis` INTEGER NOT NULL, `action` TEXT NOT NULL, `actionAtMillis` INTEGER NOT NULL)")
                        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_reminder_occurrences_reminderId_occurrenceMillis ON reminder_occurrences (`reminderId`, `occurrenceMillis`)")
                    }
                })
                .addMigrations(object : androidx.room.migration.Migration(3, 4) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS dayflow_days (`date` TEXT NOT NULL, `journal` TEXT NOT NULL, `mood` TEXT NOT NULL, `updatedAtMillis` INTEGER NOT NULL, PRIMARY KEY(`date`))")
                        db.execSQL("CREATE TABLE IF NOT EXISTS dayflow_sessions (`id` TEXT NOT NULL, `kind` TEXT NOT NULL, `startedAtMillis` INTEGER NOT NULL, `endAtMillis` INTEGER NOT NULL, `remainingMillis` INTEGER NOT NULL, `state` TEXT NOT NULL, `finishedAtMillis` INTEGER, PRIMARY KEY(`id`))")
                    }
                })
                .addMigrations(object : androidx.room.migration.Migration(4, 5) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL("ALTER TABLE dayflow_days ADD COLUMN journalTitle TEXT NOT NULL DEFAULT ''")
                    }
                })
                .addMigrations(object : androidx.room.migration.Migration(5, 6) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS focus_app_limits (" +
                                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                "`packageName` TEXT NOT NULL, " +
                                "`dailyLimitMinutes` INTEGER NOT NULL, " +
                                "`enabled` INTEGER NOT NULL, " +
                                "`createdAtMillis` INTEGER NOT NULL, " +
                                "`updatedAtMillis` INTEGER NOT NULL)"
                        )
                        db.execSQL(
                            "CREATE UNIQUE INDEX IF NOT EXISTS index_focus_app_limits_packageName ON focus_app_limits (`packageName`)"
                        )
                    }
                })
                .addMigrations(object : androidx.room.migration.Migration(6, 7) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        // Recently deleted: a nullable stamp, so existing rows stay live.
                        db.execSQL("ALTER TABLE secure_notes ADD COLUMN deletedAtMillis INTEGER")
                        db.execSQL("ALTER TABLE key_store_entries ADD COLUMN deletedAtMillis INTEGER")
                        db.execSQL("ALTER TABLE vault_files ADD COLUMN deletedAtMillis INTEGER")
                    }
                })
                .addMigrations(object : androidx.room.migration.Migration(7, 8) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        // Typed Key Store entries: existing rows are single-value (format 1).
                        db.execSQL("ALTER TABLE key_store_entries ADD COLUMN format INTEGER NOT NULL DEFAULT 1")
                    }
                })
                .addMigrations(object : androidx.room.migration.Migration(8, 9) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS dayflow_plan_items (" +
                                "`id` TEXT NOT NULL, " +
                                "`date` TEXT NOT NULL, " +
                                "`title` TEXT NOT NULL, " +
                                "`note` TEXT NOT NULL, " +
                                "`priority` INTEGER NOT NULL, " +
                                "`completed` INTEGER NOT NULL, " +
                                "`sortOrder` INTEGER NOT NULL, " +
                                "`createdAtMillis` INTEGER NOT NULL, " +
                                "`completedAtMillis` INTEGER, " +
                                "PRIMARY KEY(`id`))",
                        )
                        db.execSQL(
                            "CREATE INDEX IF NOT EXISTS index_dayflow_plan_items_date ON dayflow_plan_items (`date`)",
                        )
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS dayflow_activities (" +
                                "`id` TEXT NOT NULL, " +
                                "`name` TEXT NOT NULL, " +
                                "`category` TEXT NOT NULL, " +
                                "`inputType` TEXT NOT NULL, " +
                                "`iconKey` TEXT NOT NULL, " +
                                "`colorKey` TEXT NOT NULL, " +
                                "`unit` TEXT NOT NULL, " +
                                "`stepAmount` REAL NOT NULL, " +
                                "`dailyGoal` REAL, " +
                                "`pinned` INTEGER NOT NULL, " +
                                "`archived` INTEGER NOT NULL, " +
                                "`createdAtMillis` INTEGER NOT NULL, " +
                                "PRIMARY KEY(`id`))",
                        )
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS dayflow_activity_logs (" +
                                "`id` TEXT NOT NULL, " +
                                "`activityId` TEXT NOT NULL, " +
                                "`date` TEXT NOT NULL, " +
                                "`loggedAtMillis` INTEGER NOT NULL, " +
                                "`value` REAL, " +
                                "`secondaryValue` REAL, " +
                                "`unit` TEXT NOT NULL, " +
                                "`tag` TEXT NOT NULL, " +
                                "`costMinor` INTEGER, " +
                                "`note` TEXT NOT NULL, " +
                                "PRIMARY KEY(`id`))",
                        )
                        db.execSQL(
                            "CREATE INDEX IF NOT EXISTS index_dayflow_activity_logs_date ON dayflow_activity_logs (`date`)",
                        )
                        db.execSQL(
                            "CREATE INDEX IF NOT EXISTS index_dayflow_activity_logs_activityId ON dayflow_activity_logs (`activityId`)",
                        )
                        db.execSQL(
                            "CREATE INDEX IF NOT EXISTS index_dayflow_activity_logs_loggedAtMillis ON dayflow_activity_logs (`loggedAtMillis`)",
                        )
                    }
                })
                .addMigrations(object : androidx.room.migration.Migration(9, 10) {
                    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS daykit_notifications (" +
                                "`id` TEXT NOT NULL, " +
                                "`source` TEXT NOT NULL, " +
                                "`title` TEXT NOT NULL, " +
                                "`body` TEXT NOT NULL, " +
                                "`targetRoute` TEXT NOT NULL, " +
                                "`dedupeKey` TEXT, " +
                                "`createdAtMillis` INTEGER NOT NULL, " +
                                "`readAtMillis` INTEGER, " +
                                "`dismissedAtMillis` INTEGER, " +
                                "PRIMARY KEY(`id`))",
                        )
                        db.execSQL(
                            "CREATE INDEX IF NOT EXISTS index_daykit_notifications_createdAtMillis ON daykit_notifications (`createdAtMillis`)",
                        )
                        db.execSQL(
                            "CREATE INDEX IF NOT EXISTS index_daykit_notifications_readAtMillis ON daykit_notifications (`readAtMillis`)",
                        )
                        db.execSQL(
                            "CREATE INDEX IF NOT EXISTS index_daykit_notifications_dedupeKey ON daykit_notifications (`dedupeKey`)",
                        )
                        db.execSQL(
                            "ALTER TABLE dayflow_sessions ADD COLUMN durationMillis INTEGER NOT NULL DEFAULT 1500000",
                        )
                        db.execSQL(
                            "UPDATE dayflow_sessions SET durationMillis = 300000 WHERE kind = 'break'",
                        )
                        db.execSQL(
                            "ALTER TABLE dayflow_sessions ADD COLUMN minimalMode INTEGER NOT NULL DEFAULT 0",
                        )
                        db.execSQL(
                            "ALTER TABLE dayflow_sessions ADD COLUMN label TEXT NOT NULL DEFAULT ''",
                        )
                    }
                })
                .build()
        }
    }
}
