package com.daykit.core.security

/**
 * Verifies [pin] and unwraps the MSK for the main unlock gate.
 *
 * Older versions wrote two stores in sequence: [SensitiveKeyManager.rewrap] first,
 * then [CredentialRepository.saveCredential]. If the process dies (or the second
 * write throws) in between, the MSK is wrapped by the new PIN while the verifier
 * still holds the old one. Without recovery neither PIN would open the vault.
 *
 * So when the verifier rejects a PIN (but is not locked out), we try the PIN
 * against the wrapped MSK itself. The GCM tag makes a successful unwrap proof of
 * the correct PIN, so this grants nothing a wrong guess could exploit; it only
 * heals the stale verifier. The lockout is still enforced first.
 */
fun unlockWithMasterPin(
    credentialRepository: CredentialRepository,
    sensitiveKeyManager: SensitiveKeyManager,
    pin: String,
): PinVerifyResult {
    val store = credentialRepository.envelope
    if (store != null) return synchronized(credentialRepository.verifyLock) {
        val activeLockout = credentialRepository.lockoutRemainingMillis()
        if (activeLockout > 0L) return@synchronized PinVerifyResult.LockedOut(activeLockout)
        val generation = sensitiveKeyManager.unlockGeneration()
        val result = credentialRepository.verify(pin.toCharArray())
        if (result == PinVerifyResult.Unavailable || (store.exists() && result != PinVerifyResult.Success))
            return@synchronized result
        val secret = pin.toCharArray()
        try {
            val key = try {
                sensitiveKeyManager.unwrap(secret)
            } catch (_: Exception) {
                return@synchronized PinVerifyResult.Unavailable
            } ?: return@synchronized if (result == PinVerifyResult.Success) {
                PinVerifyResult.Unavailable
            } else result
            try {
                if (result != PinVerifyResult.Success) {
                    // The GCM tag on the wrapped MSK proved this credential is valid despite
                    // a stale legacy verifier; clear the failure just recorded before unlocking.
                    credentialRepository.clearLockout()
                }
                if (!sensitiveKeyManager.unlockWithMasterKey(key, generation))
                    return@synchronized PinVerifyResult.Wrong
                // Migration is best effort. Never change the existing credential on failure.
                runCatching {
                    if (store.exists()) {
                        store.confirmColdStart(credentialRepository, sensitiveKeyManager)
                        store.reportMigration(store.status())
                    } else if ((com.daykit.BuildConfig.AUTO_MIGRATE || result != PinVerifyResult.Success) &&
                        sensitiveKeyManager.isUnlocked() && sensitiveKeyManager.unlockGeneration() == generation + 1) {
                        val kind = if (result == PinVerifyResult.Success) credentialRepository.credentialKind()
                            else if (pin.all(Char::isDigit) && pin.length in 6..12) CredentialKind.Pin
                            else CredentialKind.Password
                        store.reportMigration("Upgrading credential protection…")
                        store.commit(secret, kind, key)
                    } else store.reportMigration(store.status())
                }.onFailure(store::migrationFailed)
                PinVerifyResult.Success
            } finally { key.fill(0) }
        } finally { secret.fill(' ') }
    }
    return synchronized(credentialRepository.verifyLock) {
        val activeLockout = credentialRepository.lockoutRemainingMillis()
        if (activeLockout > 0L) return@synchronized PinVerifyResult.LockedOut(activeLockout)
        when (val verifyResult = credentialRepository.verify(pin.toCharArray())) {
            PinVerifyResult.Success -> {
                if (!sensitiveKeyManager.isInitialized()) {
                    // Heal a first-run crash between saveCredential() and initialize().
                    sensitiveKeyManager.initialize(pin.toCharArray())
                    PinVerifyResult.Success
                } else if (sensitiveKeyManager.unlock(pin.toCharArray())) {
                    PinVerifyResult.Success
                } else {
                    PinVerifyResult.Wrong
                }
            }

            PinVerifyResult.Wrong, is PinVerifyResult.LockedOut ->
                if (sensitiveKeyManager.isInitialized() && sensitiveKeyManager.unlock(pin.toCharArray())) {
                    // Also clears the failed attempt the stale verifier just recorded.
                    credentialRepository.saveCredential(pin.toCharArray())
                    PinVerifyResult.Success
                } else {
                    verifyResult
                }

            PinVerifyResult.Unavailable -> verifyResult
        }
    }
}
