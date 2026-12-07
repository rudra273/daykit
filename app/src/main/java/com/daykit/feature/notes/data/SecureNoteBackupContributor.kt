package com.daykit.feature.notes.data

import android.util.Base64
import com.daykit.core.backup.BackupContributor
import com.daykit.core.backup.BackupLimits
import org.json.JSONArray
import org.json.JSONObject

class SecureNoteBackupContributor(
    private val repository: SecureNoteRepository,
) : BackupContributor {
    override val toolKey: String = "secure_notes"
    // Keep schemaVersion = 1 with optional `images` array so older and newer backups stay mutually compatible.
    override val schemaVersion: Int = 1

    override suspend fun exportJson(): JSONObject {
        val exportedNotes = repository.exportRecords()
        val records = JSONArray()
        exportedNotes.forEach { record ->
            records.put(
                JSONObject()
                    .put("noteId", record.noteId)
                    .put("title", record.title)
                    .put("content", record.content)
                    .put("labels", record.labels)
                    .put("version", record.version)
                    .put("createdAtMillis", record.createdAtMillis)
                    .put("updatedAtMillis", record.updatedAtMillis),
            )
        }
        val exportedImages = repository.exportImagesForBackup(exportedNotes.map { it.noteId }.toSet())
        val images = JSONArray()
        try {
            exportedImages.forEach { image ->
                images.put(
                    JSONObject()
                        .put("imageId", image.imageId)
                        .put("noteId", image.noteId)
                        .put("position", image.position)
                        .put("createdAtMillis", image.createdAtMillis)
                        .put("bytes", Base64.encodeToString(image.bytes, Base64.NO_WRAP)),
                )
            }
        } finally {
            exportedImages.forEach { it.bytes.fill(0) }
        }
        return JSONObject()
            .put("records", records)
            .put("images", images)
    }

    override suspend fun importJson(payload: JSONObject) {
        val records = payload.getJSONArray("records")
        val parsed = buildList {
            for (index in 0 until records.length()) {
                val record = records.getJSONObject(index)
                add(
                    SecureNoteBackupRecord(
                        noteId = record.getString("noteId"),
                        title = record.getString("title"),
                        content = record.getString("content"),
                        labels = record.getString("labels"),
                        version = record.getInt("version"),
                        createdAtMillis = record.getLong("createdAtMillis"),
                        updatedAtMillis = record.getLong("updatedAtMillis"),
                    ),
                )
            }
        }
        repository.importRecords(parsed)

        val imagesJson = payload.optJSONArray("images") ?: return
        val decodedSizes = mutableListOf<Long>()
        for (index in 0 until imagesJson.length()) {
            val row = imagesJson.getJSONObject(index)
            decodedSizes += BackupLimits.decodedBase64Size(row.getString("bytes"))
        }
        BackupLimits.checkVaultSizes(decodedSizes)
        val parsedImages = mutableListOf<SecureNoteImageBackupRecord>()
        try {
            for (index in 0 until imagesJson.length()) {
                val row = imagesJson.getJSONObject(index)
                parsedImages += SecureNoteImageBackupRecord(
                    imageId = row.getString("imageId"),
                    noteId = row.getString("noteId"),
                    position = row.optInt("position", index),
                    createdAtMillis = row.optLong("createdAtMillis", System.currentTimeMillis()),
                    bytes = Base64.decode(row.getString("bytes"), Base64.NO_WRAP),
                )
            }
            repository.importImages(parsedImages)
        } finally {
            parsedImages.forEach { it.bytes.fill(0) }
        }
    }
}
