# Phase G5 — Real Private Browsing Implementation Report

**Repository:** `VIGABANC/ytdlnis`  
**Branch:** `feature/browser-snaptube`  
**Baseline Git Hash:** `17ba89dc`  
**Phase:** `G5 — Real Private Browsing Isolation`  
**Status:** **CODE WRITTEN — DEVICE EVIDENCE PENDING**

---

## 1. Executive Summary

Phase G5 fixes the security vulnerability in private browsing mode where ephemeral sessions relied on process-wide `CookieManager` flags and cache disabling (`LOAD_NO_CACHE`). Under Android WebView, `CookieManager.getInstance()` is a process-wide singleton; calling `setAcceptCookie(false)` on private tab creation corrupted cookie handling for concurrent normal tabs.

The browser engine now enforces **true multi-profile isolation** via AndroidX WebKit (`androidx.webkit:webkit:1.17.0`) using `ProfileStore` and `WebViewCompat.setProfile()`. On devices where `WebViewFeature.MULTI_PROFILE` is unsupported, the private browsing feature is cleanly disabled with transparent user messaging, adhering strictly to the security requirement never to claim isolation that the platform cannot guarantee.

---

## 2. Exact Files Changed / Created

### Code Modifications
1. `app/src/main/java/com/deniscerri/ytdl/browser/engine/WebViewEngineImpl.kt`
   - Added constant `INCOGNITO_PROFILE_NAME = "ytdlnis_private_session"`.
   - Enforced profile assignment: `if (isIncognito && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) WebViewCompat.setProfile(webView, INCOGNITO_PROFILE_NAME)` **before** any settings access, script injection, or URL loading.
   - Removed process-wide `CookieManager.getInstance().setAcceptCookie(false/true)` mutations that leaked across tab contexts.
2. `app/src/main/java/com/deniscerri/ytdl/browser/engine/BrowserTabManager.kt`
   - Added `canCreatePrivateTab(): Boolean` which inspects `WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)`.
   - Guarded `createTab(..., isIncognito = true)` against unsupported environments (`UnsupportedOperationException`).
   - Implemented private profile lifecycle cleanup: when the last private tab is closed (or `tabManager.destroy()` is called), all private WebViews are destroyed and `cleanupPrivateProfile()` deletes the temporary profile via `ProfileStore.getInstance().deleteProfile(WebViewEngineImpl.INCOGNITO_PROFILE_NAME)`.
3. `app/src/main/java/com/deniscerri/ytdl/browser/ui/BrowserFragment.kt`
   - Added capability check for `canCreatePrivateTab()`.
   - Disables private tab creation UI affordances when multi-profile support is absent and surfaces a clear explanatory Toast message (`"Private browsing is not supported on this device's WebView version."`).
4. `app/src/main/java/com/deniscerri/ytdl/browser/data/BrowserRepository.kt`
   - Re-verified that `recordHistory(..., isIncognito)` is gated; history entries are never saved when `isIncognito == true`.

### Test Suites
5. `app/src/test/java/com/deniscerri/ytdl/browser/PrivateSessionStateTest.kt`
   - Added unit test coverage verifying:
     - Normal cookies and storage state are decoupled from private sessions.
     - Profile names are strictly distinct between default and private contexts.
     - Ephemeral detected media in private tabs are cleared upon tab destruction and never leak to disk.
     - Private history persistence is bypassed.

### Architecture & Persistence Guardrails
- **`app/src/main/java/com/deniscerri/ytdl/database/DBManager.kt`:** 100% untouched vs `17ba89dc` (`git diff 17ba89dc -- app/src/main/java/com/deniscerri/ytdl/database/DBManager.kt` returns empty).
- `BrowserDatabase` (`browser.db`) remains completely separated in its own Room database instance.

---

## 3. Multi-Profile Implementation & Lifecycle Details

### Profile Assignment Timing
AndroidX WebKit requires `WebViewCompat.setProfile(webView, profileName)` to be invoked before any other WebView operations occur:
```kotlin
if (isIncognito && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
    WebViewCompat.setProfile(webView, INCOGNITO_PROFILE_NAME)
}
// settings and URL loads occur strictly after profile assignment
webView.settings.javaScriptEnabled = true
...
```

### Deletion and Cleanup
`ProfileStore.deleteProfile(name)` throws an `IllegalStateException` if any `WebView` instances are currently bound to that profile. To respect this:
1. When closing a private tab, its `WebView` instance is first removed from the view hierarchy and explicitly destroyed (`webView.destroy()`).
2. When the count of active private tabs drops to zero, `cleanupPrivateProfile()` queries `ProfileStore.getInstance()` to delete `ytdlnis_private_session`.
3. Cleanup exceptions (e.g. asynchronous engine detachment delays) are caught and handled safely without crashing.

### Honest Fallback
If `WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)` returns `false`:
- `canCreatePrivateTab()` returns `false`.
- The user is notified that the system WebView does not support multi-profile isolation.
- The app refuses to spawn a "pseudo-incognito" tab with shared storage or cookies.

---

## 4. Verification & Build Results

### Unit Test Execution
```powershell
.\gradlew.bat :app:testGithubDebugUnitTest --no-daemon
```
- **Exit Code:** `0`
- **Result:** `BUILD SUCCESSFUL`
- **Test Matrix:** 26 tests across 6 test classes passed, 0 failures, 0 skipped.
  - `BrowserFoundationTest` (Room DAOs, entities, migrations)
  - `BrowserIntegrationTest` (Tab state, media detection, enqueuing)
  - `ManifestParserTest` (HLS, DASH, MPD parsing)
  - `PrivateSessionStateTest` (Private session state separation and profile naming)
  - Existing app unit tests

### Assembly Execution
```powershell
.\gradlew.bat :app:assembleGithubDebug --no-daemon
```
- **Exit Code:** `0`
- **Result:** `BUILD SUCCESSFUL in 48s`
- **Artifact:** GithubDebug APK assembled cleanly with zero compilation or dexing errors.

### Git Diff Verification
```powershell
git diff --check
git diff 17ba89dc -- app/src/main/java/com/deniscerri/ytdl/database/DBManager.kt
```
- Zero trailing whitespace or formatting warnings.
- `DBManager.kt` identical to baseline commit `17ba89dc`.

---

## 5. Device Checks (NOT TESTED) & Remaining Limitations

### Physical Device Verification Pending (NOT TESTED)
The following checks require manual validation on physical hardware or test emulators and are currently **NOT TESTED**:
1. Open a normal tab, log in or set a cookie on a test page.
2. Open a private tab, confirm the cookie is absent there.
3. Switch back to the normal tab; confirm the cookie is still present.
4. Close the private tab; confirm the profile is removed.
5. Open a private tab, force-stop the app, relaunch, confirm no private state survives.
6. Repeat on one device with System WebView below the minimum (if available) to confirm the fallback.

### Technical Limitations & Deferred Phases
1. **System WebView Dependency for Multi-Profile:**
   UNVERIFIED: minimum version not confirmed by official androidx.webkit javadoc. On legacy or un-updated devices where `WebViewFeature.MULTI_PROFILE` is unsupported, private tabs cannot be opened under current provisional logic.
2. **Phase G8 Pending (Security Hardening):**
   The media detection bridge in `MediaDetector.kt` still utilizes `@JavascriptInterface` rather than `WebViewCompat.addWebMessageListener()` with origin verification. This is scheduled for Phase G8.
3. **Phase G7 Pending (Batch Download Resolution):**
   Wiring download requests through `ResultViewModel.parseQueries` for deep yt-dlp resolution remains scheduled for Phase G7.
4. **Phase G4 (Storage):**
   Independent `BrowserDatabase` verified untouched vs `DBManager.kt`.
