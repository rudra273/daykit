package com.daykit.core.data

import com.daykit.core.security.CipherPayload
import com.daykit.core.security.ValueCipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withContext

class SecureSettingRepository(
    private val dao: SecureSettingDao,
    private val cipher: ValueCipher,
    private val flagCache: SettingFlagCache,
) {
    suspend fun getBoolean(key: String): Boolean? = withContext(Dispatchers.Default) {
        val value = dao.get(key)?.decrypt()?.toBooleanStrictOrNull()
        flagCache.put(key, value)
        value
    }

    fun observeBoolean(key: String): Flow<Boolean?> {
        return dao.observe(key)
            .map { it?.decrypt()?.toBooleanStrictOrNull() }
            .onEach { flagCache.put(key, it) }
            .flowOn(Dispatchers.Default)
            .onStart { if (flagCache.contains(key)) emit(flagCache.get(key)) }
            .distinctUntilChanged()
    }

    suspend fun getInt(key: String): Int? = withContext(Dispatchers.Default) {
        val value = dao.get(key)?.decrypt()?.toIntOrNull()
        flagCache.putInt(key, value)
        value
    }

    fun observeInt(key: String): Flow<Int?> {
        return dao.observe(key)
            .map { it?.decrypt()?.toIntOrNull() }
            .onEach { flagCache.putInt(key, it) }
            .flowOn(Dispatchers.Default)
            .onStart { if (flagCache.contains(key)) emit(flagCache.getInt(key)) }
            .distinctUntilChanged()
    }

    suspend fun getString(key: String): String? = withContext(Dispatchers.Default) {
        dao.get(key)?.decrypt()
    }

    fun observeString(key: String): Flow<String?> {
        return dao.observe(key)
            .map { it?.decrypt() }
            .flowOn(Dispatchers.Default)
    }

    // Only an explicit encrypted opt-out can skip the gate. Ignore the startup flag cache.
    fun observeKeyStoreLock(): Flow<Boolean> = observeString(KEY_STORE_LOCK)
        .map { it != "false" }
        .catch { emit(true) }
        .distinctUntilChanged()

    suspend fun setKeyStoreLock(enabled: Boolean) = putString(KEY_STORE_LOCK, enabled.toString())

    suspend fun putBoolean(key: String, value: Boolean) {
        putString(key, value.toString())
        flagCache.put(key, value)
    }

    suspend fun putInt(key: String, value: Int) {
        putString(key, value.toString())
        flagCache.putInt(key, value)
    }

    suspend fun putString(key: String, value: String) = withContext(Dispatchers.Default) {
        val payload = cipher.encryptString(value.toString(), aad = key)
        dao.upsert(
            SecureSettingEntity(
                key = key,
                valueCiphertext = payload.ciphertext,
                valueIv = payload.iv,
                updatedAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun delete(key: String) {
        dao.delete(key)
        flagCache.put(key, null)
    }

    private fun SecureSettingEntity.decrypt(): String {
        return cipher.decryptString(
            payload = CipherPayload(valueCiphertext, valueIv),
            aad = key,
        )
    }

    companion object {
        private const val KEY_STORE_LOCK = "privacy.key_store_lock"
        const val KEY_BIOMETRIC_ENABLED = "app_lock.biometric_enabled"
        /**
         * Legacy location of the backup password, under the always-available
         * Keystore key. Read only to migrate into [KEY_BACKUP_PASSWORD_SESSION];
         * use BackupPasswordStore, never this repository, for the password.
         */
        const val KEY_BACKUP_PASSWORD = "backup.password"
        /** Backup password encrypted with the PIN-derived MSK (BackupPasswordStore). */
        const val KEY_BACKUP_PASSWORD_SESSION = "backup.password.session"
        const val KEY_DRIVE_BACKUP_SCHEDULE = "backup.drive.schedule"
        /** When the last backup ran. Also the automatic schedule's due-check clock. */
        const val KEY_DRIVE_LAST_BACKUP_AT = "backup.drive.last_backup_at"
        const val KEY_DRIVE_LAST_BACKUP_SIZE_BYTES = "backup.drive.last_backup_size_bytes"
        const val KEY_DRIVE_LAST_UPLOAD_AT = "backup.drive.last_upload_at"
        const val KEY_DRIVE_LAST_ERROR = "backup.drive.last_error"
        const val KEY_DRIVE_NEEDS_AUTHORIZATION = "backup.drive.needs_authorization"
        const val KEY_DRIVE_ACCOUNT_EMAIL = "backup.drive.account_email"
        const val KEY_BACKUP_INCLUDE_DAYFLOW = "backup.include.dayflow"
        const val KEY_BACKUP_INCLUDE_FOCUS = "backup.include.focus"
        const val KEY_BACKUP_INCLUDE_EXPENSES = "backup.include.expenses"
        const val KEY_BACKUP_INCLUDE_HABITS = "backup.include.habits"
        // Vault files are NOT backed up unless the user explicitly opts in (default off).
        const val KEY_BACKUP_INCLUDE_VAULT = "backup.include.vault"
        const val KEY_BACKUP_INCLUDE_REMINDERS = "backup.include.reminders"
        const val KEY_BACKUP_INCLUDE_APP_LOCK = "backup.include.app_lock"
        const val KEY_BACKUP_INCLUDE_APP_PREFERENCES = "backup.include.app_preferences"
        const val KEY_SCREENSHOT_PROTECTION = "privacy.screenshot_protection"
        /**
         * Seconds the MSK survives after DayKit is backgrounded (LockGracePeriod).
         * Int setting, mirrored in SettingFlagCache so ON_STOP can read it synchronously.
         */
        const val KEY_LOCK_GRACE_SECONDS = "privacy.lock_grace_seconds"
        const val KEY_WIDGET_EXPENSES = "dashboard_widget.expenses"
        const val KEY_WIDGET_HABITS = "dashboard_widget.habits"
    }
}
