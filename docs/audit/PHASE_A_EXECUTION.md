# Phase A Critical Audit Fixes — Execution Report

**Branch**: `fix/critical-audit-phase-a` (created from `main` at `6e224786`)  
**Final Verification**:
- `./gradlew :app:compileGithubDebugKotlin --no-daemon` — **PASSED**
- `./gradlew :app:testGithubDebugUnitTest --no-daemon` — **PASSED** (247/247 tests across 18 suites, 0 failures, 0 skipped)
- `./gradlew :app:lintGithubRelease --no-daemon` — **PASSED** (0 lint errors)

## Summary Table

| ID | Status | File(s) | Commit | Test | Verification | Notes / deviation |
|---|---|---|---|---|---|---|
| CORE-05 | APPLIED | `app/src/main/java/com/mediasaver/app/core/models/YTDLRequest.kt`, `app/src/test/java/com/mediasaver/app/ArgumentBuilderTest.kt` | `283d493f` | ✅ | ✅ | `YTDLRequest` has constructors `(String)` and `(List<String>)` with `addCommands(...)` rather than named `options`/`customCommandList` constructor params; adapted the 2 new unit tests in existing `ArgumentBuilderTest.kt` to use `YTDLRequest(listOf(...))` + `.addCommands(...)`. |
| MAN-01 | APPLIED | `app/src/main/AndroidManifest.xml` | `4d76d73c` | N/A | ✅ | Removed `<uses-permission android:name="android.permission.ACTION_OPEN_DOCUMENT" />` at line 18. Verified `AndroidManifest.xml` has no remaining occurrences and `app/src/main/java` only uses `Intent.ACTION_OPEN_DOCUMENT` / `Intent.ACTION_OPEN_DOCUMENT_TREE`. |
| CORE-03 | APPLIED | `app/src/main/java/com/mediasaver/app/work/DownloadWorker.kt` | `f2a1b5c5` | ✅ | ✅ | Enclosing lambda at line 140 is `collectLatest`, so used `return@collectLatest`. Preserved `hasDownloadDelay` branch (`1 - running.size`), clamped `availableSlots` via `.coerceAtLeast(0)`, and protected both `priorityItemIDs.take(availableSlots)` and `items.take(availableSlots)`. |
| CORE-07 | APPLIED | `app/src/main/java/com/mediasaver/app/database/DBManager.kt`, `app/src/androidTest/java/com/mediasaver/app/DatabaseMigrationTest.kt` | `3150678b` | ⚠️ | ⚠️ | `ensureLegacyDatabaseMigrated(context)` placed on `DBManager.Companion` as `internal` (instead of `private`) so `DatabaseMigrationTest` in `com.mediasaver.app` can invoke it directly. `compileGithubDebugKotlin` and `compileGithubDebugAndroidTestKotlin` passed; instrumented execution is `UNVERIFIED` (no `adb`/emulator). |
| BLD-01 | APPLIED | `app/build.gradle`, `.github/workflows/android.yml` | `5f798539` | N/A | ⚠️ | Left existing `signingConfigs.debug` / `keystore.properties` `try/catch` block untouched; added `signingConfigs.release` supporting both `storeFile`/`storePassword`/`keyAlias`/`keyPassword` and `signingConfig.*` keys, defaulting `storeFile` to `release_keystore.jks` (CI writes `app/release_keystore.jks` and `keystore.properties`). Added `apksigner verify --print-certs` after the matrix build step rather than removing the build step itself. `compileGithubDebugKotlin` passed; `apksigner verify` is `UNVERIFIED` locally (`keystore.properties` absent). |
| SEC-09 | APPLIED | `.github/workflows/android.yml` | `33f22d37` | N/A | ✅ | `.github/workflows/tg-bot.yml` already used `env:` for secrets and had no third-party `uses:` actions. In `android.yml`: pinned `actions/checkout` (`11d5960a326750d5838078e36cf38b85af677262`, v4.4.0), `actions/setup-java` (`cf277c60eb25467037889841efdb72551f06f6c3`, v4.9.1), `actions/upload-artifact` (`ea165f8d65b6e75b540449e92b4886f43607fa02`, v4.6.2), `appleboy/telegram-action` (`68ac04bda0e0f4755e24649161566b4b6732cc83`, v1.1.2); moved `BASE_64_SIGNING_KEY` and `LOCAL_PROPERTIES` from inline `run:` to `env:`; added `pull_request` trigger plus `test` and `lint` jobs. |

## What I could NOT verify

- **Instrumented test (`CORE-07`)**: `:app:connectedGithubDebugAndroidTest` was not run because `adb` / an Android emulator is not available in this environment (`compileGithubDebugAndroidTestKotlin` passed).
- **Release APK signing (`BLD-01`)**: `keystore.properties` is absent locally, so `assembleGithubRelease` signing and `apksigner verify --print-certs` could not be executed locally.
- **CI workflow execution (`SEC-09`)**: GitHub Actions workflow execution on PR/push was not triggered (no push to remote).
- **Deviations from audit references**:
  - `YTDLRequest.kt`: constructor takes `List<String>` / `String` + `addCommands(...)` rather than `options` and `customCommandList` constructor parameters.
  - `DownloadWorker.kt`: enclosing block is `collectLatest` (`return@collectLatest`), and both `priorityItemIDs.take(...)` and `items.take(...)` plus `hasDownloadDelay` needed the clamped `availableSlots`.
  - `DBManager.kt`: `ensureLegacyDatabaseMigrated` made `internal` on `DBManager.Companion` so `DatabaseMigrationTest` can call it.
  - `android.yml`: CI writes `app/release_keystore.jks` and `keystore.properties`, and uses `matrix.task` (`Build ${{ matrix.flavor }} APK release`), so `Verify release APK is signed` was added after the build step rather than replacing it.
