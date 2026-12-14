package com.daykit.core.backup

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import java.io.File
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.daykit.core.data.DayKitDatabase
import com.daykit.core.security.PasswordHasher
import com.daykit.core.security.SessionValueCipher
import com.daykit.feature.dayflow.data.DayflowBackupContributor
import com.daykit.feature.dayflow.data.DayflowRepository
import com.daykit.feature.expense.data.ExpenseBackupContributor
import com.daykit.feature.expense.data.ExpenseRepository
import com.daykit.feature.habit.data.HabitBackupContributor
import com.daykit.feature.habit.data.HabitRepository
import com.daykit.feature.keystore.data.KeyStoreBackupContributor
import com.daykit.feature.keystore.data.KeyStoreRepository
import com.daykit.feature.notes.data.SecureNoteBackupContributor
import com.daykit.feature.notes.data.SecureNoteRepository
import com.daykit.feature.reminder.data.ReminderBackupContributor
import com.daykit.feature.reminder.data.ReminderRepository
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.security.SecureRandom

/**
 * Export → encrypt → decrypt → import through the real [DayKitBackupService],
 * [BackupCrypto] and repositories, into a second empty database, and checks that
 * every section comes back identical. This is the test that catches a field
 * dropped from one side of a contributor, or a section silently skipped.
 *
 * Both databases are in-memory and use their own random session key, so running
 * this on a phone never touches the real DayKit data. Preferences, the recovery
 * journal and vault files use a separate context for each installation.
 */
@RunWith(AndroidJUnit4::class)
class BackupRoundTripTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val crypto = BackupCrypto(PasswordHasher())
    private lateinit var source: Install
    private lateinit var target: Install

    @Before
    fun setUp() {
        source = Install()
        target = Install()
    }

    @After
    fun tearDown() {
        source.db.close()
        target.db.close()
        source.root.deleteRecursively()
        target.root.deleteRecursively()
    }

    @Test
    fun everySectionSurvivesAFullEncryptedRoundTrip() = runBlocking {
        source.seed()
        val before = source.exportSections()
        before.forEach { (key, section) ->
            assertTrue("fixture for $key exported nothing", section.toString().length > 40)
        }

        val backup = source.service.exportEncrypted(PASSWORD.toCharArray(), source.toolKeys)
        assertFalse("backup leaked plaintext", backup.contains("correct horse"))

        val preview = target.restore.verify(backup, PASSWORD.toCharArray())
        assertEquals(source.toolKeys, preview.counts.map { it.tool }.toSet())
        assertTrue(preview.counts.all { it.total == it.added })
        assertTrue(target.db.keyStoreEntryDao().getAll().isEmpty())
        assertTrue(target.restore.restore(preview, false))
        assertTrue(runCatching { target.restore.restore(preview, false) }.isFailure)

        val after = target.exportSections()
        before.forEach { (key, section) ->
            assertEquals("$key changed in the round trip", canonical(section), canonical(after[key]))
        }
    }

    @Test
    fun unreadableEntryStopsExport() = runBlocking {
        source.seed()
        val dao = source.db.keyStoreEntryDao()
        val row = dao.getAll().first()
        dao.upsert(row.copy(valueCiphertext = byteArrayOf(1)))
        assertTrue(runCatching { source.service.exportEncrypted(PASSWORD.toCharArray(), source.toolKeys) }.isFailure)
    }

    @Test
    fun restoringTwiceDoesNotDuplicateRecords() = runBlocking {
        source.seed()
        val backup = source.service.exportEncrypted(PASSWORD.toCharArray(), source.toolKeys)
        target.applyBackup(backup, PASSWORD.toCharArray())
        val once = target.exportSections()
        target.applyBackup(backup, PASSWORD.toCharArray())
        val twice = target.exportSections()
        once.forEach { (key, section) -> assertEquals("$key duplicated on re-import", canonical(section), canonical(twice[key])) }
    }

    @Test
    fun exportFailsInsteadOfDroppingImagesOverTheLimit() = runBlocking {
        val image = ByteArray(BackupLimits.MAX_VAULT_BYTES / 4)
        repeat(4) { index ->
            val noteId = source.notes.addNote("Note $index", "", "")
            source.notes.addImage(noteId, image)
        }
        val notesOnly = setOf(BackupToolKeys.NOTES)
        val backup = source.service.exportEncrypted(PASSWORD.toCharArray(), notesOnly)
        target.applyBackup(backup, PASSWORD.toCharArray())
        assertEquals(4, target.notes.countLiveImages())

        val extraNote = source.notes.addNote("One more note", "", "")
        source.notes.addImage(extraNote, byteArrayOf(1))
        try {
            source.service.exportEncrypted(PASSWORD.toCharArray(), notesOnly)
            fail("A backup that would lose an image succeeded")
        } catch (error: BackupSizeException) {
            assertTrue(error.message.orEmpty().contains("Secure Note images"))
        }
        assertEquals(5, source.notes.countLiveImages())
    }

    @Test
    fun aNewerSectionPreventsPartialRestore() = runBlocking {
        source.seed()
        val newerContributors = source.contributors.map { contributor ->
            if (contributor.toolKey != BackupToolKeys.NOTES) contributor
            else object : BackupContributor by contributor {
                override val schemaVersion = contributor.schemaVersion + 1
            }
        }
        val backup = DayKitBackupService(crypto, newerContributors)
            .exportEncrypted(PASSWORD.toCharArray(), source.toolKeys)
        assertTrue(runCatching { target.applyBackup(backup, PASSWORD.toCharArray()) }.exceptionOrNull() is RestoreIncompatible)
        assertTrue(target.db.keyStoreEntryDao().getAll().isEmpty())
    }

    @Test
    fun unknownSectionsPreventRestore() = runBlocking {
        source.seed()
        val backup = source.service.exportEncrypted(PASSWORD.toCharArray(), source.toolKeys)
        val payload = crypto.decrypt(JSONObject(backup), PASSWORD.toCharArray())
        payload.getJSONObject("tools").put("future", JSONObject())
        val future = crypto.encrypt(payload, PASSWORD.toCharArray()).toString()
        assertTrue(runCatching { target.applyBackup(future, PASSWORD.toCharArray()) }.exceptionOrNull() is RestoreIncompatible)
        assertTrue(target.db.keyStoreEntryDao().getAll().isEmpty())
    }

    @Test
    fun excludedToolsAreNotExported() = runBlocking {
        source.seed()
        val backup = source.service.exportEncrypted(PASSWORD.toCharArray(), setOf(BackupToolKeys.KEY_STORE))
        target.applyBackup(backup, PASSWORD.toCharArray())
        assertEquals(1, target.db.keyStoreEntryDao().getAll().size)
        assertEquals(0, target.exportSections().getValue(BackupToolKeys.NOTES).getJSONArray("records").length())
    }

    @Test
    fun trashedItemsAreLeftOutOfTheBackup() = runBlocking {
        source.seed()
        source.notes.deleteNote("7d0a4f0e-2b8b-4d5e-8a4c-3f1e2d6c7b02")
        val backup = source.service.exportEncrypted(PASSWORD.toCharArray(), source.toolKeys)
        target.applyBackup(backup, PASSWORD.toCharArray())
        assertEquals(0, target.exportSections().getValue(BackupToolKeys.NOTES).getJSONArray("records").length())
        assertEquals(1, target.exportSections().getValue(BackupToolKeys.KEY_STORE).getJSONArray("records").length())
    }

    @Test
    fun invalidBackupsLeaveExistingDataUntouched() = runBlocking {
        source.seed()
        target.seed()
        target.notes.deleteNote("7d0a4f0e-2b8b-4d5e-8a4c-3f1e2d6c7b02")
        val before = target.exportSections().mapValues { canonical(it.value) }
        val backup = source.service.exportEncrypted(PASSWORD.toCharArray(), source.toolKeys)
        val damaged = JSONObject(backup)
        val text = damaged.getString("ciphertext")
        damaged.put("ciphertext", (if (text.first() == 'A') "B" else "A") + text.drop(1))
        val payload = crypto.decrypt(JSONObject(backup), PASSWORD.toCharArray())
        payload.getJSONObject("inventory").put("entryId", JSONArray())
        val mismatch = crypto.encrypt(payload, PASSWORD.toCharArray()).toString()
        for (bad in listOf(backup.take(backup.length / 2), damaged.toString(), mismatch)) {
            val password = PASSWORD.toCharArray()
            assertTrue(runCatching { target.applyBackup(bad, password) }.isFailure)
            assertTrue(password.all { it == '\u0000' })
            assertEquals(before, target.exportSections().mapValues { canonical(it.value) })
        }
    }

    @Test
    fun olderBackupWithoutInventoryStillRestores() = runBlocking {
        source.seed()
        val backup = source.service.exportEncrypted(PASSWORD.toCharArray(), source.toolKeys)
        val payload = crypto.decrypt(JSONObject(backup), PASSWORD.toCharArray())
        payload.remove("inventory")
        val legacy = crypto.encrypt(payload, PASSWORD.toCharArray()).toString()
        target.applyBackup(legacy, PASSWORD.toCharArray())
        assertEquals(source.exportSections().mapValues { canonical(it.value) },
            target.exportSections().mapValues { canonical(it.value) })
    }

    @Test
    fun aWrongPasswordRestoresNothing() = runBlocking {
        source.seed()
        val backup = source.service.exportEncrypted(PASSWORD.toCharArray(), source.toolKeys)
        try {
            target.applyBackup(backup, "wrong password".toCharArray())
            fail("import with the wrong password succeeded")
        } catch (_: Exception) {
        }
        assertEquals(0, target.exportSections().getValue(BackupToolKeys.KEY_STORE).getJSONArray("records").length())
    }

    @Test
    fun previewProtectsChangedAndDeletedNotesAndRejectsStalePlans() = runBlocking {
        source.seed()
        val id = "7d0a4f0e-2b8b-4d5e-8a4c-3f1e2d6c7b02"
        val backup = source.service.exportEncrypted(PASSWORD.toCharArray(), source.toolKeys)
        val stale = target.restore.verify(backup, PASSWORD.toCharArray())
        target.seed()
        target.notes.updateNote(id, "Newer", "local content", "")
        assertTrue(runCatching { target.restore.restore(stale, false) }.exceptionOrNull() is RestoreChanged)
        target.applyBackup(backup, PASSWORD.toCharArray())
        assertEquals("Newer", target.notes.exportRecords().single().title)
        target.notes.deleteNote(id)
        target.applyBackup(backup, PASSWORD.toCharArray())
        assertTrue(target.notes.exportRecords().isEmpty())
    }

    @Test
    fun checksStorageAndSessionAtApply() = runBlocking {
        source.seed()
        val backup = source.service.exportEncrypted(PASSWORD.toCharArray(), source.toolKeys)
        val preview = target.restore.verify(backup, PASSWORD.toCharArray())
        target.freeSpace = 0
        assertTrue(runCatching { target.restore.restore(preview, false) }.exceptionOrNull() is BackupSizeException)
        target.freeSpace = Long.MAX_VALUE
        target.version++
        assertTrue(runCatching { target.restore.restore(preview, false) }.isFailure)
        preview.close()
        assertTrue(target.db.keyStoreEntryDao().getAll().isEmpty())
    }

    @Test
    fun trialAndInterruptedPublishLeaveVaultPreferencesAndDatabaseUntouched() = runBlocking {
        source.seed()
        val backup = source.service.exportEncrypted(PASSWORD.toCharArray(), source.toolKeys)
        val payload = crypto.decrypt(JSONObject(backup), PASSWORD.toCharArray())
        payload.remove("inventory")
        val tools = payload.getJSONObject("tools")
        fun add(key: String, data: JSONObject) {
            tools.put(key, JSONObject().put("schemaVersion", 1).put("payload", data))
        }
        add(BackupToolKeys.VAULT, JSONObject().put("files", JSONArray().put(JSONObject()
            .put("fileId", java.util.UUID.randomUUID().toString()).put("name", "test.bin")
            .put("mimeType", "application/octet-stream").put("createdAtMillis", T1).put("bytes", "AQID"))))
        add(BackupToolKeys.APP_LOCK, JSONObject().put("apps", JSONArray().put(JSONObject()
            .put("packageName", "org.example.test").put("label", "Test"))))
        val data = crypto.encrypt(payload, PASSWORD.toCharArray()).toString()
        val cache = com.daykit.feature.applock.data.LockedPackageCache(target.isolated)
        val vault = File(target.root, "vault")
        val preview = target.restore.verify(data, PASSWORD.toCharArray())
        assertTrue(cache.getPackages().isNullOrEmpty())
        assertFalse(vault.exists())
        target.lockDuringPublish = true
        assertTrue(runCatching { target.restore.restore(preview, false) }.exceptionOrNull() is com.daykit.core.security.SensitiveDataLockedException)
        assertTrue(cache.getPackages().isNullOrEmpty())
        assertTrue(vault.listFiles().isNullOrEmpty())
        assertFalse(target.journal.pending())
        assertTrue(target.db.keyStoreEntryDao().getAll().isEmpty())
        target.lockDuringPublish = false
        target.applyBackup(data, PASSWORD.toCharArray())
        assertEquals(setOf("org.example.test"), cache.getPackages())
        assertEquals(1, vault.listFiles()?.size)
        assertFalse(target.journal.pending())
    }

    @Test
    fun startupRecoveryUsesDurableCommitMarker() = runBlocking {
        val prefs = target.isolated.getSharedPreferences("test", 0)
        prefs.edit().putLong("test", 42L).commit()
        for (commit in listOf(false, true)) {
            RestoreWorkspace(target.isolated, true).use { workspace ->
                workspace.getSharedPreferences("test", 0).edit().putLong("test", 12L).commit()
                val result = runCatching {
                    target.db.withTransaction {
                        target.journal.publish(target.db, workspace)
                        if (!commit) error("simulated interruption")
                    }
                }
                assertEquals(commit, result.isSuccess)
                assertTrue(target.journal.pending())
                target.journal.recover(target.db)
                assertEquals(if (commit) 12L else 42L, prefs.getLong("test", 0L))
                assertFalse(target.journal.pending())
            }
        }
    }

    @Test
    fun toolPreferencesRequireOptInAndFocusIsVerified() = runBlocking {
        source.seed()
        val raw = source.service.exportEncrypted(PASSWORD.toCharArray(), source.toolKeys)
        val payload = crypto.decrypt(JSONObject(raw), PASSWORD.toCharArray())
        val tools = payload.getJSONObject("tools")
        tools.put(BackupToolKeys.APP_PREFERENCES, JSONObject().put("schemaVersion", 1).put("payload",
            JSONObject().put("theme", "DARK").put("haptics", true).put("expenseWidget", true)
                .put("habitWidget", false).put("currency", "INR").put("homeHiddenTools", JSONArray().put("test"))))
        tools.put(BackupToolKeys.EVENT_LIGHT, JSONObject().put("schemaVersion", 2).put("payload",
            JSONObject().put("thicknessDp", 8).put("colorTemp", 0.7)))
        tools.put(BackupToolKeys.FOCUS, JSONObject().put("schemaVersion", 2).put("payload",
            JSONObject().put("groups", JSONArray().put(JSONObject().put("groupId", "group").put("name", "Focus")))
                .put("blocks", JSONArray().put(JSONObject().put("packageName", "org.example.expired").put("lockUntilMillis", 1L)))))
        val data = crypto.encrypt(payload, PASSWORD.toCharArray()).toString()
        val prefs = target.isolated.getSharedPreferences("app_prefs", 0)
        prefs.edit().putString("theme_mode", "LIGHT").commit()
        val preview = target.restore.verify(data, PASSWORD.toCharArray())
        assertEquals(1, preview.counts.single { it.tool == BackupToolKeys.FOCUS }.added)
        assertEquals("LIGHT", prefs.getString("theme_mode", null))
        assertTrue(target.restore.restore(preview, false))
        assertEquals("LIGHT", prefs.getString("theme_mode", null))
        assertTrue(target.restore.restore(target.restore.verify(data, PASSWORD.toCharArray()), true))
        assertEquals("DARK", prefs.getString("theme_mode", null))
        assertEquals(setOf("test"), prefs.getStringSet("home_hidden_tools", null))
        assertTrue(target.db.focusGroupDao().getGroup("group") != null)
        assertFalse(target.journal.pending())
    }

    @Test
    fun billMonthAndActiveTimerSurviveDifferentIncomingIds() = runBlocking {
        source.seed()
        val db = target.db
        val change = source.db.expenseDao().getAllBillAmounts().single()
        db.expenseDao().upsertBillAmount(change.copy(id = 0, changeId = "local", amountMinor = 5L))
        val session = source.db.dayflowDao().getSessions().single().copy(state = "paused", finishedAtMillis = null)
        source.db.dayflowDao().upsertSession(session)
        db.dayflowDao().upsertSession(session.copy(id = "local", startedAtMillis = T1 - 1000))
        val backup = source.service.exportEncrypted(PASSWORD.toCharArray(), source.toolKeys)
        target.applyBackup(backup, PASSWORD.toCharArray())
        assertEquals(5L, db.expenseDao().getAllBillAmounts().single().amountMinor)
        assertEquals("local", db.dayflowDao().getActiveSession()?.id)
    }

    @Test
    fun encryptedDatabaseReopensAndRecoversWithAndroidKeystore() = runBlocking {
        System.loadLibrary("sqlcipher")
        val name = "restore-fixture-" + java.util.UUID.randomUUID()
        val hardware = com.daykit.core.security.AndroidKeyStoreCrypto(name)
        val settings = com.daykit.core.security.SensitiveValueCipher(hardware)
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val records = SessionValueCipher { key.copyOf() }
        fun open() = Room.databaseBuilder(context, DayKitDatabase::class.java, name)
            .openHelperFactory(net.zetetic.database.sqlcipher.SupportOpenHelperFactory(key.copyOf())).build()
        try {
            source.seed()
            val data = source.service.exportEncrypted(PASSWORD.toCharArray(), source.toolKeys)
            val db = open()
            try {
                val restore = RestoreCoordinator(target.isolated, db, source.service, records, settings, { 1L })
                assertTrue(restore.restore(restore.verify(data, PASSWORD.toCharArray()), false))
                RestoreWorkspace(target.isolated, true).use { workspace ->
                    workspace.getSharedPreferences("fixture", 0).edit().putString("value", "new").commit()
                    db.withTransaction { RestoreJournal(target.isolated, settings).publish(db, workspace) }
                }
            } finally { db.close() }
            val reopened = open()
            try {
                val journal = RestoreJournal(target.isolated, com.daykit.core.security.SensitiveValueCipher(
                    com.daykit.core.security.AndroidKeyStoreCrypto(name)))
                assertTrue(journal.pending())
                journal.recover(reopened)
                assertFalse(journal.pending())
                assertEquals("new", target.isolated.getSharedPreferences("fixture", 0).getString("value", null))
                assertEquals(source.notes.exportRecords(), SecureNoteRepository(reopened.secureNoteDao(), records).exportRecords())
                assertEquals(1, reopened.keyStoreEntryDao().getAll().size)
            } finally { reopened.close() }
        } finally {
            hardware.deleteKey()
            key.fill(0)
            context.deleteDatabase(name)
        }
    }

    @Test
    fun legacyV1EventLightBackupStillVerifiesAndRestores() = runBlocking {
        val target = Install()
        try {
            val payload = JSONObject()
                .put("formatVersion", 1)
                .put("exportedAtMillis", 1_700_000_000_000L)
                .put(
                    "tools",
                    JSONObject()
                        .put(
                            BackupToolKeys.KEY_STORE,
                            JSONObject().put("schemaVersion", 2).put("payload", fixtures.getValue(BackupToolKeys.KEY_STORE)),
                        )
                        .put(
                            BackupToolKeys.EVENT_LIGHT,
                            JSONObject()
                                .put("schemaVersion", 1)
                                .put(
                                    "payload",
                                    JSONObject()
                                        .put("colorArgb", -1)
                                        .put("thicknessDp", 48.0)
                                        .put("brightness", 1.0)
                                        .put("opacity", 0.9),
                                ),
                        ),
                )
            val encrypted = crypto.encrypt(payload, PASSWORD.toCharArray()).toString()
            val preview = target.restore.verify(encrypted, PASSWORD.toCharArray())
            assertTrue(target.restore.restore(preview, includeSettings = true))
            assertEquals(1, target.db.keyStoreEntryDao().getAll().size)
            val restored = com.daykit.feature.eventlight.data.EventLightStore.get(target.isolated)
            assertEquals(com.daykit.feature.eventlight.data.EVENT_LIGHT_MAX_THICKNESS_DP, restored.thicknessDp, 0.001f)
            assertEquals(com.daykit.feature.eventlight.data.EVENT_LIGHT_DEFAULT_COLOR_TEMP, restored.colorTemp, 0.001f)
        } finally {
            target.db.close()
            target.root.deleteRecursively()
        }
    }

    /** One independent "phone": its own in-memory DB, session key and contributors. */
    private inner class Install {
        val db: DayKitDatabase = Room.inMemoryDatabaseBuilder(context, DayKitDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        private val key = ByteArray(32).also(SecureRandom()::nextBytes)
        private val cipher = SessionValueCipher { key.copyOf() }
        val root = File(context.cacheDir, java.util.UUID.randomUUID().toString()).apply { mkdirs() }
        val isolated = object : android.content.ContextWrapper(context) {
            private val prefs = mutableMapOf<String, RestorePreferences>()
            override fun getApplicationContext(): Context = this
            override fun getFilesDir() = root
            override fun getCacheDir() = root
            override fun getNoBackupFilesDir() = root
            override fun getSharedPreferences(name: String, mode: Int) =
                prefs.getOrPut(name) { RestorePreferences(emptyMap<String, Any>()) }
        }
        val journal = RestoreJournal(isolated, cipher)
        var freeSpace = Long.MAX_VALUE
        var version = 1L
        var lockDuringPublish = false
        val restore by lazy {
            RestoreCoordinator(isolated, db, service, cipher, cipher, {
                if (lockDuringPublish && journal.pending()) 2L else version
            }, { freeSpace })
        }
        suspend fun applyBackup(data: String, password: CharArray) {
            assertTrue(restore.restore(restore.verify(data, password), false))
        }
        val notes = SecureNoteRepository(db.secureNoteDao(), cipher)

        val contributors: List<BackupContributor> = listOf(
            KeyStoreBackupContributor(KeyStoreRepository(db.keyStoreEntryDao(), cipher)),
            SecureNoteBackupContributor(notes),
            ExpenseBackupContributor(ExpenseRepository(db.expenseDao())),
            HabitBackupContributor(HabitRepository(db.habitDao())),
            DayflowBackupContributor(DayflowRepository(db.dayflowDao())),
            ReminderBackupContributor(ReminderRepository(db.reminderDao())),
        )
        val toolKeys = contributors.map { it.toolKey }.toSet()
        val service = DayKitBackupService(crypto, contributors, db)

        suspend fun seed() = contributors.forEach { it.importJson(fixtures.getValue(it.toolKey)) }

        suspend fun exportSections(): Map<String, JSONObject> = contributors.associate { it.toolKey to it.exportJson() }
    }

    /** Android's org.json has no `similar()`; compare with object keys sorted. */
    private fun canonical(value: Any?): String = when (value) {
        is JSONObject -> value.keys().asSequence().sorted()
            .joinToString(",", "{", "}") { "\"$it\":${canonical(value.opt(it))}" }
        is JSONArray -> (0 until value.length()).joinToString(",", "[", "]") { canonical(value.opt(it)) }
        null, JSONObject.NULL -> "null"
        is String -> JSONObject.quote(value)
        else -> value.toString()
    }

    private companion object {
        const val PASSWORD = "backup-test-password"
        const val T1 = 1_759_000_000_000L
        const val T2 = 1_759_100_000_000L

        val fixtures: Map<String, JSONObject> = mapOf(
            BackupToolKeys.KEY_STORE to JSONObject().put("records", JSONArray().put(
                JSONObject()
                    .put("entryId", "2f1c7c1e-4a63-4c1f-9f2b-0f7f2a1b5c01")
                    .put("name", "Email")
                    .put("label", "personal")
                    .put("value", "correct horse battery staple")
                    .put("version", 1)
                    .put("createdAtMillis", T1)
                    .put("updatedAtMillis", T2),
            )),
            BackupToolKeys.NOTES to JSONObject().put("records", JSONArray().put(
                JSONObject()
                    .put("noteId", "7d0a4f0e-2b8b-4d5e-8a4c-3f1e2d6c7b02")
                    .put("title", "Groceries · ünïcödé")
                    .put("content", "milk\neggs\n🔑 correct horse")
                    .put("labels", "home")
                    .put("version", 2)
                    .put("createdAtMillis", T1)
                    .put("updatedAtMillis", T2),
            )),
            BackupToolKeys.EXPENSES to JSONObject()
                .put("entries", JSONArray().put(
                    JSONObject()
                        .put("entryId", "c3b2a190-1d2e-4f3a-9b8c-7d6e5f4a3b03")
                        .put("monthKey", "2026-09")
                        .put("title", "Coffee")
                        .put("category", "Food")
                        .put("amountMinor", 450L)
                        .put("kind", "Daily")
                        .put("sourceBillId", JSONObject.NULL)
                        .put("expenseDate", "2026-09-15")
                        .put("note", "with a friend")
                        .put("createdAtMillis", T1)
                        .put("updatedAtMillis", T2),
                ))
                .put("bills", JSONArray().put(
                    JSONObject()
                        .put("billId", "a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c04")
                        .put("title", "Rent")
                        .put("category", "Housing")
                        .put("amountMinor", 120_000L)
                        .put("active", true)
                        .put("startMonthKey", "2026-01")
                        .put("endMonthKey", JSONObject.NULL)
                        .put("dueDay", 5)
                        .put("createdAtMillis", T1)
                        .put("updatedAtMillis", T2),
                ))
                .put("billAmounts", JSONArray().put(
                    JSONObject()
                        .put("changeId", "b2c3d4e5-f6a7-4b8c-9d0e-1f2a3b4c5d05")
                        .put("billId", "a1b2c3d4-e5f6-4a7b-8c9d-0e1f2a3b4c04")
                        .put("effectiveMonthKey", "2026-06")
                        .put("amountMinor", 125_000L)
                        .put("createdAtMillis", T1)
                        .put("updatedAtMillis", T2),
                ))
                .put("months", JSONArray().put(
                    JSONObject()
                        .put("monthKey", "2026-09")
                        .put("limitMinor", 500_000L)
                        .put("createdAtMillis", T1)
                        .put("updatedAtMillis", T2),
                )),
            BackupToolKeys.HABITS to JSONObject()
                .put("habits", JSONArray().put(
                    JSONObject()
                        .put("habitId", "d4e5f6a7-b8c9-4d0e-8f1a-2b3c4d5e6f06")
                        .put("name", "Read")
                        .put("kind", "Build")
                        .put("goalType", "Count")
                        .put("targetMinutes", 0)
                        .put("targetCount", 10)
                        .put("unitLabel", "pages")
                        .put("colorIndex", 3)
                        .put("reminderEnabled", true)
                        .put("reminderHour", 21)
                        .put("reminderMinute", 30)
                        .put("active", true)
                        .put("createdAtMillis", T1)
                        .put("updatedAtMillis", T2),
                ))
                .put("logs", JSONArray().put(
                    JSONObject()
                        .put("logId", "e5f6a7b8-c9d0-4e1f-9a2b-3c4d5e6f7a07")
                        .put("habitId", "d4e5f6a7-b8c9-4d0e-8f1a-2b3c4d5e6f06")
                        .put("date", "2026-09-30")
                        .put("minutes", 0)
                        .put("progressCount", 12)
                        .put("completed", true)
                        .put("relapse", false)
                        .put("note", "good chapter")
                        .put("createdAtMillis", T1)
                        .put("updatedAtMillis", T2),
                )),
            BackupToolKeys.DAYFLOW to JSONObject()
                .put("days", JSONArray().put(
                    JSONObject()
                        .put("date", "2026-09-30")
                        .put("journal", "Shipped the release")
                        .put("mood", "great")
                        .put("updatedAtMillis", T2)
                        .put("journalTitle", "Release day"),
                ))
                .put("sessions", JSONArray().put(
                    JSONObject()
                        .put("id", "f6a7b8c9-d0e1-4f2a-8b3c-4d5e6f7a8b08")
                        .put("kind", "focus")
                        .put("startedAtMillis", T1)
                        .put("endAtMillis", T1 + 25 * 60_000L)
                        .put("remainingMillis", 0L)
                        .put("state", "finished")
                        .put("finishedAtMillis", T1 + 25 * 60_000L),
                ))
                .put("planItems", JSONArray().put(
                    JSONObject()
                        .put("id", "11a7b8c9-d0e1-4f2a-8b3c-4d5e6f7a8b11")
                        .put("date", "2026-10-01")
                        .put("title", "Service bike")
                        .put("note", "Synthetic oil")
                        .put("priority", 1)
                        .put("completed", false)
                        .put("sortOrder", 0)
                        .put("createdAtMillis", T1)
                        .put("completedAtMillis", JSONObject.NULL),
                ))
                .put("activities", JSONArray().put(
                    JSONObject()
                        .put("id", "custom_guitar")
                        .put("name", "Guitar")
                        .put("category", "custom")
                        .put("inputType", "duration")
                        .put("iconKey", "music")
                        .put("colorKey", "purple")
                        .put("unit", "min")
                        .put("stepAmount", 15.0)
                        .put("dailyGoal", 30.0)
                        .put("pinned", true)
                        .put("archived", false)
                        .put("createdAtMillis", T1),
                ))
                .put("activityLogs", JSONArray().put(
                    JSONObject()
                        .put("id", "22a7b8c9-d0e1-4f2a-8b3c-4d5e6f7a8b22")
                        .put("activityId", "blood_pressure")
                        .put("date", "2026-09-30")
                        .put("loggedAtMillis", T2)
                        .put("value", 118.0)
                        .put("secondaryValue", 76.0)
                        .put("unit", "mmHg")
                        .put("tag", "Resting")
                        .put("costMinor", JSONObject.NULL)
                        .put("note", "Feeling calm"),
                )),
            BackupToolKeys.REMINDERS to JSONObject().put("reminders", JSONArray().put(
                JSONObject()
                    .put("reminderId", "0a1b2c3d-4e5f-4a6b-8c7d-9e0f1a2b3c09")
                    .put("title", "Pay rent")
                    .put("scheduledAtMillis", T2)
                    .put("completed", false)
                    .put("acknowledgedAtMillis", JSONObject.NULL)
                    .put("createdAtMillis", T1)
                    .put("updatedAtMillis", T2)
                    .put("recurrenceRule", JSONObject.NULL)
                    .put("pendingOccurrenceMillis", JSONObject.NULL)
                    .put("paused", false)
                    .put("snoozedUntilMillis", JSONObject.NULL),
            )),
        )
    }
}
