package com.daykit.core.backup

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import com.daykit.core.data.DayKitDatabase
import com.daykit.core.data.SecureSettingRepository
import com.daykit.core.data.SettingFlagCache
import com.daykit.core.security.ValueCipher
import com.daykit.feature.applock.data.*
import com.daykit.feature.dayflow.data.DayflowBackupContributor
import com.daykit.feature.dayflow.data.DayflowRepository
import com.daykit.feature.eventlight.data.EventLightBackupContributor
import com.daykit.feature.expense.data.ExpenseBackupContributor
import com.daykit.feature.expense.data.ExpenseRepository
import com.daykit.feature.filelocker.data.*
import com.daykit.feature.focus.data.*
import com.daykit.feature.habit.data.HabitBackupContributor
import com.daykit.feature.habit.data.HabitRepository
import com.daykit.feature.keystore.data.KeyStoreBackupContributor
import com.daykit.feature.keystore.data.KeyStoreRepository
import com.daykit.feature.notes.data.SecureNoteBackupContributor
import com.daykit.feature.notes.data.SecureNoteRepository
import com.daykit.feature.reminder.data.ReminderBackupContributor
import com.daykit.feature.reminder.data.ReminderRepository
import java.io.File
import java.util.UUID

/** No alarms, widgets, notifications, monitor services or global preferences during import. */
internal class RestoreWorkspace(base: Context, private val merging: Boolean) : ContextWrapper(base), AutoCloseable {
    private val directory = File(base.cacheDir, "restore-trial/${UUID.randomUUID()}")
    val preferences = mutableMapOf<String, RestorePreferences>()
    override fun getApplicationContext(): Context = this
    override fun getFilesDir(): File = directory
    override fun getSharedPreferences(name: String, mode: Int): SharedPreferences =
        preferences.getOrPut(name) {
            RestorePreferences(if (merging) baseContext.getSharedPreferences(name, mode).all else emptyMap<String, Any>())
        }

    fun contributors(db: DayKitDatabase, records: ValueCipher, settings: ValueCipher) = listOf(
        KeyStoreBackupContributor(KeyStoreRepository(db.keyStoreEntryDao(), records)),
        SecureNoteBackupContributor(SecureNoteRepository(db.secureNoteDao(), records)),
        VaultBackupContributor(VaultFileRepository(this, db.vaultFileDao(), VaultStreamingCrypto(), records)),
        ExpenseBackupContributor(ExpenseRepository(db.expenseDao())),
        HabitBackupContributor(HabitRepository(db.habitDao())),
        DayflowBackupContributor(DayflowRepository(db.dayflowDao())),
        ReminderBackupContributor(ReminderRepository(db.reminderDao())),
        AppLockBackupContributor(AppLockRepository(LockedPackageCache(this)), packageName) {},
        EventLightBackupContributor(this),
        AppPreferencesBackupContributor(this, SecureSettingRepository(db.secureSettingDao(), settings, SettingFlagCache(this))),
        FocusBackupContributor(FocusBlockStore(this), db.focusGroupDao(), db.focusScheduleDao(),
            db.focusAppLimitDao(), FocusAppLimitCache(this)),
    ).associateBy { it.toolKey }

    fun blobs() = File(directory, "vault").listFiles().orEmpty().toList()
    override fun close() {
        preferences.clear()
        if (!directory.deleteRecursively()) android.util.Log.w("DayKit", "Temporary restore cleanup pending")
    }
}

/** Private, single-operation preference buffer. Only changed keys are ever published. */
internal class RestorePreferences(val before: Map<String, *>) : SharedPreferences {
    private val data = before.toMutableMap()
    val changes get() = (before.keys + data.keys).filter { before[it] != data[it] }
    override fun getAll() = data.toMap()
    override fun contains(key: String) = data.containsKey(key)
    override fun getBoolean(key: String, fallback: Boolean) = data[key] as? Boolean ?: fallback
    override fun getString(key: String, fallback: String?) = data[key] as? String ?: fallback
    override fun getInt(key: String, fallback: Int) = data[key] as? Int ?: fallback
    override fun getLong(key: String, fallback: Long) = data[key] as? Long ?: fallback
    override fun getFloat(key: String, fallback: Float) = data[key] as? Float ?: fallback
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, fallback: MutableSet<String>?) =
        (data[key] as? Set<String>)?.toMutableSet() ?: fallback
    override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private val pending = mutableMapOf<String, Any?>()
        private var clear = false
        override fun putString(key: String, value: String?) = apply { pending[key] = value }
        override fun putStringSet(key: String, value: MutableSet<String>?) = apply { pending[key] = value?.toSet() }
        override fun putInt(key: String, value: Int) = apply { pending[key] = value }
        override fun putLong(key: String, value: Long) = apply { pending[key] = value }
        override fun putFloat(key: String, value: Float) = apply { pending[key] = value }
        override fun putBoolean(key: String, value: Boolean) = apply { pending[key] = value }
        override fun remove(key: String) = apply { pending[key] = null }
        override fun clear() = apply { clear = true }
        override fun apply() { commit() }
        override fun commit(): Boolean {
            if (clear) data.clear()
            for ((key, value) in pending) if (value == null) data.remove(key) else data[key] = value
            pending.clear()
            clear = false
            return true
        }
    }
}
