package com.daykit.core.backup

import org.json.JSONObject
import androidx.room.withTransaction
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class DayKitBackupService(
    private val crypto: BackupCrypto,
    private val contributors: List<BackupContributor>,
    private val database: com.daykit.core.data.DayKitDatabase? = null,
) {
    internal val operationMutex = Mutex()

    suspend fun exportEncrypted(password: CharArray, includedToolKeys: Set<String> = includedBackupToolKeys(false, false, false)): String =
        try { operationMutex.withLock { exportInternal(password, includedToolKeys) } }
        finally { password.fill('\u0000') }

    private suspend fun exportInternal(password: CharArray, includedToolKeys: Set<String>): String {
        val tools = JSONObject()
        suspend fun collectSnapshot() {
            // Keep the Event Light contributor for restoring older archives only.
            contributors.filter { it.toolKey != BackupToolKeys.EVENT_LIGHT && it.toolKey in includedToolKeys }.forEach { contributor ->
                tools.put(
                    contributor.toolKey,
                    JSONObject()
                        .put("schemaVersion", contributor.schemaVersion)
                        .put("payload", contributor.exportJson()),
                )
            }
        }
        if (database == null) collectSnapshot() else database.withTransaction {
            collectSnapshot()
            val actual = inventory(tools)
            fun checkIds(name: String, expected: List<String>) {
                check(actual.getJSONArray(name).toString() == org.json.JSONArray(expected.sorted()).toString())
            }
            if (tools.has(BackupToolKeys.KEY_STORE)) checkIds("entryId", database.keyStoreEntryDao().getAll().map { it.entryId })
            if (tools.has(BackupToolKeys.NOTES)) {
                val dao = database.secureNoteDao()
                val notes = dao.getAll()
                checkIds("noteId", notes.map { it.noteId })
                checkIds("imageId", notes.flatMap { dao.getImagesForNote(it.noteId).map { row -> row.imageId } })
            }
            if (tools.has(BackupToolKeys.VAULT)) checkIds("fileId", database.vaultFileDao().observeAllOnce().map { it.fileId })
        }
        val payload = JSONObject()
            .put("inventory", inventory(tools))
            .put("app", "DayKit")
            .put("payloadVersion", PAYLOAD_VERSION)
            .put("exportedAtMillis", System.currentTimeMillis())
            .put("tools", tools)

        val verificationPassword = password.copyOf()
        val encrypted = try {
            val envelope = crypto.encrypt(payload, password)
            check(crypto.decrypt(envelope, verificationPassword).getJSONObject("inventory").toString() == payload.getJSONObject("inventory").toString()) {
                "Backup verification failed"
            }
            envelope.toString()
        } finally { verificationPassword.fill(' ') }
        if (encrypted.length > BackupLimits.MAX_ENVELOPE_BYTES) {
            throw BackupSizeException("This backup exceeds the supported 16 MiB file size. Turn off optional utilities to reduce its size.")
        }
        return encrypted
    }

    internal fun readTools(encryptedBackup: String, password: CharArray): JSONObject {
        if (encryptedBackup.length > BackupLimits.MAX_ENVELOPE_BYTES) {
            throw BackupSizeException("This backup exceeds the supported 16 MiB file size.")
        }
        val payload = crypto.decrypt(JSONObject(encryptedBackup), password)
        require(payload.getString("app") == "DayKit") { "Unexpected backup application" }
        val payloadVersion = payload.getInt("payloadVersion")
        require(payloadVersion > 0) { "Invalid backup version" }
        if (payloadVersion > PAYLOAD_VERSION) {
            throw NewerBackupException(payloadVersion, PAYLOAD_VERSION)
        }

        val tools = payload.getJSONObject("tools")
        require(tools.length() > 0) { "Empty backup" }
        if (payload.has("inventory")) {
            val it = payload.getJSONObject("inventory")
            require(it.toString() == inventory(tools).toString()) { "Backup inventory mismatch" }
        }
        return tools
    }

    /** A backup written by a newer app version than this build can read. */
    class NewerBackupException(
        val backupVersion: Int,
        val supportedVersion: Int,
    ) : Exception(
        "This backup was made by a newer version of DayKit " +
            "(format v$backupVersion, this version reads v$supportedVersion). Update the app to restore it.",
    )

    private fun inventory(tools: JSONObject): JSONObject {
        val result = JSONObject()
        fun add(section: String, array: String, key: String) {
            val rows = tools.optJSONObject(section)?.optJSONObject("payload")?.optJSONArray(array)
            val ids = (0 until (rows?.length() ?: 0)).map { rows!!.getJSONObject(it).getString(key) }
            check(ids.distinct().size == ids.size)
            result.put(key, org.json.JSONArray(ids.sorted()))
        }
        add(BackupToolKeys.KEY_STORE, "records", "entryId")
        add(BackupToolKeys.NOTES, "records", "noteId")
        add(BackupToolKeys.NOTES, "images", "imageId")
        add(BackupToolKeys.VAULT, "files", "fileId")
        return result
    }

    companion object {
        const val PAYLOAD_VERSION = 1
    }
}
