package com.daykit.core.backup

import android.util.Base64
import com.daykit.core.security.PasswordHasher
import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

class BackupCrypto(
    private val passwordHasher: PasswordHasher,
) {
    fun encrypt(payload: JSONObject, password: CharArray): JSONObject {
        val salt = ByteArray(SALT_BYTES).also(secureRandom::nextBytes)
        val iv = ByteArray(IV_BYTES).also(secureRandom::nextBytes)
        val key = passwordHasher.deriveKey(password, salt, KDF_CONTEXT)
        val plaintextBytes = payload.toString().toByteArray(Charsets.UTF_8)
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, KEY_ALGORITHM), GCMParameterSpec(GCM_TAG_BITS, iv))
            val ciphertext = cipher.doFinal(plaintextBytes)
            JSONObject()
                .put("formatVersion", FORMAT_VERSION)
                .put("cipher", CIPHER_NAME)
                .put("kdf", KDF_NAME)
                .put("kdfSalt", salt.base64())
                .put("iv", iv.base64())
                .put("ciphertext", ciphertext.base64())
        } finally {
            plaintextBytes.fill(0)
            key.fill(0)
            password.fill('\u0000')
        }
    }

    fun decrypt(envelope: JSONObject, password: CharArray): JSONObject {
        // Older envelopes stay readable; only a newer format than this build knows
        // is refused. The cipher/KDF checks stay exact — those name the algorithm
        // we are about to run, not a version we can degrade across.
        val envelopeVersion = envelope.getInt("formatVersion")
        require(envelopeVersion in 1..FORMAT_VERSION) {
            if (envelopeVersion > FORMAT_VERSION) {
                "This backup was made by a newer version of DayKit (format v$envelopeVersion, " +
                    "this version reads v$FORMAT_VERSION). Update the app to restore it."
            } else {
                "Invalid backup format version"
            }
        }
        require(envelope.getString("cipher") == CIPHER_NAME) { "Unsupported backup cipher" }
        require(envelope.getString("kdf") == KDF_NAME) { "Unsupported backup KDF" }

        val salt = envelope.getString("kdfSalt").decodeBase64()
        val iv = envelope.getString("iv").decodeBase64()
        val ciphertext = envelope.getString("ciphertext").decodeBase64()
        require(salt.size == SALT_BYTES) { "Invalid backup salt length" }
        require(iv.size == IV_BYTES) { "Invalid backup IV length" }
        require(ciphertext.size >= GCM_TAG_BITS / 8) { "Invalid backup ciphertext" }
        val key = passwordHasher.deriveKey(password, salt, KDF_CONTEXT)
        var plaintext: ByteArray? = null
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, KEY_ALGORITHM), GCMParameterSpec(GCM_TAG_BITS, iv))
            plaintext = cipher.doFinal(ciphertext)
            JSONObject(plaintext.toString(Charsets.UTF_8))
        } finally {
            plaintext?.fill(0)
            key.fill(0)
            password.fill('\u0000')
        }
    }

    private fun ByteArray.base64(): String = Base64.encodeToString(this, Base64.NO_WRAP)

    private fun String.decodeBase64(): ByteArray = Base64.decode(this, Base64.NO_WRAP)

    private companion object {
        const val FORMAT_VERSION = 1
        const val CIPHER_NAME = "AES-256-GCM"
        const val KDF_NAME = "Argon2id"
        const val KDF_CONTEXT = "daykit.app.backup.v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_ALGORITHM = "AES"
        const val GCM_TAG_BITS = 128
        const val SALT_BYTES = 32
        const val IV_BYTES = 12
        val secureRandom = SecureRandom()
    }
}
