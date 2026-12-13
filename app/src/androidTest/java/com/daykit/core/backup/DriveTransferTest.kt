package com.daykit.core.backup

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Exercises the production HTTP request sequence without a real account or network access. */
class DriveTransferTest {
    private val folder = """{"files":[{"id":"folder"}]}"""
    private val uploaded = """{"id":"new","name":"new.daykit","appProperties":{"type":"pending"}}"""
    private val promoted = """{"id":"new","appProperties":{"type":"backup"}}"""
    private val data = """{"ciphertext":"test-only"}"""

    private class Drive {
        val methods = mutableListOf<String>()
        val bodies = mutableListOf<String>()
        val paths = mutableListOf<String>()
        val responses = ArrayDeque<Pair<Int, String>>()
        fun reply(body: String, code: Int = 200) { responses.addLast(code to body) }
        val client = GoogleDriveBackupClient { endpoint ->
            assertEquals("www.googleapis.com", endpoint.host)
            val (status, body) = responses.removeFirst()
            object : HttpURLConnection(endpoint) {
                val bytes = ByteArrayOutputStream()
                // Android's concrete HTTPS implementation supports PATCH, but the
                // abstract connection used by this test double rejects it.
                override fun setRequestMethod(value: String) {
                    if (value == "PATCH") method = value else super.setRequestMethod(value)
                }
                override fun connect() = Unit
                override fun usingProxy() = false
                override fun disconnect() = Unit
                override fun getOutputStream() = bytes
                override fun getResponseCode(): Int {
                    assertEquals("Bearer fixture", getRequestProperty("Authorization"))
                    assertFalse(instanceFollowRedirects)
                    methods.add(requestMethod)
                    paths.add(url.toString())
                    bodies.add(bytes.toString("UTF-8"))
                    if (status == 0) throw IOException("Interrupted")
                    return status
                }
                override fun getInputStream() = body.byteInputStream()
                override fun getErrorStream() = body.byteInputStream()
            }
        }
    }

    @Test
    fun androidSupportsDriveMetadataUpdate() {
        val connection = URL("https://www.googleapis.com/drive/v3/files/unused").openConnection() as HttpURLConnection
        try { connection.requestMethod = "PATCH" } finally { connection.disconnect() }
    }

    @Test
    fun interruptedUploadAndHttpErrorsPreservePriorFiles() = runBlocking {
        for (code in listOf(0, 401, 403, 429, 503)) {
            val drive = Drive()
            drive.reply(folder)
            drive.reply("private-server-detail", code)
            val failure = runCatching { drive.client.uploadBackup("fixture", data, DriveBackupSource.Automatic) }.exceptionOrNull()
            assertTrue(failure is IOException)
            assertFalse(failure.toString().contains("private-server-detail"))
            assertEquals(listOf("GET", "POST"), drive.methods)
        }
    }

    @Test
    fun truncatedReadbackAndFailedConfirmationNeverPrune() = runBlocking {
        for (result in listOf("broken", "missing", "patch")) {
            val drive = Drive()
            drive.reply(folder)
            drive.reply(uploaded)
            when (result) {
                "broken" -> drive.reply(data.dropLast(2))
                "missing" -> drive.reply("", 404)
                else -> {
                    drive.reply(data)
                    drive.reply("", 403)
                }
            }
            assertTrue(runCatching { drive.client.uploadBackup("fixture", data, DriveBackupSource.Manual) }.isFailure)
            assertEquals(if (result == "patch") 4 else 3, drive.methods.size)
            assertFalse("DELETE" in drive.methods)
        }
    }

    private fun verified() = Drive().apply {
        reply(folder)
        reply(uploaded)
        reply(data)
        reply(promoted)
        reply(folder)
    }

    private fun record(id: String, time: Int, type: String = "backup") =
        """{"id":"$id","name":"$id.daykit","appProperties":{"createdAtMillis":"$time","type":"$type"}}"""

    @Test
    fun rotationRequiresCompleteListingAndKeepsNewUpload() = runBlocking {
        val others = (2..5).joinToString(",") { record("old$it", it) }
        for (listing in listOf(
            """{"files":[$others]}""",
            """{"files":[${record("new", 1)},$others]}""",
            """{"incompleteSearch":true,"files":[${record("new", 6)},$others]}""",
        )) {
            val drive = verified()
            drive.reply(listing)
            assertEquals(0, drive.client.uploadBackup("fixture", data, DriveBackupSource.Automatic).deletedOldBackups)
            assertFalse("DELETE" in drive.methods)
        }
    }

    @Test
    fun onlyVerifiedFilesCountAcrossPages() = runBlocking {
        val drive = verified()
        drive.reply("""{"nextPageToken":"page2","files":[${record("new", 5)},${record("pending", 6, "pending")},${record("a", 4)}]}""")
        drive.reply("""{"files":[${record("b", 3)},${record("c", 2)}]}""")
        drive.reply("", 204)
        val result = drive.client.uploadBackup("fixture", data, DriveBackupSource.Manual)
        assertEquals(1, result.deletedOldBackups)
        assertEquals(listOf("GET", "POST", "GET", "PATCH", "GET", "GET", "GET", "DELETE"), drive.methods)
        assertTrue(drive.bodies[1].contains("\"type\":\"pending\""))
        assertEquals("backup", JSONObject(drive.bodies[3]).getJSONObject("appProperties").getString("type"))
        assertTrue(drive.paths[6].contains("pageToken=page2"))
        assertTrue(drive.paths.last().endsWith("/c"))
    }
}
