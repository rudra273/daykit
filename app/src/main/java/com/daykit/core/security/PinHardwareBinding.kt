package com.daykit.core.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.StrongBoxUnavailableException
import java.security.InvalidAlgorithmParameterException
import java.security.KeyStore
import java.security.ProviderException
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

/** Non-exportable Keystore HMAC. Hardware backing must be checked for each alias. */
class PinHardwareBinding(
    // Overridable only so instrumented tests never touch the real key.
    internal val keyAlias: String = KEY_ALIAS,
) {
    /** True when the binding key exists. Never creates it. */
    fun hasKey(): Boolean = runCatching { existingKey() != null }.getOrDefault(false)

    /**
     * HMAC-SHA256 of [input] under the hardware key. With [createIfMissing] false
     * a missing key throws [KeyUnavailableException] rather than silently minting a
     * new key that would derive different bytes forever after.
     */
    fun bind(input: ByteArray, createIfMissing: Boolean): ByteArray {
        val key = existingKey()
            ?: if (createIfMissing) createKey() else throw KeyUnavailableException(
                "The hardware key protecting your PIN is missing.",
                null,
            )
        val mac = Mac.getInstance(MAC_ALGORITHM)
        mac.init(key)
        return mac.doFinal(input)
    }

    fun securityLevel(): String = runCatching {
        val key = existingKey() ?: return "Unavailable"
        val factory = javax.crypto.SecretKeyFactory.getInstance(key.algorithm, ANDROID_KEYSTORE)
        val info = factory.getKeySpec(key, android.security.keystore.KeyInfo::class.java)
            as android.security.keystore.KeyInfo
        when (info.securityLevel) {
            KeyProperties.SECURITY_LEVEL_STRONGBOX -> "StrongBox"
            KeyProperties.SECURITY_LEVEL_TRUSTED_ENVIRONMENT -> "TEE"
            KeyProperties.SECURITY_LEVEL_UNKNOWN_SECURE -> "Hardware"
            KeyProperties.SECURITY_LEVEL_SOFTWARE -> "Software"
            else -> "Unverified"
        }
    }.getOrDefault("Unavailable")

    fun verifiedHardware() = securityLevel() in setOf("StrongBox", "TEE", "Hardware")

    fun clear() {
        runCatching { keyStore().deleteEntry(keyAlias) }
    }

    private fun existingKey(): SecretKey? =
        (keyStore().getEntry(keyAlias, null) as? KeyStore.SecretKeyEntry)?.secretKey

    private fun createKey(): SecretKey =
        try {
            generate(strongBox = true)
        } catch (_: StrongBoxUnavailableException) {
            generate(strongBox = false)
        } catch (_: ProviderException) {
            // Many OEM StrongBox implementations reject HmacSHA256 with ProviderException;
            // fall back to TEE hardware-backed Keystore rather than downgrading to software-only.
            generate(strongBox = false)
        } catch (_: InvalidAlgorithmParameterException) {
            generate(strongBox = false)
        }

    private fun generate(strongBox: Boolean): SecretKey {
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(keyAlias, KeyProperties.PURPOSE_SIGN)
                .setDigests(KeyProperties.DIGEST_SHA256)
                .setIsStrongBoxBacked(strongBox)
                .build(),
        )
        return generator.generateKey()
    }

    private fun keyStore(): KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "daykit.pin.binding.v1"
        const val MAC_ALGORITHM = "HmacSHA256"
    }
}
