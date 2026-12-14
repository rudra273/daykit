package com.daykit.core.security

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import android.util.Base64
import androidx.core.content.edit
import java.security.MessageDigest

/**
 * Result of a PIN verification attempt.
 *
 * [LockedOut] is returned when too many wrong attempts have accumulated; the
 * caller must wait [remainingMillis] before the PIN will be checked again. No
 * data is ever deleted on failure — the lockout only throttles guessing.
 */
sealed interface PinVerifyResult {
    data object Success : PinVerifyResult
    data object Wrong : PinVerifyResult
    data object Unavailable : PinVerifyResult
    data class LockedOut(val remainingMillis: Long) : PinVerifyResult
}

/** Shape of the master credential: digits on a PIN pad, or a typed password. */
enum class CredentialKind {
    Pin,
    Password,
}

class CredentialRepository(
    context: Context,
    private val passwordHasher: PasswordHasher,
    private val hardwareBinding: PinHardwareBinding,
    private val clock: () -> Long = System::currentTimeMillis,
    private val monotonicClock: () -> Long = { runCatching { SystemClock.elapsedRealtime() }.getOrDefault(0L) },
    // Overridable only so instrumented tests never touch the real credential.
    prefsName: String = PREFS_NAME,
    internal val envelope: CredentialEnvelopeStore? = null,
) {
    private val appContext = context.applicationContext
    private val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
    internal val verifyLock = Any()

    fun hasCredential(): Boolean {
        return envelope?.exists() == true || prefs.contains(KEY_SALT) && prefs.contains(KEY_HASH)
    }

    /** Kind of the stored credential. Credentials saved before kinds existed are PINs. */
    fun credentialKind(): CredentialKind =
        envelope?.current()?.kind ?: prefs.getString(KEY_KIND, null)
            ?.let { stored -> CredentialKind.entries.firstOrNull { it.name == stored } }
            ?: CredentialKind.Pin

    fun isHardwareBound(): Boolean = if (envelope?.exists() == true) {
        envelope.current()?.binding?.verifiedHardware() == true
    } else hasCredential() && hashVersion() == HASH_VERSION_HARDWARE && hardwareBinding.verifiedHardware()

    internal fun saveCredential(secret: CharArray, kind: CredentialKind = credentialKind()) {
        check(envelope == null)
        synchronized(verifyLock) {
            try {
                val salt = passwordHasher.newSalt()
                val (version, hash) = hashForStorage(secret, salt)
                prefs.edit(commit = true) {
                    putString(KEY_SALT, salt.encodeBase64())
                    putString(KEY_HASH, hash.encodeBase64())
                    putInt(KEY_HASH_VERSION, version)
                    putInt(KEY_PIN_LENGTH, secret.size)
                    putString(KEY_KIND, kind.name)
                    remove(KEY_FAILED_ATTEMPTS)
                    remove(KEY_LOCKED_UNTIL)
                    remove(KEY_LOCKED_ELAPSED_UNTIL)
                    remove(KEY_LOCKED_BOOT_COUNT)
                }
            } finally {
                secret.fill(' ')
            }
        }
    }

    /**
     * Verifies [secret] against the stored PIN, enforcing an escalating lockout.
     *
     * The lockout is checked and updated here (not in callers) so every unlock
     * surface is protected automatically and no screen can bypass it — including
     * ones that auto-submit on each keystroke.
     */
    fun verify(secret: CharArray): PinVerifyResult = synchronized(verifyLock) {
        return try {
            val now = clock()
            val remaining = currentLockoutRemainingMillis(now)
            if (remaining > 0L) {
                return PinVerifyResult.LockedOut(remaining)
            }

            val matches = if (envelope?.exists() == true) {
                val active = envelope.current() ?: return PinVerifyResult.Unavailable
                try { active.verify(secret) } catch (_: Exception) { return PinVerifyResult.Unavailable }
            } else {
                try {
                    // An absent legacy verifier may still be repaired by authenticating the
                    // original wrapped key. Keep that attempt subject to normal throttling.
                    val salt = prefs.getString(KEY_SALT, null)?.decodeBase64()
                    val expectedHash = prefs.getString(KEY_HASH, null)?.decodeBase64()
                    salt != null && expectedHash != null && matches(secret, salt, expectedHash)
                } catch (_: Exception) {
                    // A failed Keystore operation provides no evidence of a wrong guess.
                    return PinVerifyResult.Unavailable
                }
            }

            if (matches) {
                if (envelope == null && hashVersion() < HASH_VERSION_HARDWARE) {
                    // The PIN is only in hand at verify time, so upgrade here.
                    // saveCredential wipes its argument, so hand it a copy.
                    runCatching { saveCredential(secret.copyOf(), credentialKind()) }
                }
                prefs.edit(commit = true) {
                    remove(KEY_FAILED_ATTEMPTS)
                    remove(KEY_LOCKED_UNTIL)
                    remove(KEY_LOCKED_ELAPSED_UNTIL)
                    remove(KEY_LOCKED_BOOT_COUNT)
                }
                PinVerifyResult.Success
            } else {
                registerFailure(now)
            }
        } finally {
            secret.fill(' ')
        }
    }

    /**
     * Digit count of the stored PIN — sizes the unlock dots and the auto-submit
     * threshold. Falls back to [MIN_PIN_LENGTH] for credentials saved before the
     * length was recorded. Meaningless for [CredentialKind.Password].
     */
    fun pinLength(): Int = envelope?.current()?.length ?: prefs.getInt(KEY_PIN_LENGTH, LEGACY_DEFAULT_PIN_LENGTH)

    internal fun retireLegacy() {
        check(prefs.edit().remove(KEY_SALT).remove(KEY_HASH).remove(KEY_PIN_LENGTH)
            .remove(KEY_KIND).remove(KEY_HASH_VERSION).commit())
    }

    fun protection(): String = envelope?.current()?.let { it.binding.securityLevel() }
        ?: if (isHardwareBound()) hardwareBinding.securityLevel() else "Legacy"

    /** Remaining lockout in millis, or 0 if not currently locked out. */
    fun lockoutRemainingMillis(): Long = currentLockoutRemainingMillis(clock())

    /** Clears failed-attempt lockout counters after a cryptographic unwrap proves the secret. */
    internal fun clearLockout() = synchronized(verifyLock) {
        prefs.edit(commit = true) {
            remove(KEY_FAILED_ATTEMPTS)
            remove(KEY_LOCKED_UNTIL)
            remove(KEY_LOCKED_ELAPSED_UNTIL)
            remove(KEY_LOCKED_BOOT_COUNT)
        }
    }

    /**
     * Uses monotonic `elapsedRealtime` (when on the same boot) so advancing the wall clock
     * cannot bypass brute-force lockout, and clamps wall-clock remaining time to
     * [MAX_LOCKOUT_MILLIS] so rewinding the clock cannot trap the user indefinitely.
     */
    private fun currentLockoutRemainingMillis(nowWall: Long): Long {
        val boot = currentBootCount()
        val storedBoot = prefs.getInt(KEY_LOCKED_BOOT_COUNT, -1)
        val elapsedUntil = prefs.getLong(KEY_LOCKED_ELAPSED_UNTIL, 0L)
        val monoNow = monotonicClock()
        if (boot >= 0 && storedBoot == boot && elapsedUntil > 0L && monoNow > 0L) {
            return (elapsedUntil - monoNow).coerceIn(0L, MAX_LOCKOUT_MILLIS)
        }
        val wallUntil = prefs.getLong(KEY_LOCKED_UNTIL, 0L)
        if (wallUntil <= nowWall) return 0L
        return (wallUntil - nowWall).coerceAtMost(MAX_LOCKOUT_MILLIS)
    }

    private fun currentBootCount(): Int = runCatching {
        Settings.Global.getInt(appContext.contentResolver, Settings.Global.BOOT_COUNT, -1)
    }.getOrDefault(-1)

    private fun hashForStorage(secret: CharArray, salt: ByteArray): Pair<Int, ByteArray> {
        val argonHash = passwordHasher.hash(secret, salt)
        return try {
            HASH_VERSION_HARDWARE to hardwareBinding.bind(argonHash, createIfMissing = true)
        } finally { argonHash.fill(0) }
    }

    private fun matches(secret: CharArray, salt: ByteArray, expectedHash: ByteArray): Boolean {
        if (hashVersion() < HASH_VERSION_HARDWARE) {
            return passwordHasher.matches(secret, salt, expectedHash)
        }
        val hash = passwordHasher.hash(secret, salt)
        val candidate = try {
            hardwareBinding.bind(hash, createIfMissing = false)
        } finally { hash.fill(0) }
        return try { MessageDigest.isEqual(candidate, expectedHash) } finally { candidate.fill(0) }
    }

    private fun hashVersion(): Int = prefs.getInt(KEY_HASH_VERSION, HASH_VERSION_ARGON_ONLY)

    /**
     * Times of recent wrong PIN/password entries, newest first, across every
     * unlock surface. Unlike the lockout counter this survives a correct entry,
     * so the user can see that someone tried while they were away.
     */
    fun failedAttemptLog(): List<Long> =
        prefs.getString(KEY_FAILED_LOG, null)
            ?.split(',')
            ?.mapNotNull(String::toLongOrNull)
            .orEmpty()

    fun clearFailedAttemptLog() {
        prefs.edit { remove(KEY_FAILED_LOG) }
    }

    private fun registerFailure(now: Long): PinVerifyResult {
        val attempts = prefs.getInt(KEY_FAILED_ATTEMPTS, 0) + 1
        val lockMillis = lockoutForAttempts(attempts)
        val log = (listOf(now) + failedAttemptLog()).take(MAX_FAILED_LOG_ENTRIES)
        val monoNow = monotonicClock()
        val boot = currentBootCount()
        prefs.edit(commit = true) {
            putString(KEY_FAILED_LOG, log.joinToString(","))
            putInt(KEY_FAILED_ATTEMPTS, attempts)
            if (lockMillis > 0L) {
                putLong(KEY_LOCKED_UNTIL, now + lockMillis)
                if (monoNow > 0L && boot >= 0) {
                    putLong(KEY_LOCKED_ELAPSED_UNTIL, monoNow + lockMillis)
                    putInt(KEY_LOCKED_BOOT_COUNT, boot)
                }
            }
        }
        return if (lockMillis > 0L) {
            PinVerifyResult.LockedOut(lockMillis)
        } else {
            PinVerifyResult.Wrong
        }
    }

    /**
     * Escalating backoff: the first [FREE_ATTEMPTS] wrong tries cost nothing;
     * after that every additional block of [ATTEMPTS_PER_STEP] wrong tries adds
     * [STEP_MILLIS] of lockout, capped at [MAX_LOCKOUT_MILLIS].
     *
     * e.g. attempts 1–4: free; 5: 30s; 10: 60s; 15: 90s; ... up to 30 min.
     */
    private fun lockoutForAttempts(attempts: Int): Long {
        if (attempts <= FREE_ATTEMPTS) return 0L
        val steps = (attempts - FREE_ATTEMPTS + ATTEMPTS_PER_STEP - 1) / ATTEMPTS_PER_STEP
        return (steps * STEP_MILLIS).coerceAtMost(MAX_LOCKOUT_MILLIS)
    }

    /** Erases the stored PIN and its lockout state. Part of a full data reset. */
    fun clear() {
        prefs.edit(commit = true) { clear() }
    }

    private fun ByteArray.encodeBase64(): String = Base64.encodeToString(this, Base64.NO_WRAP)

    private fun String.decodeBase64(): ByteArray = Base64.decode(this, Base64.NO_WRAP)

    companion object {
        /** Minimum digits required for a new master PIN. */
        const val MIN_PIN_LENGTH = 6
        const val LEGACY_DEFAULT_PIN_LENGTH = 6
        const val RECOMMENDED_PIN_LENGTH = 8
        const val MAX_PIN_LENGTH = 12

        /** Bounds for a new alphanumeric master password. */
        const val MIN_PASSWORD_LENGTH = 15
        const val MAX_PASSWORD_LENGTH = 64

        /** Keeps typed input within what [kind] allows; digits only for a PIN. */
        fun sanitize(input: String, kind: CredentialKind): String = when (kind) {
            CredentialKind.Pin -> input.filter(Char::isDigit).take(MAX_PIN_LENGTH)
            CredentialKind.Password -> input.filterNot(Char::isISOControl).take(MAX_PASSWORD_LENGTH)
        }

        /** Why [secret] cannot be a new credential of [kind], or null when it can. */
        fun newCredentialError(secret: String, kind: CredentialKind, length: Int? = null): String? =
            when (kind) {
                CredentialKind.Pin -> when {
                    secret.length !in MIN_PIN_LENGTH..MAX_PIN_LENGTH || secret.any { !it.isDigit() } ->
                        "Use 6–12 digits"
                    length != null && length != secret.length -> "Enter exactly $length digits"
                    weakPin(secret) -> "Avoid repeated or sequential digits"
                    else -> null
                }
                CredentialKind.Password -> if (secret.length > MAX_PASSWORD_LENGTH)
                    "Use at most $MAX_PASSWORD_LENGTH characters" else passwordError(secret)
            }

        private fun weakPin(pin: String): Boolean {
            val digits = pin.map { it.digitToInt() }
            return (1..pin.length / 2).any { n -> pin.length % n == 0 && pin.take(n).repeat(pin.length / n) == pin } ||
                listOf(1, 9).any { step -> digits.zipWithNext().all { (a,b) -> (b-a+10)%10 == step } } ||
                pin in setOf("12312345", "112233", "11223344", "121314", "123321", "12344321")
        }

        fun passwordError(value: String): String? = when {
            value.trim().length < MIN_PASSWORD_LENGTH -> "Use at least 15 characters"
            value.toSet().size < 5 || value.lowercase().matches(
                Regex("(password|qwerty|letmein|daykit|welcome|admin|iloveyou|1234567890)[0-9!@#$%]*")
            ) -> "Choose a less predictable passphrase"
            else -> null
        }

        private const val PREFS_NAME = "daykit_credential_store"
        private const val KEY_SALT = "pin_salt"
        private const val KEY_HASH = "pin_hash"
        private const val KEY_HASH_VERSION = "pin_hash_version"
        private const val KEY_PIN_LENGTH = "pin_length"
        private const val KEY_KIND = "credential_kind"
        private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        private const val KEY_LOCKED_UNTIL = "locked_until_millis"
        private const val KEY_LOCKED_ELAPSED_UNTIL = "locked_elapsed_until_millis"
        private const val KEY_LOCKED_BOOT_COUNT = "locked_boot_count"
        private const val KEY_FAILED_LOG = "failed_attempt_log"
        private const val MAX_FAILED_LOG_ENTRIES = 20

        private const val HASH_VERSION_ARGON_ONLY = 1
        private const val HASH_VERSION_HARDWARE = 2

        private const val FREE_ATTEMPTS = 4
        private const val ATTEMPTS_PER_STEP = 5
        private const val STEP_MILLIS = 30_000L
        private const val MAX_LOCKOUT_MILLIS = 30 * 60_000L
    }
}
