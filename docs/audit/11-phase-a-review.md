# 11 — Phase A Critical Fixes Review

> **Reviewed branch**: `fix/critical-audit-phase-a` (commits `283d493f`..`33f22d37`), integrated onto `goal/clean-and-verified`.

## Summary

All 6 Phase A critical audit fixes were reviewed against the audit findings (`01-build-and-deps.md`, `02-backend-core.md`, `03-security-privacy.md`) and verified against the static gate (`compileGithubDebugKotlin`, `testGithubDebugUnitTest`, `lintGithubRelease`).

| ID | Commit | Review Verdict | Verification Status | Notes |
|---|---|---|---|---|
| `CORE-05` | `283d493f` | **APPROVED** | Verified by `ArgumentBuilderTest` | Inserts `--` delimiter before yt-dlp URLs in `YTDLRequest` to block option/argument injection. |
| `MAN-01` | `4d76d73c` | **APPROVED** | Verified in `AndroidManifest.xml` & `lintGithubRelease` | Removes invalid `<uses-permission android:name="android.permission.ACTION_OPEN_DOCUMENT" />`. |
| `CORE-03` | `f2a1b5c5` | **APPROVED** | Verified by `compileGithubDebugKotlin` & unit tests | Clamps `availableSlots` with `.coerceAtLeast(0)` and returns early from `collectLatest` in `DownloadWorker.kt` to prevent `IllegalArgumentException` in `take()`. |
| `CORE-07` | `3150678b` | **APPROVED** | `compileGithubDebugAndroidTestKotlin` passed; device upgrade via `adb install -r` passed (`versionCode=100000004`); `DatabaseMigrationTest` instrumented run pending unlocked device | `ensureLegacyDatabaseMigrated` copies `YTDLnisDatabase` (+ `-wal`, `-shm`) to `MediaSaverDatabase` on cold start while preserving legacy files for rollback. |
| `BLD-01` | `5f798539` | **APPROVED** | Gradle config & lint passed; `apksigner verify` pending CI / release keystore | Adds `signingConfigs.release` reading `keystore.properties` and wires `buildTypes.release.signingConfig` without altering `signingConfigs.debug`. |
| `SEC-09` | `33f22d37` | **APPROVED** | YAML syntax & CI workflow review passed; remote workflow execution not triggered (no push) | Pins GitHub Actions (`checkout`, `setup-java`, `upload-artifact`, `telegram-action`) to full commit SHAs, moves secrets to `env:`, and adds `test` and `lint` CI jobs. |

## Remaining Follow-Up Outside Phase A
- Instrumented execution of `DatabaseMigrationTest` (`:app:connectedGithubDebugAndroidTest`) when an unlocked device/emulator is available.
- CI release APK signing verification (`apksigner verify --print-certs`) on a release build with `keystore.properties`.
