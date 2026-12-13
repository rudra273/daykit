package com.daykit.core.security

import android.content.Context
import android.util.AtomicFile
import android.util.Base64
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** Single writer, shared by all unlock surfaces. Never create a binding while reading. */
class CredentialEnvelopeStore internal constructor(
    context: Context,
    name: String,
    private val writeBytes: (java.io.FileOutputStream, ByteArray) -> Unit,
) {
    constructor(context: Context, name: String = "master") :
        this(context, name, { stream, bytes -> stream.write(bytes) })

    private val file = AtomicFile(File(context.noBackupFilesDir, "$name.auth"))
    private val state = context.getSharedPreferences("$name.auth.state", Context.MODE_PRIVATE)
    private val alias = "daykit.$name.binding.v3"
    private val hasher = PasswordHasher()
    private val random = SecureRandom()
    private val initialGeneration = current()?.generation

    // Offer the existing credential once per process. A user who needs fingerprint
    // can still choose it and keep using automatic biometric unlock this session.
    private var offered = false
    @Synchronized internal fun offerMasterUnlock(): Boolean {
        if (!com.daykit.BuildConfig.AUTO_MIGRATE || offered) return false
        if (exists()) {
            val generation = current()?.generation ?: return false
            if (generation != initialGeneration || state.getString("verified", null) == generation) return false
        }
        offered = true
        return true
    }

    private val progress = kotlinx.coroutines.flow.MutableStateFlow(status())
    val migrationStatus: kotlinx.coroutines.flow.StateFlow<String> = progress

    internal fun reportMigration(message: String) {
        progress.value = message
        if (com.daykit.BuildConfig.DEBUG) android.util.Log.i("DayKitMigration", message)
    }

    internal fun migrationFailed(error: Throwable) {
        if (com.daykit.BuildConfig.DEBUG) {
            // Never log exception messages, credentials, file contents or key material.
            val frame = error.stackTrace.firstOrNull { it.className.startsWith("com.daykit.") }
            android.util.Log.w("DayKitMigration", "${error.javaClass.simpleName} at ${frame?.methodName} line ${frame?.lineNumber}")
        }
        reportMigration(when {
            error is HardwareUnverified -> "PIN migration paused. Hardware protection could not be verified. Retry or choose a long password."
            error is java.io.IOException -> "Credential storage unavailable. Check free space and retry."
            else -> "Migration paused. Retry with your master credential on the main unlock screen."
        })
    }

    private class HardwareUnverified : IllegalStateException("Hardware protection is unavailable. Choose a long password or retry.")

    @Synchronized fun exists() = file.baseFile.exists() || state.contains("active")

    @Synchronized fun current(): Record? = if (!file.baseFile.exists()) null else
        runCatching { Record(JSONObject(file.readFully().decodeToString())) }.getOrNull()

    inner class Record internal constructor(private val data: JSONObject) {
        val generation = data.getString("generation")
        val kind = CredentialKind.valueOf(data.getString("kind"))
        val length = data.getInt("length")
        val binding = PinHardwareBinding(alias)
        init {
            require(data.getInt("version") == 3 && data.getString("alias") == alias)
            require(length in 1..64)
        }
        private fun bytes(key: String) = Base64.decode(data.getString(key), Base64.NO_WRAP)
        private fun derive(secret: CharArray, create: Boolean = false): ByteArray {
            val input = hasher.deriveKey(secret, bytes("salt"), "daykit.master.v3")
            return try { binding.bind(input, create) } finally { input.fill(0) }
        }
        private fun verifier(key: ByteArray) = javax.crypto.Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(key, "HmacSHA256"))
            doFinal("daykit.verify.v3/$alias/$generation/$kind/$length".toByteArray())
        }
        private fun cipher(mode: Int, key: ByteArray) = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, bytes("iv")))
            updateAAD("daykit.v3/$alias/$generation/$kind/$length".toByteArray())
        }
        internal fun seal(secret: CharArray, master: ByteArray, createBinding: Boolean) {
            val key = derive(secret, createBinding)
            try {
                if (kind == CredentialKind.Pin && !binding.verifiedHardware()) {
                    if (com.daykit.BuildConfig.DEBUG) android.util.Log.i("DayKitMigration", binding.securityLevel())
                    throw HardwareUnverified()
                }
                data.put("check", verifier(key).encoded())
                data.put("wrapped", cipher(Cipher.ENCRYPT_MODE, key).doFinal(master).encoded())
            } finally { key.fill(0) }
        }
        fun verify(secret: CharArray): Boolean {
            val key = derive(secret)
            return try { MessageDigest.isEqual(bytes("check"), verifier(key)) } finally { key.fill(0) }
        }
        fun open(secret: CharArray): ByteArray? {
            val key = derive(secret)
            return try {
                if (!MessageDigest.isEqual(bytes("check"), verifier(key))) null
                else cipher(Cipher.DECRYPT_MODE, key).doFinal(bytes("wrapped"))
            } finally { key.fill(0) }
        }
    }

    private fun ByteArray.encoded() = Base64.encodeToString(this, Base64.NO_WRAP)

    @Synchronized internal fun commit(secret: CharArray, kind: CredentialKind, master: ByteArray) {
        require(master.size == 32)
        val firstEnvelope = !exists()
        check(firstEnvelope || current()?.binding?.hasKey() == true)
        val data = JSONObject().put("version", 3).put("generation", UUID.randomUUID().toString())
            .put("alias", alias).put("kind", kind.name).put("length", secret.size)
            .put("salt", hasher.newSalt().encoded()).put("iv", ByteArray(12).also(random::nextBytes).encoded())
        // A second lookup can fail even after hasKey(). Never replace an existing binding.
        Record(data).seal(secret, master, createBinding = firstEnvelope)
        val bytes = data.toString().toByteArray()
        val recovered = checkNotNull(Record(JSONObject(bytes.decodeToString())).open(secret))
        try { check(MessageDigest.isEqual(recovered, master)) } finally { recovered.fill(0) }
        val out = file.startWrite()
        try {
            writeBytes(out, bytes)
            if (out.channel.size() != bytes.size.toLong()) throw java.io.IOException("Incomplete credential write")
            out.fd.sync()
            file.finishWrite(out)
        } catch (e: Throwable) {
            file.failWrite(out)
            throw e
        }
        check(file.readFully().contentEquals(bytes))
        // Reopen the persisted record through a fresh Keystore lookup. Keep the
        // legacy copy until a later process authenticates independently.
        val persisted = checkNotNull(current()?.open(secret))
        try { check(MessageDigest.isEqual(persisted, master)) } finally { persisted.fill(0) }
        // The atomic file is authoritative after the read-back. A failed marker write
        // must not report a failed PIN change once the previous PIN has been retired.
        state.edit().putString("active", data.getString("generation")).commit()
        reportMigration(status())
    }

    @Synchronized internal fun confirmColdStart(repository: CredentialRepository, keys: SensitiveKeyManager) {
        val generation = current()?.generation ?: return
        if (generation != initialGeneration || state.getString("verified", null) == generation) return
        check(state.edit().putString("active", generation).commit())
        repository.retireLegacy()
        keys.retireLegacy()
        check(state.edit().putString("verified", generation).commit())
        reportMigration(status())
    }

    fun status() = when {
        !exists() && com.daykit.BuildConfig.AUTO_MIGRATE -> "Use your master PIN or password on the main DayKit unlock screen."
        !exists() -> "Legacy storage"
        current() == null -> "Recovery required"
        current()?.generation == state.getString("verified", null) -> "Verified"
        current()?.generation == initialGeneration -> "Use your master PIN or password to finish verification."
        else -> PROTECTED
    }

    companion object {
        const val PROTECTED = "New protection is active. DayKit will finish verification during normal use."
    }

    @Synchronized fun clear() {
        file.delete()
        state.edit().clear().commit()
        PinHardwareBinding(alias).clear()
        reportMigration(status())
    }
}

fun CredentialRepository.setMaster(
    keys: SensitiveKeyManager, secret: String, kind: CredentialKind, previous: String? = null,
) = synchronized(verifyLock) {
    require(CredentialRepository.newCredentialError(secret, kind) == null)
    val generation = keys.unlockGeneration()
    val store = checkNotNull(envelope)
    val master = if (previous == null) {
        check(!hasCredential() && !keys.isInitialized() && !store.exists())
        ByteArray(32).also(SecureRandom()::nextBytes)
    } else {
        check(keys.isUnlocked())
        val old = previous.toCharArray()
        try { checkNotNull(keys.unwrap(old)) } finally { old.fill(' ') }
    }
    val input = secret.toCharArray()
    try {
        store.commit(input, kind, master)
        keys.unlockWithMasterKey(master, generation)
        // A credential change must immediately retire the former credential.
        if (previous != null) {
            retireLegacy()
            keys.retireLegacy()
        }
    } finally { input.fill(' '); master.fill(0) }
}
