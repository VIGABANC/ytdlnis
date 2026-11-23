---
sessionId: session-261116-174255-3tdq
---

# Requirements

### Overview
Unify the Browser and Home tabs so they share the same media extraction engine (`ResultRepository` → `YTDLPUtil`/`NewPipeUtil`) and the same download pipeline (`DownloadViewModel` → `DownloadWorker`). Currently, Browser calls `YTDLPUtil` directly in `WebViewEngineImpl`, converts `ResultItem` to the lossy `DetectedMedia` model (dropping formats, subtitles, chapters), and has no format selection UI.

### Goals
- Browser uses `ResultRepository` for extraction (same routing, preferences, and extractors as Home)
- Browser displays full metadata: formats, resolutions, audio quality, subtitles, chapters
- Browser retains DOM detection (`MediaDetector`) as supplementary discovery
- Both detection sources merge into a unified results list with deduplication
- Browser downloads go through the same `DownloadViewModel` path as Home
- No duplicate extraction or download engines
- Home behavior unchanged
- `DBManager.kt` untouched

### User Stories
- As a user browsing YouTube in the Browser tab, I want to see the same video formats and quality options as the Home screen so I can choose what to download
- As a user browsing a site with HTML5 video, I want direct stream detection to still work
- As a user switching between Home and Browser, I expect consistent download behavior

### Scope
**In Scope:**
- Create `PageMediaResolver` coordinator that wraps `ResultRepository`
- Refactor `WebViewEngineImpl` to use `PageMediaResolver` instead of calling `YTDLPUtil` directly
- Add debouncing, cancellation, and per-tab extraction state
- Merge yt-dlp `ResultItem` results with DOM `DetectedMedia` in a unified flow
- Update Browser UI to show full metadata and format selection
- Unify download path through shared `DownloadViewModel`

**Out of Scope:**
- Modifying `DBManager.kt` or database schemas
- Changing HomeFragment behavior
- Creating new download workers or extraction engines
- Modifying `DownloadWorker`, `RuntimeManager`, or `NotificationUtil`

# Technical Design

### Validation Approach
Build and install on device. Manual testing since extraction requires real yt-dlp runtime and network access.

### Key Scenarios
1. **Browser → YouTube video**: Navigate to youtube.com/watch?v=... → wait for extraction → tap media button → see video with formats → select format → download starts
2. **Browser → HTML5 video site**: Navigate to site with `<video>` tag → DOM detection finds it → appears in media tray → quick download works
3. **Home → YouTube video**: Same flow as before → unchanged behavior
4. **Tab switch**: Browser → Home → Browser → extraction results preserved
5. **Navigation during extraction**: Start extraction → navigate away → old extraction cancelled, new one starts
6. **Internal URLs**: about:blank, chrome:// URLs → no extraction triggered
7. **Multiple tabs**: Each tab has independent detection state

### Edge Cases
- Extraction fails (unsupported site) → error shown in media tray, DOM results still displayed
- Slow network → loading indicator during extraction
- Rapid navigation → only latest page's results shown
- DRM-protected media → excluded from download, marked as protected
- Blob URLs from DOM → filtered out (existing behavior)
- Same video detected by both DOM and yt-dlp → deduplicated, yt-dlp result preferred

### Regression Checks
- Home search and download still work identically
- Browser tab switching preserves sessions (P0-3)
- Incognito isolation intact (P0-1)
- `DBManager.kt` not modified
- No new dependencies added

# Delivery Steps

### ✓ Step 1: Create PageMediaResolver and BrowserMediaItem model
Add the thin coordinator and unified media model that form the foundation of the shared pipeline.
- Create `browser/resolve/PageMediaResolver.kt`: constructor takes `ResultRepository` and `Context`; `resolvePage(url)` delegates to `ResultRepository.getResultsFromSource()` with Browser-specific playlistTitle; `getFormats(url)` delegates to `ResultRepository.getFormats()`; includes debounce (skip duplicate URL) and `cancel()` for in-flight extraction.
- Create `browser/model/BrowserMediaItem.kt`: sealed class with `YtDlpResult(resultItem: ResultItem)` and `DomDetected(media: DetectedMedia)` variants; unified display properties (title, thumbnail, duration, source label).
- Modify `browser/engine/BrowserEngine.kt`: add `resolvedResultsFlow: StateFlow<List<ResultItem>>` to the interface.
- Modify `browser/model/BrowserTab.kt`: add `lastExtractedUrl: String?` and `extractionJob: Job?` for per-tab cancellation.

### ✓ Step 2: Refactor WebViewEngineImpl to use PageMediaResolver
Replace direct YTDLPUtil calls with the shared extraction coordinator.
- Remove `extractMediaWithYtDLP()` method and `YTDLPUtil` import from `WebViewEngineImpl.kt`.
- Add `PageMediaResolver` instance (constructed with shared `ResultRepository` from `DBManager`).
- On `onPageFinished`: call `pageMediaResolver.resolvePage(url)` → emit `ResultItem`s to `_resolvedResultsFlow`.
- On navigation (`loadUrl`, `goBack`, `goForward`, `reload`): cancel previous extraction via `pageMediaResolver.cancel()`.
- Filter internal URLs (about:blank, chrome://, file://, asset://) before extraction.
- Keep DOM detection (`injectDetector()`, `checkAndInterceptMedia`) unchanged.
- Add `clearResolvedResults()` called on navigation to prevent stale results.

### ✓ Step 3: Update Browser UI for unified media display
Browser bottom sheet handles both ResultItem and DetectedMedia with proper format selection.
- Modify `DetectedMediaBottomSheetDialog.kt`: accept `List<BrowserMediaItem>`; for `YtDlpResult` items, show format count and open `DownloadBottomSheetDialog` on tap for format selection; for `DomDetected` items, keep checkbox quick-download.
- Modify `DetectedMediaAdapter.kt`: render two card styles — format-rich cards for yt-dlp results (thumbnail, title, duration, format badge) and simple cards for DOM items.
- Modify `BrowserFragment.kt`: collect both `resolvedResultsFlow` and `detectedMediaFlow` from the active engine; merge into `BrowserMediaItem` list with deduplication (by URL, prefer yt-dlp); pass unified list to bottom sheet.
- Update media badge count from unified list size.

### ✓ Step 4: Unify download path and verify end-to-end
Ensure all downloads flow through the shared DownloadViewModel and verify the complete pipeline.
- Modify `BrowserBatchEnqueuer.kt`: keep for DOM-detected items only; add a new path for `ResultItem`-backed items that routes through `DownloadViewModel.queueDownloads()` with format selection.
- Build (`./gradlew.bat clean assembleGithubDebug --no-daemon`), install on device, and verify:
  - Browser → YouTube → extraction works → format selection available → download completes
  - Browser → HTML5 video site → DOM detection works → quick download works
  - Home → YouTube → unchanged behavior
  - Tab switch preserves Browser state
  - Navigation cancels stale extraction
  - No AndroidRuntime errors in logcat