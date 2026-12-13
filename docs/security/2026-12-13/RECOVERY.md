# Credential migration recovery checks

13 December 2026 · Android 15 arm64 emulator · isolated synthetic records

Both release configurations passed 271 JVM tests and 39 targeted Android tests each. All four additional process interruption checks passed on stage 2.

## Method

The [recovery suite](../../../app/src/androidTest/java/com/daykit/core/security/MigrationRecoveryTest.kt) uses dedicated SharedPreferences, Keystore aliases and a separate atomic file. It encrypts a test record with the original session key and checks authenticated decryption after recovery. It never reads the user's master credential. The SQLCipher upgrade fixture and the credential fixtures exercise different layers.

| Condition | Result |
|---|---|
| Simulated ENOSPC after half the migration write | Existing credentials and record remained usable. Stage 2 retried on the next unlock. |
| Simulated ENOSPC replacing an existing credential | Previous credential file remained byte-identical. Old password opened the record and the unsuccessful replacement was rejected. |
| Short write during PIN-to-password change | Incomplete file rejected before publication. Original six-digit keypad and PIN worked. A subsequent successful change rejected the prior PIN. |
| Temporary empty Keystore lookup simulated with an absent alias | No failed guess was recorded. Retrying with the original binding decrypted the record. |
| Deleted test binding | Six attempts returned storage unavailable. No replacement key or incorrect PIN log was created. No recovery claim for a permanently lost key. |
| Interrupted legacy change with a stale PIN verifier | The replacement password recovered the record and the old PIN was rejected after the repair. |
| Truncated or missing active file with a surviving marker | Remained locked without accepting the legacy credential. The test restored the original bytes to verify the record. DayKit cannot recreate a missing file automatically. |
| Leftover staging file | Valid published credential remained in use. |

## Controlled process interruptions

On a disposable stage 2 test installation only, invoke the instrumentation method `com.daykit.core.security.MigrationRecoveryTest#processBoundary` with the `recoveryPhase` argument. Each deliberate termination reports a crashed instrumentation process. Confirm the requested phase in the fixture marker before invoking the same method with `verify` in a fresh process. Repeat separately for each phase.

- `partial` stops while the temporary file contains half the payload.
- `synced` stops after flushing the entire temporary payload and before publication.
- `published` recreates the missing active marker after publication, then stops the process.
- `retiring` recreates interrupted legacy cleanup by removing the old verifier while retaining the key wrap, then stops the process.

The last two cases reconstruct the persisted states. They do not time a kill inside Android's filesystem or SharedPreferences implementation. The verification run checks the original encrypted record, opens it again through a fresh store, checks Verified status and confirms removal of the legacy wrap.

## Limits

These tests inject write errors without exhausting device storage. They do not exercise physical power loss, a real vendor Keystore outage, or a signed Play upgrade. Real-device testing should still cover biometric enrollment changes, low free space, StrongBox and TEE hardware, and access after an interrupted upgrade. Preserve affected installations and verified backups. Never clear user storage to resolve a migration problem.
