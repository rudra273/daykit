# DayKit security review · 13 December 2026

**Release recommendation — hold the Key Store rollout for high-value secrets.** The Android app has several strong controls. The main concerns are what happens when Keystore fails, what an already unlocked session authorizes, and whether a backup can recover every secret.

Reviewed DayKit 1.3.0 (14), branch `dev`, revision `c062924`, min SDK 31 and target SDK 36. Source references below are relative to [the application package](../app/src/main/java/com/daykit). Priorities reflect the impact of storing passwords, recovery codes, wallet phrases, card details and PINs together. Findings describe code paths and risk conditions. No external compromise was demonstrated.

## What is working

- SQLCipher protects the Room database with a random 32-byte passphrase wrapped by Android Keystore. Key Store, Secure Notes and File Vault keys also use a separate, session-only encryption key. See [AppContainer](../app/src/main/java/com/daykit/AppContainer.kt#L175) and [SessionValueCipher](../app/src/main/java/com/daykit/core/security/SessionValueCipher.kt).
- The normal master credential path uses Argon2id with 64 MiB, three iterations and parallelism two, followed by a Keystore HMAC. The app uses AES-GCM to wrap a random 256-bit master key. PIN attempts have a shared escalating delay. Optional [biometric unlock](../app/src/main/java/com/daykit/core/security/BiometricUnlockManager.kt#L54) requires a strong biometric for each key operation.
- File Vault uses Tink streaming authenticated encryption with per-file keys. The release manifest disables system backup, the extraction rules exclude cloud and device transfer, and the file provider is private with narrow share paths. The app encrypts its own backups before writing or uploading them.

## Release priorities

### 1. High · Prevent silent loss of device binding

[SensitiveKeyManager](../app/src/main/java/com/daykit/core/security/SensitiveKeyManager.kt#L255) and [CredentialRepository](../app/src/main/java/com/daykit/core/security/CredentialRepository.kt#L162) independently fall back to Argon2id alone on errors. This can affect new setup or credential changes. A copy of an unbound verifier or wrapped key could permit offline guesses against a short PIN. Acquiring those private files requires additional access. SQLCipher has its own separate protection.

[HowSecureScreen](../app/src/main/java/com/daykit/feature/settings/ui/HowSecureScreen.kt#L145) infers StrongBox or TEE protection from the verifier version and key presence alone. Neither the actual hardware security level nor the master key wrap version is checked. Falling back from StrongBox to a verified TEE is reasonable. Silently dropping the binding is the concern.

**Release check.** Require verified binding for new PINs, retain the last working state on failure and offer a retry. Keep legacy installs readable and upgrade them after a successful unlock. Check both stored versions and [Android KeyInfo.securityLevel](https://developer.android.com/privacy-and-security/keystore) before advertising hardware protection. Distinguish temporary lookup failures from permanently missing keys. Test all combinations on StrongBox and TEE devices.

### 2. High · Protect bulk export and the most sensitive actions

An already unlocked session can [set the first backup password](../app/src/main/java/com/daykit/feature/settings/ui/BackupRestoreScreen.kt#L1023) and [export a local backup](../app/src/main/java/com/daykit/feature/settings/ui/BackupRestoreScreen.kt#L338) without fresh master authentication. Changing an existing backup password checks the old password. Restoring and removing it have additional checks. [Key Store reveal and copy](../app/src/main/java/com/daykit/feature/keystore/ui/KeyStoreScreen.kt#L665) and [vault export to shared storage](../app/src/main/java/com/daykit/feature/filelocker/ui/FileLockerScreen.kt#L234) also rely on the session. Someone holding an already unlocked phone could take sensitive data. Background grace defaults to 10 seconds and can reach 60 seconds.

**Release check.** Require fresh master authentication or a cryptographically verified strong biometric for manual bulk exports, backup setup and destination changes. Bind approval to the intended action and invalidate it on lock. Apply the same protection to revealing or copying wallet phrases, recovery codes and PINs. Keep scheduled backups limited to the approved account and settings. Default to immediate lock for sensitive screens. See [OWASP MASVS-AUTH-3](https://mas.owasp.org/MASVS/controls/MASVS-AUTH-3/).

### 3. High · Strengthen the independent backup password

[BackupToolKeys](../app/src/main/java/com/daykit/core/backup/BackupContributor.kt#L50) always includes Key Store and Secure Notes. [BackupCrypto](../app/src/main/java/com/daykit/core/backup/BackupCrypto.kt#L14) derives the portable encryption key from the backup password alone. The destination app checks its own master credential on restore, but that check cannot protect a copied file. The UI accepts eight characters. A weak or reused password exposes the entire included collection to offline guessing if the encrypted file is obtained.

**Release check.** Offer a generated high-entropy recovery password, encourage independent storage and require a long unique passphrase for new user-chosen passwords. Reject common choices locally. Allow existing backups to restore. Explain that changing the password only protects future exports. Verify a fresh backup before retiring older copies. Clearly disclose included sensitive fields and let users decide whether to back up their highest-value records.

### 4. High · Make credential changes recoverable

[SecuritySettingsScreen](../app/src/main/java/com/daykit/feature/settings/ui/SecuritySettingsScreen.kt#L507) saves the new key wrap and then the verifier in separate preference files. A crash between writes can leave the old input type and length. [MasterPinUnlock](../app/src/main/java/com/daykit/core/security/MasterPinUnlock.kt#L34) tries to heal a stale verifier, but the [unlock UI](../app/src/main/java/com/daykit/MainActivity.kt#L439) still selects the old keypad. A new alphanumeric password may be impossible to type after an interrupted PIN-to-password switch. The existing interrupted-change test covers two equal-length PINs.

**Release check.** Persist the wrap, verifier, credential kind, length and versions together in one durable transaction. Check [write success](https://developer.android.com/reference/android/content/SharedPreferences.Editor#commit()) before reporting completion. Preserve the original key through migration. Distinguish first use from missing key material on an existing install. Test interrupted writes, failed storage, cold restart, both directions of type change and PIN length changes.

### 5. High · Stop incomplete backups before retention runs

[KeyStoreRepository](../app/src/main/java/com/daykit/feature/keystore/data/KeyStoreRepository.kt#L132) and [SecureNoteRepository](../app/src/main/java/com/daykit/feature/notes/data/SecureNoteRepository.kt#L169) omit null results during export. Their decoders rethrow a locked-session error but return null for other failures, including unreadable records. A backup can therefore appear successful with missing data. Repeated incomplete uploads could eventually [prune previous good backups](../app/src/main/java/com/daykit/core/backup/GoogleDriveBackupClient.kt#L55).

**Release check.** Fail the entire export if any live record fails authentication or decoding. Verify counts and record IDs against a consistent snapshot, and keep the last known-good backup until the new copy is verified. Never mark an incomplete export successful or prune older copies. Show the last successful backup separately from password setup on the [security screen](../app/src/main/java/com/daykit/feature/settings/ui/HowSecureScreen.kt#L174).

## Additional hardening

| Area | Risk and next step |
|---|---|
| Session lifecycle | [The UI remains mounted behind the lock dialog](../app/src/main/java/com/daykit/MainActivity.kt#L596). Editor drafts, open previews and revealed state can outlive the cached key. Clear sensitive UI state on lock, release media streams, and update key availability and UI lock state atomically. Check screen-off during authentication, split screen, rotation, pending pickers and task restoration. No lock-screen bypass was confirmed. |
| Clipboard | [SensitiveClipboard](../app/src/main/java/com/daykit/core/util/SensitiveClipboard.kt#L88) clears the current clip without checking ownership and drops its deadline before confirming success. A replacement clip could be cleared or a secret could linger. Use a unique non-secret marker per copy, check ownership and expiry, retry on focus if needed, and avoid copying high-value secrets by default. [Android clipboard guidance](https://developer.android.com/privacy-and-security/risks/secure-clipboard-handling) explains preview and access limits. |
| External media | Shared items require confirmation. [The import stream](../app/src/main/java/com/daykit/feature/filelocker/data/VaultFileRepository.kt#L424) has no byte budget and the app tries to delete the original after import. Limit item counts and total bytes, reserve free space, support cancellation, verify URI access and require explicit move consent. Test slow providers and incomplete reads. See [Android content resolver guidance](https://developer.android.com/privacy-and-security/risks/content-resolver). |
| Logs | [FileLockerScreen](../app/src/main/java/com/daykit/feature/filelocker/ui/FileLockerScreen.kt#L180) logs the full failed import URI and exception. Remove provider identifiers, paths and raw errors from release logs. This is metadata exposure to privileged diagnostics. See [Android logging guidance](https://developer.android.com/privacy-and-security/risks/log-info-disclosure). |
| Record integrity | [Key Store associated data](../app/src/main/java/com/daykit/feature/keystore/data/KeyStoreRepository.kt#L270) identifies the field but omits the record ID. Add a versioned format authenticating stable record ID, field and format together. Preserve old reads during migration. This adds protection if database writes are already compromised. |

## Verification and limits

| Check | Result |
|---|---|
| JVM unit tests, forced rerun | 242 passed across 48 suites, no skips |
| Debug APK and Android test APK | Both built successfully |
| Android 15 temporary emulator with synthetic data | 24 passed across PinHardeningTest, SensitiveValueCipherTest, BackupRoundTripTest and RecentlyDeletedRepositoryTest |
| Release lint and merged manifest | 0 errors, 200 warnings, 25 hints. No Security-category lint findings. The 22 dependency update warnings do not establish known vulnerabilities. |

The backup round-trip suite uses in-memory databases and excludes File Vault blobs and several preference-backed contributors. Before release, verify a minified build on physical devices, test real biometric re-enrollment and Keystore failures, exercise a cross-device restore including vault files with a test account, and scan the resolved release dependencies and native libraries against current advisories. Review exported receivers and optional high-privilege services against least privilege. These checks did not include a penetration test, a live Drive account, a signed Play artifact or a full dependency advisory scan.
