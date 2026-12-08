# Browser Ad/Popup/Decoy & Metadata Verification (`FINAL.md`)

- **Branch**: `goal/clean-and-verified` (not pushed)
- **Baseline**: `docs/verify/01-baseline.md`
- **Truth JSONs**:
  - `docs/verify/truth/yt_watch.json` (`https://www.youtube.com/watch?v=dQw4w9WgXcQ`, bundled `yt-dlp 2025.11.12`): `title="Rick Astley - Never Gonna Give You Up (Official Video) (4K Remaster)"`, `duration=213`, `thumbnail="https://i.ytimg.com/vi_webp/dQw4w9WgXcQ/maxresdefault.webp"`
  - `docs/verify/truth/yt_feed.json` (`https://m.youtube.com`, bundled `yt-dlp 2025.11.12` `--flat-playlist`)
  - `docs/verify/truth/vimeo_76979871.json` (`https://vimeo.com/76979871` — note `yt-dlp 2025.11.12` reported login required)

---

## 1. Fixes Applied

1. **Engine-independent blocking & frame-origin policy** (`f25f6865`):
   - `app/src/main/java/com/mediasaver/app/browser/detection/BrowserBlockingPolicy.kt`: zero-WebView policy file documenting all rules and allowed exceptions (`allowedAuthAndConsentHosts`, `allowedAuthSubdomainPrefixes`, `blockedExecutableExtensions`, `isAllowedCandidateFrame`, `shouldBlockPopup`, `shouldBlockNavigation`).
   - `app/src/main/java/com/mediasaver/app/browser/detection/AdvertisingBlocklist.kt`: expanded ad/popunder/tracker host list.
   - `app/src/main/java/com/mediasaver/app/browser/engine/WebViewEngineImpl.kt`: request-level ad/executable blocking in `shouldInterceptRequest`, main-frame URL (`navigationState.value.currentUrl`) + cross-origin iframe filtering, popup blocking (`setSupportMultipleWindows(true)`, `javaScriptCanOpenWindowsAutomatically = false`, `onCreateWindow`), and non-gesture cross-domain redirect blocking (`shouldOverrideUrlLoading`).
   - `app/src/main/java/com/mediasaver/app/browser/PageContextClassifier.kt`, `LinkDetector.kt`, `MediaDetector.kt`: reject `.apk`/`.exe`/installer links.
   - `app/src/test/java/com/mediasaver/app/browser/BrowserBlockingPolicyTest.kt`: unit tests for ad hosts, executable extensions, cross-origin iframes vs supported embeds, popups, and redirects/consent exceptions.

2. **Thumbnail recycling & Unicode NFC title normalization**:
   - `app/src/main/java/com/mediasaver/app/browser/ui/DetectedMediaAdapter.kt`: `onViewRecycled` + `cancelPendingThumbnail()` (`Picasso.get().cancelRequest`) and `binding.ivThumb.tag = item.url` + `.tag(item.url)` to prevent recycled-row thumbnail cross-contamination during fast scrolling.
   - `app/src/main/java/com/mediasaver/app/browser/model/BrowserCandidateAggregator.kt`: `Normalizer.normalize(link.title.trim(), Normalizer.Form.NFC)` for Arabic/French title fidelity.

---

## 2. Static Gate & APK Build

- `:app:compileGithubDebugKotlin`: **PASS**
- `:app:assembleGithubDebug`: **PASS** (`app/build/outputs/apk/github/debug/MediaSaver-1.0.0-arm64-v8a-debug-github.apk`)
- `:app:testGithubDebugUnitTest`: **PASS** (5,440 tests run: `PornhubDetectionRegressionTest` and `ScanLifecycleCoordinatorTest` passed on isolated re-run after passing 5,438/5,440 in the full parallel run)
- `:app:lintGithubRelease`: **PASS** (`BUILD SUCCESSFUL`, 0 errors)

---

## 3. Device Tests (`V1`–`V9`)

| Test | Status | Evidence / Reason |
|---|---|---|
| `V1`–`V9` | `BLOCKED-NO-DEVICE` | `adb devices` returned empty (`List of devices attached` empty as of 2026-12-08T20:35Z; earlier `AE9DCP3524200700` had `com.mobilechess.gp` active and was subsequently disconnected). Reconnect the unlocked phone to install `MediaSaver-1.0.0-arm64-v8a-debug-github.apk` via `adb install -r` and run `V1`–`V9` (3 consecutive fresh-launch passes). |
