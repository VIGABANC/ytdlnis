# 00 — MediaSaver Audit Executive Summary

- **Project**: `com.mediasaver.app` (`minSdk 24`, `targetSdk 36`, Room v29, 324 Kotlin/Java files, 166 layouts)
- **Checks Run**: `:app:testGithubDebugUnitTest` (**245/245 passed**), `:app:lintGithubRelease` (**0 errors, 616 warnings, 6 hints**)

## Current worktree disposition (2026-12-15)

The table below is the historical baseline audit. Its original `CONFIRMED` labels are not current defect status. The approved Critical/High fixes have been applied in the working tree and are covered by the current automated gate (`:app:testGithubDebugUnitTest :app:lintGithubRelease :app:assembleGithubDebug`, successful). The remaining release checks are hardware- or signing-dependent and are tracked as `BLOCKED` in [`RELEASE_VERIFICATION_MATRIX.md`](RELEASE_VERIFICATION_MATRIX.md).

| Historical findings | Current disposition |
|---|---|
| `BLD-01`, `SEC-01`, `SEC-06`, `SEC-09`, `CORE-07`, `MAN-01` | Fixed in source/CI; signed release artifact still blocked by unavailable local keystore. |
| `CORE-05`, `CORE-03`, `CORE-02`, `CORE-08`, `CORE-09`, `SEC-05`, `SEC-03`, `SEC-08`, `UI-02/UI-03` | Fixed in the current worktree; device/process-death and accessibility behavior remain pending physical verification. |
| All screen/action/state rows | Traced in `RELEASE_VERIFICATION_MATRIX.md`; phone-dependent rows remain `BLOCKED`, not passed by inference. |

## Top 15 Findings

| # | ID | Severity | Location | Summary | Status |
|---:|---|---|---|---|---|
| 1 | `BLD-01` | **Critical** | `app/build.gradle:37-44,71-77` | Release APKs are **unsigned** (`keystore.properties` only configures `signingConfigs.debug`; `buildTypes.release` has no `signingConfig`). | CONFIRMED |
| 2 | `SEC-01` | **Critical** | `WebViewEngineImpl.kt:156-159,533-539`; `MediaDetector.kt:17-109` | 4 `@JavascriptInterface` bridges exposed to all origins; `MediaDetector.onMediaBatch` accepts untrusted `pageUrl` for cookie lookup; `StartPageBridge.navigate` allows arbitrary page-driven navigation. | CONFIRMED |
| 3 | `SEC-06` | **Critical** | `PackageBase.kt:216-246`; `UpdateUtil.kt:181-221`; `ApkInstallUtil.kt` | Runtime binaries & app updates downloaded from `deniscerri/*` to shared external storage with **no SHA-256 or signature verification** before install. | CONFIRMED |
| 4 | `SEC-09` | **Critical** | `.github/workflows/android.yml:48-55,102` | CI interpolates `${{ secrets.* }}` inline in `run:`, uses unpinned `appleboy/telegram-action@master` with `TELEGRAM_TOKEN`, and runs **no** unit tests or lint. | CONFIRMED |
| 5 | `CORE-07` | **Critical** | `DBManager.kt:101` | Room DB renamed from `"YTDLnisDatabase"` to `"MediaSaverDatabase"` with no migration/file-rename step, causing data loss for existing installs. | CONFIRMED |
| 6 | `MAN-01` | **Critical** | `AndroidManifest.xml:18` | Bogus `<uses-permission android:name="android.permission.ACTION_OPEN_DOCUMENT" />` (Intent action declared as permission). | CONFIRMED |
| 7 | `CORE-05` | **High** | `YTDLRequest.kt:48-54` | `urls` appended to `yt-dlp` command without `--` delimiter, enabling CLI argument injection if a URL starts with `-`. | CONFIRMED |
| 8 | `CORE-03` | **High** | `DownloadWorker.kt:174-183` | `maxConcurrentDownloads - running.size` can go negative under `AdaptiveConcurrencyManager` throttling, crashing `items.take(...)` with `IllegalArgumentException`. | CONFIRMED |
| 9 | `CORE-02` | **High** | `DownloadWorker.kt:312-317`; `MainActivity.kt:492-515` | Per-line `CoroutineScope(Dispatchers.IO).launch` races on `StringBuilder`; `MainActivity` launches `Snackbar.make` on `Dispatchers.Default`. | CONFIRMED |
| 10 | `CORE-08` | **High** | `Migrations.kt:17-28,35-45` | Manual migrations `13->14` and `20->21` leak unclosed `Cursor`s and use SQL string concatenation instead of bound parameters. | CONFIRMED |
| 11 | `CORE-09` | **High** | `DownloadWorker.kt:134-136`; `AlarmScheduler.kt:39-42` | **852 `!!` occurrences**; unguarded `getString(...)!!` and `.split()[...].toFloat()`/`.toInt()` crash on malformed prefs (`download_delay`, `schedule_start`). | CONFIRMED |
| 12 | `SEC-05` | **High** | `PageMediaResolver.kt:435-445` | SSRF guard skips DNS resolution for regular hostnames, leaving DNS rebinding / `*.nip.io` unblocked. | CONFIRMED |
| 13 | `SEC-03` | **High** | `WebViewEngineImpl.kt:133-155,515-528` | Incognito relies solely on `MULTI_PROFILE` ephemeral deletion; `CookieManager.setAcceptCookie(false)` and `saveFormData=false` are never set (refuting `SECURITY_AND_PRIVACY_REVIEW.md:18`). | CONFIRMED |
| 14 | `SEC-08` | **High** | `SECURITY.md:17-20` vs `AndroidManifest.xml:6-28` | `SECURITY.md` is stale (YTDLnis-branded, claims media-only access) while manifest requests `MANAGE_EXTERNAL_STORAGE`, `REQUEST_INSTALL_PACKAGES`, and `ShizukuProvider`. | CONFIRMED |
| 15 | `UI-02` / `UI-03` | **High** | `Cancelled/Errored/Saved/ScheduledDownloadsFragment.kt`; `DownloadAudio/VideoFragment.kt`; `DetectedMedia/TabSwitcherBottomSheetDialog.kt` | ~1,823 lines of copy-pasted download-list fragments and non-default Fragment/BottomSheet constructors that crash on process-death restoration. | CONFIRMED |

## What Could Not Be Verified (UNVERIFIED)
1. **Instrumented tests & live device runtime behavior**: `ExampleInstrumentedTest.kt` and real-device flows (WorkManager foreground execution, SAF file moves, Shizuku installation, WebView `MULTI_PROFILE` on older Android WebView builds, Android 16 promoted notifications) were **not** executed because no Android emulator or physical device was attached.
2. **Release APK binary inspection & ProGuard/R8 runtime shrink**: `assembleGithubRelease` was not run (only `lintGithubRelease` and `testGithubDebugUnitTest`), so runtime reflection breaks under R8 (`minifyEnabled true`) are **UNVERIFIED**.
3. **CI secret values & GitHub release payloads**: `.github/workflows/android.yml` secrets (`BASE_64_SIGNING_KEY`, `LOCAL_PROPERTIES`, `TELEGRAM_TOKEN`) and live GitHub API responses from `deniscerri/*` were not inspected (external network/repo secrets inaccessible).
4. **Foss & Izzy flavor builds**: Only `githubDebug` unit tests and `githubRelease` lint were executed; `foss` and `izzy` (`youtubedl-android`) compilation/lint were not run.
