package com.daykit.core.backup

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import com.daykit.core.data.DayKitDatabase
import com.daykit.core.security.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean

internal class RestorePreview(
    val counts: List<RestoreCount>,
    internal val generation: Long,
    internal val size: Int,
    internal val fingerprint: ByteArray,
    private val sealed: CipherPayload,
) : AutoCloseable {
    private val used = AtomicBoolean()
    fun consume(cipher: ValueCipher): JSONObject {
        check(used.compareAndSet(false, true))
        return try { JSONObject(cipher.decryptString(sealed, PREVIEW_AAD)) } finally { wipe() }
    }
    private fun wipe() { sealed.ciphertext.fill(0); sealed.iv.fill(0) }
    override fun close() { if (used.compareAndSet(false, true)) wipe() }
}

private const val PREVIEW_AAD = "daykit.restore.preview.v1"
internal class RestoreChanged : Exception()
internal class RestoreIncompatible : Exception()

internal class RestoreCoordinator(
    private val context: Context,
    private val db: DayKitDatabase,
    private val service: DayKitBackupService,
    private val records: ValueCipher,
    private val settings: ValueCipher,
    private val generation: () -> Long,
    private val freeSpace: () -> Long = { context.filesDir.usableSpace },
    private val afterCommit: suspend (String) -> Unit = {},
) {
    private val journal = RestoreJournal(context, settings)
    private fun checkSpace(size: Int) {
        if (freeSpace() < 32L * 1024 * 1024 + 4L * size)
            throw BackupSizeException("Free up device storage before verifying or restoring this backup.")
    }
    private fun guard(expected: Long) {
        if (generation() != expected) throw SensitiveDataLockedException()
    }

    suspend fun verify(encrypted: String, password: CharArray): RestorePreview = try {
        withContext(Dispatchers.IO) {
            service.operationMutex.withLock {
                val version = generation()
                checkSpace(encrypted.length)
                val tools = service.readTools(encrypted, password)
                guard(version)
                runTrial(tools, version)
                val plan = RestoreWorkspace(context, true).use { db.planRestore(tools, it) }
                guard(version)
                RestorePreview(plan.counts, version, encrypted.length, plan.fingerprint(),
                    records.encryptString(tools.toString(), PREVIEW_AAD))
            }
        }
    } finally { password.fill(0.toChar()) }

    private suspend fun runTrial(tools: JSONObject, version: Long) {
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val cipher = SessionValueCipher { key.copyOf() }
        try {
            RestoreWorkspace(context, false).use { workspace ->
                val trial = Room.inMemoryDatabaseBuilder(context, DayKitDatabase::class.java).build()
                try {
                    val destinations = workspace.contributors(trial, cipher, cipher)
                    for (tool in tools.keys()) {
                        currentCoroutineContext().ensureActive()
                        guard(version)
                        val part = tools.getJSONObject(tool)
                        val contributor = destinations[tool] ?: throw RestoreIncompatible()
                        if (part.getInt("schemaVersion") !in 1..contributor.schemaVersion) throw RestoreIncompatible()
                        val input = part.getJSONObject("payload")
                        contributor.importJson(input)
                        if (tool !in optionalSettings) checkTrial(tool, input, contributor.exportJson())
                    }
                } finally { trial.close() }
            }
        } finally { key.fill(0) }
    }

    /** Returns false only when data committed but a follow-up refresh needs a restart. */
    suspend fun restore(preview: RestorePreview, includeSettings: Boolean): Boolean = withContext(Dispatchers.IO) {
        service.operationMutex.withLock {
            guard(preview.generation)
            checkSpace(preview.size)
            journal.recover(db)
            val tools = preview.consume(records)
            val changed = mutableSetOf<String>()
            RestoreWorkspace(context, true).use { workspace ->
                try {
                    db.withTransaction {
                        val plan = db.planRestore(tools, workspace)
                        if (!plan.fingerprint().contentEquals(preview.fingerprint)) throw RestoreChanged()
                        val destinations = workspace.contributors(db, records, settings)
                        for ((tool, payload) in plan.payloads) {
                            if (tool in optionalSettings && !includeSettings) continue
                            guard(preview.generation)
                            destinations.getValue(tool).importJson(payload)
                            changed += tool
                        }
                        check(workspace.blobs().size == (plan.payloads[BackupToolKeys.VAULT]?.getJSONArray("files")?.length() ?: 0))
                        guard(preview.generation)
                        journal.publish(db, workspace)
                        currentCoroutineContext().ensureActive()
                        guard(preview.generation)
                    }
                } catch (error: Throwable) {
                    withContext(NonCancellable) { journal.recover(db) }
                    throw error
                }
            }
            withContext(NonCancellable) {
                var success = runCatching { journal.recover(db) }.isSuccess
                for (tool in changed) if (runCatching { afterCommit(tool) }.isFailure) success = false
                success
            }
        }
    }
}
