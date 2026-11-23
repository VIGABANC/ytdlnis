# FINAL PRIORITY LIST — YTDLnis+ Browser Feature

**Date:** November 16, 2026
**Based on:** FINAL_AUDIT.md

---

## P0 — Critical (Build, Security, or Data-Loss Problems)

### P0-1: Fix Incognito Profile Prefix Mismatch
**Severity:** Critical — Tests don't validate production code
**Files:** `WebViewEngineImpl.kt`, `IncognitoProfileUtil.kt`, `App.kt`
**Problem:** `WebViewEngineImpl` uses `"MediaSaver_private_"` while `IncognitoProfileUtil` uses `"ytdlnis_private_"`. Production code uses `WebViewEngineImpl`, tests use `IncognitoProfileUtil`. If someone switches production to use the utility class, stale profile cleanup will silently fail.
**Fix:** Consolidate to a single source of truth. Either:
- Option A: Make `IncognitoProfileUtil` the single source and have `WebViewEngineImpl` delegate to it.
- Option B: Delete `IncognitoProfileUtil` and have tests import from `WebViewEngineImpl` directly.
**Effort:** Small (1–2 steps)

### P0-2: Fix Tab Destruction on Fragment Destroy
**Severity:** Critical — User data loss
**Files:** `BrowserFragment.kt`
**Problem:** `onDestroyView()` calls `tabManager.destroy()`, which destroys all WebViews and clears all tabs. Navigating away from the browser tab and returning loses all open tabs.
**Fix:** Move `tabManager` to a ViewModel or Application-scoped singleton so it survives fragment destruction. Only destroy engines for tabs that are explicitly closed.
**Effort:** Medium (refactor tabManager lifecycle)

---

## P1 — High (Core Browser and Download Functionality)

### P1-1: Harden JavaScript Bridge (G8)
**Severity:** High — Security vulnerability
**Files:** `MediaDetector.kt`, `WebViewEngineImpl.kt`
**Problem:** `@JavascriptInterface` is exposed via `addJavascriptInterface` to all frames, including third-party iframes. No origin validation, no payload size limit, no rate limiting.
**Fix:** Migrate to `WebViewCompat.addWebMessageListener()` with:
- Origin validation (only accept messages from the main frame's origin)
- 64 KB payload size limit
- Rate limiting (e.g., max 10 messages per second)
- Strict JSON validation
**Effort:** Medium (requires JavaScript changes + Android changes)

### P1-2: Wire yt-dlp Page Resolution
**Severity:** High — Core download functionality missing
**Files:** `BrowserBatchEnqueuer.kt`, `ResultViewModel.kt`
**Problem:** The browser only downloads direct media URLs found in the DOM. It does not resolve page URLs through yt-dlp, so YouTube pages, for example, will only download direct streams found in the page, not the full format list from yt-dlp.
**Fix:** In `BrowserBatchEnqueuer.enqueueMedia()`, before inserting direct media, check if the page URL is supported by yt-dlp via `ResultViewModel.parseQueries()`. If supported, use yt-dlp results instead of direct media detection.
**Effort:** Medium (requires understanding ResultViewModel.parseQueries signature)

### P1-3: Add Tab Switcher UI
**Severity:** High — Tabs exist but can't be switched
**Files:** `BrowserFragment.kt`, new tab switcher dialog
**Problem:** The tabs button creates a new tab but there's no way to see existing tabs or switch between them. The tab count badge shows the number, but users can't interact with individual tabs.
**Fix:** Implement a tab switcher dialog (similar to Chrome's tab drawer) that shows all open tabs with thumbnails or titles, allows switching, closing, and reordering.
**Effort:** Medium (new UI component)

### P1-4: Add Tab Persistence
**Severity:** High — Tabs lost on app restart
**Files:** `BrowserTabManager.kt`, `BrowserRepository.kt`
**Problem:** Tabs are not saved to disk. When the app is killed and restarted, all tabs are lost.
**Fix:** Save tab URLs and titles to `BrowserHistoryDao` or a new `BrowserTabEntity`. On startup, offer to restore tabs from the last session (respecting user's settings preference).
**Effort:** Medium (new entity + restore logic)

---

## P2 — Medium (UI/UX and Performance Improvements)

### P2-1: Wire Manifest Parsing into Detection Pipeline
**Severity:** Medium — HLS/DASH quality variants not shown
**Files:** `WebViewEngineImpl.kt`, `ManifestParser.kt`
**Problem:** When an `.m3u8` or `.mpd` URL is detected, it's added as a single `STREAM_MANIFEST` item. The manifest is never fetched and parsed to show quality variants.
**Fix:** When a manifest URL is detected, fetch and parse it using `ManifestParser.parseHlsManifest()` / `parseDashManifest()`, then add each variant as a separate `DetectedMedia` item.
**Effort:** Medium (network fetch + parsing integration)

### P2-2: Add Duplicate Download Detection
**Severity:** Medium — Same item can be enqueued twice
**Files:** `BrowserBatchEnqueuer.kt`
**Problem:** If a user opens the media tray and clicks "Download Selected" twice, the same items are enqueued again.
**Fix:** Before inserting `ResultItem`s, check `resultDao` for existing items with the same URL that are not yet completed.
**Effort:** Small

### P2-3: Add Find in Page
**Severity:** Medium — Common browser feature missing
**Files:** `BrowserFragment.kt`, `WebViewEngineImpl.kt`
**Problem:** No find-in-page functionality.
**Fix:** Add `findInPage()` method to `BrowserEngine` interface and implement in `WebViewEngineImpl` using `WebView.find()`. Add UI in the overflow menu.
**Effort:** Small

### P2-4: Add Share Page
**Severity:** Medium — Common browser feature missing
**Files:** `BrowserFragment.kt`
**Problem:** No way to share the current page URL.
**Fix:** Add share intent in the overflow menu using `Intent.ACTION_SEND` with the current URL.
**Effort:** Small

### P2-5: Fix SpecialButtonState.java API Exposure
**Severity:** Medium — Unnecessary public fields
**Files:** `SpecialButtonState.java`
**Problem:** Fields were changed from package-private to `public` to fix Kotlin-Java interop. This exposes internal state without encapsulation.
**Fix:** Add getter methods instead of making fields public. Kotlin can call Java getters.
**Effort:** Small

### P2-6: Add Bookmarks UI
**Severity:** Medium — DAO exists but no UI
**Files:** `BrowserFragment.kt`, new bookmarks dialog
**Problem:** Bookmark DAO and entities exist, but there's no UI to add, view, or manage bookmarks.
**Fix:** Add a bookmark button in the address bar (star icon) and a bookmarks dialog accessible from the overflow menu.
**Effort:** Medium (new UI component)

### P2-7: Add History UI
**Severity:** Medium — DAO exists but no browsing UI
**Files:** `BrowserFragment.kt`, new history dialog
**Problem:** History is recorded and can be cleared, but there's no UI to browse past visits.
**Fix:** Add a history dialog accessible from the overflow menu, showing recent visits with timestamps.
**Effort:** Medium (new UI component)

### P2-8: Clean Up Empty deniscerri Directory Tree
**Severity:** Medium — Dead code artifacts
**Files:** `app/src/main/java/com/deniscerri/` (empty directories)
**Problem:** Empty directory tree from the package migration remains in the source tree.
**Fix:** Delete the empty `com/deniscerri/ytdl/` directory tree.
**Effort:** Trivial

### P2-9: Fix Test Directory Structure
**Severity:** Medium — Cosmetic but confusing
**Files:** `app/src/test/java/com/deniscerri/ytdl/browser/`
**Problem:** Test files live under `com/deniscerri/ytdl/` but declare `package com.mediasaver.app.browser`.
**Fix:** Move test files to `app/src/test/java/com/mediasaver/app/browser/` to match package declarations.
**Effort:** Small

---

## P3 — Low (Optional Advanced Features)

### P3-1: Add Tablet/Landscape Layouts
**Severity:** Low — Nice to have
**Files:** `fragment_browser.xml`, new layout variants
**Problem:** No alternative layouts for tablets or landscape mode.
**Fix:** Create `layout-sw600dp/` and `layout-land/` variants of the browser fragment layout.
**Effort:** Medium

### P3-2: Add Concurrency Slider UI
**Severity:** Low — Preference exists but no UI
**Files:** Settings XML, `BrowserBatchEnqueuer.kt`
**Problem:** `concurrent_downloads` preference can be read/written, but there's no user-facing control.
**Fix:** Add a slider or dropdown in the downloading preferences XML.
**Effort:** Small

### P3-3: Add Instrumentation Tests
**Severity:** Low — Important for quality but not blocking
**Files:** New test classes in `androidTest/`
**Problem:** No instrumentation tests for WebView behavior, SSL handling, or actual media detection.
**Fix:** Add Espresso/WebView tests for:
- SSL error cancellation
- Media detection on synthetic HTML pages
- Tab creation and destruction
**Effort:** Large

### P3-4: Add Favicon Extraction
**Severity:** Low — Nice to have
**Files:** `WebViewEngineImpl.kt`, `MediaDetector.kt`
**Problem:** Page titles are captured but favicons are not extracted.
**Fix:** Parse `<link rel="icon">` and `<link rel="apple-touch-icon">` tags in the JavaScript detector.
**Effort:** Small

### P3-5: Add Clear Selection Button in Media Tray
**Severity:** Low — UX improvement
**Files:** `DetectedMediaBottomSheetDialog.kt`
**Problem:** No way to clear all selections at once.
**Fix:** Add a "Clear" button next to "Select All" and "Invert".
**Effort:** Trivial

### P3-6: Add Quality Selection for Downloads
**Severity:** Low — UX improvement
**Files:** `DetectedMediaBottomSheetDialog.kt`, `BrowserBatchEnqueuer.kt`
**Problem:** No way to select download quality (e.g., 1080p vs 720p).
**Fix:** Add a quality dropdown in the download dialog. Requires P2-1 (manifest parsing) to be useful for HLS/DASH.
**Effort:** Medium

---

## Recommended Execution Order

1. **P0-1** (Prefix mismatch) — Quick fix, eliminates test-production mismatch
2. **P0-2** (Tab destruction) — Critical data loss fix
3. **P1-1** (G8 security) — High-severity security hardening
4. **P1-2** (yt-dlp resolution) — Core download functionality
5. **P1-3** (Tab switcher) — Makes tabs actually usable
6. **P2-2** (Duplicate detection) — Quick quality improvement
7. **P2-3** (Find in page) — Quick feature addition
8. **P2-4** (Share page) — Quick feature addition
9. **P2-5** (SpecialButtonState) — Code quality fix
10. **P1-4** (Tab persistence) — Completes tab management
11. **P2-1** (Manifest parsing) — Enables quality variant display
12. **P2-6** (Bookmarks UI) — Completes bookmark feature
13. **P2-7** (History UI) — Completes history feature
14. **P2-8** (Clean directories) — Housekeeping
15. **P2-9** (Fix test dirs) — Housekeeping
16. **P3 items** — As time permits

---

## Estimated Effort Summary

| Priority | Count | Total Effort |
|----------|-------|-------------|
| P0 | 2 | Small + Medium |
| P1 | 4 | 4 × Medium |
| P2 | 9 | 2× Trivial + 4× Small + 3× Medium |
| P3 | 6 | 2× Small + 2× Medium + 1× Large + 1× Trivial |

**Total actionable items:** 21
**Quick wins (Trivial + Small):** 9 items
**Medium effort:** 10 items
**Large effort:** 1 item (instrumentation tests)
