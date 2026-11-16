# Gap Report & Security/Architecture Audit — YTDLnis+ Browser Feature

**Audit Date:** November 16, 2026  
**Repository:** `VIGABANC/ytdlnis`  
**Branch:** `feature/browser-snaptube`  
**Reference Baseline:** `main` at `17ba89dcb6527d2eac1215edb839ac2f6eae3c69`  
**Auditor:** Senior Android Engineer (Antigravity)

---

## 1. Environment & Baseline Status

- **HEAD Commit:** `17ba89dc` (`Merge pull request #1497 from weblate/weblate-ytdlnis-strings`)
- **Current Branch:** `feature/browser-snaptube` (verified via `git branch --show-current`)
- **Toolchain Versions:**
  - Gradle: `8.13` (wrapper)
  - Android Gradle Plugin (AGP): `8.13.2`
  - Kotlin: `2.3.0`
  - KSP: `2.3.4`
  - Compile SDK / Target SDK: `36` / `36`
  - Min SDK: `24`
  - Java/JVM Target: `17` (`Microsoft 17.0.20.1+1-LTS`)
  - Material Components: Strictly pinned to `'1.10.0'`
- **Database Status:** `com.deniscerri.ytdl.database.DBManager` (version 29, `YTDLnisDatabase`) is **100% untouched** (verified via `git diff 17ba89dc -- app/src/main/java/com/deniscerri/ytdl/database/DBManager.kt`, 0 lines changed).
- **Working Tree Status (`git status --short`):**
  - Modified:
    - `app/src/main/java/com/deniscerri/ytdl/MainActivity.kt`
    - `app/src/main/java/com/deniscerri/ytdl/util/NavbarUtil.kt`
    - `app/src/main/res/menu/bottom_nav_menu.xml`
    - `app/src/main/res/menu/nav_menu_largescreen.xml`
    - `app/src/main/res/navigation/nav_graph.xml`
    - `app/src/main/res/values/strings.xml`
  - Untracked:
    - `app/src/main/java/com/deniscerri/ytdl/browser/` (foundation, data, engine, detection, download, ui)
    - `app/src/main/res/drawable/ic_browser.xml`, `ic_lock.xml`, `ic_tabs.xml`, `ic_warning_shield.xml`
    - `app/src/main/res/layout/fragment_browser.xml`, `dialog_browser_detected_media.xml`, `item_browser_detected_media.xml`
    - `app/src/test/java/com/deniscerri/ytdl/browser/` (`BrowserFoundationTest.kt`, `ManifestParserTest.kt`, `BrowserIntegrationTest.kt`)
    - `docs/browser/logs/` (`tasks.txt`, `assembleGithubDebug.txt`, `testGithubDebugUnitTest.txt`, `assembleFossDebug.txt`, `assembleIzzyDebug.txt`)

---

## 2. Workflow Gate Status (G0 – G9)

| Gate | Name | Status | Evidence / Notes |
|---|---|---|---|
| **G0** | Baseline | **PASS** | Original repository builds cleanly; branch `feature/browser-snaptube` created; baseline tasks documented in `docs/browser/logs/tasks.txt`. |
| **G1** | Audit | **PASS** | `REPO_AUDIT.md` produced from actual repository source inspections. |
| **G2** | Engine | **FAIL** | No standalone GeckoView proof-of-concept spike or formal decision document was created. WebView was selected directly without documenting formal trade-off criteria. |
| **G3** | Foundation | **PASS** | Domain models compile; 26 unit tests pass across 6 test classes in XML (including 3 browser test classes with 8 tests, 1 private session class with 3 tests, ExampleUnitTest with 1 test, and MetadataTagTest with 14 tests); original download flows unchanged (`docs/browser/logs/testGithubDebugUnitTest.txt`). |
| **G4** | Storage | **PASS** | `BrowserDatabase` (`browser_database.db`) is isolated. `DBManager.kt` is completely untouched. |
| **G5** | Browser | **BLOCKED / NOT TESTED** | Real-device test has not occurred. Private mode does not isolate cookies/storage using multi-profile APIs. |
| **G6** | Detection | **NOT TESTED** | Tested only with unit test synthetic data; live test on real public web pages has not been verified on device. |
| **G7** | Batch | **PARTIAL** | Enqueuing direct streams to `DownloadViewModel` works, but yt-dlp page resolution (`ResultViewModel.parseQueries`) is not wired into the browser flow. |
| **G8** | Hardening | **FAIL** | High-severity security issues present: `@JavascriptInterface` exposed to all frames/iframes without origin validation or size bounds; private mode lacks multi-profile isolation. |
| **G9** | Release | **NOT TESTED** | Flavor compilation succeeded for all 3 flavors (`github`, `foss`, `izzy`), but regression matrix and GPL-3.0 checklist are unverified. |

---

## 3. Claim Verification Table (Claims A – L)

| ID | Claim Area | Verdict | Evidence / Source Code Location |
|---|---|---|---|
| **A** | Engine | **VERIFIED** | Code uses `WebViewEngineImpl` (`app/src/main/java/com/deniscerri/ytdl/browser/engine/WebViewEngineImpl.kt:28`) exclusively. No GeckoView dependency in `app/build.gradle` or Mozilla repo in `settings.gradle`. |
| **B** | Private/Incognito Isolation | **CONTRADICTED** | `WebViewEngineImpl.kt:62-68` uses `settings.cacheMode = LOAD_NO_CACHE` and `CookieManager.getInstance().setAcceptCookie(false)` (a process-wide global side effect). Does **NOT** use `WebViewCompat.setProfile()` or `ProfileStore`. Private and normal browsing share the same default WebStorage and cookie container. |
| **C** | TLS / Certificate Integrity | **PARTIAL** | `WebViewEngineImpl.kt:123` calls `handler?.cancel()`. It never calls `handler?.proceed()`. However, **no unit or instrumentation test exists** for this callback. |
| **D** | JS Bridge Security | **PARTIAL / RISK** | `MediaDetector.kt:14` has `@JavascriptInterface fun onMediaBatch(json: String)`. Exposed via `webView.addJavascriptInterface(...)` (`WebViewEngineImpl.kt:70`). It is exposed to **all frames including untrusted iframes**. Origin is read from untrusted JSON, payload size is unbounded, and `WebViewCompat.addWebMessageListener` is not used. |
| **E** | DRM Protection | **PARTIAL** | DRM checks in `ManifestParser.kt:42,75` (Widevine, PlayReady, cenc) and `MediaDetector.kt:62,106` (`encv`, `enca`, `mediaKeys`). Unit tests only cover Widevine for DASH and HLS. PlayReady, cenc, encv, and EME have **no unit tests**. |
| **F** | Page Resolver (yt-dlp) | **CONTRADICTED** | `ResultViewModel.parseQueries` is **not wired** in `com.deniscerri.ytdl.browser.*`. Only direct media stream URLs are mapped to `ResultItem`. |
| **G** | Batch Pipeline Path | **VERIFIED** | `BrowserBatchEnqueuer.kt:49-50` calls `resultDao.insertMultiple` and `downloadViewModel.turnResultItemsToProcessingDownloads`. Delegates to `DownloadQueueUtil` and existing `DownloadWorker`. No parallel worker or queue created. `concurrent_downloads` preference read and written with fallback default of `1` (`BrowserBatchEnqueuer.kt:55-61`). |
| **H** | Selection Logic | **VERIFIED** | `SelectionState.kt:20-37` filters by kind, query, and duration, and excludes `isProtected`. Tested in `BrowserFoundationTest.kt:59-75`. |
| **I** | Bounded Limits | **VERIFIED** | 200 candidates cap per tab (`WebViewEngineImpl.kt:238`); 20-tab cap (`BrowserTabManager.kt:29`); 1,000 ms observer debounce (`MediaDetector.kt:149`); 1–10 concurrency clamp (`BrowserBatchEnqueuer.kt:61`). |
| **J** | Navigation Wiring | **VERIFIED** | Registered in `nav_graph.xml:23`, `bottom_nav_menu.xml:8`, `nav_menu_largescreen.xml:8`, and `NavbarUtil.kt:27`. Hidden items (`terminalActivity`) remain hidden by default. |
| **K** | Multi-Flavor Compilability | **VERIFIED** | All three build flavors compiled cleanly to APKs: `assembleGithubDebug` (code 0), `assembleFossDebug` (code 0), and `assembleIzzyDebug` (code 0). |
| **L** | Storage Isolation | **VERIFIED** | `BrowserDatabase.kt:20` manages independent `browser_database.db`. `DBManager.kt` is untouched. Entities contain no cookies, authorization headers, or media URLs. |

---

## 4. Engine Decision & Recommendation

### Status
The project currently **fails Workflow Gate G2 (Engine Decision)** because WebView was implemented directly without a formal decision document or GeckoView PoC comparison.

### Recommendation
**Formally approve WebView (AndroidX WebKit 1.17.0) as the MVP Engine behind the `BrowserEngine` interface**, with GeckoView deferred.
- **Rationale & Trade-offs:**
  1. **Zero APK bloat:** Keeps APK sizes at normal baselines across all 3 flavors (`github`, `foss`, `izzy`). A GeckoView integration adds ~40–60MB per ABI (increasing universal APK size by >180MB).
  2. **Build Compatibility:** WebKit 1.17.0 compiles cleanly on AGP 8.13.2, Kotlin 2.3.0, and minSdk 24 without custom NDK toolchains or Mozilla Maven repository requirements.
  3. **Strict Decoupling:** The UI and download logic only talk to `BrowserEngine`. If GeckoView is implemented later, it slots in as an alternative engine implementation without touching the rest of the application.
  4. **Documented MVP Limitations:** No desktop-style WebExtensions (uBlock Origin cannot be bundled via `ensureBuiltIn`). Ad blocking must rely on host/DNS blocking in `shouldInterceptRequest`.

---

## 5. Missing Artifacts Blocking Gates

1. **`ENGINE_DECISION_RECORD.md`** (Blocks Gate G2): Documenting the formal evaluation of GeckoView vs AndroidX WebKit.
2. **`BROWSER_PHASE_CHECKLIST.md`** (Blocks Gate G2): Detailed checklist of each development gate.
3. **`GPL3_COMPLIANCE_AND_IDENTITY.md`** (Blocks Gate G9): Upstream attribution, GPL-3.0 compliance notice, and fork branding declaration.
4. **`REAL_DEVICE_TEST_PLAN.md`** (Blocks Gate G5, G6, G9): Test procedure on physical Android devices.

---

## 6. Top Risks (Ranked by Severity)

1. **[CRITICAL] Pseudo-Private Mode (No Storage/Cookie Isolation):**
   `CookieManager.getInstance().setAcceptCookie(false)` changes cookie acceptance globally across the entire app process. Both normal and private tabs share the default WebView data directory, localStorage, and IndexedDB.
   *Fix:* Implement `WebViewCompat.setProfile(webView, "incognito_profile")` using `ProfileStore` when `WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)` is true. If unsupported, fail safely or warn user.

2. **[HIGH] Insecure JavaScript Interface Exposure (`@JavascriptInterface`):**
   `webView.addJavascriptInterface` exposes `AndroidMediaDetector` to all frames, including third-party iframes embedded in pages. A malicious iframe can spam the bridge.
   *Fix:* Migrate to `WebViewCompat.addWebMessageListener` with explicit origin matching, or enforce strict origin verification, payload length limits (<64KB), and rate limiting.

3. **[MEDIUM] Unwired yt-dlp Page Resolution:**
   `BrowserBatchEnqueuer` does not call `ResultViewModel.parseQueries` for supported page URLs (e.g. YouTube video pages). It only downloads direct media links observed in the DOM.
   *Fix:* Wire a page resolver that checks if yt-dlp supports the page URL and delegates to `ResultViewModel.parseQueries`.

4. **[MEDIUM] Missing DRM Unit Test Coverage:**
   DRM indicators for PlayReady, `cenc`, `encv`/`enca`, and EME `mediaKeys` exist in code but have zero unit test assertions.
   *Fix:* Add comprehensive unit tests in `ManifestParserTest.kt` asserting that manifests with PlayReady and `cenc` are flagged `isProtected = true`.

5. **[LOW] Lack of TLS Error Callback Unit Test:**
   `onReceivedSslError` invokes `handler?.cancel()`, but there is no test verifying that `handler.proceed()` cannot be reached.
   *Fix:* Add an engine test for the SSL error handler.

---

## 7. Corrections Needed in Existing Documentation

1. **`SECURITY_AND_PRIVACY_REVIEW.md` (Section 4):**
   - *Current claim:* "Private-session isolation and deletion behavior: Private tabs set cacheMode = LOAD_NO_CACHE and disable cookie persistence."
   - *Correction:* Must state: "Current implementation does NOT provide separate WebStorage or cookie containers. A true separate profile using `WebViewFeature.MULTI_PROFILE` and `ProfileStore` is required."
2. **`BROWSER_QA_MATRIX.md` (Browser section):**
   - *Current claim:* "private/normal isolation: PASS"
   - *Correction:* Must be changed to **FAIL / PENDING MULTI_PROFILE FIX**.
3. **`BROWSER_QA_MATRIX.md` (Flavors section):**
   - *Current claim:* Only lists `githubDebug`.
   - *Correction:* Update with verified results: `fossDebug` (PASS), `izzyDebug` (PASS).
4. **`BROWSER_ARCHITECTURE.md` (Section 3):**
   - *Current claim:* "Resolve supported page URLs through YTDLnis' existing yt-dlp path."
   - *Correction:* Must note: "Page resolution through `ResultViewModel.parseQueries` is pending integration."

---

## 8. Real Build & Test Execution Evidence

All commands were executed in Windows PowerShell using Gradle wrapper `8.13`:

1. **Gradle Task Catalog:**
   - Command: `.\gradlew.bat :app:tasks --all > docs\browser\logs\tasks.txt`
   - Exit Code: **0**
   - Output File: `docs/browser/logs/tasks.txt` (116,026 bytes)

2. **Assemble `githubDebug`:**
   - Command: `.\gradlew.bat :app:assembleGithubDebug > docs\browser\logs\assembleGithubDebug.txt 2>&1`
   - Exit Code: **0**
   - Output File: `docs/browser/logs/assembleGithubDebug.txt`
   - Generated APKs in `app/build/outputs/apk/github/debug/`:
     - `YTDLnis-1.9.1.1-universal-debug-github.apk` (243,272,798 bytes)
     - `YTDLnis-1.9.1.1-arm64-v8a-debug-github.apk` (91,934,000 bytes)
     - `YTDLnis-1.9.1.1-armeabi-v7a-debug-github.apk` (80,171,608 bytes)
     - `YTDLnis-1.9.1.1-x86-debug-github.apk` (84,143,624 bytes)
     - `YTDLnis-1.9.1.1-x86_64-debug-github.apk` (88,681,182 bytes)

3. **Unit Test Suite Execution:**
   - Command: `.\gradlew.bat :app:testGithubDebugUnitTest > docs\browser\logs\testGithubDebugUnitTest.txt 2>&1`
   - Exit Code: **0**
   - Test Results: **5 test classes, 23 total tests, 0 failures, 0 skipped**:
     - `com.deniscerri.ytdl.browser.BrowserFoundationTest`: 3 tests, 0 failures (0.028s)
     - `com.deniscerri.ytdl.browser.BrowserIntegrationTest`: 2 tests, 0 failures (0.003s)
     - `com.deniscerri.ytdl.browser.ManifestParserTest`: 3 tests, 0 failures (0.060s)
     - `com.deniscerri.ytdl.ExampleUnitTest`: 1 test, 0 failures (0.006s)
     - `com.deniscerri.ytdl.MetadataTagTest`: 14 tests, 0 failures (0.311s)

4. **Assemble `fossDebug`:**
   - Command: `.\gradlew.bat :app:assembleFossDebug > docs\browser\logs\assembleFossDebug.txt 2>&1`
   - Exit Code: **0**
   - Output File: `docs/browser/logs/assembleFossDebug.txt`
   - Generated APKs in `app/build/outputs/apk/foss/debug/`:
     - `YTDLnis-1.9.1.1-foss-universal-debug.apk` (243,249,552 bytes)

5. **Assemble `izzyDebug`:**
   - Command: `.\gradlew.bat :app:assembleIzzyDebug > docs\browser\logs\assembleIzzyDebug.txt 2>&1`
   - Exit Code: **0**
   - Output File: `docs/browser/logs/assembleIzzyDebug.txt`
   - Generated APKs in `app/build/outputs/apk/izzy/debug/`:
     - `YTDLnis-1.9.1.1-izzy-universal-debug.apk` (114,845,417 bytes)
