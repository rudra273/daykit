package com.daykit.core.data

import android.content.Context
import android.util.Base64
import androidx.core.content.edit
import com.daykit.core.security.AndroidKeyStoreCrypto
import com.daykit.core.security.CipherPayload
import java.security.SecureRandom

class DatabasePassphraseProvider(
    context: Context,
    private val keyStoreCrypto: AndroidKeyStoreCrypto,
) {
    private val contextForDatabase = context.applicationContext
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getOrCreatePassphrase(): ByteArray {
        val encrypted = prefs.getString(KEY_CIPHERTEXT, null)
        val iv = prefs.getString(KEY_IV, null)
        if (encrypted != null && iv != null) {
            // A KeyUnavailableException here means the wrapped passphrase can never
            // be recovered, so the encrypted DB is permanently unreadable. Propagate
            // it as-is — the caller turns it into a user-visible recovery screen
            // rather than an uncaught crash on every launch.
            return keyStoreCrypto.decrypt(
                payload = CipherPayload(
                    ciphertext = encrypted.decodeBase64(),
                    iv = iv.decodeBase64(),
                ),
                aad = AAD,
            )
        }

        if (encrypted != null || iv != null || contextForDatabase.getDatabasePath("daykit_secure.db").exists()) {
            throw com.daykit.core.security.KeyUnavailableException("Database credentials are unavailable. Retry before resetting.", null)
        }
        val passphrase = ByteArray(PASSPHRASE_BYTES).also(SecureRandom()::nextBytes)
        val payload = keyStoreCrypto.encrypt(passphrase, AAD)
        if (!prefs.edit().putString(KEY_CIPHERTEXT, payload.ciphertext.encodeBase64())
                .putString(KEY_IV, payload.iv.encodeBase64()).commit()) {
            passphrase.fill(0)
            throw com.daykit.core.security.KeyUnavailableException("Secure storage write failed.", null)
        }
        return passphrase
    }

    /**
     * Forgets the stored (wrapped) passphrase so the next call mints a fresh one.
     *
     * Only meaningful as part of a full data reset: the existing database file is
     * encrypted under the old passphrase and becomes garbage once this is called.
     */
    fun clear() {
        prefs.edit(commit = true) {
            remove(KEY_CIPHERTEXT)
            remove(KEY_IV)
        }
    }

    private fun ByteArray.encodeBase64(): String = Base64.encodeToString(this, Base64.NO_WRAP)

    private fun String.decodeBase64(): ByteArray = Base64.decode(this, Base64.NO_WRAP)

    private companion object {
        const val PREFS_NAME = "daykit_sqlcipher_passphrase"
        const val KEY_CIPHERTEXT = "ciphertext"
        const val KEY_IV = "iv"
        const val PASSPHRASE_BYTES = 32
        val AAD = "daykit.secure.database.passphrase".toByteArray()
    }
}
