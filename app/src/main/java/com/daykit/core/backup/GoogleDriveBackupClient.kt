package com.daykit.core.backup

import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL
import java.time.Instant
import java.util.UUID

class GoogleDriveBackupClient internal constructor(
    private val connectionFor: (URL) -> HttpURLConnection,
) {
    constructor() : this({ it.openConnection() as HttpURLConnection })

    suspend fun listBackups(accessToken: String): List<DriveBackupFile> {
        val folderId = findBackupFolder(accessToken) ?: return emptyList()
        val query = "'$folderId' in parents and trashed = false and " +
            "mimeType = '$BACKUP_MIME_TYPE' and " +
            "appProperties has { key='app' and value='$APP_PROPERTY_VALUE' } and " +
            "appProperties has { key='type' and value='$TYPE_PROPERTY_VALUE' }"
        val fields = "nextPageToken,incompleteSearch,files($FILE_FIELDS)"
        val base = "$DRIVE_FILES_URL?q=${query.urlEncoded()}&fields=${fields.urlEncoded()}&pageSize=100"
        val backups = linkedMapOf<String, DriveBackupFile>()
        val seen = mutableSetOf<String>()
        var token = ""
        do {
            check(seen.add(token)) { "Repeated Drive page" }
            val url = URL(base + if (token.isEmpty()) "" else "&pageToken=${token.urlEncoded()}")
            val response = url.openDriveConnection(accessToken, "GET").readJson()
            check(!response.optBoolean("incompleteSearch")) { "Incomplete Drive listing" }
            val files = response.getJSONArray("files")
            for (index in 0 until files.length()) {
                val item = files.getJSONObject(index)
                if (item.optJSONObject("appProperties")?.optString("type") != TYPE_PROPERTY_VALUE) continue
                val backup = checkNotNull(item.toDriveBackupFile())
                backups[backup.id] = backup
            }
            token = response.optString("nextPageToken")
        } while (token.isNotEmpty())
        return backups.values.sortedByDescending { it.createdAtMillis }
    }

    suspend fun uploadBackup(
        accessToken: String,
        encryptedBackup: String,
        source: DriveBackupSource,
        createdAt: Instant = Instant.now(),
        payloadVersion: Int = DayKitBackupService.PAYLOAD_VERSION,
        retainCount: Int = RETAIN_BACKUP_COUNT,
    ): DriveUploadResult {
        require(retainCount > 0)
        val folderId = findBackupFolder(accessToken) ?: createBackupFolder(accessToken)
        val fileName = BackupFileNames.backupName(
            payloadVersion = payloadVersion,
            createdAt = createdAt,
            source = source,
        )
        val file = createBackupFile(
            accessToken = accessToken,
            folderId = folderId,
            fileName = fileName,
            encryptedBackup = encryptedBackup,
            source = source,
            createdAtMillis = createdAt.toEpochMilli(),
            payloadVersion = payloadVersion,
        )
        check(file.id.isNotBlank() && downloadBackup(accessToken, file.id) == encryptedBackup) {
            "Drive verification failed. Previous backups were kept."
        }
        // Unverified uploads must never displace a good backup, even on a later run.
        val properties = JSONObject().put("type", TYPE_PROPERTY_VALUE)
        val confirmed = URL("$DRIVE_FILES_URL/${file.id.pathEncoded()}?fields=id,appProperties")
            .openDriveConnection(accessToken, "PATCH", "application/json; charset=utf-8")
            .writeJson(JSONObject().put("appProperties", properties))
            .readJson()
        check(confirmed.getString("id") == file.id &&
            confirmed.getJSONObject("appProperties").getString("type") == TYPE_PROPERTY_VALUE)
        val deletedCount = try {
            pruneBackups(accessToken, retainCount, file.id)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // A listing or retention failure does not invalidate a verified upload.
            0
        }
        return DriveUploadResult(file = file, deletedOldBackups = deletedCount)
    }

    suspend fun downloadBackup(accessToken: String, fileId: String): String {
        return URL("$DRIVE_FILES_URL/${fileId.pathEncoded()}?alt=media")
            .openDriveConnection(accessToken, "GET")
            .readTextBody()
    }

    private suspend fun deleteBackup(accessToken: String, fileId: String) {
        URL("$DRIVE_FILES_URL/${fileId.pathEncoded()}")
            .openDriveConnection(accessToken, "DELETE")
            .readTextBody()
    }

    private suspend fun pruneBackups(
        accessToken: String,
        retainCount: Int,
        verifiedId: String,
    ): Int {
        val backups = listBackups(accessToken)
        if (backups.none { it.id == verifiedId }) return 0
        val oldBackups = DriveBackupRetention.backupsToDelete(backups, retainCount)
        if (oldBackups.any { it.id == verifiedId }) return 0
        oldBackups.forEach { deleteBackup(accessToken, it.id) }
        return oldBackups.size
    }

    private fun findBackupFolder(accessToken: String): String? {
        val query = "mimeType = '$DRIVE_FOLDER_MIME_TYPE' and name = '$BACKUP_FOLDER_NAME' and trashed = false"
        val fields = "files(id,name)"
        val url = URL(
            "$DRIVE_FILES_URL?q=${query.urlEncoded()}&fields=${fields.urlEncoded()}&pageSize=1",
        )
        val response = url.openDriveConnection(accessToken, "GET").readJson()
        val files = response.optJSONArray("files") ?: JSONArray()
        return files.optJSONObject(0)?.optString("id")?.takeIf(String::isNotBlank)
    }

    private fun createBackupFolder(accessToken: String): String {
        val metadata = JSONObject()
            .put("name", BACKUP_FOLDER_NAME)
            .put("mimeType", DRIVE_FOLDER_MIME_TYPE)
        val response = URL(DRIVE_FILES_URL)
            .openDriveConnection(accessToken, "POST", "application/json; charset=utf-8")
            .writeJson(metadata)
            .readJson()
        return response.getString("id")
    }

    private fun createBackupFile(
        accessToken: String,
        folderId: String,
        fileName: String,
        encryptedBackup: String,
        source: DriveBackupSource,
        createdAtMillis: Long,
        payloadVersion: Int,
    ): DriveBackupFile {
        val boundary = "daykit-${UUID.randomUUID()}"
        val appProperties = JSONObject()
            .put("app", APP_PROPERTY_VALUE)
            .put("type", "pending")
            .put("payloadVersion", payloadVersion.toString())
            .put("source", source.value)
            .put("createdAtMillis", createdAtMillis.toString())
        val metadata = JSONObject()
            .put("name", fileName)
            .put("mimeType", BACKUP_MIME_TYPE)
            .put("parents", JSONArray().put(folderId))
            .put("appProperties", appProperties)

        val bodyBytes = buildString {
            append("--").append(boundary).append("\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(metadata.toString()).append("\r\n")
            append("--").append(boundary).append("\r\n")
            append("Content-Type: ").append(BACKUP_MIME_TYPE).append("\r\n\r\n")
            append(encryptedBackup).append("\r\n")
            append("--").append(boundary).append("--")
        }.toByteArray(Charsets.UTF_8)

        val connection = URL("$DRIVE_UPLOAD_URL?uploadType=multipart&fields=${FILE_FIELDS.urlEncoded()}")
            .openDriveConnection(accessToken, "POST", "multipart/related; boundary=$boundary")
        connection.doOutput = true
        connection.setFixedLengthStreamingMode(bodyBytes.size)
        connection.outputStream.use { out ->
            out.write(bodyBytes)
        }
        return connection.readJson().toDriveBackupFile()
            ?: DriveBackupFile(
                id = "",
                name = fileName,
                createdAtMillis = createdAtMillis,
                payloadVersion = payloadVersion,
                source = source,
                sizeBytes = null,
            )
    }

    private fun JSONObject.toDriveBackupFile(): DriveBackupFile? {
        val id = optString("id").takeIf(String::isNotBlank) ?: return null
        val name = optString("name").takeIf(String::isNotBlank) ?: return null
        val appProperties = optJSONObject("appProperties")
        val parsedName = BackupFileNames.parse(name)
        val createdAtMillis = appProperties
            ?.optString("createdAtMillis")
            ?.toLongOrNull()
            ?: parsedName?.exportedAtMillis
            ?: optString("createdTime").toInstantMillisOrNull()
            ?: optString("modifiedTime").toInstantMillisOrNull()
            ?: 0L
        val payloadVersion = appProperties
            ?.optString("payloadVersion")
            ?.toIntOrNull()
            ?: parsedName?.version
            ?: DayKitBackupService.PAYLOAD_VERSION
        // appProperties is authoritative; the `-m`/`-a` name marker is the fallback for
        // files whose metadata is missing (copied/re-uploaded outside the app).
        val source = appProperties?.optString("source")
            ?.takeIf(String::isNotBlank)
            ?.let(DriveBackupSource::fromValue)
            ?: parsedName?.source
            ?: DriveBackupSource.Manual
        val sizeBytes = optString("size").toLongOrNull()
        return DriveBackupFile(
            id = id,
            name = name,
            createdAtMillis = createdAtMillis,
            payloadVersion = payloadVersion,
            source = source,
            sizeBytes = sizeBytes,
        )
    }

    private fun URL.openDriveConnection(
        accessToken: String,
        method: String,
        contentType: String? = null,
    ): HttpURLConnection {
        require(protocol == "https") { "Google Drive requests must use HTTPS" }
        return connectionFor(this).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = false
            setRequestProperty("Authorization", "Bearer $accessToken")
            setRequestProperty("Accept", "application/json")
            contentType?.let { setRequestProperty("Content-Type", it) }
        }
    }

    private fun HttpURLConnection.writeJson(json: JSONObject): HttpURLConnection {
        doOutput = true
        OutputStreamWriter(outputStream, Charsets.UTF_8).use { writer ->
            writer.write(json.toString())
        }
        return this
    }

    private fun HttpURLConnection.readJson(): JSONObject {
        val body = readTextBody()
        return JSONObject(body.ifBlank { "{}" })
    }

    private fun HttpURLConnection.readTextBody(): String {
        return try {
            val code = responseCode
            if (code !in 200..299) {
                errorStream?.close()
                // Drive response bodies can contain private file or account details.
                throw DriveRequestException(code)
            }
            inputStream?.use(BackupLimits::readEnvelope).orEmpty()
        } finally {
            disconnect()
        }
    }

    private fun String.urlEncoded(): String = URLEncoder.encode(this, "UTF-8")

    private fun String.pathEncoded(): String = URLEncoder.encode(this, "UTF-8")

    private fun String.toInstantMillisOrNull(): Long? {
        return runCatching { Instant.parse(this).toEpochMilli() }.getOrNull()
    }

    companion object {
        const val RETAIN_BACKUP_COUNT = 3
        const val BACKUP_FOLDER_NAME = "DayKit Backups"
        const val BACKUP_MIME_TYPE = "application/vnd.daykit.backup+json"
        private const val APP_PROPERTY_VALUE = "DayKit"
        private const val TYPE_PROPERTY_VALUE = "backup"
        private const val DRIVE_FOLDER_MIME_TYPE = "application/vnd.google-apps.folder"
        private const val DRIVE_FILES_URL = "https://www.googleapis.com/drive/v3/files"
        private const val DRIVE_UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"
        private const val FILE_FIELDS = "id,name,createdTime,modifiedTime,size,appProperties"
        private const val CONNECT_TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000
    }
}


internal class DriveRequestException(val status: Int) : java.io.IOException(
    when (status) {
        401 -> "Reconnect Google Drive"
        403 -> "Check Drive permissions and available storage"
        404 -> "The Drive file is no longer available"
        429 -> "Drive is busy. Try again later"
        else -> "Drive request failed ($status)"
    },
)
