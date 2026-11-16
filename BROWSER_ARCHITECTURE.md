# Architecture Specification — YTDLnis+ In-App Browser

## 1. Overview
The in-app browser feature introduces a Snaptube-like **detect → select → download** experience directly inside YTDLnis without modifying `DBManager.kt`, duplicating `DownloadWorker`, or altering existing download queues.

```mermaid
graph TD
    A[BrowserFragment] --> B[BrowserTabManager]
    B --> C[BrowserEngine]
    C --> D[WebViewEngineImpl]
    D --> E[Injected MediaDetector Script]
    E --> F[MediaDetector Interface]
    F --> G[ManifestParser]
    G --> H[DetectedMedia StateFlow]
    H --> I[DetectedMediaBottomSheetDialog]
    I --> J[BrowserBatchEnqueuer]
    J --> K[ResultDao]
    K --> L[DownloadViewModel]
    L --> M[DownloadQueueUtil & DownloadWorker]
    B --> N[(BrowserDatabase)]
```

## 2. Decoupled Engine Architecture
- **`BrowserEngine`**: An engine abstraction providing navigation (`loadUrl`, `goBack`, `goForward`, `reload`, `stopLoading`), state flows (`navigationState`, `detectedMediaFlow`), JavaScript execution, desktop user-agent toggling, and lifecycle management.
- **`WebViewEngineImpl`**: High-performance, lightweight implementation using AndroidX WebKit (`androidx.webkit:webkit:1.17.0`). Handles SSL security strictly (never bypasses TLS certificate errors), isolates incognito storage, and intercepts network media requests.
- **GeckoView Readiness**: If GeckoView is bundled in the future, it implements `BrowserEngine` without requiring changes to the UI, detection models, or download pipeline.

## 3. Media Detection Pipeline
1. **DOM Elements**: Scans `<video>`, `<audio>`, and `<source>` elements for `currentSrc` and `src`.
2. **Metadata**: Extracts OpenGraph (`og:video`, `og:audio`) and JSON-LD `VideoObject` / `AudioObject` tags.
3. **Dynamic Elements**: Uses a debounced `MutationObserver` to capture dynamic players and infinite feeds.
4. **Manifest Parsing**:
   - **HLS (`.m3u8`)**: Identifies master playlists, parses `#EXT-X-STREAM-INF` variants with resolution/bandwidth, and presents stream variants as unified items rather than individual `.ts` chunks.
   - **DASH (`.mpd`)**: Parses XML representations and resolution parameters without exposing individual `.m4s` segments.
5. **DRM Protection Policy**:
   - Detects Widevine (`edef8ba9-79d6-4ace-a3c8-27dcd51d21ed`), PlayReady (`9a04f079-9840-4286-ab92-e65be0885f95`), `cenc`, and encrypted MIME types (`encv`, `enca`).
   - Marks media as `isProtected = true` and visually disables checkboxes/download actions.

## 4. Isolated Persistence Layer
- **`BrowserDatabase`** (`browser_database.db`):
  - `BrowserBookmarkEntity`: Bookmarks saved by users.
  - `BrowserHistoryEntity`: Visited pages, timestamps, and visit counts.
  - `BrowserSiteRuleEntity`: Origin-scoped rules (desktop mode, popups, detection).
- **Rule 6 Compliance**: Completely separate from `DBManager.kt` (`YTDLnisDatabase` v29 remains 100% untouched).
- **Incognito Isolation**: Private tabs write zero records to `BrowserDatabase` and use isolated session cookies.

## 5. Downloader Pipeline Integration
- **`BrowserBatchEnqueuer`**:
  - Translates selected `DetectedMedia` instances into `ResultItem`s.
  - Preserves domain metadata as `website`/`author`.
  - Inserts into `ResultDao` and invokes `DownloadViewModel.turnResultItemsToProcessingDownloads(...)`.
  - Seamlessly queues downloads into `DownloadQueueUtil` and `DownloadWorker` while honoring the user's `concurrent_downloads` preference.

