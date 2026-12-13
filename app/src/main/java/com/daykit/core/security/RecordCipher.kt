package com.daykit.core.security

/** The IV column stores a one-byte format header plus the unchanged 96-bit GCM nonce.
 * Legacy rows have exactly 12 bytes. Never retry failed authentication as legacy. */
internal class RecordCipher(
    private val delegate: ValueCipher,
    private val id: String,
    private val format: Int = 0,
    private val writeBound: Boolean = com.daykit.BuildConfig.AUTO_MIGRATE,
) : ValueCipher {
    private fun context(field: String) = "record.v2/$field/$format/$id"

    override fun encryptBytes(value: ByteArray, aad: String): CipherPayload {
        if (!writeBound) return delegate.encryptBytes(value, aad)
        val result = delegate.encryptBytes(value, context(aad))
        check(result.iv.size == 12)
        val tagged = result.copy(iv = byteArrayOf(2) + result.iv)
        val verified = decryptBytes(tagged, aad)
        try { check(verified.contentEquals(value)) } finally { verified.fill(0) }
        return tagged
    }

    override fun decryptBytes(payload: CipherPayload, aad: String): ByteArray {
        if (payload.iv.size == 12) return delegate.decryptBytes(payload, aad)
        require(payload.iv.size == 13 && payload.iv.first() == 2.toByte())
        return delegate.decryptBytes(payload.copy(iv = payload.iv.copyOfRange(1, 13)), context(aad))
    }

    override fun encryptString(value: String, aad: String): CipherPayload {
        val bytes = value.toByteArray()
        return try { encryptBytes(bytes, aad) } finally { bytes.fill(0) }
    }

    override fun decryptString(payload: CipherPayload, aad: String): String {
        val bytes = decryptBytes(payload, aad)
        return try { bytes.decodeToString() } finally { bytes.fill(0) }
    }
}
