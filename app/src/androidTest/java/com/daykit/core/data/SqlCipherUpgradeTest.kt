package com.daykit.core.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Pass -e cipherPhase seed on the old APK and verify on the replacement APK.
 * Without arguments this checks an encrypted close/reopen on the same build.
 */
@RunWith(AndroidJUnit4::class)
class SqlCipherUpgradeTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "sqlcipher-upgrade-fixture.db"
    private val sample = ByteArray(8193) { (it * 31).toByte() }

    private fun open(): DayKitDatabase {
        System.loadLibrary("sqlcipher")
        return Room.databaseBuilder(context, DayKitDatabase::class.java, name)
            .openHelperFactory(SupportOpenHelperFactory(ByteArray(32) { it.toByte() }))
            .build()
    }

    @Test
    fun encryptedRoomDataSurvivesUpgrade() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        val phase = args.getString("cipherPhase", "both")
        require(phase in setOf("seed", "verify", "both"))
        if (phase != "verify") {
            context.deleteDatabase(name)
            val db = open()
            try {
                val version = db.openHelper.writableDatabase.query("PRAGMA cipher_version").use {
                    assertTrue(it.moveToFirst())
                    it.getString(0)
                }
                if (phase == "seed") assertTrue(version.startsWith("4.15.0"))
                db.secureSettingDao().upsert(SecureSettingEntity("fixture", sample, ByteArray(12), 123L))
            } finally {
                db.close()
            }
        }
        val file = context.getDatabasePath(name)
        assertTrue(file.isFile)
        val header = ByteArray(16)
        java.io.DataInputStream(file.inputStream()).use { it.readFully(header) }
        assertFalse(header.decodeToString().startsWith("SQLite format"))
        if (phase == "seed") return@runBlocking
        val db = open()
        try {
            val sql = db.openHelper.writableDatabase
            sql.query("PRAGMA cipher_version").use {
                assertTrue(it.moveToFirst())
                args.getString("expectedCipher")?.let { version -> assertTrue(it.getString(0).startsWith(version)) }
            }
            sql.query("PRAGMA integrity_check").use {
                assertTrue(it.moveToFirst())
                assertEquals("ok", it.getString(0))
            }
            sql.query("PRAGMA cipher_integrity_check").use { assertFalse(it.moveToFirst()) }
            val row = checkNotNull(db.secureSettingDao().get("fixture"))
            assertArrayEquals(sample, row.valueCiphertext)
            assertEquals(123L, row.updatedAtMillis)
            db.secureSettingDao().upsert(row.copy(updatedAtMillis = 456L))
        } finally {
            db.close()
        }
        val reopened = open()
        try {
            val row = checkNotNull(reopened.secureSettingDao().get("fixture"))
            assertEquals(456L, row.updatedAtMillis)
            assertArrayEquals(sample, row.valueCiphertext)
        } finally {
            reopened.close()
        }
        context.deleteDatabase(name)
        Unit
    }
}
