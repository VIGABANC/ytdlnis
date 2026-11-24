---
sessionId: session-261123-111419-1xrv
---

# Plan

## Browser Unification Plan — Revised (Keep Detection)

### Grep Inventory Results

| Symbol | Callers Found | Status |
|---|---|---|
| `BrowserBatchEnqueuer` | None — already deleted | Deleted |
| `BrowserMediaItem` | None — already deleted | Deleted |
| `SelectionState` | None — already deleted | Deleted |
| `detectedMediaFlow` | Only comments in WebViewEngineImpl (removed in prev impl) | **RESTORE** |
| `addDetectedMedia` | None (removed in prev impl) | **RESTORE** |
| `checkAndInterceptMedia` | None (removed in prev impl) | **RESTORE** |
| `clearMedia` | WebViewEngineImpl: loadUrl, goBack, goForward, reload; BrowserEngine interface; BrowserSessionPersistenceTest | **KEEP and restore** |

### Revised Approach: Keep Detection, Route Through ResultRepository

**Keep (detection layer):**
- `detectedMediaFlow` in `BrowserEngine` and `WebViewEngineImpl`
- `addDetectedMedia()` method
- `MediaDetector` DOM callback in `WebViewEngineImpl`
- `checkAndInterceptMedia()` network interception in `shouldInterceptRequest`
- `ManifestParser` for HLS/DASH parsing
- `MediaDetector.SCRIPT` injection
- `DetectedMedia` data class (detection-time record)

**Change (post-detection routing):**
- Each `DetectedMedia` candidate → call `PageMediaResolver.resolveCandidate()` → `ResultRepository.getResultsFromSource()`
- Add `resolveCandidate()` to `PageMediaResolver` for individual candidate URLs
- Debounce and de-duplicate by streamUrl
- Show resulting `ResultItem`s in `DetectedMediaBottomSheetDialog`
- If extraction fails, show error on that item — no fallback to direct download

**Already deleted (dead code — stays deleted):**
- `BrowserBatchEnqueuer.kt` — no callers
- `BrowserMediaItem.kt` — no callers
- `SelectionState.kt` — tests only
- `BrowserFoundationTest.kt` — tested dead SelectionState

# Delivery Steps

### ✓ Step 1: Add resolveCandidate to PageMediaResolver
Add method to resolve individual detected candidate URLs through ResultRepository.
- Add `resolveCandidate(streamUrl: String, pageUrl: String)` to `PageMediaResolver`
- De-duplicate by streamUrl, debounce rapid calls
- Call `ResultRepository.getResultsFromSource()` with candidate URL
- Merge results into `resolvedResultsFlow`
- Track extraction failures per candidate URL

### ✓ Step 2: Restore detectedMediaFlow and detection code
Restore the detection layer in BrowserEngine and WebViewEngineImpl.
- Add `detectedMediaFlow` and `addDetectedMedia()` back to `BrowserEngine` interface
- In `WebViewEngineImpl`: restore `_detectedMediaFlow`, `mediaDetector` callback, `checkAndInterceptMedia()`, `addDetectedMedia()`
- Restore `clearMedia()` to clear `_detectedMediaFlow`
- Wire `addDetectedMedia()` to call `pageMediaResolver?.resolveCandidate()`
- Restore `shouldInterceptRequest` media interception
- Restore `AndroidMediaDetector` JS interface
- Verify build passes

### ✓ Step 3: Update DetectedMediaBottomSheetDialog for candidate resolution
Ensure the bottom sheet shows results from detected candidates, not just page URL.
- The dialog already observes `resolvedResultsFlow` — no change needed since PageMediaResolver merges candidate results
- DRM items: `isProtected` candidates are still resolved; yt-dlp reports DRM errors, shown as failure in ResultItem
- No code changes needed for this step

### ✓ Step 4: Update BROWSER_UNIFY_PLAN.md and verify
Create corrected mapping document and run final verification.
- Update `BROWSER_UNIFY_PLAN.md` with revised approach
- Run all tests — 70 passed, 2 pre-existing BrowserStartPageTest failures (unrelated)
- Build passes — compileGithubDebugKotlin SUCCESSFUL

---
## Follow-up Fixes (Issue: 5 items)

### ✓ Step 5: Pass request context headers
Extended `ResultRepository.getResultsFromSource()` with optional `headers: Map<String, String>?` parameter. Extended `YTDLPUtil.getFromYTDL()` to accept headers and pass them via `--add-header`. `resolveCandidate()` builds headers map with Referer=pageUrl plus any WebView headers. Home callers pass null (default).

### ✓ Step 6: Block DRM candidates
`resolveCandidate()` checks `isProtected=true` and immediately adds error item "Protected (DRM)" without calling ResultRepository. `DetectedMediaAdapter` displays error items dimmed and non-clickable. Unit test added.

### ✓ Step 7: Error items non-downloadable
Error items use `id=-1` and `formats=emptyList()`. `DetectedMediaAdapter.isErrorItem()` checks `id < 0 && formats.isEmpty()`. Error items are dimmed, not clickable, and `openFormatSelection()` guards against passing them to DownloadViewModel. Unit tests added.

### ✓ Step 8: Threading docs and null handling
`resolveCandidate()` documented: launches on `Dispatchers.IO + SupervisorJob()`, safe from any caller thread. If `pageMediaResolver` is null, logs warning with candidate URL — never drops silently. Unit tests added.

### ✓ Step 9: Cap and cancel candidates
Candidates capped at `MAX_CANDIDATES_PER_PAGE = 50`. `cancel()` and `clearResolvedResults()` already cancel in-flight jobs and clear tracking sets. Unit test added.