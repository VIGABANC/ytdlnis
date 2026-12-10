# Technology integration report

Branch: `feat/technology-integration`. No push was made. The branch inherited an already dirty worktree; unrelated edits remain unstaged. The baseline audit file was written before any implementation edit and committed with the first integration.

## Final checklist

| Technology | Final status | Outcome |
| --- | --- | --- |
| AndroidX Media3 / ExoPlayer | FULLY IMPLEMENTED | Existing Media3 1.9.0 previews, controls and HLS/DASH support retained. Background media session is outside the current preview workflow. |
| Coil 3 | NOT APPLICABLE | Picasso 2.71828 already supplies image loading; no measured defect justifies replacing it. |
| Paging 3 | FULLY IMPLEMENTED | Existing Paging 3.3.6 and Room Paging 2.8.4 cover history, downloads, playlists and results. No schema change. |
| Brave adblock-rust | NOT APPLICABLE | Kotlin blocking policy retained; no fixture measurement proves a gain worth four-ABI JNI payload and maintenance. |
| OkHttp + MockWebServer | FULLY IMPLEMENTED | Existing OkHttp 5.3.2 now probes direct media with HEAD, bounded redirects and ranged GET; test-only MockWebServer 5.3.2 covers seven cases. |
| AndroidX WebKit | FULLY IMPLEMENTED | Existing WebKit 1.17.0 feature-gated messages retained; detector messages validate main frame and origin. Start page now uses the reserved appassets origin instead of Google. Legacy provider fallback remains. |
| Jetpack DataStore | NOT APPLICABLE | SharedPreferences backup/restore and immediate readers remain compatible. |
| User-initiated data transfer | NOT APPLICABLE | Direct JobScheduler UIDT is not safely composable with the current WorkManager queue worker; see decision below. |
| MediaStore + SAF | PARTIALLY IMPLEMENTED | Existing tree picker and provider copy retained; failed fallback writes now remove partial output and `keepCache` preserves sources. Public MediaStore collection publishing remains a separate destination redesign. |
| Jsoup | TRANSITIVE DEPENDENCY | NewPipeExtractor supplies Jsoup 1.22.2; custom parser remains because no fixture demonstrated a safer replacement. |

## Implemented

1. `d9578d29` — Direct file probe in `DirectMediaProbe.kt` and `PageMediaResolver.kt`, with seven `DirectMediaProbeTest` cases. The probe reuses the existing OkHttp client. It accepts valid media responses, obtains length from HEAD or `Content-Range`, follows at most five redirects, strips credentials on cross-origin redirects, rejects private resolved addresses and HTML responses, and closes ranged responses without consuming the full body. It enriches extractor formats with a missing size; the existing extractor remains authoritative for download format selection. `app/build.gradle` adds only test-scope MockWebServer.
2. `4eea430b` — `WebViewEngineImpl`, browser detector scripts, start page asset and `BrowserStartPage` use feature-gated WebMessages and a reserved local origin. `BrowserStartPageTest` checks that remote and lookalike origins are rejected. These browser changes were already partly present as uncommitted work at branch creation and were completed and committed together because they form one integration.
3. `2c31d1b9` — `FileUtil` keeps the source when `keepCache` is true for foreign SAF providers, closes copy streams on every path, and deletes a newly created provider document if writing fails.
4. `6b8c7c00` — The full JVM suite exposed two fixture tests that injected an extractor but used example CDN URLs. The probe is now wired only by the production resolver constructor; injected test resolvers do no network I/O. The full suite passed after this correction.

## Existing implementation and compatibility

- The resolved github debug runtime graph confirms Media3, Picasso, Paging, OkHttp, WebKit, WorkManager and transitive Jsoup. Source search found Media3 usage in 7 Kotlin files, Picasso in 5, Paging in 20, WebKit in 4, OkHttp in 7, and no direct Jsoup imports. `SharedPreferences` or `PreferenceManager` occurs in 99 Kotlin files; a source scan found at least 182 literal preference read keys across 73 reader files. Dynamic keys and XML preferences make the true count higher.
- No runtime library or native binary was added. MockWebServer 5.3.2 is a JVM test dependency, so the expected APK size impact is zero from new dependencies. A binary before/after size comparison was **not measured**. The built debug APKs are 96,367,474 bytes for arm64 and 247,706,268 bytes for universal; these are final sizes, not size deltas. Existing four ABI packaging is unchanged. All changes use APIs compatible with min API 24; the origin bridge uses `WebViewFeature` checks and retains the older provider fallback.
- The app remains GPL-3.0. MockWebServer is [Apache-2.0](https://central.sonatype.com/artifact/com.squareup.okhttp3/mockwebserver/5.3.2) and test-only. [adblock-rust is MPL-2.0](https://github.com/brave/adblock-rust), [Coil is Apache-2.0](https://github.com/coil-kt/coil), and [Jsoup is MIT](https://github.com/jhy/jsoup/blob/master/LICENSE); none was newly packaged. Existing library versions were resolved by Gradle; [Media3](https://developer.android.com/jetpack/androidx/releases/media3), [Paging](https://developer.android.com/jetpack/androidx/releases/paging), and [WorkManager](https://developer.android.com/jetpack/androidx/releases/work) release pages confirm their published series. No version upgrade was needed.
- Maven Central confirms [OkHttp 5.3.2](https://central.sonatype.com/artifact/com.squareup.okhttp3/okhttp/5.3.2) and transitive [Jsoup 1.22.2](https://central.sonatype.com/artifact/org.jsoup/jsoup/1.22.2); AndroidX confirms [WebKit 1.17.0](https://developer.android.com/jetpack/androidx/releases/webkit). These resolved versions compile with the project toolchain. Picasso's existing version was resolved by Gradle but was not independently checked against its upstream release page: **UNVERIFIED**; no Picasso change was made.

## Files changed for this integration

- Added: `docs/audit/TECHNOLOGY_INTEGRATION_AUDIT.md`, `docs/audit/TECHNOLOGY_INTEGRATION_REPORT.md`, `app/src/main/java/com/mediasaver/app/browser/resolve/DirectMediaProbe.kt`, and `app/src/test/java/com/mediasaver/app/browser/resolve/DirectMediaProbeTest.kt`.
- Modified: `app/build.gradle`, `PageMediaResolver.kt`, `WebViewEngineImpl.kt`, `BrowserStartPage.kt`, `browser_start_page.html`, `MediaDetector.kt`, `LinkDetector.kt`, `PlayerConfigParser.kt`, `BrowserStartPageTest.kt`, and `FileUtil.kt` under their existing `app/src` paths. Unrelated inherited edits remain outside these commits.

## DECISION-NEEDED and remaining limitations

- **UIDT architecture.** Option A: redesign a user-visible, per-transfer execution lane around direct API 34+ `JobScheduler` jobs, persistent restart state, progress notifications and cancellation, while retaining the existing WorkManager queue for scheduled/deferred jobs. Option B (conservative, selected): keep the existing queue worker. It handles mixed user/scheduled items, concurrency, retries and a shared foreground notification; merely wrapping it in UIDT would still use `dataSync` and would not avoid the Android 15 timeout. [Android guidance](https://developer.android.com/develop/background-work/background-tasks/uidt) says there is no Jetpack UIDT adapter; Android 16 also applies [job quotas](https://developer.android.com/develop/background-work/services/fgs/changes) to WorkManager jobs. The current app's long-running download behavior on Android 15/16 remains device-unverified and subject to `dataSync` limits.
- **All-files access.** Option A: redesign default and custom direct destinations around MediaStore public collections and SAF tree URIs, migrate stored paths/history and then remove `MANAGE_EXTERNAL_STORAGE`. Option B (conservative, selected): retain the permission and current destinations. Removing it now could alter user-visible custom paths or historical file references. See [scoped storage guidance](https://developer.android.com/training/data-storage/shared/media).
- **DataStore migration.** Option A: inventory all keys, migrate an isolated group with `SharedPreferencesMigration`, and version backup/restore. Option B (conservative, selected): retain current preferences because the backup serializes all keys and 73 source files read them directly.
- The direct-file probe enriches metadata for URLs handled by the extraction pipeline; it does not invent a new download format when the extractor returns no result. That avoids a format ID incompatible with yt-dlp.
- The legacy WebView JavaScript interface remains on providers lacking `WEB_MESSAGE_LISTENER`; detector payloads are limited and page identity is derived from navigation state, but old-provider behavior still needs device tests.
- Release packaging requires the maintainer's existing signing configuration. The release Kotlin compile, R8 and vital lint tasks completed, but `:app:packageGithubRelease` could not package an APK because signing `storeFile` is absent in this checkout. No signing material was requested or altered.
- Physical-phone verification is **PENDING** by user instruction. Emulator verification is tracked separately below.
- **UNVERIFIED:** API 24 old WebView provider fallback, Android 15/16 dataSync timeout and job quotas on long downloads, actual public/custom folder behavior across devices, physical phone, unsigned release packaging without signing material, and before/after APK size delta. The emulator run confirms only the three tests listed below.

## Verification

| Check | Result | Output tail / evidence |
| --- | --- | --- |
| `:app:compileGithubDebugKotlin --no-daemon` | PASS | `BUILD SUCCESSFUL in 1m 15s` after SAF change. |
| Focused HTTP and start-page JVM tests | PASS | `BUILD SUCCESSFUL in 1m 35s`; seven HTTP probe tests and start-page tests completed. |
| `:app:compileFossDebugKotlin :app:compileIzzyDebugKotlin --no-daemon` | PASS | `BUILD SUCCESSFUL in 4m 15s`; both flavor compile tasks completed. |
| `:app:testGithubDebugUnitTest --no-daemon` | PASS | Initial run: `5455 tests completed, 2 failed` in fixture tests because the probe ran in injected resolvers. After the correction: `BUILD SUCCESSFUL in 2m`, `GradleExit=0`. |
| `:app:lintGithubRelease --no-daemon` | PASS | `:app:lintReportGithubRelease` wrote the HTML report; `BUILD SUCCESSFUL in 5m 54s`, `GradleExit=0`. |
| `:app:assembleGithubDebug --no-daemon` | PASS | `:app:packageGithubDebug` and `:app:assembleGithubDebug` completed; `BUILD SUCCESSFUL in 1m`, `GradleExit=0`. |
| `:app:assembleGithubRelease --no-daemon` | FAIL (signing configuration) | `:app:compileGithubReleaseKotlin`, `:app:minifyGithubReleaseWithR8`, and `:app:lintVitalGithubRelease` completed; `:app:packageGithubRelease FAILED`: `SigningConfig "release" is missing required property "storeFile"`; `BUILD FAILED in 5m 9s`, `GradleExit=1`. |
| Emulator instrumented tests | PASS | `adb devices` found `emulator-5554`; `:app:connectedGithubDebugAndroidTest` finished 3 tests on `Pixel_8(AVD) - 14`; `BUILD SUCCESSFUL in 1m 6s`, `GradleExit=0`. |
| Physical phone | PENDING | Deferred by user. |
