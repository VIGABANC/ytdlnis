# FINAL AUDIT — YTDLnis+ Browser Feature

**Audit Date:** November 16, 2026
**Repository:** VIGABANC/ytdlnis
**Branch:** feature/browser-snaptube
**HEAD Commit:** d2921ba2 ("docs(browser): reconcile test suites, update reports, and mark provisional fallback")
**Auditor:** Senior Android Engineer (Junie)

---

## 1. Project Overview

### Namespace and Package Structure

The project has been **migrated from `com.deniscerri.ytdl` to `com.mediasaver.app`**. All source files under `com.deniscerri.ytdl` were deleted and recreated under `com.mediasaver.app`. The build configuration confirms:

- **Namespace:** `com.mediasaver.app` (app/build.gradle line 28)
- **applicationId:** `com.mediasaver.app` (app/build.gradle line 48)
- **App label:** "MediaSaver" (AndroidManifest.xml line 51)
- **Min SDK:** 24, **Target SDK:** 36

The old `com.deniscerri.ytdl` directory tree remains as **empty directories** — no source files, just folder structure. These are dead artifacts from the migration.

### Test Package Discrepancy

Test files live under `app/src/test/java/com/deniscerri/ytdl/browser/` but declare `package com.mediasaver.app.browser`. The directory structure still uses the old package name, but the code imports from `com.mediasaver.app.*`. This is cosmetically confusing but functionally correct since Kotlin uses the package declaration, not the directory path.

### Build Configuration

- **Gradle:** 8.13 (wrapper)
- **AGP:** 8.13.2
- **Kotlin:** 2.3.0
- **Three flavors:** github, foss, izzy
- **Compile SDK / Target SDK:** 36 / 36

---

## 2. Browser Feature Audit

### B1. Browser Navigation — IMPLEMENTED

**File:** `BrowserFragment.kt`, `WebViewEngineImpl.kt`

| Feature | Status | Notes |
|---------|--------|-------|
| Address bar (URL + search) | ✅ Working | DuckDuckGo search fallback |
| HTTPS/HTTP navigation | ✅ Working | No scheme auto-prefix for non-HTTPS |
| URL validation | ⚠️ Partial | `isURL()` extension used; no formal validation |
| Back/Forward | ✅ Working | WebView navigation |
| Reload/Stop | ✅ Working | Toggle based on loading state |
| Home button | ✅ Working | Loads DuckDuckGo |
| Loading progress | ✅ Working | LinearProgressIndicator |
| Page title/favicon | ⚠️ Partial | Title captured; favicon not extracted |
| Tab counter | ✅ Working | Badge on tabs button |
| Desktop mode | ✅ Working | User agent swap + reload |
| Find in page | ❌ Missing | Not implemented |
| Share page | ❌ Missing | Not implemented |
| TLS certificate handling | ✅ Working | `handler?.cancel()` — never bypassed |
| Security indicator | ✅ Working | Lock/warning icon |

### B2. Tabs — PARTIALLY IMPLEMENTED

**File:** `BrowserTabManager.kt`, `BrowserFragment.kt`

| Feature | Status | Notes |
|---------|--------|-------|
| New tab | ✅ Working | Normal and incognito |
| Close tab | ✅ Working | With profile cleanup |
| Switch tab | ❌ Missing | No tab list or switcher UI |
| Reorder tabs | ❌ Missing | Not implemented |
| Restore tabs | ❌ Missing | No tab persistence |
| Close all tabs | ❌ Missing | Not implemented |
| Tab previews | ❌ Missing | Not implemented |
| Max tab limit | ✅ Working | 20 tabs, oldest auto-closed |
| WebView lifecycle | ⚠️ Risk | `onDestroyView()` calls `tabManager.destroy()` — all tabs lost when fragment is destroyed |

**Critical Issue:** `BrowserFragment.onDestroyView()` calls `tabManager.destroy()`, which destroys all WebViews and clears all tabs. If the user navigates away from the browser and returns, all tabs are lost. No tab persistence exists.

### B3. Private Browsing — IMPLEMENTED WITH ISSUES

**Files:** `App.kt`, `WebViewEngineImpl.kt`, `BrowserTabManager.kt`, `IncognitoProfileUtil.kt`

| Feature | Status | Notes |
|---------|--------|-------|
| Dedicated WebKit profile | ✅ Working | `WebViewCompat.setProfile()` with MULTI_PROFILE check |
| Cookie separation | ✅ Working | Via ProfileStore isolation |
| localStorage separation | ✅ Working | Via ProfileStore isolation |
| Private history not persisted | ✅ Working | `BrowserRepository.recordVisit()` skips incognito |
| Private bookmarks blocked | ✅ Working | `BrowserRepository.addBookmark()` skips incognito |
| Stale profile cleanup at startup | ✅ Working | Prefix-based filtering in `App.onCreate()` |
| Default profile protection | ✅ Working | Only `ytdlnis_private_*` profiles targeted |
| MULTI_PROFILE unsupported | ✅ Working | Graceful disable with toast message |
| Cleanup failure handling | ✅ Working | `privateBrowsingDisabled` flag set |
| Unique per-session profiles | ✅ Working | UUID-based names |

**⚠️ P0 Bug — Prefix Mismatch:**
- `WebViewEngineImpl.kt` line 257: `INCOGNITO_PROFILE_PREFIX = "MediaSaver_private_"`
- `IncognitoProfileUtil.kt` line 9: `INCOGNITO_PROFILE_PREFIX = "ytdlnis_private_"`
- `App.kt` calls `WebViewEngineImpl.isIncognitoProfile()` → uses `"MediaSaver_private_"`
- Tests use `IncognitoProfileUtil` → tests `"ytdlnis_private_"`

**Impact:** Profiles are created with `"MediaSaver_private_"` and cleaned with `"MediaSaver_private_"` — they are internally consistent. However, `IncognitoProfileUtil` is a dead code path in production; it exists only for tests. The tests pass but do not validate the actual production prefix. If someone switches to using `IncognitoProfileUtil` in production, the cleanup will silently fail to find stale profiles.

### B4. Bookmarks and History — PARTIALLY IMPLEMENTED

**Files:** `BrowserDatabase.kt`, `BrowserRepository.kt`, `BrowserDao.kt`

| Feature | Status | Notes |
|---------|--------|-------|
| Add bookmarks | ⚠️ Partial | DAO exists; no UI to add bookmarks |
| Remove bookmarks | ⚠️ Partial | DAO exists; no UI |
| Open bookmarks | ❌ Missing | No UI |
| Edit bookmark titles | ❌ Missing | No UI |
| Search bookmarks | ❌ Missing | No search functionality |
| Browse history | ❌ Missing | No UI |
| Clear history | ✅ Working | Menu item in overflow menu |
| Private browsing isolation | ✅ Working | Incognito visits/bookmarks skipped |
| BrowserDatabase independence | ✅ Working | Separate from DBManager |

---

## 3. Media Detection Audit

### C1. Detection — IMPLEMENTED

**Files:** `MediaDetector.kt`, `WebViewEngineImpl.kt`

| Feature | Status | Notes |
|---------|--------|-------|
| HTML video/audio | ✅ Working | JavaScript DOM scanning |
| Source elements | ✅ Working | Nested source tags |
| Direct media links | ✅ Working | Network intercept in `shouldInterceptRequest` |
| Open Graph metadata | ✅ Working | og:video tags |
| JSON-LD VideoObject | ✅ Working | script[type="application/ld+json"] |
| MutationObserver | ✅ Working | 1-second debounce |
| Deduplication | ✅ Working | By generated ID |
| Per-tab detection | ✅ Working | Each WebViewEngineImpl has its own flow |
| 200 candidate limit | ✅ Working | `takeLast(200)` |

**⚠️ Bug in MediaDetector.kt line 22:**
```kotlin
if (streamUrl.isBlank() || streamUrl.startsWith("blob:") && !obj.optBoolean("hasRealSrc", false)) {
```
Operator precedence: `&&` binds tighter than `||`. This evaluates as:
```
streamUrl.isBlank() || (streamUrl.startsWith("blob:") && !obj.optBoolean("hasRealSrc", false))
```
The intent was likely to skip blob URLs that don't have a real source. The current code skips blank URLs AND blob URLs without real sources, which is actually correct behavior, but the logic is confusing and should be parenthesized for clarity.

### C2. HLS and DASH — IMPLEMENTED

**File:** `ManifestParser.kt`

| Feature | Status | Notes |
|---------|--------|-------|
| HLS master playlists | ✅ Working | EXT-X-STREAM-INF parsing |
| HLS quality variants | ✅ Working | Resolution and bandwidth extraction |
| DASH MPD | ✅ Working | Representation parsing |
| Resolution/bandwidth | ✅ Working | Regex-based extraction |
| DRM detection (HLS) | ✅ Working | SAMPLE-AES, Widevine, FairPlay |
| DRM detection (DASH) | ✅ Working | Widevine, PlayReady, cenc |
| Malformed manifest handling | ✅ Working | Returns non-manifest result |

**Note:** Manifest parsing is not wired into the detection pipeline. `ManifestParser` is called from `MediaDetector` for kind classification, but the full `parseHlsManifest`/`parseDashManifest` methods are never invoked from the browser flow. A detected `.m3u8` or `.mpd` URL is added as a single `STREAM_MANIFEST` item, not expanded into quality variants.

### C3. DRM Protection — IMPLEMENTED

| Feature | Status | Notes |
|---------|--------|-------|
| DRM indicators detected | ✅ Working | Widevine, PlayReady, cenc, encv, enca |
| PROTECTED flag | ✅ Working | `isProtected` field on DetectedMedia |
| Download disabled | ✅ Working | Filtered out in `BrowserBatchEnqueuer` |
| No DRM bypass | ✅ Verified | No bypass code exists |

---

## 4. Security Audit (G8)

### D. JavaScript Communication — NOT HARDENED

**File:** `MediaDetector.kt`, `WebViewEngineImpl.kt`

| Requirement | Status | Notes |
|-------------|--------|-------|
| `@JavascriptInterface` | ❌ Insecure | Direct exposure via `addJavascriptInterface` |
| `addWebMessageListener` | ❌ Not used | G8 migration not done |
| Origin validation | ❌ Missing | No sourceOrigin check |
| Main-frame validation | ❌ Missing | Iframes can call the bridge |
| 64 KB message limit | ❌ Missing | No payload size check |
| JSON validation | ⚠️ Partial | Try/catch in `onMediaBatch` |
| Rate limiting | ❌ Missing | No event rate limiting |
| Listener cleanup | ❌ Missing | No removal on destroy |

**Severity: HIGH.** The `AndroidMediaDetector` JavaScript interface is exposed to all frames, including third-party iframes. A malicious iframe can:
1. Spam `onMediaBatch()` with fabricated media entries
2. Send arbitrarily large JSON payloads
3. Potentially exploit deserialization bugs

---

## 5. Download System Audit

### E1. Page Resolver (yt-dlp) — NOT WIRED

**File:** `BrowserBatchEnqueuer.kt`

The batch enqueuer only handles **direct media URLs** found in the DOM. It does not call `ResultViewModel.parseQueries()` to resolve page URLs through yt-dlp. If a user detects a media item on a YouTube page, the direct stream URL is enqueued, but the page itself is not resolved through yt-dlp for additional formats.

### E2. Direct Media — IMPLEMENTED

| Feature | Status | Notes |
|---------|--------|-------|
| URL mapping | ✅ Working | streamUrl → ResultItem.url |
| Title | ✅ Working | From page title |
| Thumbnail | ✅ Working | From thumbnailUrl |
| Format | ⚠️ Partial | Duration formatted; no format list |
| MIME type | ❌ Missing | Not passed to ResultItem |
| Size | ❌ Missing | Not available from detection |
| Headers | ❌ Missing | No referer/cookie forwarding |

### E3. Batch Download — IMPLEMENTED

| Feature | Status | Notes |
|---------|--------|-------|
| Select items | ✅ Working | SelectionState with toggle |
| Audio-only mode | ✅ Working | Passed to enqueueMedia |
| Quality selection | ❌ Missing | No quality picker |
| Duplicate handling | ❌ Missing | Same item can be enqueued twice |
| Per-item errors | ⚠️ Partial | DownloadViewModel handles errors |
| Cancellation | ✅ Working | Via existing download queue |
| Download progress | ✅ Working | Via existing notifications |
| Queue integration | ✅ Working | Uses existing DownloadQueueUtil |
| Background downloads | ✅ Working | Uses existing DownloadWorker |

### E4. Concurrency — IMPLEMENTED

| Feature | Status | Notes |
|---------|--------|-------|
| Read preference | ✅ Working | `concurrent_downloads` from SharedPreferences |
| Write preference | ✅ Working | Clamped to 1-10 |
| User-facing slider | ❌ Missing | No UI for concurrency setting |

---

## 6. UI/UX Audit

### Browser Screen

| Element | Status | Notes |
|---------|--------|-------|
| Address bar | ✅ Working | URL input + search |
| HTTPS lock | ✅ Working | Lock/warning icon |
| Loading progress | ✅ Working | LinearProgressIndicator |
| Back/Forward | ✅ Working | Bottom bar buttons |
| Home | ✅ Working | Loads DuckDuckGo |
| Tabs button | ⚠️ Partial | Opens new tab; no tab list |
| Menu | ✅ Working | Overflow menu with 4 items |
| Media badge | ✅ Working | Shows detected media count |
| Tab count badge | ✅ Working | Shows tab count |

### Media Detection Tray

| Element | Status | Notes |
|---------|--------|-------|
| Found N / Selected N | ✅ Working | Header text |
| Select All | ✅ Working | Button |
| Clear selection | ❌ Missing | No clear button |
| Invert selection | ✅ Working | Button |
| Video/Audio filters | ✅ Working | Chip filters |
| Quality info | ⚠️ Partial | Format shown; resolution from manifest not expanded |
| Thumbnails | ⚠️ Partial | Shown if available from detection |
| Duration | ⚠️ Partial | Shown if available from detection |
| Protected indicators | ✅ Working | Protected items filtered from download |
| Download Selected | ✅ Working | Button |
| Audio Only | ✅ Working | Button |

### Layout Issues

1. **WebViewContainer margin:** `android:layout_marginBottom="56dp"` on the WebView container may cause overlap issues on different screen sizes.
2. **No tablet layout:** No alternative layout for tablets or landscape mode.
3. **No RTL support verified:** Layouts use `start`/`end` in some places but not consistently.
4. **Touch targets:** Most buttons are 48dp, meeting accessibility guidelines.

---

## 7. Code Quality Issues

### SpecialButtonState.java — Unnecessary API Exposure

**File:** `SpecialButtonState.java`

Fields `isCreated`, `isActive`, `isLocked`, `buttons`, and `mVirtualKeysView` were changed from package-private to `public` to allow Kotlin code in `VirtualKeysView.kt` to access them. While this fixes compilation, it:

1. Exposes internal state directly without encapsulation
2. Allows external code to mutate state without going through the setter methods (`setIsCreated`, `setIsActive`, `setIsLocked`) which have side effects
3. The `buttons` list can be replaced entirely, breaking the button text color logic in `setIsActive()`

**Recommendation:** Use Kotlin property accessors or package-level visibility. Since both files are in the same package (`com.mediasaver.app.ui.more.terminal.virtualkeys`), package-private should work. The root cause may be that Kotlin cannot access Java package-private fields from a different file in the same package — this is a known Kotlin-Java interop limitation. A better fix would be to add getter methods.

### Empty Directory Artifacts

The `com.deniscerri.ytdl` directory tree exists with empty subdirectories. These should be cleaned up to avoid confusion.

### Test-Production Mismatch

`IncognitoProfileUtil.kt` uses `"ytdlnis_private_"` while `WebViewEngineImpl.kt` uses `"MediaSaver_private_"`. Tests validate the utility class, not the production code. If the prefix in `WebViewEngineImpl` changes, tests will still pass.

---

## 8. Database Audit

### DBManager.kt — UNTOUCHED ✅

The original `DBManager.kt` (YTDLnisDatabase, version 29) was not modified. The browser uses a separate `BrowserDatabase` (browser_database.db, version 1) with three entities: bookmarks, history, and site rules.

### BrowserDatabase — ISOLATED ✅

- Separate Room database instance
- No shared entities with DBManager
- No cookies, credentials, or media URLs stored
- Incognito data correctly excluded from persistence

---

## 9. Build and Test Status

### Last Known Successful Builds

| Command | Result | Notes |
|---------|--------|-------|
| `testGithubDebugUnitTest` | ✅ BUILD SUCCESSFUL in 1m 10s | 30 tasks, all tests passed |
| `assembleGithubDebug` | ✅ BUILD SUCCESSFUL in 1m 41s | APK assembled cleanly |
| `git diff --check` | ✅ No whitespace errors | Exit code 0 |

### Test Coverage

| Test Class | Tests | Coverage |
|------------|-------|----------|
| PrivateSessionStateTest | 12 | Profile lifecycle, prefix filtering, cleanup failure |
| BrowserFoundationTest | 3 | URL validation, navigation state, selection filters |
| BrowserIntegrationTest | 2 | Engine creation, tab management |
| ManifestParserTest | 3 | HLS/DASH parsing, DRM detection |
| ExampleUnitTest | 1 | Basic assertion |
| MetadataTagTest | 14 | Metadata parsing |
| **Total** | **35** | **Unit tests only; no instrumentation tests** |

**Missing test coverage:**
- No instrumentation tests for WebView behavior
- No tests for `BrowserBatchEnqueuer`
- No tests for `BrowserRepository`
- No tests for `BrowserTabManager` lifecycle
- No tests for SSL error handling
- No tests for PlayReady/cenc DRM detection

---

## 10. Known Risks and Limitations

### P0 — Critical
1. **Prefix mismatch:** `IncognitoProfileUtil` vs `WebViewEngineImpl` use different profile prefixes. Tests don't validate production code.
2. **Tab destruction on fragment destroy:** All tabs are lost when navigating away from the browser.

### P1 — High
3. **@JavascriptInterface exposure:** No origin validation, no payload size limit, no rate limiting. Malicious iframes can spam the bridge.
4. **No yt-dlp page resolution:** Browser only downloads direct media URLs, not page-resolved content.
5. **No tab persistence:** Tabs are not saved/restored across app restarts.

### P2 — Medium
6. **Manifest parsing not wired:** HLS/DASH manifests are detected but not expanded into quality variants.
7. **No duplicate download detection:** Same item can be enqueued multiple times.
8. **No find-in-page or share functionality.**
9. **SpecialButtonState.java public fields:** Unnecessary API exposure.

### P3 — Low
10. **Empty deniscerri directory tree:** Dead artifacts from package migration.
11. **No tablet/landscape layouts.**
12. **No concurrency slider UI.**
13. **Test directory structure uses old package name.**

---

## 11. Files Changed in This Session (G5.1/G5.2)

| File | Change |
|------|--------|
| `App.kt` | Added `cleanupStalePrivateProfile()` and `privateBrowsingDisabled` flag |
| `WebViewEngineImpl.kt` | Added `INCOGNITO_PROFILE_PREFIX`, `generateIncognitoProfileName()`, `isIncognitoProfile()` |
| `BrowserTabManager.kt` | Added session profile tracking, `canCreatePrivateTab()`, profile cleanup |
| `IncognitoProfileUtil.kt` | New pure-Kotlin utility for profile name operations |
| `PrivateSessionStateTest.kt` | 12 tests for G5.2 lifecycle hardening |
| `SpecialButtonState.java` | Fields changed to public (visibility fix) |
| `G5_PRIVATE_SESSION_REPORT.md` | Updated with G5.1 and G5.2 results |

---

## 12. Conclusion

The browser feature is **functionally usable** for basic navigation, media detection, and batch downloading of direct media streams. Private browsing provides real profile isolation on supported devices. However, several critical issues remain:

1. **Security (G8) is not hardened** — `@JavascriptInterface` is exposed without safeguards.
2. **yt-dlp page resolution is not wired** — the browser cannot resolve page URLs through the existing download engine.
3. **Tab management is incomplete** — no tab list, no persistence, tabs destroyed on fragment exit.
4. **Test coverage is thin** — only unit tests for model logic; no instrumentation tests for WebView behavior.
5. **The prefix mismatch** between `IncognitoProfileUtil` and `WebViewEngineImpl` means tests don't validate production code.

The application is **not yet release-ready** for the browser feature. The P0 and P1 items should be resolved before considering a release.
