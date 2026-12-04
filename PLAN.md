# MediaSaver Scan Page Detection, Video Validation, Metadata & Thumbnail Fix Plan

## Part 1: Investigation of Screenshot Bugs

### Bug 1: Channel URLs displayed as videos
- **Examples**: `https://m.youtube.com/@tutorialismic`, `https://m.youtube.com/@Simy_official`, `https://m.youtube.com/@universedejustine_colo`
- **Responsible File**: `app/src/main/java/com/mediasaver/app/browser/ui/DetectedMediaBottomSheetDialog.kt`
- **Exact Method and Lines**: `onViewCreated`, lines 207–234; and `app/src/main/java/com/mediasaver/app/browser/detection/LinkDetector.kt`, `SCRIPT` lines 75–80.
- **Root Cause**: `LinkDetector.kt` extracts all `<a>` tags on the page indiscriminately. Then `DetectedMediaBottomSheetDialog.kt` takes all links from `detectedLinksFlow` and wraps each link into `CandidateMediaResult.Success(ResultItem(..., link.url, link.title, ...))` without classifying whether the URL is a channel, profile, or video. Because they are emitted as `Success` without resolution, channel links are presented directly as downloadable video rows.
- **Proposed Correction**:
  1. Use `PageContextClassifier` to classify candidate URLs. Reject any URL classified as `LISTING`, `CHANNEL`, or `PROFILE` immediately during prefiltering.
  2. Never emit raw links as `CandidateMediaResult.Success`. Candidate video links must be prefiltered and routed through `PageMediaResolver` to confirm they are playable videos before display.

---

### Bug 2: Short videos displayed with raw URLs
- **Example**: `https://m.youtube.com/shorts/kWx...`
- **Responsible File**: `app/src/main/java/com/mediasaver/app/browser/ui/DetectedMediaBottomSheetDialog.kt`
- **Exact Method and Lines**: `onViewCreated`, lines 212–231; and `app/src/main/java/com/mediasaver/app/browser/ui/DetectedMediaAdapter.kt`, lines 125–127.
- **Root Cause**: The link `/shorts/kWx...` was extracted as a raw link and converted directly to a dummy `ResultItem` with `title = link.title.ifBlank { "" }`. When `title` was blank or matched the raw URL, `DetectedMediaAdapter` fell back to `binding.root.context.getString(R.string.untitled)` or raw URL string. The candidate was never sent to `PageMediaResolver` for yt-dlp metadata extraction.
- **Proposed Correction**:
  1. Distinguish `/shorts/{id}` as a valid candidate video link (not a channel link).
  2. Route all candidate video links through `PageMediaResolver` to resolve the real title, duration, author, thumbnail, and formats.
  3. Enforce that raw URLs are never displayed as titles; if metadata is missing or unresolvable, the candidate is discarded.

---

### Bug 3: Canonical URL incorrectly treated as a video
- **Example**: `Canonical URL` / `www.youtube.com`
- **Responsible File**: `app/src/main/java/com/mediasaver/app/browser/detection/LinkDetector.kt` & `DetectedMediaBottomSheetDialog.kt`
- **Exact Method and Lines**: `LinkDetector.kt`, lines 92–95; `DetectedMediaBottomSheetDialog.kt`, lines 207–234.
- **Root Cause**: `LinkDetector.kt` explicitly queries `document.querySelector('link[rel="canonical"]')` and emits it with `title = "Canonical URL"` and `type = 'CANONICAL'`. `DetectedMediaBottomSheetDialog` combines `detectedLinksFlow` into `resolvedResultsFlow` as `CandidateMediaResult.Success`. Thus, `<link rel="canonical">` was shown as a downloadable video.
- **Proposed Correction**:
  1. Remove canonical links and metadata refresh tags from candidate video discovery.
  2. In `PageContextClassifier` and prefiltering, explicitly reject canonical links, homepage URLs (`/`), and non-video navigation links.

---

### Bug 4: Actual videos sometimes lack real thumbnails
- **Example**: `Can we pass the glute test? 50 M de vues` showing a generic camera placeholder.
- **Responsible File**: `app/src/main/java/com/mediasaver/app/browser/ui/DetectedMediaBottomSheetDialog.kt` & `DetectedMediaAdapter.kt`
- **Exact Method and Lines**: `DetectedMediaBottomSheetDialog.kt`, lines 214–229; `DetectedMediaAdapter.kt`, lines 161–169.
- **Root Cause**:
  1. Raw link items created dummy `ResultItem`s with `thumb = ""`. When bound, `DetectedMediaAdapter` falls back to `binding.ivThumb.setImageResource(R.drawable.ic_video)`.
  2. When `PageMediaResolver` resolves candidates, thumbnail association can be lost if candidates are merged incorrectly or if the image URL is not passed through SSRF validation.
  3. Picasso image loading lacks error fallback and cache control for recycled rows.
- **Proposed Correction**:
  1. Ensure all displayed items are validated candidates with real thumbnails resolved from the metadata priority pipeline (`resolver.thumb` > `JSON-LD thumbnailUrl` > `playerConfig.image_url` > `og:image` > `poster` > `card image`).
  2. Validate thumbnail URLs through SSRF checks.
  3. Ensure `DetectedMediaAdapter` resets image views on recycling and handles placeholder/error states cleanly.

---

### Bug 5: Scan runs indefinitely
- **Symptom**: The loading spinner remains active continuously while rows keep popping up.
- **Responsible File**: `app/src/main/java/com/mediasaver/app/browser/engine/WebViewEngineImpl.kt` & `app/src/main/java/com/mediasaver/app/browser/resolve/PageMediaResolver.kt` & `app/src/main/java/com/mediasaver/app/browser/detection/MediaDetector.kt`
- **Exact Method and Lines**:
  - `MediaDetector.kt`, lines 145–149 (unthrottled `MutationObserver` on `document.body` observing `childList` and `subtree`).
  - `WebViewEngineImpl.kt`, `shouldInterceptRequest` lines 212–221.
  - `PageMediaResolver.kt`, `_isResolving` lines 81, 121, 222, 269.
- **Root Cause**:
  Modern dynamic websites (especially YouTube) trigger continuous DOM mutations and network requests (beacons, analytics, player time updates). `MediaDetector`'s `MutationObserver` continuously triggered `detectMedia()`, which submitted candidates to `PageMediaResolver.resolveCandidate()`. Each candidate sets `_isResolving.value = true`, so `isResolving` never settles to `false`, keeping the spinner spinning indefinitely without a finite scan lifecycle or hard budget timeout.
- **Proposed Correction**:
  Implement the finite state machine (`IDLE` -> `SCANNING` -> `SETTLING` -> `DONE`) with centralized `ScanConfig`:
  - `quietWindowMs = 1_500L`
  - `scanBudgetMs = 8_000L`
  - `maxCandidatesPerPage = 20`
  - `resolverConcurrency = 3`
  - Hard deadline terminates the scan regardless of background activity.
  - Disconnect `MutationObserver` on scan completion (`DONE` or `CANCELLED`).
  - Provide explicit Stop and Rescan actions.

---

### Bug 6: Invalid candidates are automatically selected
- **Responsible File**: `app/src/main/java/com/mediasaver/app/browser/ui/DetectedMediaAdapter.kt`
- **Exact Method and Lines**: `submitList`, lines 43–45.
- **Root Cause**:
  `if (selectedUrls.isEmpty()) { validItems.forEach { selectedUrls.add(it.url) } }` automatically selected every item in the list on initial load, including channel URLs, canonical URLs, and unverified links.
- **Proposed Correction**:
  - Change default selection to **EMPTY**: do not pre-select any items.
  - Only allow user-driven selection (individual click or explicit "Tout sélectionner").
  - Failed, DRM-locked, or invalid items must never be selectable.

---

### Bug 7: Download button accepts invalid entries
- **Example**: `Canonical URL` / `www.youtube.com` -> `Télécharger (1)`
- **Responsible File**: `app/src/main/java/com/mediasaver/app/browser/ui/DetectedMediaBottomSheetDialog.kt` & `DetectedMediaAdapter.kt`
- **Exact Method and Lines**: `DetectedMediaBottomSheetDialog.kt`, lines 105–176, 336–342; `DetectedMediaAdapter.kt`, lines 85–89.
- **Root Cause**:
  Because invalid entries (canonical, channel, etc.) were marked as `CandidateMediaResult.Success` and auto-selected, `selectedCount` was `1`, enabling the download button `Télécharger (1)`.
- **Proposed Correction**:
  - Download count must strictly equal `selectedItems.count { it.isPlayable && !it.isProtected }`.
  - Non-playable, unverified, DRM, or canonical items can never be selected or counted.
  - If selected count is 0, download button is disabled.

---

## Part 2: Architecture & Implementation Plan

### 1. Scan Lifecycle State Machine (`ScanLifecycleCoordinator.kt`)
- States: `IDLE`, `SCANNING`, `SETTLING`, `DONE`, `CANCELLED`, `FAILED`.
- Configuration: `ScanConfig(quietWindowMs = 1500, scanBudgetMs = 8000, maxCandidatesPerPage = 20, resolverConcurrency = 3)`.
- State transitions:
  - Navigation starts / user taps Scan -> `SCANNING`.
  - First candidate / quiet window timer starts -> `SETTLING`.
  - Quiet window expires OR `scanBudgetMs` expires OR candidate cap reached -> `DONE`.
  - User taps Stop OR navigates away -> `CANCELLED`.
- Cleanup on `DONE` / `CANCELLED`:
  - Disconnect MutationObserver via JS bridge.
  - Cancel in-flight resolver jobs.
  - Stop spinner; show [Rescan].

### 2. Candidate Discovery & Prefiltering (`CandidateDiscoveryManager.kt`)
- Sources:
  - DOM `<video>` / `<audio>` elements
  - Manifests (HLS/DASH)
  - Network intercept
  - JSON-LD VideoObject
  - PlayerConfig (`mediaDefinitions`)
  - Video card links (`<a href>`)
- Prefilter checks:
  1. SSRF check (`isExtractableUrl`).
  2. Ad blocklist check (`AdvertisingBlocklist.isAdvertisingResource`).
  3. Page context check (`PageContextClassifier`): reject `LISTING`, `CHANNEL`, `PROFILE`, `SEARCH`, `CANONICAL`.
  4. Candidate limit (`MAX_CANDIDATES_PER_PAGE = 20`).
  5. Provenance match (active tab and current session ID).

### 3. Resolution Pipeline (`PageMediaResolver.kt` enhancements)
- Semaphore / Channel limiting concurrent yt-dlp extractions to `RESOLVER_CONCURRENCY = 3`.
- Candidate validation: must return at least one playable format (`formats.isNotEmpty()`).
- Title priority: metadata title > JSON-LD name > og:title > card title. Reject raw URLs.
- Thumbnail priority: resolver thumb > JSON-LD thumb > playerConfig image_url > og:image > poster > card image.
- Non-playable / failed candidates are discarded and not displayed.

### 4. UI Updates (`DetectedMediaBottomSheetDialog.kt`, `DetectedMediaAdapter.kt`, Layouts)
- Default selection is empty.
- Download button disabled when 0 items selected.
- Header shows:
  - Scanning: `Scanning… N found` + [Stop]
  - Done: `Scan finished · N videos` + [Rescan]
  - Empty: `No downloadable videos found on this page` + [Rescan]
- Localized strings for EN and FR.
