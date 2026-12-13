package com.daykit.feature.notes.data

import com.daykit.core.backup.BackupLimits
import com.daykit.core.backup.BackupSizeException
import com.daykit.core.data.RecentlyDeleted
import com.daykit.core.security.CipherPayload
import com.daykit.core.security.SensitiveDataLockedException
import com.daykit.core.security.ValueCipher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.util.UUID

class SecureNoteRepository(
    private val dao: SecureNoteDao,
    private val cipher: ValueCipher,
    private val unlockedFlow: Flow<Boolean> = flowOf(true),
) {
    fun observeNotes(): Flow<List<SecureNote>> {
        return combine(dao.observeAll(), unlockedFlow) { entities, unlocked ->
            if (!unlocked) {
                emptyList()
            } else {
                entities.mapNotNull { entity -> entity.toDomainOrThrowIfLocked() }
            }
        }.catch { error ->
            // See KeyStoreRepository.observeEntries: swallow the locked-key race
            // instead of crashing while the unlock gate takes over.
            if (error is SensitiveDataLockedException) emit(emptyList()) else throw error
        }
    }

    suspend fun addNote(title: String, content: String, labels: String): String {
        val cleanTitle = title.trim()
        val cleanContent = content.trim()
        require(cleanTitle.isNotBlank() || cleanContent.isNotBlank()) { "Note cannot be empty" }
        val now = System.currentTimeMillis()
        val noteId = UUID.randomUUID().toString()
        dao.upsert(
            encryptedEntity(
                id = 0,
                noteId = noteId,
                title = cleanTitle,
                content = cleanContent,
                labels = cleanLabels(labels),
                version = INITIAL_VERSION,
                createdAtMillis = now,
                updatedAtMillis = now,
            ),
        )
        return noteId
    }

    suspend fun updateNote(noteId: String, title: String, content: String, labels: String) {
        val existing = dao.getByNoteId(noteId) ?: return
        val cleanTitle = title.trim()
        val cleanContent = content.trim()
        require(cleanTitle.isNotBlank() || cleanContent.isNotBlank()) { "Note cannot be empty" }
        dao.upsert(
            encryptedEntity(
                id = existing.id,
                noteId = existing.noteId,
                title = cleanTitle,
                content = cleanContent,
                labels = cleanLabels(labels),
                version = existing.version + 1,
                createdAtMillis = existing.createdAtMillis,
                updatedAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    /** Moves the note to Recently deleted; it stays encrypted and can be restored. */
    suspend fun deleteNote(noteId: String) {
        dao.setDeletedAt(noteId, System.currentTimeMillis())
    }

    suspend fun restoreNote(noteId: String) {
        dao.setDeletedAt(noteId, null)
    }

    /** Permanently removes the note and its images. */
    suspend fun deleteNoteForever(noteId: String) {
        dao.deleteImagesForNote(noteId)
        dao.deleteByNoteId(noteId)
    }

    fun observeTrash(): Flow<List<SecureNote>> {
        return combine(dao.observeTrash(), unlockedFlow) { entities, unlocked ->
            if (!unlocked) {
                emptyList()
            } else {
                entities.mapNotNull { entity -> entity.toDomainOrThrowIfLocked() }
            }
        }.catch { error ->
            if (error is SensitiveDataLockedException) emit(emptyList()) else throw error
        }
    }

    suspend fun emptyTrash() {
        dao.trashedIds().forEach { deleteNoteForever(it) }
    }

    /** Purges notes past the retention window. Needs no key, so it can run before unlock. */
    suspend fun purgeExpiredTrash(nowMillis: Long = System.currentTimeMillis()) {
        dao.trashedBefore(RecentlyDeleted.purgeCutoff(nowMillis)).forEach { deleteNoteForever(it) }
    }

    /** Emits the decrypted images for every live note, keyed by noteId. */
    fun observeImagesByNote(): Flow<Map<String, List<SecureNoteImage>>> {
        return combine(dao.observeAllImages(), unlockedFlow) { entities, unlocked ->
            if (!unlocked) {
                emptyMap()
            } else {
                entities.mapNotNull { it.toImageOrThrowIfLocked() }
                    .groupBy { it.noteId }
            }
        }.catch { error ->
            if (error is SensitiveDataLockedException) emit(emptyMap()) else throw error
        }
    }

    /** Count of images attached to live notes without loading image BLOBs into RAM. */
    suspend fun countLiveImages(): Int = dao.countLiveImages()

    suspend fun getImages(noteId: String): List<SecureNoteImage> {
        return dao.getImagesForNote(noteId).mapNotNull { it.toImageOrThrowIfLocked() }
    }

    suspend fun addImage(noteId: String, bytes: ByteArray) {
        require(bytes.isNotEmpty()) { "Image is empty" }
        val imageId = UUID.randomUUID().toString()
        val payload = imageCipher(noteId, imageId).encryptBytes(bytes, aad = AAD_IMAGE)
        val nextPosition = dao.maxImagePosition(noteId) + 1
        dao.upsertImage(
            SecureNoteImageEntity(
                id = 0,
                imageId = imageId,
                noteId = noteId,
                imageCiphertext = payload.ciphertext,
                imageIv = payload.iv,
                position = nextPosition,
                createdAtMillis = System.currentTimeMillis(),
            ),
        )
    }

    suspend fun deleteImage(imageId: String) {
        dao.deleteImageById(imageId)
    }

    private fun SecureNoteImageEntity.toImageOrThrowIfLocked(): SecureNoteImage? {
        val result = runCatching {
            SecureNoteImage(
                imageId = imageId,
                noteId = noteId,
                bytes = imageCipher(noteId, imageId).decryptBytes(CipherPayload(imageCiphertext, imageIv), aad = AAD_IMAGE),
                position = position,
                createdAtMillis = createdAtMillis,
            )
        }
        val error = result.exceptionOrNull()
        if (error is SensitiveDataLockedException) throw error
        return result.getOrNull()
    }

    /** Returns every live note, propagating [SensitiveDataLockedException] so exports never write empty backups. */
    suspend fun exportRecords(): List<SecureNoteBackupRecord> {
        return dao.getAll().map { entity -> checkNotNull(entity.toDomainOrThrowIfLocked()) { "An encrypted note could not be read. Backup stopped." } }
            .map { note ->
                SecureNoteBackupRecord(
                    noteId = note.noteId,
                    title = note.title,
                    content = note.content,
                    labels = note.labels,
                    version = note.version,
                    createdAtMillis = note.createdAtMillis,
                    updatedAtMillis = note.updatedAtMillis,
                )
            }
    }

    /**
     * Exports all attachments for the selected notes or fails the backup.
     */
    suspend fun exportImagesForBackup(noteIds: Set<String>): List<SecureNoteImageBackupRecord> {
        var remaining = BackupLimits.MAX_VAULT_BYTES.toLong()
        val images = mutableListOf<SecureNoteImageBackupRecord>()
        try {
            for (noteId in noteIds) {
                for (entity in dao.getImagesForNote(noteId)) {
                    val image = checkNotNull(entity.toImageOrThrowIfLocked()) {
                        "A Secure Note image could not be read. The backup was not created."
                    }
                    if (image.bytes.size.toLong() > remaining) {
                        image.bytes.fill(0)
                        throw BackupSizeException(
                            "Secure Note images exceed the 4 MiB backup limit. No backup was created.",
                        )
                    }
                    remaining -= image.bytes.size.toLong()
                    images += SecureNoteImageBackupRecord(
                        imageId = image.imageId,
                        noteId = image.noteId,
                        bytes = image.bytes,
                        position = image.position,
                        createdAtMillis = image.createdAtMillis,
                    )
                }
            }
            return images
        } catch (error: Throwable) {
            images.forEach { it.bytes.fill(0) }
            throw error
        }
    }

    suspend fun importRecords(records: List<SecureNoteBackupRecord>) {
        records.forEach { record ->
            val existing = dao.getByNoteId(record.noteId)
            if (existing == null ||
                existing.deletedAtMillis != null ||
                record.updatedAtMillis > existing.updatedAtMillis
            ) {
                dao.upsert(
                    encryptedEntity(
                        id = existing?.id ?: 0,
                        noteId = record.noteId,
                        title = record.title,
                        content = record.content,
                        labels = cleanLabels(record.labels),
                        version = record.version,
                        createdAtMillis = record.createdAtMillis,
                        updatedAtMillis = record.updatedAtMillis,
                    ),
                )
            }
        }
    }

    suspend fun importImages(images: List<SecureNoteImageBackupRecord>) {
        images.forEach { image ->
            if (image.bytes.isEmpty()) return@forEach
            if (dao.getImageById(image.imageId) != null) return@forEach
            val payload = imageCipher(image.noteId, image.imageId).encryptBytes(image.bytes, aad = AAD_IMAGE)
            dao.upsertImage(
                SecureNoteImageEntity(
                    id = 0,
                    imageId = image.imageId,
                    noteId = image.noteId,
                    imageCiphertext = payload.ciphertext,
                    imageIv = payload.iv,
                    position = image.position,
                    createdAtMillis = image.createdAtMillis,
                ),
            )
        }
    }

    private fun encryptedEntity(
        id: Long,
        noteId: String,
        title: String,
        content: String,
        labels: String,
        version: Int,
        createdAtMillis: Long,
        updatedAtMillis: Long,
    ): SecureNoteEntity {
        val cipher = com.daykit.core.security.RecordCipher(this.cipher, noteId)
        val titlePayload = cipher.encryptString(title, aad = AAD_TITLE)
        val contentPayload = cipher.encryptString(content, aad = AAD_CONTENT)
        val labelsPayload = cipher.encryptString(labels, aad = AAD_LABELS)
        return SecureNoteEntity(
            id = id,
            noteId = noteId,
            titleCiphertext = titlePayload.ciphertext,
            titleIv = titlePayload.iv,
            contentCiphertext = contentPayload.ciphertext,
            contentIv = contentPayload.iv,
            labelsCiphertext = labelsPayload.ciphertext,
            labelsIv = labelsPayload.iv,
            version = version,
            createdAtMillis = createdAtMillis,
            updatedAtMillis = updatedAtMillis,
        )
    }

    private fun SecureNoteEntity.toDomainOrThrowIfLocked(): SecureNote? {
        val result = runCatching {
            val cipher = com.daykit.core.security.RecordCipher(cipher, noteId)
            SecureNote(
                id = id,
                noteId = noteId,
                title = cipher.decryptString(CipherPayload(titleCiphertext, titleIv), aad = AAD_TITLE),
                content = cipher.decryptString(CipherPayload(contentCiphertext, contentIv), aad = AAD_CONTENT),
                labels = cipher.decryptString(CipherPayload(labelsCiphertext, labelsIv), aad = AAD_LABELS),
                version = version,
                createdAtMillis = createdAtMillis,
                updatedAtMillis = updatedAtMillis,
                deletedAtMillis = deletedAtMillis,
            )
        }
        val error = result.exceptionOrNull()
        if (error is SensitiveDataLockedException) throw error
        return result.getOrNull()
    }

    private fun imageCipher(note: String, image: String) =
        com.daykit.core.security.RecordCipher(cipher, "${note.length}/$note/$image")

    private fun cleanLabels(labels: String): String {
        return labels.split(",")
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(", ")
    }

    private companion object {
        const val INITIAL_VERSION = 1
        const val AAD_TITLE = "secure_notes.note.title"
        const val AAD_CONTENT = "secure_notes.note.content"
        const val AAD_LABELS = "secure_notes.note.labels"
        const val AAD_IMAGE = "secure_notes.note.image"
    }
}

data class SecureNoteBackupRecord(
    val noteId: String,
    val title: String,
    val content: String,
    val labels: String,
    val version: Int,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
)

data class SecureNoteImageBackupRecord(
    val imageId: String,
    val noteId: String,
    val bytes: ByteArray,
    val position: Int,
    val createdAtMillis: Long,
)
