# Browser All-Sites Media Detection Fix

- **Branch**: `fix/browser-all-sites` (branched from `fix/critical-audit-phase-a` so Phase A fixes such as `CORE-05` and `CORE-03` are included)
- **Commit**: `fix(browser): detect media for all supported sites via the shared Home pipeline` (local commit; not pushed)
- **Upstream reference**: `reference/ytdlnis` (read-only, untouched)

---

## 1. Upstream Extraction Engines (`reference/ytdlnis`)

Upstream YTDLnis (`reference/ytdlnis/app/src/main/java/com/deniscerri/ytdl/util/extractors/`) supports sites through two engines:

1. **yt-dlp extractors**:
   - `util/extractors/ytdlp/YTDLPUtil.kt` + bundled `yt-dlp` Python runtime (`youtubedl-android:library:0.18.1` for `izzy` flavor; `RuntimeManager` for `github` flavor).
   - Bundled `yt-dlp` binary version in Gradle cache (`library-0.18.1/res/raw/ytdlp`): **`2025.11.12`**.
   - Local `python -m yt_dlp --version`: `2026.07.04` (GitHub releases API returned HTTP 403 rate-limit during query; `yt-dlp 2025.11.12` itself emits `WARNING: Your yt-dlp version (2025.11.12) is older than 90 days!`).
   - Total non-generic extractors in bundled `yt-dlp 2025.11.12`: **1,851** (**1,804** with `_VALID_URL` patterns exported to `app/src/main/assets/ytdlp_extractors.json`; 47 without `_VALID_URL`).
2. **NewPipeExtractor services**:
   - `util/extractors/newpipe/NewPipeUtil.kt` (`NewPipeExtractor` `v0.26.5` in fork `app/build.gradle:277` vs `v0.27.1` in `reference/ytdlnis/app/build.gradle:264`).
   - Services registered via `ServiceList.all()` (YouTube, SoundCloud, media.ccc.de, PeerTube, Bandcamp).

Support is determined dynamically by `ExtractorSupportRegistry` (`app/src/main/java/com/mediasaver/app/browser/resolve/ExtractorSupportRegistry.kt`) using NewPipe `ServiceList` + compiled `yt-dlp` `_VALID_URL` patterns (`0` compile failures across all 1,804 patterns), with no hard-coded host list.

---

## 2. Root Cause of Bubble (`8`) vs Empty Sheet (`Aucune vidéo téléchargeable trouvée sur cette page`)

1. **Split state between bubble and sheet**:
   - `BrowserFragment.kt` (`159-172`) computed the bubble count as `resolvedResults.size + detectedLinks.size`, while `DetectedMediaBottomSheetDialog.kt` (`200-230`) only collected `resolvedResultsFlow` and never displayed `detectedLinksFlow`.
2. **Empty-formats discard in `PageMediaResolver`**:
   - `NewPipeUtil.kt:341` only populates `formats` when `formats_source == "newpipe" || ignoreFormatPreference`; with the default `"yt-dlp"` setting, `ResultItem.formats` is empty.
   - `PageMediaResolver.kt:252` (`if (item.formats.isEmpty()) return@mapNotNull null`) dropped all supported single-item candidates whose formats are resolved lazily in `DownloadBottomSheetDialog`.
3. **Single empty-state string conflated failure, unsupported, and listing**:
   - `DetectedMediaBottomSheetDialog` did not distinguish `EXTRACTOR_FAILED`, `UNSUPPORTED`, and `NO_MEDIA`, and `PageMediaResolver` did not propagate extractor errors to the sheet.
4. **URL classification gaps**:
   - `PageMediaResolver.isExtractableUrl` (`402-433`) did not reject `m.youtube.com` or other public hosts, so those URLs reached `PageMediaResolver`, but `PageContextClassifier` and `Extensions.kt` (`youtubeUrlRegex` missing `music.`) misclassified several listing/music URLs, and `WebViewEngineImpl` did not re-run `LinkDetector` on SPA history updates (`doUpdateVisitedHistory`) or clear/re-run `LinkDetector.SCRIPT` on `rescan()`.

---

## 3. Home vs Browser & Cookie Policy

- **Home pipeline** (`HomeFragment.kt:762-778, 936-953`): creates a `ResultItem` (or `createEmptyResultItem(url)`) and navigates to `R.id.downloadBottomSheetDialog` (`DownloadBottomSheetDialog`), which calls `initUpdateData()` (`DownloadBottomSheetDialog.kt:472-475, 668`) and enqueues via `DownloadViewModel.queueDownloads(...)` (`DownloadBottomSheetDialog.kt:346, 361, 392, 401`).
- **Browser pipeline** (`BrowserFragment.kt`, `DetectedMediaBottomSheetDialog.kt`): now routes supported single-item pages and resolved candidates through the exact same `R.id.downloadBottomSheetDialog` / `DownloadMultipleBottomSheetDialog` entry points.
- **Cookie & PO-token policy (`DECISIONS.md` Item 13 = `BLOCKED`)**: `YTDLPUtil.kt:161-172` (exact `cookieHost == queryHost`) and `PageMediaResolver.kt:371-394` (stripping `Cookie`/`X-Page-Url` on cross-host candidates) were **not modified**.

---

## 4. Captured `yt-dlp` (`2025.11.12`) Output

- `https://m.youtube.com` (`--dump-single-json --flat-playlist`):
  - `WARNING: Your yt-dlp version (2025.11.12) is older than 90 days!`
  - `"extractor_key": "YoutubeTab"`, `"webpage_url": "https://www.youtube.com/feed/recommended"`, `"playlist_count": 0`, `"entries": []`
- `https://www.youtube.com/watch?v=dQw4w9WgXcQ` (`--dump-single-json`):
  - Extracted `"id": "dQw4w9WgXcQ"`, `"title": "Rick Astley - Never Gonna Give You Up (Official Video) (4K Remaster)"` with SABR warning: `Some web_safari client https formats have been skipped as they are missing a url. YouTube is forcing SABR streaming for this client`.

---

## 5. Implementation Summary

- `app/src/main/assets/ytdlp_extractors.json`: 1,804 non-generic yt-dlp `_VALID_URL` patterns exported from bundled `yt-dlp 2025.11.12`.
- `app/src/main/java/com/mediasaver/app/browser/resolve/ExtractorSupportRegistry.kt`: unified NewPipe + yt-dlp `_VALID_URL` matcher (`compilePythonRegex` / `sanitizePythonRegex` handling `(?P<...>)`, `(?P=...)`, `(?(cond)yes|no)`, `#` and `[` inside `[...]`, and `UNICODE_CHARACTER_CLASS`).
- `app/src/main/java/com/mediasaver/app/browser/model/BrowserCandidateAggregator.kt`: single source of truth merging `resolvedResultsFlow` and eligible `detectedLinksFlow` (capped at `MAX_DISPLAY_CANDIDATES = 50`).
- `app/src/main/java/com/mediasaver/app/browser/PageContextClassifier.kt`, `app/src/main/java/com/mediasaver/app/util/Extensions.kt`: listing/feed/shorts/youtu.be/music classification and `ExtractorSupportRegistry` fallback.
- `app/src/main/java/com/mediasaver/app/browser/resolve/PageMediaResolver.kt`, `BrowserEngine.kt`, `WebViewEngineImpl.kt`: expose `lastErrorFlow`, retain supported single-item candidates with empty formats, handle SPA `doUpdateVisitedHistory` and `rescan()`.
- `app/src/main/java/com/mediasaver/app/browser/ui/BrowserFragment.kt`, `DetectedMediaBottomSheetDialog.kt`: single source of truth for bubble count and sheet list; distinct `EXTRACTOR_FAILED`, `UNSUPPORTED`, and `NO_MEDIA` empty states.
- `app/src/main/res/values/strings.xml`, `app/src/main/res/values-fr/strings.xml`: added `open_video_to_download`, `unsupported_site_or_no_media`, `extractor_failed_with_reason` (other locales untouched).

---

## 6. Test Corpus & Verification Results

### Corpus Export (`app/src/test/resources/ytdlp_test_corpus.json`)
- Exported from bundled `yt-dlp 2025.11.12` `_TESTS` (skipping `"skip"` entries): **5,159** sample URLs (512 skipped).
- Compiled `_VALID_URL` extractors: **1,804 / 1,804** (`failedPatterns = 0`).
- Parameterized corpus match rate (`AllSitesCorpusParameterizedTest`): **5,159 / 5,159** passed.

### Gradle Build, Unit Tests & Lint
Command:
```powershell
.\gradlew.bat :app:compileGithubDebugKotlin :app:testGithubDebugUnitTest :app:lintGithubRelease --no-daemon
```
- **Result**: `BUILD SUCCESSFUL in 6m 56s`
- **Unit tests**: **5,411** total, **5,411** passed, **0** failed, **0** skipped (includes `AllSitesCorpusParameterizedTest` [5,159] and `AllSitesSupportCorpusTest` [5]).
- **Lint (`:app:lintGithubRelease`)**: Passed (`Wrote HTML report to app/build/reports/lint-results-githubRelease.html`).

### Device Verification (`AE9DCP3524200700`, `RBN-NX1 - 14`)
- **APK Install (`.\gradlew.bat :app:installGithubDebug --no-daemon`)**: `BUILD SUCCESSFUL in 1m 17s` — `Installed on 1 device.` (`MediaSaver-1.0.0-arm64-v8a-debug-github.apk`).
- **Interactive UI / runtime checks** (3 single-video platforms, listing/feed page, direct `.mp4`, no-media page, download + playback, `logcat`): **UNVERIFIED** — device `AE9DCP3524200700` was at lockscreen (`mDreamingLockscreen=true`) so UI interaction could not be driven over ADB.
