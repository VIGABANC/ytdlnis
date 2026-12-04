# Browser Ad/Popup/Decoy & Metadata Baseline (`01-baseline.md`)

- **Branch**: `goal/clean-and-verified`
- **Truth JSONs (`docs/verify/truth/`)**:
  - `yt_watch.json` (`https://www.youtube.com/watch?v=dQw4w9WgXcQ`, bundled `yt-dlp 2025.11.12`):
    - `title`: `"Rick Astley - Never Gonna Give You Up (Official Video) (4K Remaster)"`
    - `duration`: `213` seconds (`3:33`)
    - `thumbnail`: `"https://i.ytimg.com/vi_webp/dQw4w9WgXcQ/maxresdefault.webp"`
  - `yt_feed.json` (`https://m.youtube.com`, bundled `yt-dlp 2025.11.12` `--flat-playlist`):
    - `extractor_key`: `"YoutubeTab"`, `title`: `"recommended"`, `entries`: `[]`
- **Live device capture status**: `PENDING-DEVICE-IN-USE` — device `AE9DCP3524200700` had `com.mobilechess.gp` in the foreground during baseline capture (`ui_b.xml`), so interactive browser screenshots were deferred to avoid interrupting active user activity.

---

## 1. Where the `8` in the Feed Badge Came From (Sheet = `0`)

In the pre-fix browser pipeline:
1. `BrowserFragment.kt:159-172` computed the floating bubble badge count as `resolvedResults.size + detectedLinks.size` (yielding `8` from DOM `VIDEO_CARD` / `LinkDetector` items).
2. `DetectedMediaBottomSheetDialog.kt:200-230` only collected `resolvedResultsFlow` and never collected `detectedLinksFlow`.
3. `NewPipeUtil.kt:341` leaves `ResultItem.formats` empty when `formats_source != "newpipe"`, and `PageMediaResolver.kt:252` (`if (item.formats.isEmpty()) return@mapNotNull null`) discarded every resolved candidate whose formats are fetched lazily.
4. Result: bubble showed `8`, sheet showed `0` (`"Aucune vidéo téléchargeable trouvée sur cette page"`). (Fixed in `bea3350f` via `BrowserCandidateAggregator` single source of truth.)

---

## 2. Phase 3 Root Causes Found (`file:line` Evidence)

### A. Ads, Trackers, Frame Origin & Fake Download Links
1. **`DECISIONS.md` check**: `DECISIONS.md:62-79` (Item 15, `Request-level ad blocking`) is `APPROVED` for GeckoView + uBlock Origin + EasyList/EasyPrivacy. For the WebView engine (and shared engine-independent policy that carries over to GeckoView), `AdvertisingBlocklist.kt` (`app/src/main/java/com/mediasaver/app/browser/detection/AdvertisingBlocklist.kt`) exists.
2. **Requests not blocked in `shouldInterceptRequest` (`WebViewEngineImpl.kt:272-284`)**:
   - `shouldInterceptRequest` calls `checkAndInterceptMedia(reqUrl, pageUrl)` and always returns `super.shouldInterceptRequest(view, request)`. It never returns an empty `WebResourceResponse` when `AdvertisingBlocklist.isAdvertisingResource(reqUrl)` is true, so ad scripts, trackers, and ad frames still load.
3. **Wrong `pageUrl` and missing frame-origin check in `shouldInterceptRequest` (`WebViewEngineImpl.kt:276-282`)**:
   - Line 280 passes `val pageUrl = request.url?.toString() ?: reqUrl` (the subresource URL itself!) instead of the main frame's URL, and never checks whether a request/candidate originated from a cross-origin `<iframe>` (allowing cross-origin iframe `<video>` elements to leak into `checkAndInterceptMedia`).
4. **No fake-download extension filter**:
   - Neither `AdvertisingBlocklist` nor `BrowserBlockingPolicy` / `LinkDetector` / `PageContextClassifier` explicitly rejects executable/installer extensions (`.apk`, `.exe`, `.msi`, `.dmg`, `.deb`, `.bat`, `.sh`).

### B. Popups & Auto-Redirects
1. **Popups (`WebViewEngineImpl.kt:157-177, 297-316`)**:
   - `settings.setSupportMultipleWindows(true)` is not enabled and `WebChromeClient.onCreateWindow` is not overridden, so `window.open(...)` without a user gesture can navigate/open unexpectedly.
2. **Redirects (`WebViewEngineImpl.kt:187-196`)**:
   - `shouldOverrideUrlLoading` only intercepts `mediastart://` and returns `false` for everything else. It does not block non-gesture (`!request.hasGesture()`) redirects to different registrable domains, ad domains, or `.apk`/`.exe` URLs.

### C. Titles & Thumbnails
1. **Recycled row thumbnail cross-contamination (`DetectedMediaAdapter.kt:156-165`)**:
   - `ResultItemViewHolder.bind` calls `Picasso.get().load(item.thumb)...into(binding.ivThumb)` without `Picasso.get().cancelRequest(binding.ivThumb)`, without tagging `binding.ivThumb` with `item.url`, and without `onViewRecycled` cancellation. Fast scrolling can cause an in-flight Picasso request from a recycled row to paint onto the wrong row.
2. **Unicode normalization**:
   - Titles from DOM/extractor are not NFC-normalized before comparison/display (`Normalizer.normalize(title, Normalizer.Form.NFC)`).

