# Pornhub-Like Site Detection Pipeline Trace

**Date**: 2026-12-04  
**Scope**: Phase 1.1 & 1.2 (Read-only inspection, no code changes)

---

## 1. End-to-End Detection Chain

```
BrowserFragment
  └─▶ WebViewEngineImpl (4 JS bridges: AndroidMediaDetector, AndroidPlayerConfigDetector, AndroidLinkDetector, AndroidBridge)
        ├─▶ MediaDetector.SCRIPT (DOM <video>/<audio>/<source>, Shadow DOM, OpenGraph, JSON-LD, VIDEO_CARD anchors, MutationObserver)
        │     └─▶ MediaDetector.onMediaBatch(json) ──▶ WebViewEngineImpl.addDetectedMedia(item)
        ├─▶ PlayerConfigParser.SCRIPT (scans window.* for objects with mediaDefinitions/sources/streams/formats)
        │     └─▶ MediaDetector.onPlayerConfigBatch(json) ──▶ PlayerConfigParser.parsePlayerConfigBatch ──▶ addDetectedMedia(item)
        ├─▶ LinkDetector.SCRIPT (scans a[href] up to 100 links)
        │     └─▶ LinkDetector.onLinkBatch(json) ──▶ _detectedLinksFlow
        ├─▶ shouldInterceptRequest (network interception for .m3u8, .mpd, .mp4, .webm, .mkv, .mp3, .m4a, .ogg, .opus)
        │     └─▶ checkAndInterceptMedia() ──▶ addDetectedMedia(item)
        └─▶ onPageFinished / doUpdateVisitedHistory
              └─▶ PageMediaResolver.resolvePage(url, headers) (unless PageType.LISTING)

WebViewEngineImpl.addDetectedMedia(media)
  ├─▶ AdvertisingBlocklist.isAdvertisingResource(media.streamUrl) [drop if ad]
  ├─▶ ScanLifecycleCoordinator.onCandidateDiscovered(...)
  ├─▶ _detectedMediaFlow (dedupes by media.id = sha256(pageUrl + "|" + normalizeUrl(streamUrl)), capped at 200)
  ├─▶ if source == VIDEO_CARD: routes to _detectedLinksFlow (unless ExtractorSupportRegistry.isSupportedSingleItem(currentPage))
  └─▶ else: PageMediaResolver.resolveCandidate(streamUrl, pageUrl, isProtected, resolvedHeaders)
        ├─▶ PageMediaResolver.isExtractableUrl(streamUrl) [SSRF filter]
        ├─▶ AdvertisingBlocklist.isAdvertisingResource(streamUrl)
        ├─▶ Dedupe by exact streamUrl in resolvedCandidateUrls; cap at MAX_CANDIDATES_PER_PAGE = 20
        ├─▶ If isProtected: emit CandidateMediaResult.Failure("Protected (DRM)")
        ├─▶ sanitizeCandidateHeaders(streamUrl, pageUrl, headers) [sets Referer=pageUrl; strips Cookie/X-Page-Url if streamHost != pageHost]
        └─▶ ResultRepository.getResultsFromSource(streamUrl, ...) ──▶ YTDLPUtil ──▶ _resolvedResultsFlow

BrowserCandidateAggregator.buildDisplayCandidates(resolvedResults, detectedLinks)
  ├─▶ Merges resolvedResults + eligible detectedLinks (max MAX_DISPLAY_CANDIDATES = 50)
  └─▶ Observed by DetectedMediaBottomSheetDialog ──▶ DetectedMediaAdapter
```

---

## 2. `DetectedMedia` Fields (`browser/model/DetectedMedia.kt`)

| Field | Type | Default / Source |
|---|---|---|
| `id` | `String` | `sha256("$pageUrl|${normalizeUrl(streamUrl)}").take(16)` |
| `pageUrl` | `String` | `window.location.href` or intercepted page URL |
| `streamUrl` | `String` | Candidate stream/media URL |
| `title` | `String` | From `video_title`/`title`, DOM `document.title`, JSON-LD `name`, or card title |
| `thumbnailUrl` | `String?` | `null`; from `image_url`, `<video poster>`, `og:image`, or JSON-LD `thumbnailUrl` |
| `mimeType` | `String?` | `null`; from `<video type>` / `<source type>` / JSON-LD `encodingFormat` |
| `format` | `String?` | `null`; `"${quality}p"` in `PlayerConfigParser`, `"HLS Stream"` / `"DASH Stream"` in `WebViewEngineImpl` |
| `durationSeconds` | `Long?` | `null`; from `video_duration`/`duration`/`durationSeconds` or `video.duration` |
| `byteSize` | `Long?` | `null` |
| `mediaKind` | `MediaKind` | `ALL`, `VIDEO`, `AUDIO`, `STREAM_MANIFEST`, `UNKNOWN` |
| `source` | `DetectionSource` | Default `DOM_VIDEO` |
| `isProtected` | `Boolean` | `false`; set from `el.mediaKeys` or encrypted MIME (`encv`/`enca`/`drm`) |
| `headers` | `Map<String, String>` | `emptyMap()` |
| `detectedAt` | `Long` | `System.currentTimeMillis()` |

**Missing fields needed for Pornhub-like video cards**: `author` (channel/uploader) and `codecs`/`resolution`/`bandwidth` for manifest variants.

---

## 3. `DetectionSource` Values (`browser/model/DetectionSource.kt`)

`DOM_VIDEO`, `DOM_AUDIO`, `SOURCE_ELEMENT`, `OPEN_GRAPH`, `JSON_LD`, `HLS_MANIFEST`, `DASH_MANIFEST`, `NETWORK_INTERCEPT`, `PAGE_RESOLVED`, `YT_DLP`, `PLAYER_CONFIG`, `VIDEO_CARD`.

---

## 4. How `master.m3u8` Is Handled Today

- `ManifestParser.parseHlsManifest(content, baseUrl)` and `ManifestParser.parseDashManifest(content, baseUrl)` exist in `browser/detection/ManifestParser.kt` and are unit-tested in `ManifestParserTest.kt`.
- **However, neither `parseHlsManifest` nor `parseDashManifest` is called anywhere in `app/src/main/java/`!**
- Today, a `master.m3u8` detected via `PlayerConfigParser`, `MediaDetector`, or `NETWORK_INTERCEPT` is passed directly as a single `streamUrl` to `PageMediaResolver.resolveCandidate(...)` → `ResultRepository` → `YTDLPUtil` (`-j`). It is **not** parsed into quality variants (`DetectedMedia` items with resolution/bandwidth/codecs) before resolution, and if `YTDLPUtil` resolves a raw `.m3u8` URL or fails, the user does not see the manifest's quality variants or DRM status from `ManifestParser`.

---

## 5. Cookie Scoping & `Referer` Header

### Cookies
1. `WebViewEngineImpl.extractWebViewCookies(url)` reads `CookieManager.getInstance().getCookie(url)` (skipped when `isIncognito == true`) and returns `{"Cookie": cookies, "X-Page-Url": url, "User-Agent": userAgent}`.
2. `PageMediaResolver.sanitizeCandidateHeaders(streamUrl, pageUrl, headers)` enforces **exact-host matching** (`streamHost == pageHost`, per `DECISIONS.md` Item 13):
   - If `streamHost != pageHost` (e.g., page `www.pornhub.com` vs CDN `ev.phncdn.com`), `Cookie` and `X-Page-Url` are **stripped**.
3. `YTDLPUtil.kt` (lines 161–189, 1918–1938) also checks `cookieHost == queryHost`:
   - When matching, it writes a temporary Netscape `cookies.txt` file in `context.cacheDir` and passes `--cookies <tempFile>` (never `--add-header Cookie:...`).
   - The temp file is deleted in a `finally` block.

### `Referer` Header
- During **extraction** (`PageMediaResolver.sanitizeCandidateHeaders`), `sanitized["Referer"] = pageUrl` is always set, and `YTDLPUtil` passes `--add-header Referer:<pageUrl>`.
- During **actual download** (`DownloadItem` → `DownloadWorker` → `YTDLPUtil`), `DownloadItem` has **no `referer` or `headers` field**! Thus `Referer` is NOT propagated from detection/page context to the download `YTDLRequest`.

---

## 6. `flashvars_*` Handling & Edge Cases (`PlayerConfigParser.kt`)

- `PlayerConfigParser.SCRIPT` does not use a regex on HTML; it iterates `Object.keys(window)` (`checked < 200`) and inspects objects containing `mediaDefinitions`, `media_definitions`, `sources`, `streams`, `formats`, or any array whose first element `looksLikeMediaDef`.
- **Gaps observed**:
  1. **200-object cap without prioritizing `flashvars*`/`player*`**: On script-heavy pages, `checked < 200` can exhaust before reaching `flashvars_*`.
  2. **Non-numeric quality strings**: `optInt(def, "quality")` in Kotlin (`el.asString.toIntOrNull()`) and `parseInt(def['quality'], 10)` in JS fail on `"720P"`, `"quality_720p"`, or `["720", "480"]`.
  3. **Duration in `mm:ss` / `hh:mm:ss`**: `PlayerConfigParser.extractDuration` only calls `toLongOrNull()`, returning `null` for `"12:34"`. JS `SCRIPT` uses `parseInt("12:34", 10)` which returns `12` (wrong!).
  4. **Missing `author` extraction**: Neither `PlayerConfigParser` nor `DetectedMedia` extracts `author` / `uploader`.
  5. **HTML/script fallback**: `PlayerConfigParser` has no Kotlin-side `flashvars_*` HTML/script extractor for unit-testing or fallback when JS object enumeration misses it.

---

## 7. `PornhubDetectionTest.kt` Audit (Phase 1.2)

Ran: `.\gradlew.bat :app:testGithubDebugUnitTest --tests "com.mediasaver.app.browser.PornhubDetectionTest" --no-daemon --rerun-tasks`  
Result: **82 tests, 0 failures, 0 errors, 0 skipped** (all baseline unit tests: **5411 total, 0 failures, 0 skipped**).

| Section | Test Count | What It Asserts | Fixtures Used | Pass / Fail |
|---|---|---|---|---|
| Section 2: URL recognition & PageContextClassifier | 20 | `isExtractableUrl` accepts Pornhub video/embed/search/playlist/gif URLs; `PageContextClassifier.classify` returns `LISTING` for channel/user/model/pornstar/search/playlist/viewChunked/categories and `VIDEO` for `view_video.php`, `/video/show`, `/embed/`, YouTube watch | Inline URL strings | PASS (20/20) |
| Section 3: PlayerConfigParser | 14 | Extracts `mediaDefinitions` & `sources`, sets `PLAYER_CONFIG`, extracts `image_url`, `video_duration` (int), `closedCaptionsFile`, rejects `blob:`, private IPs, loopback, handles empty/malformed JSON | Inline JSON strings | PASS (14/14) |
| Section 4: Metadata priority & title | 3 | `image_url` -> `thumbnailUrl`, `video_duration` -> `durationSeconds`, raw URL not used as title | Inline JSON & `DetectedMedia` | PASS (3/3) |
| Section 5: Media CDN classification | 3 | `phncdn.com` URLs pass `isExtractableUrl` and are not flagged by `AdvertisingBlocklist` | Inline URLs | PASS (3/3) |
| Section 6: Advertising & tracker blocking | 14 | Blocks `/_xa/ads_batch`, `trafficjunky`, `adtng`, `doubleclick`, `googlesyndication`, `googleadservices`, `/pixel/` even with `.mp4` | Inline URLs | PASS (14/14) |
| Section 7: Search, playlist, pagination | 3 | Search, playlist, `viewChunked` are `LISTING` (not `VIDEO`) | Inline URLs | PASS (3/3) |
| Section 8: Age verification & protected content | 3 | `isProtected` flag, zero duration, `blob:` rejection | Inline `DetectedMedia` / URLs | PASS (3/3) |
| Fixtures A–H | 17 | End-to-end fixture checks for video, search, playlist, channel/profile, GIF, embed, ad-heavy, invalid/DRM | Inline JSON & URLs (no real HTML file fixtures yet) | PASS (17/17) |
| Section 10: Scan lifecycle & cap | 2 | `cancel()` clears state; `MAX_CANDIDATES_PER_PAGE = 20` enforced | Mocked `PageMediaResolver` | PASS (2/2) |
| Section 12: Generic acceptance criteria | 3 | All `phncdn.com` subdomains pass SSRF; ad hosts blocked; title != streamUrl | Inline URLs & `DetectedMedia` | PASS (3/3) |

**Fixture staleness note**: `PornhubDetectionTest.kt` uses **inline JSON** (simulating `PlayerConfigParser.SCRIPT` output) and URL strings only — there are **no HTML/JS `flashvars_*` fixtures** or `master.m3u8` integration fixtures, and it does not test `mm:ss` duration, `"720P"`/`"quality_720p"` quality strings, `author` extraction, or `master.m3u8` variant expansion.

---

## 8. Manual Reproduction (Phase 1.3 & 1.4)

- **Status**: **UNVERIFIED** — `adb` / Android device / emulator is not available in this environment (`adb` command not found). All Phase 2–5 fixes will be verified via JVM unit tests, Kotlin compilation, Android lint, and APK assembly.
