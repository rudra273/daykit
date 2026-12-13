# DayKit dependency remediation · 13 December 2026

The [original assessment](../README.md) records the pre-update state. Stage 1 and stage 2 now select the same release runtime modules. This review covers local builds. Production distribution remains pending.

## Findings after the change

- Media3 now resolves Guava 33.7.2-android through a Gradle constraint. This is the first patched Android version in [GHSA-xxph-c9ww-hj94](https://github.com/advisories/GHSA-xxph-c9ww-hj94). The [runtime inventory](runtime.csv) contains 175 modules and 137 artifacts. Rechecking the same 7,322-record OSV Maven snapshot identified eight matching affected-package entries and **zero affected resolved versions**. The snapshot date and hash are in the original assessment. This check cannot rule out unreported issues.
- [SQLCipher 4.21.0](https://www.zetetic.net/blog/2026/12/01/sqlcipher-4.21.0-and-5.0.0-rc-release/) replaces 4.15.0. The [native release inventory](native.csv) covers 16 shared objects. The SQLCipher binaries for all four ABIs contain SQLite 3.54.1, beyond both [upstream fix versions](https://www.sqlite.org/cves.html) in the original review. All merged native inputs matched their AAR entries. The stripped outputs retained RELRO, immediate binding, non-executable stack declarations and 16 KiB minimum load alignment.
- LibTomCrypt still reports 1.18.2. The [Android 4.21.0 source tag](https://github.com/sqlcipher/sqlcipher-android/tree/v4.21.0/sqlcipher/src/main/jni/libtomcrypt) pins [vendor commit 476a957](https://github.com/sqlcipher/libtomcrypt/commit/476a9579ae94f32b9ea9e2747bfb04b302370259). The changed lines in the relevant decoder match [upstream fix 508](https://github.com/libtom/libtomcrypt/pull/508) for CVE-2019-17362. This resolves the source-level question. The distributed binaries were not independently reproduced.
- Other resolved changes were AndroidX SQLite and framework modules 2.6.2 → 2.7.0, failureaccess 1.0.2 → 1.0.3 and jspecify 1.0.0 → 1.0.1. No changes to the DayKit schema, encryption credentials or database file location were required.

## Upgrade evidence

On a disposable Android 15 arm64 emulator, SqlCipherUpgradeTest created a synthetic database using DayKit's Room schema under 4.15.0. The new debug APK and test APK were installed in place. The test confirmed the 4.21.0 engine, encrypted file header check, SQLite integrity check, SQLCipher page authentication check, byte equality for an 8,193-byte fixture, a successful update and persistence after reopening. No user records were accessed.

To repeat, build the older dependency set with this test included. Install both APKs on an isolated test device and pass the instrumentation arguments below. Replace both APKs in place with the new build and run verification without clearing storage.

```sh
adb -s "$SERIAL" shell am instrument -w -e class com.daykit.core.data.SqlCipherUpgradeTest -e cipherPhase seed com.daykit.test/androidx.test.runner.AndroidJUnitRunner
# Install the replacement app and test APKs using adb install -r before verifying.
adb -s "$SERIAL" shell am instrument -w -e class com.daykit.core.data.SqlCipherUpgradeTest -e cipherPhase verify -e expectedCipher 4.21.0 com.daykit.test/androidx.test.runner.AndroidJUnitRunner
```

Both configurations passed 271 JVM tests each. Stage 2 release optimization with R8 also passed. The updated stage 2 build passed 31 targeted instrumentation tests including local Media3 WAV playback, encrypted database reopening, PIN handling, encrypted values, backup round trips and trash handling. The cross-version test was run separately. These checks do not cover signed Play delivery, physical-device upgrade paths, live Google Drive recovery, or interrupted credential writes.
