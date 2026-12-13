package com.daykit.feature.filelocker.data

import com.daykit.core.data.RecentlyDeleted
import com.daykit.core.backup.BackupLimits
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import kotlinx.coroutines.ensureActive
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.system.Os
import com.daykit.core.security.CipherPayload
import com.daykit.core.security.SensitiveDataLockedException
import com.daykit.core.security.ValueCipher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.SecureRandom
import java.util.UUID

/**
 * The vault: files are always ciphertext at rest in app-private storage and are
 * only ever decrypted to memory (for viewing) or to a user-chosen location (on
 * explicit export). No plaintext copy is written to disk to view a file.
 *
 * Key hierarchy:
 *  - each file has a random 256-bit data key (DEK)
 *  - the DEK is wrapped by the PIN-derived session key ([cipher]) and stored in
 *    the (SQLCipher-encrypted) DB — never persisted in the clear, and not
 *    recoverable without the user's PIN
 *  - the file bytes are stream-encrypted with the DEK via [VaultStreamingCrypto]
 */
class VaultFileRepository(
    context: Context,
    private val dao: VaultFileDao,
    private val streamingCrypto: VaultStreamingCrypto,
    private val cipher: ValueCipher,
    private val clock: () -> Long = System::currentTimeMillis,
    private val sessionGeneration: () -> Long = { 0L },
    private val unlockedFlow: Flow<Boolean> = flowOf(true),
) {
    private val appContext = context.applicationContext
    private val vaultDir: File by lazy {
        File(appContext.filesDir, VAULT_DIR).apply { mkdirs() }
    }

    fun observeFiles(): Flow<List<VaultFile>> =
        combine(dao.observeAll(), unlockedFlow) { list, unlocked ->
            if (!unlocked) emptyList() else list.map { it.toVaultFile() }
        }.catch { error ->
            if (error is SensitiveDataLockedException) emit(emptyList()) else throw error
        }

    /** Reloads selected metadata after an external picker has required re-authentication. */
    suspend fun getFiles(fileIds: Set<String>): List<VaultFile> =
        dao.observeAllOnce()
            .filter { it.fileId in fileIds }
            .map { it.toVaultFile() }

    /**
     * Imports [uri] into the vault: streams source -> encrypt -> app-private
     * blob, records metadata, then deletes the original. Crash-safe: the DB row
     * is written only after the ciphertext is fully flushed and fsync'd, and the
     * original is deleted only after the row commits. A crash mid-import leaves
     * at most an orphan blob (cleaned by [pruneOrphans]), never data loss.
     *
     * @return true if the original was also removed from its source location.
     */
    suspend fun importFile(uri: Uri): Boolean {
        require(uri.scheme == "content") { "Only content:// URIs can be imported into the File Vault" }
        require(!uri.authority.isNullOrBlank() && uri.authority?.substringAfterLast('@') != "${appContext.packageName}.fileprovider")
        val meta = resolveSourceMeta(uri)
        val fileId = UUID.randomUUID().toString()
        val blob = VaultStorageSafety.createBlob(vaultDir)
        val storedName = blob.name

        val dek = ByteArray(DEK_BYTES).also(secureRandom::nextBytes)
        try {
            var plaintextSize = 0L
            val afd = appContext.contentResolver.openAssetFileDescriptor(uri, "r")
                ?: error("Could not open source file")
            afd.use { descriptor ->
                verifyOutsidePrivateData(descriptor.parcelFileDescriptor.fd)
                descriptor.createInputStream().use { rawInput ->
                    FileOutputStream(blob).use { fileOut ->
                        streamingCrypto.newEncryptingStream(dek, fileOut, fileId.toByteArray()).use { cipherOut ->
                            plaintextSize = rawInput.copyToCounting(cipherOut)
                        }
                    }
                    // The encrypting stream closes fileOut when it flushes the final
                    // segment, so fsync must go through a reopened handle.
                    fsync(blob)
                }
            }

            val wrappedDek = cipher.encryptBytes(dek, DEK_AAD)
            val nameCipher = cipher.encryptString(meta.name, fileId)
            val mimeCipher = cipher.encryptString(meta.mimeType, fileId)
            dao.upsert(
                VaultFileEntity(
                    fileId = fileId,
                    storedFileName = storedName,
                    nameCiphertext = nameCipher.ciphertext,
                    nameIv = nameCipher.iv,
                    mimeCiphertext = mimeCipher.ciphertext,
                    mimeIv = mimeCipher.iv,
                    wrappedDekCiphertext = wrappedDek.ciphertext,
                    wrappedDekIv = wrappedDek.iv,
                    sizeBytes = plaintextSize,
                    createdAtMillis = clock(),
                ),
            )
        } catch (error: Throwable) {
            blob.delete()
            throw error
        } finally {
            dek.fill(0)
        }

        return deleteOriginal(uri)
    }

    /**
     * Opens a decrypting stream over a stored file's plaintext. The caller owns
     * closing it. Plaintext exists only as the bytes it reads — nothing is
     * written to disk. Returns null if the file id is unknown.
     */
    suspend fun openDecryptedStream(fileId: String): InputStream? {
        val entity = dao.getByFileId(fileId) ?: return null
        val blob = File(vaultDir, entity.storedFileName)
        if (!blob.exists()) return null
        val dek = unwrapDek(entity)
        var rawStream: FileInputStream? = null
        return try {
            rawStream = blob.inputStream()
            streamingCrypto.newDecryptingStream(dek, rawStream, fileId.toByteArray())
        } catch (error: Throwable) {
            runCatching { rawStream?.close() }
            throw error
        } finally {
            dek.fill(0)
        }
    }

    /**
     * Opens a random-access decrypting channel over a stored file's plaintext,
     * for on-demand media playback. Seeking decrypts only the touched 1 MiB
     * segment — no full-file decrypt, no plaintext temp file. Caller closes it.
     * Returns null if the file id is unknown or the blob is missing.
     */
    suspend fun openSeekableChannel(fileId: String): java.nio.channels.SeekableByteChannel? {
        val entity = dao.getByFileId(fileId) ?: return null
        val blob = File(vaultDir, entity.storedFileName)
        if (!blob.exists()) return null
        val dek = unwrapDek(entity)
        var raf: java.io.RandomAccessFile? = null
        return try {
            raf = java.io.RandomAccessFile(blob, "r")
            streamingCrypto.newSeekableDecryptingChannel(dek, raf.channel, fileId.toByteArray())
        } catch (error: Throwable) {
            runCatching { raf?.close() }
            throw error
        } finally {
            dek.fill(0)
        }
    }

    /** Streams a file's decrypted bytes into [destination], always closing [destination]. */
    suspend fun exportTo(fileId: String, destination: OutputStream): Boolean {
        destination.use { out ->
            val generation = sessionGeneration()
            val input = openDecryptedStream(fileId) ?: return false
            input.use { plaintext ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                try {
                    while (true) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        val count = plaintext.read(buffer)
                        if (generation != sessionGeneration()) throw SensitiveDataLockedException()
                        if (count < 0) break
                        out.write(buffer, 0, count)
                    }
                } finally { buffer.fill(0) }
            }
        }
        return true
    }

    /** Moves the file to Recently deleted; the encrypted blob stays on disk until purged. */
    suspend fun delete(fileId: String) {
        dao.setDeletedAt(fileId, clock())
    }

    /** Not to be confused with [restoreToGallery]: this only takes the file out of Recently deleted. */
    suspend fun restoreFromTrash(fileId: String) {
        dao.setDeletedAt(fileId, null)
    }

    fun observeTrash(): Flow<List<VaultFile>> =
        combine(dao.observeTrash(), unlockedFlow) { list, unlocked ->
            if (!unlocked) emptyList() else list.map { it.toVaultFile() }
        }.catch { error ->
            if (error is SensitiveDataLockedException) emit(emptyList()) else throw error
        }

    suspend fun emptyTrash() {
        dao.trashedIds().forEach { deleteForever(it) }
    }

    /** Purges files past the retention window. Needs no key, so it can run before unlock. */
    suspend fun purgeExpiredTrash(nowMillis: Long = clock()) {
        dao.trashedBefore(RecentlyDeleted.purgeCutoff(nowMillis)).forEach { deleteForever(it) }
    }

    /** Deletes orphan `.bin` blobs left behind by crashed imports or failed deletes. Needs no key. */
    suspend fun pruneOrphans() {
        val liveNames = dao.allStoredFileNames().toHashSet()
        vaultDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(BLOB_EXTENSION) && it.name !in liveNames }
            ?.forEach { it.delete() }
    }

    /** Permanently removes the row and its encrypted blob. */
    suspend fun deleteForever(fileId: String) {
        val entity = dao.getByFileId(fileId) ?: return
        // A database failure leaves the encrypted source intact. Failed file cleanup
        // leaves only an orphan, not an unreadable row pointing at a missing source.
        dao.deleteByFileId(fileId)
        File(vaultDir, entity.storedFileName).delete()
    }

    /**
     * Exports every vault file as decrypted plaintext bytes, for inclusion in an
     * (encrypted) app backup. Called ONLY when the user has explicitly opted in
     * to backing up vault files — see the backup contributor. The bytes are
     * re-protected by the backup's own AES-256-GCM envelope.
     */
    suspend fun exportForBackup(): List<VaultBackupRecord> {
        val entities = dao.observeAllOnce()
        BackupLimits.checkVaultSizes(entities.map { it.sizeBytes })
        var remaining = BackupLimits.MAX_VAULT_BYTES
        return entities.map { entity ->
            val bytes = openDecryptedStream(entity.fileId)?.use {
                BackupLimits.readBounded(it, remaining, BackupLimits.VAULT_LIMIT_MESSAGE)
            } ?: error("A vault file is missing. Backup stopped to avoid saving an empty replacement.")
            remaining -= bytes.size
            VaultBackupRecord(
                fileId = entity.fileId,
                name = cipher.decryptString(CipherPayload(entity.nameCiphertext, entity.nameIv), entity.fileId),
                mimeType = cipher.decryptString(CipherPayload(entity.mimeCiphertext, entity.mimeIv), entity.fileId),
                createdAtMillis = entity.createdAtMillis,
                plaintext = bytes,
            )
        }
    }

    /** Re-imports vault files from a backup, re-encrypting each with a fresh DEK. */
    suspend fun importFromBackup(records: List<VaultBackupRecord>) {
        // Validate the entire section before touching files or database rows.
        records.forEach { VaultStorageSafety.validateId(it.fileId) }
        require(records.map { it.fileId }.distinct().size == records.size) { "Duplicate vault IDs in backup" }
        BackupLimits.checkVaultSizes(records.map { it.plaintext.size.toLong() })
        records.forEach { record ->
            val existing = dao.getByFileId(record.fileId)
            if (existing != null) {
                val existingBlob = File(vaultDir, existing.storedFileName)
                if (existingBlob.isFile) {
                    // Restore out of Recently Deleted if the user trashed it locally.
                    if (existing.deletedAtMillis != null) {
                        dao.setDeletedAt(record.fileId, null)
                    }
                    return@forEach
                }
            }
            val blob = VaultStorageSafety.createBlob(vaultDir)
            val storedName = blob.name
            val dek = ByteArray(DEK_BYTES).also(secureRandom::nextBytes)
            try {
                FileOutputStream(blob).use { fileOut ->
                    streamingCrypto.newEncryptingStream(dek, fileOut, record.fileId.toByteArray()).use { cipherOut ->
                        cipherOut.write(record.plaintext)
                    }
                }
                fsync(blob)
                val wrappedDek = cipher.encryptBytes(dek, DEK_AAD)
                val nameCipher = cipher.encryptString(record.name, record.fileId)
                val mimeCipher = cipher.encryptString(record.mimeType, record.fileId)
                dao.upsert(
                    VaultFileEntity(
                        id = existing?.id ?: 0,
                        fileId = record.fileId,
                        storedFileName = storedName,
                        nameCiphertext = nameCipher.ciphertext,
                        nameIv = nameCipher.iv,
                        mimeCiphertext = mimeCipher.ciphertext,
                        mimeIv = mimeCipher.iv,
                        wrappedDekCiphertext = wrappedDek.ciphertext,
                        wrappedDekIv = wrappedDek.iv,
                        sizeBytes = record.plaintext.size.toLong(),
                        createdAtMillis = record.createdAtMillis,
                        deletedAtMillis = null,
                    ),
                )
            } catch (error: Throwable) {
                blob.delete()
                throw error
            } finally {
                dek.fill(0)
            }
        }
    }

    /** Flushes [file]'s written bytes to disk before the DB row referencing it commits. */
    private fun fsync(file: File) {
        java.io.RandomAccessFile(file, "rw").use { it.fd.sync() }
    }

    private fun unwrapDek(entity: VaultFileEntity): ByteArray {
        return cipher.decryptBytes(
            payload = CipherPayload(entity.wrappedDekCiphertext, entity.wrappedDekIv),
            aad = DEK_AAD,
        )
    }

    private fun VaultFileEntity.toVaultFile(): VaultFile {
        return VaultFile(
            fileId = fileId,
            name = cipher.decryptString(CipherPayload(nameCiphertext, nameIv), fileId),
            mimeType = cipher.decryptString(CipherPayload(mimeCiphertext, mimeIv), fileId),
            sizeBytes = sizeBytes,
            createdAtMillis = createdAtMillis,
            deletedAtMillis = deletedAtMillis,
        )
    }

    private data class SourceMeta(val name: String, val mimeType: String)

    /** Rejects file descriptors that point inside DayKit's own private app storage (CWE-610). */
    private fun verifyOutsidePrivateData(fd: Int) {
        val resolved = runCatching {
            File(Os.readlink("/proc/self/fd/$fd")).canonicalPath
        }.getOrNull() ?: return
        val blockedDirs = listOfNotNull(
            appContext.applicationInfo.dataDir,
            appContext.applicationInfo.deviceProtectedDataDir,
            appContext.filesDir.parent,
        ).mapNotNull { runCatching { File(it).canonicalPath }.getOrNull() }
        require(blockedDirs.none { dir -> resolved == dir || resolved.startsWith("$dir/") }) {
            "Refusing to import app-private file into File Vault"
        }
    }

    private fun resolveSourceMeta(uri: Uri): SourceMeta {
        val resolver = appContext.contentResolver
        val mimeType = runCatching { resolver.getType(uri) }.getOrNull().orEmpty().ifBlank { GENERIC_MIME_TYPE }
        val fallback = if (mimeType.startsWith("video/")) "video" else "file"
        val name = runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    val col = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (col >= 0 && cursor.moveToFirst()) cursor.getString(col) else null
                }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: fallback
        return SourceMeta(name = name, mimeType = mimeType)
    }

    private fun deleteOriginal(uri: Uri): Boolean {
        val resolver = appContext.contentResolver
        return runCatching {
            // Picker results are document URIs; plain ContentResolver.delete()
            // always throws for those — they require the DocumentsContract API.
            if (DocumentsContract.isDocumentUri(appContext, uri)) {
                DocumentsContract.deleteDocument(resolver, uri)
            } else {
                resolver.delete(uri, null, null) > 0
            }
        }.getOrDefault(false)
    }

    /**
     * Moves a vault file back out into shared storage (the Gallery for media,
     * Downloads otherwise) and deletes it from the vault. The vault entry is
     * removed only after the plaintext is fully written and published.
     */
    suspend fun restoreToGallery(fileId: String): Boolean {
        val entity = dao.getByFileId(fileId) ?: return false
        val name = cipher.decryptString(CipherPayload(entity.nameCiphertext, entity.nameIv), fileId)
        val mimeType = cipher.decryptString(CipherPayload(entity.mimeCiphertext, entity.mimeIv), fileId)
            .ifBlank { GENERIC_MIME_TYPE }
        val resolver = appContext.contentResolver
        val (collection, relativePath) = when {
            mimeType.startsWith("image/") ->
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                    "${Environment.DIRECTORY_PICTURES}/DayKit"
            mimeType.startsWith("video/") ->
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                    "${Environment.DIRECTORY_MOVIES}/DayKit"
            else ->
                MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to
                    "${Environment.DIRECTORY_DOWNLOADS}/DayKit"
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val target = runCatching { resolver.insert(collection, values) }.getOrNull()
            ?: runCatching {
                // Fallback to Downloads if MediaStore rejects an exotic MIME type for Images/Video.
                values.put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/DayKit")
                resolver.insert(MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)
            }.getOrNull()
            ?: return false
        return restoreVaultCopy(
            publish = {
                val out = resolver.openOutputStream(target)
                    ?: error("Could not open destination for restore")
                out.use { if (!exportTo(fileId, it)) error("Vault file missing") }
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                check(resolver.update(target, values, null, null) == 1) { "Could not publish restored file" }
            },
            cleanupSource = { delete(fileId) },
            discardUnpublished = { resolver.delete(target, null, null) },
            cleanupFailed = { android.util.Log.w("VaultRestore", "File restored; vault cleanup will need retry", it) },
        )
    }

    private suspend fun InputStream.copyToCounting(out: OutputStream): Long {
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var total = 0L
        while (true) {
            kotlinx.coroutines.currentCoroutineContext().ensureActive()
            if (total % (1024 * 1024) < buffer.size) check(vaultDir.usableSpace > 64L * 1024 * 1024)
            val read = read(buffer)
            if (read < 0) break
            check(total + read <= 4L * 1024 * 1024 * 1024)
            out.write(buffer, 0, read)
            total += read
        }
        return total
    }

    companion object {
        private const val VAULT_DIR = "vault"
        private const val BLOB_EXTENSION = ".bin"
        private const val DEK_BYTES = 32
        private const val GENERIC_MIME_TYPE = "application/octet-stream"
        private const val DEK_AAD = "daykit.vault.file.dek"
        private val secureRandom = SecureRandom()
    }
}
