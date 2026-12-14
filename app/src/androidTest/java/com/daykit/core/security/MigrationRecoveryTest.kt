package com.daykit.core.security

import android.content.Context
import android.system.ErrnoException
import android.system.OsConstants
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.daykit.BuildConfig
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.IOException

/** All keys, prefs, files and payloads belong to this fixture only. */
@RunWith(AndroidJUnit4::class)
class MigrationRecoveryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "recoveryTest"
    private val binding = PinHardwareBinding("daykit.test.recovery.pin")
    private val hasher = PasswordHasher()
    private val file = File(context.noBackupFilesDir, "$name.auth")
    private val fixture = File(context.noBackupFilesDir, "$name.sample")
    private val old = "copper maple lantern grove"
    private val replacement = "quiet alpine garden kettle"

    private inner class Session(
        val store: CredentialEnvelopeStore? = CredentialEnvelopeStore(context, name),
        lookup: PinHardwareBinding = binding,
    ) {
        val keys = SensitiveKeyManager(context, hasher, lookup, "$name.keys", store)
        val repo = CredentialRepository(context, hasher, lookup, prefsName = "$name.repo", envelope = store)
        fun unlock(secret: String = old) = unlockWithMasterPin(repo, keys, secret)
        fun verifyRecord() {
            val bytes = fixture.readBytes()
            val payload = CipherPayload(bytes.copyOfRange(12, bytes.size), bytes.copyOfRange(0, 12))
            assertEquals("saved test record", SessionValueCipher(keys).decryptString(payload, "record"))
        }
    }

    private fun clear() {
        CredentialEnvelopeStore(context, name).clear()
        binding.clear()
        for (suffix in listOf("keys", "repo")) {
            check(context.getSharedPreferences("$name.$suffix", Context.MODE_PRIVATE).edit().clear().commit())
        }
        fixture.delete()
    }

    private fun seed(secret: String = old, kind: CredentialKind = CredentialKind.Password) {
        clear()
        val legacy = Session(null)
        legacy.repo.saveCredential(secret.toCharArray(), kind)
        legacy.keys.initialize(secret.toCharArray())
        val encrypted = SessionValueCipher(legacy.keys).encryptString("saved test record", "record")
        fixture.writeBytes(encrypted.iv + encrypted.ciphertext)
        legacy.keys.lock()
    }

    private fun fullDisk() = CredentialEnvelopeStore(context, name) { out, bytes ->
        out.write(bytes, 0, bytes.size / 2)
        throw IOException(ErrnoException("write", OsConstants.ENOSPC))
    }

    @Test
    fun diskFullDuringMigrationKeepsLegacyUsableAndRetries() {
        seed()
        try {
            val session = Session(fullDisk())
            assertEquals(PinVerifyResult.Success, session.unlock())
            session.verifyRecord()
            assertFalse(file.exists())
            if (BuildConfig.AUTO_MIGRATE) assertTrue(session.store!!.migrationStatus.value.contains("free space"))
            session.keys.lock()
            val retry = Session()
            assertEquals(PinVerifyResult.Success, retry.unlock())
            assertEquals(BuildConfig.AUTO_MIGRATE, file.exists())
            retry.verifyRecord()
        } finally { clear() }
    }

    @Test
    fun diskFullDuringChangePreservesPreviousEnvelope() {
        seed()
        try {
            val first = Session()
            assertEquals(PinVerifyResult.Success, first.unlock())
            first.repo.setMaster(first.keys, replacement, CredentialKind.Password, old)
            first.keys.lock()
            val original = file.readBytes()
            val change = Session(fullDisk())
            assertEquals(PinVerifyResult.Success, change.unlock(replacement))
            assertThrows(IOException::class.java) {
                change.repo.setMaster(change.keys, old, CredentialKind.Password, replacement)
            }
            assertArrayEquals(original, file.readBytes())
            change.keys.lock()
            val restarted = Session()
            assertEquals(PinVerifyResult.Wrong, restarted.unlock(old))
            assertEquals(PinVerifyResult.Success, restarted.unlock(replacement))
            restarted.verifyRecord()
        } finally { clear() }
    }

    @Test
    fun incompletePinToPasswordChangeRetainsOriginalKeypadAndRecords() {
        val pin = "482915"
        seed(pin, CredentialKind.Pin)
        try {
            val change = Session(CredentialEnvelopeStore(context, name) { out, bytes ->
                out.write(bytes, 0, bytes.size / 2)
            })
            // Use the existing session without triggering the scheduled upgrade first.
            assertTrue(change.keys.unlock(pin.toCharArray()))
            assertThrows(IOException::class.java) {
                change.repo.setMaster(change.keys, replacement, CredentialKind.Password, pin)
            }
            assertFalse(file.exists())
            change.keys.lock()
            val recovered = Session()
            assertEquals(CredentialKind.Pin, recovered.repo.credentialKind())
            assertEquals(6, recovered.repo.pinLength())
            assertEquals(PinVerifyResult.Success, recovered.unlock(pin))
            recovered.verifyRecord()
            recovered.repo.setMaster(recovered.keys, replacement, CredentialKind.Password, pin)
            recovered.keys.lock()
            val changed = Session()
            assertEquals(CredentialKind.Password, changed.repo.credentialKind())
            assertEquals(PinVerifyResult.Wrong, changed.unlock(pin))
            assertEquals(PinVerifyResult.Success, changed.unlock(replacement))
            changed.verifyRecord()
        } finally { clear() }
    }

    @Test
    fun unavailableLookupCanRetryWithoutLosingTheRecord() {
        seed()
        try {
            // Simulate an empty Keystore lookup without deleting the original key.
            val missing = PinHardwareBinding("daykit.test.recovery.absent")
            val unavailable = Session(lookup = missing)
            assertEquals(PinVerifyResult.Unavailable, unavailable.unlock())
            assertFalse(missing.hasKey())
            assertFalse(unavailable.keys.isUnlocked())
            assertTrue(unavailable.repo.failedAttemptLog().isEmpty())
            val retry = Session()
            assertEquals(PinVerifyResult.Success, retry.unlock())
            retry.verifyRecord()
        } finally { clear() }
    }

    @Test
    fun missingLegacyBindingDoesNotConsumeGuessesOrGenerateKeys() {
        seed()
        try {
            binding.clear()
            val session = Session()
            repeat(6) { assertEquals(PinVerifyResult.Unavailable, session.unlock()) }
            assertFalse(session.keys.isUnlocked())
            assertTrue(session.repo.failedAttemptLog().isEmpty())
            assertFalse(binding.hasKey())
            assertFalse(file.exists())
        } finally { clear() }
    }

    @Test
    fun interruptedLegacyChangeRecoversWithTheNewPassword() {
        val pin = "482915"
        seed(pin, CredentialKind.Pin)
        try {
            val legacy = Session(null)
            assertTrue(legacy.keys.unlock(pin.toCharArray()))
            assertTrue(legacy.keys.rewrap(pin.toCharArray(), replacement.toCharArray()))
            legacy.keys.lock()
            val recovered = Session()
            assertEquals(PinVerifyResult.Success, recovered.unlock(replacement))
            assertEquals(CredentialKind.Password, recovered.repo.credentialKind())
            recovered.verifyRecord()
            recovered.keys.lock()
            val restarted = Session()
            assertEquals(PinVerifyResult.Wrong, restarted.unlock(pin))
            assertEquals(PinVerifyResult.Success, restarted.unlock(replacement))
            restarted.verifyRecord()
        } finally { clear() }
    }

    @Test
    fun corruptAndMissingActiveFileNeverFallBackToOldCredentials() {
        seed()
        try {
            val first = Session()
            assertEquals(PinVerifyResult.Success, first.unlock())
            if (!file.exists()) {
                val master = first.keys.requireKey()
                try { first.store!!.commit(old.toCharArray(), CredentialKind.Password, master) }
                finally { master.fill(0) }
            }
            first.keys.lock()
            val original = file.readBytes()
            file.writeBytes(original.copyOf(10))
            repeat(2) {
                val damaged = Session()
                assertTrue(damaged.repo.hasCredential())
                assertEquals(PinVerifyResult.Unavailable, damaged.unlock())
                assertFalse(damaged.keys.isUnlocked())
                assertTrue(damaged.repo.failedAttemptLog().isEmpty())
                file.delete()
            }
            file.writeBytes(original)
            val restored = Session()
            assertEquals(PinVerifyResult.Success, restored.unlock())
            restored.verifyRecord()
        } finally { clear() }
    }

    @Test
    fun staleLegacyVerifierRecoversEvenAfterFourPriorFailures() {
        seed(old, CredentialKind.Password)
        try {
            // Simulate an interrupted pre-1.4.0 change: wrapped MSK uses `replacement`,
            // while legacy verifier prefs still expect `old`.
            val legacy = Session(null)
            assertTrue(legacy.keys.rewrap(old.toCharArray(), replacement.toCharArray()))
            legacy.keys.lock()

            var nowWall = 1_700_000_000_000L
            var nowMono = 10_000L
            val store = CredentialEnvelopeStore(context, name)
            val keys = SensitiveKeyManager(context, hasher, binding, "$name.keys", store)
            val repo = CredentialRepository(
                context = context,
                passwordHasher = hasher,
                hardwareBinding = binding,
                clock = { nowWall },
                monotonicClock = { nowMono },
                prefsName = "$name.repo",
                envelope = store,
            )

            // 4 wrong guesses reach FREE_ATTEMPTS; 5th guess triggers LockedOut.
            repeat(4) { assertEquals(PinVerifyResult.Wrong, unlockWithMasterPin(repo, keys, "wrong guess $it")) }
            assertTrue(unlockWithMasterPin(repo, keys, "wrong guess 4") is PinVerifyResult.LockedOut)

            // While lockout is still active, even the correct credential must wait.
            assertTrue(unlockWithMasterPin(repo, keys, replacement) is PinVerifyResult.LockedOut)

            // Once lockout expires, the real new credential must recover via MSK unwrap.
            nowWall += 60_000L
            nowMono += 60_000L
            assertEquals(PinVerifyResult.Success, unlockWithMasterPin(repo, keys, replacement))
            assertEquals(0L, repo.lockoutRemainingMillis())
            assertTrue(keys.isUnlocked())
            val bytes = fixture.readBytes()
            val payload = CipherPayload(bytes.copyOfRange(12, bytes.size), bytes.copyOfRange(0, 12))
            assertEquals("saved test record", SessionValueCipher(keys).decryptString(payload, "record"))
        } finally { clear() }
    }

    /** Explicit two-process run only. The normal suite never terminates instrumentation. */
    @Test
    fun processBoundary() {
        val phase = InstrumentationRegistry.getArguments().getString("recoveryPhase")
        if (phase == null) {
            // Regular runs verify that a leftover staging file cannot replace a valid credential.
            seed()
            try {
                val first = Session()
                assertEquals(PinVerifyResult.Success, first.unlock())
                first.repo.setMaster(first.keys, replacement, CredentialKind.Password, old)
                first.keys.lock()
                File(file.path + ".new").writeBytes(byteArrayOf(1, 2, 3))
                val retry = Session()
                assertEquals(PinVerifyResult.Success, retry.unlock(replacement))
                retry.verifyRecord()
            } finally { clear() }
            return
        }
        check(BuildConfig.AUTO_MIGRATE)
        if (phase == "verify") {
            val recovered = Session()
            assertEquals(PinVerifyResult.Success, recovered.unlock())
            recovered.verifyRecord()
            recovered.keys.lock()
            val verified = Session()
            assertEquals(PinVerifyResult.Success, verified.unlock())
            verified.verifyRecord()
            assertEquals("Verified", verified.store!!.status())
            assertFalse(context.getSharedPreferences("$name.keys", Context.MODE_PRIVATE).contains("wrapped_msk"))
            clear()
            File(context.noBackupFilesDir, "$name.phase").delete()
            return
        }
        require(phase in setOf("partial", "synced", "published", "retiring"))
        seed()
        fun interrupt(): Nothing {
            File(context.noBackupFilesDir, "$name.phase").writeText(phase)
            android.os.Process.killProcess(android.os.Process.myPid())
            error("Process termination failed")
        }
        val session = Session(CredentialEnvelopeStore(context, name) { out, bytes ->
            out.write(bytes, 0, if (phase == "partial") bytes.size / 2 else bytes.size)
            out.fd.sync()
            if (phase == "partial" || phase == "synced") interrupt()
        })
        assertEquals(PinVerifyResult.Success, session.unlock())
        assertTrue(file.exists())
        if (phase == "published") {
            // Recreate the state after rename but before the active marker was committed.
            check(context.getSharedPreferences("$name.auth.state", Context.MODE_PRIVATE).edit().clear().commit())
        } else {
            session.repo.retireLegacy()
        }
        interrupt()
    }
}
