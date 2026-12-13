# DayKit security rollout

## Build selection

All builds use the current version in `app/build.gradle.kts`, currently 1.4.0 (16). Update the version name and code there together for each new release. The old `daykitSecurityStage` property no longer selects a version or changes migration behavior.

Automatic migration is enabled. For historical upgrade tests, use archived builds of 1.3.1 (15) and earlier. Before installing on a phone, compare the APK version code with the installed version and stop if the APK is older.

Use a disposable test device with synthetic records. The debug instrumentation suite must never be installed over a user's release build.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug :app:assembleDebugAndroidTest :app:lintRelease
./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.daykit.core.security.PinHardeningTest,com.daykit.core.security.SensitiveValueCipherTest,com.daykit.core.backup.BackupRoundTripTest,com.daykit.core.data.RecentlyDeletedRepositoryTest
```

## Compatibility and recovery

- The master key, existing SQLCipher database and vault blobs stay in place. The new atomic file holds a verifier and authenticated wrap of the same master key. Password changes invalidate the prior credential immediately. Automatic migration retains legacy material until successful master authentication following a process restart. An existing atomic envelope takes precedence, even if its key becomes unavailable.
- In stage 2, the first eligible unlock in each process offers the existing PIN or password before automatic fingerprint authentication. Fingerprint remains available to defer. After the first master unlock, DayKit reopens the persisted credential and compares the recovered master key before displaying **Protected**. Warm reopens retain the old material. When Android next starts a fresh process, a successful master unlock finishes verification and retires the old material. No user-initiated restart is required. The timing depends on normal process turnover and credential use.
- A biometric unlock leaves migration pending. An existing PIN on hardware where the new binding cannot be verified stays usable in legacy storage. A long password is required for new setups and credential changes there.
- Legacy record IVs contain 12 bytes. Version 2 adds a format byte to the stored IV field. Both builds read both encodings. The backup payload keeps its existing version and adds an optional encrypted inventory.
- A password change cannot protect previous backup files. Verify the new export and perform a test restore before deciding what to do with older copies. A successful file check alone does not prove every section will restore. Optional vault content has a 4 MiB limit and the complete backup has a 16 MiB limit.
- Never recommend clearing app data, reinstalling or downgrading as an upgrade fix. When authentication fails, retry after device unlock, use the manual PIN/password input for interrupted credential changes or try an enrolled biometric. Protect accessible data with a verified export. If the database key itself is lost, the biometric wrap cannot recover the database.

## Required release checks

1. Use minified builds signed with the same test identity. Test 14 → 15 → 16 and 14 → 16 upgrades on Android 12–16 with physical StrongBox and TEE devices plus an unverified device. Preserve app data between installs. Compare record IDs, content, file hashes, attachments, trash, app locks, preferences and backup selections before and after a cold restart.
2. Exercise PIN lengths 6–12, password changes in both directions, missing legacy length metadata, biometric-only opening, enrollment changes and automatic backup after unlock. Interrupt each write phase and repeat under low storage and transient Keystore failures. Confirm no invalid state triggers first-run key generation.
3. Check capture protection, background locking, unsaved edits, return from pickers, multi-window, delayed callbacks and clipboard replacement. Confirm widgets still refresh. Verify wrong credentials never complete an operation. Check release logs for sensitive data.
4. Use a test Google account. Restore legacy local and Drive backups, then test new backups on a second installation with every optional tool enabled. Exercise interrupted uploads, quota failures, missing files, incorrect passwords, corrupted entries and cloud authorization requiring an external activity. Confirm failed verification never runs retention.
5. Review the resolved release dependency graph, native libraries and independent mobile security assessment before production approval.

## Distribution and halt criteria

Run internal testing for at least three days and closed testing for seven. For each production update use 1% and 5% for at least 48 hours each, then 20% and 50% for at least 72 hours each. Review Android vitals, tester feedback and support reports at each step. At low volume, extend the observation window until representative upgrades have been verified.

Halt expansion on a confirmed data discrepancy, unexpected lockout, backup verification regression or unauthorized disclosure. Preserve the affected installation. Ship a higher-version fix that understands both storage formats. Never deploy the original 1.3.0 reader over a migrated installation.

## Verify a backup without changing the installation

Open Settings → Backup & Restore. For Drive, choose Show all and find the backup by date. For a local file, use the local backup controls. Choose **Verify & restore**, enter that file's backup password and choose **Verify backup**. Review the section counts and select **Done**. This path does not upload, prune, replace or import anything on the live installation. A failed backup password check does not attempt to unlock the master credential.

- Verification authenticates the envelope, checks the available inventory and supported schemas, then imports into a fresh in-memory Room database, temporary encrypted vault and private preference buffers. The trial checks record identities and contents including note image and vault bytes. Timer state can be normalized during import, expired Focus blocks are skipped, and preferences are parsed through their allowlisted importers. A successful trial covers the sections present in the file. It cannot establish that a missing or excluded section was originally backed up.
- **Restore missing** requires fresh authentication. A single-use, session-encrypted preview binds the operation to the verified payload. Locking, leaving the screen or closing the preview discards access. The merge keeps existing IDs, including trash, preserves local timer and bill conflicts, and skips images of existing notes. The preview counts include child records. Restoring app preferences and legacy Event Light settings requires a separate opt-in. Restoring App Lock selections and Focus rules can restrict access on a device with permissions.
- Restore checks free space again and recomputes the merge in a Room transaction. Changed additions require another verification. The rollback point consists of the SQLCipher transaction and an encrypted, app-private journal containing preference changes and newly allocated vault filenames. The journal is written before publication. A marker committed in the same transaction determines whether startup should reverse the external changes or finish cleanup. Recovery retries before another restore. If interrupted, reopen DayKit with free space available and verify the same file again. Keep the original backup.
- The rollback point protects an interrupted operation. It is discarded after success and provides no user-facing undo after a confirmed restore. Alarms, monitors and widgets refresh after commit. Keep fresh-install and signed physical-device recovery drills in the release checklist.
