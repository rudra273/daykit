package com.daykit.core.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class CredentialRulesTest {
    @Test
    fun `pin input keeps digits only up to the maximum`() {
        assertEquals("123456789012", CredentialRepository.sanitize("12a34-5678 9012345", CredentialKind.Pin))
    }

    @Test
    fun `password input keeps symbols and spaces but drops control characters`() {
        assertEquals("Ab 1!", CredentialRepository.sanitize("Ab 1!\n", CredentialKind.Password))
        assertEquals(64, CredentialRepository.sanitize("x".repeat(100), CredentialKind.Password).length)
    }

    @Test
    fun `new pin needs six digits`() {
        assertNotNull(CredentialRepository.newCredentialError("12345", CredentialKind.Pin))
        assertNull(CredentialRepository.newCredentialError("482915", CredentialKind.Pin))
    }

    @Test
    fun lengthsAndWeakChoices() {
        assertEquals(6, CredentialRepository.LEGACY_DEFAULT_PIN_LENGTH)
        assertEquals(8, CredentialRepository.RECOMMENDED_PIN_LENGTH)
        for (size in 6..12) {
            val pin = "482915307862".take(size)
            assertNull(CredentialRepository.newCredentialError(pin, CredentialKind.Pin, size))
            assertNotNull(CredentialRepository.newCredentialError(pin, CredentialKind.Pin, size + 1))
        }
        for (pin in listOf("123456", "000000", "87654321", "123123", "11223344", "abcdef"))
            assertNotNull(CredentialRepository.newCredentialError(pin, CredentialKind.Pin))
    }

    @Test
    fun passwordPolicy() {
        assertNotNull(CredentialRepository.passwordError("letters42"))
        assertNotNull(CredentialRepository.passwordError("password123456789"))
        assertNull(CredentialRepository.passwordError("eagle bridge plum rose"))
    }

    @Test
    fun recordCipherReadsLegacyAndBindsNewFields() {
        val cipher = SessionValueCipher { ByteArray(32) }
        val a = RecordCipher(cipher, "A", 1, true)
        val b = RecordCipher(cipher, "B", 1, true)
        assertEquals("old", a.decryptString(cipher.encryptString("old", "field"), "field"))
        val value = a.encryptString("new", "field")
        assertEquals("new", a.decryptString(value, "field"))
        org.junit.Assert.assertThrows(javax.crypto.AEADBadTagException::class.java) {
            b.decryptString(value, "field")
        }
    }
}
