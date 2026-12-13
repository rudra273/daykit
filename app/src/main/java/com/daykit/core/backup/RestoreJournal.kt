package com.daykit.core.backup

import android.content.Context
import android.content.SharedPreferences
import android.system.Os
import android.system.OsConstants
import android.util.AtomicFile
import com.daykit.core.data.DayKitDatabase
import com.daykit.core.data.SecureSettingRepository
import com.daykit.core.data.SettingFlagCache
import com.daykit.core.security.CipherPayload
import com.daykit.core.security.ValueCipher
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** SQLite owns the row snapshot. Journal the external changes before publishing any of them.
 * A marker in the same Room transaction decides recovery even across process death. */
internal class RestoreJournal(private val context: Context, private val cipher: ValueCipher) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "restore.undo"))
    private val vault = File(context.filesDir, "vault")
    private val aad = "daykit.restore.undo.v1"

    fun discard() = file.delete()
    fun pending() = file.baseFile.exists()

    private fun read(): JSONObject {
        val bytes = file.readFully()
        val payload = CipherPayload(bytes.copyOfRange(1 + bytes[0], bytes.size), bytes.copyOfRange(1, 1 + bytes[0]))
        return JSONObject(cipher.decryptString(payload, aad))
    }

    suspend fun publish(db: DayKitDatabase, workspace: RestoreWorkspace) {
        check(!pending())
        val blobs = workspace.blobs()
        val changes = workspace.preferences.filterValues { it.changes.isNotEmpty() }
        if (blobs.isEmpty() && changes.isEmpty()) return
        val marker = "restore.commit." + UUID.randomUUID()
        val prefs = JSONObject()
        for ((name, staged) in changes) {
            val rows = JSONObject()
            for (key in staged.changes) rows.put(key, JSONObject()
                .put("old", encode(staged.before[key])).put("new", encode(staged.all[key])))
            prefs.put(name, rows)
        }
        require(blobs.none { File(vault, it.name).exists() })
        val snapshot = JSONObject().put("marker", marker).put("prefs", prefs)
            .put("files", JSONArray(blobs.map { it.name })).toString()
        val sealed = cipher.encryptString(snapshot, aad)
        val out = file.startWrite()
        try {
            out.write(sealed.iv.size)
            out.write(sealed.iv)
            out.write(sealed.ciphertext)
            out.fd.sync()
            file.finishWrite(out)
        } catch (failure: Throwable) {
            file.failWrite(out)
            throw failure
        }
        check(read().toString() == snapshot)
        syncDir(context.noBackupFilesDir)
        SecureSettingRepository(db.secureSettingDao(), cipher, SettingFlagCache(workspace)).putString(marker, marker)
        if (blobs.isNotEmpty()) {
            check(vault.isDirectory || vault.mkdirs())
            blobs.forEach { check(it.renameTo(File(vault, it.name))) }
            syncDir(vault)
            syncDir(context.filesDir)
        }
        writePrefs(prefs, undo = false)
    }

    suspend fun recover(db: DayKitDatabase) {
        if (!pending()) return
        val snapshot = read()
        val marker = snapshot.getString("marker")
        val committed = db.secureSettingDao().get(marker) != null
        if (!committed) {
            writePrefs(snapshot.getJSONObject("prefs"), undo = true)
            val names = snapshot.getJSONArray("files")
            for (i in 0 until names.length()) {
                val blob = File(vault, names.getString(i))
                require(blob.canonicalFile.parentFile == vault.canonicalFile)
                check(!blob.exists() || blob.delete())
            }
        }
        file.delete()
        check(!pending())
        syncDir(context.noBackupFilesDir)
        if (committed) db.secureSettingDao().delete(marker)
    }

    private fun writePrefs(prefs: JSONObject, undo: Boolean) {
        for (name in prefs.keys()) {
            val target = context.getSharedPreferences(name, Context.MODE_PRIVATE)
            val current = target.all
            val editor = target.edit()
            val rows = prefs.getJSONObject(name)
            for (key in rows.keys()) {
                val row = rows.getJSONObject(key)
                val old = row.getJSONArray("old")
                val new = row.getJSONArray("new")
                // Never revert a later, unrelated edit during crash recovery.
                if (undo && encode(current[key]).toString() != new.toString()) continue
                if (!undo) check(encode(current[key]).toString() == old.toString())
                editor.write(key, if (undo) old else new)
            }
            check(editor.commit())
        }
    }

    private fun encode(value: Any?): JSONArray = JSONArray().apply {
        when (value) {
            null -> put("remove")
            is String -> put("string").put(value)
            is Boolean -> put("boolean").put(value)
            is Long -> put("long").put(value)
            is Int -> put("int").put(value)
            is Float -> put("float").put(value.toString())
            is Set<*> -> put("set").put(JSONArray(value.map { it as String }.sorted()))
            else -> error("Unsupported preference")
        }
    }

    private fun SharedPreferences.Editor.write(key: String, value: JSONArray) {
        when (value.getString(0)) {
            "remove" -> remove(key)
            "boolean" -> putBoolean(key, value.getBoolean(1))
            "string" -> putString(key, value.getString(1))
            "int" -> putInt(key, value.getInt(1))
            "long" -> putLong(key, value.getLong(1))
            "float" -> putFloat(key, value.getString(1).toFloat())
            "set" -> value.getJSONArray(1).let { a -> putStringSet(key, (0 until a.length()).map(a::getString).toSet()) }
            else -> error("Unknown preference")
        }
    }

    private fun syncDir(dir: File) {
        val fd = Os.open(dir.path, OsConstants.O_RDONLY, 0)
        try { Os.fsync(fd) } finally { Os.close(fd) }
    }
}
