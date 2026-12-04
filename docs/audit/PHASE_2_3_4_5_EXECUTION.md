# Phase 2, 3, 4, 5 Execution Log

**Branch**: `goal/clean-and-verified`

| ID | Commit SHA | File(s) | Test Name | Status | Deviation / Notes |
|---|---|---|---|---|---|
| **PH-01** | `b1d7c139` | `DetectedMedia.kt`, `PlayerConfigParser.kt`, `flashvars_variants.html` | `PornhubDetectionRegressionTest` (`PH-01 parses numeric...`) | PASS | Also added `author`, `resolution`, `codecs`, `bandwidth` nullable fields on `DetectedMedia`. |
| **PH-08** | `010f67cf` | `ManifestParser.kt` | `PornhubDetectionRegressionTest` (`PH-08 AES-128...`) | PASS | Added PlayReady UUID/KEYFORMAT check and ensured `AES-128` is never flagged as DRM. |
| **PH-07** | `cb448072` | `PlayerConfigParser.kt` | `PornhubDetectionRegressionTest` (`PH-07 extracts duration...`) | PASS | Handles `mm:ss`, `h:mm:ss`, and integer seconds in both Kotlin & JS `SCRIPT`. |
| **PH-05** | `177ab6b7` | `PageMediaResolver.kt`, `WebViewEngineImpl.kt` | `PornhubDetectionRegressionTest` (`PH-05 dedupes candidate...`) | PASS | Dedupes by `normalizeUrl(streamUrl) + "|" + quality`. |
| **PH-02** | `399dd852` | `ManifestParser.kt`, `PageMediaResolver.kt`, `master_720_1080.m3u8` | `PornhubDetectionRegressionTest` (`PH-02 expands master m3u8...`) | PASS | Caches `(url, etag)` in `ManifestParser` and populates `Format` variants in `PageMediaResolver`. |
| **PH-03** | `753d906c` | `PageMediaResolverTest.kt` | `PageMediaResolverTest` (`PH-03 sanitizeCandidateHeaders...`) | PASS | Verified `Referer` preserved across CDN host while `Cookie` is stripped per `DECISIONS.md` #13. |
| **PH-04** | N/A | `PageMediaResolver.kt:393-403` | `PageMediaResolverTest` | REFUTED | Exact-host cookie scoping is intentional (`DECISIONS.md` Item 13, BLOCKED). |
| **PH-09** | N/A | `PageContextClassifier.kt:143-220` | `PornhubDetectionTest` | REFUTED | Returning `LISTING` for channel/search/playlist/model/pornstar is intentional and asserted by 20+ existing tests. |
| **PH-06** | `e28a3185` | `MediaDetector.kt`, `PageMediaResolver.kt`, `WebViewEngineImpl.kt` | `PornhubDetectionRegressionTest` (`PH-06 prefers video-level thumbnail...`) | PASS | Prefers video-level poster over `og:image` and preserves fallback thumbnail/title. |
| **PH-DL-01** | `102bf97a` | `YTDLPUtil.kt` | `ArgumentBuilderTest` (`PH-DL-01 m3u8 input...`) | PASS | Adds `--hls-prefer-native` for `.m3u8` inputs. |
| **PH-DL-02** | `f11ae237` | `DownloadItem.kt`, `DBManager.kt`, `30.json`, `YTDLPUtil.kt`, `DetectedMediaBottomSheetDialog.kt` | `ArgumentBuilderTest` (`PH-DL-02 referer is propagated...`) | PASS | Added Room v29→30 auto-migration for `DownloadItem.referer`. |
| **PH-DL-03** | `f1a8bf53` | `FormatUtil.kt`, `YTDLPUtil.kt` | `ArgumentBuilderTest` (`PH-DL-03 remuxed HLS...`) | PASS | Added `FormatUtil.mimeToExt` and `--remux-video mp4` for HLS. |
| **PH-DL-04** | `e0294249` | `YTDLPUtil.kt` | `ArgumentBuilderTest` (`PH-DL-04 caps concurrent fragments...`) | PASS | Lookup table `DOMAIN_CONCURRENCY_CAPS` caps `phncdn.com` at 4. |
| **PH-DL-05** | `75962128` | `FileUtil.kt`, `DownloadWorker.kt` | `ArgumentBuilderTest` (`PH-DL-05 cleanupOrphanFragments...`) | PASS | Cleans `.part`/`.part-Frag*`/`.ytdl`/`.frag` on cancel and >24h stale sweep. |
| **UI-G-01** | `ad517d4f` | `FloatingDownloadBubble.kt`, `item_browser_detected_media.xml`, `dialog_browser_detected_media.xml` | `FloatingDownloadBubbleTest` | PASS | Added `ACCESSIBILITY_LIVE_REGION_POLITE`, `minimumWidth/Height`, and 48dp touch targets. |
| **UI-G-07** | `a89ecba4` | `strings.xml`, `DetectedLinksBottomSheetDialog.kt` | `:app:compileGithubDebugKotlin` | PASS | `MissingTranslation` warning already enabled in `app/build.gradle:178`. |
| **UI-G-02** | `0a5acc44` | `dialog_browser_detected_media.xml`, `DetectedMediaBottomSheetDialog.kt`, `dialog_browser_detected_links.xml`, `dialog_browser_tab_switcher.xml`, `TabSwitcherBottomSheetDialog.kt` | `:app:compileGithubDebugKotlin` | PASS | Added empty states with illustration + Rescan / New Tab CTAs. |
| **UI-G-03** | `9e625d7d` | `FloatingDownloadBubble.kt`, `BrowserFragment.kt` | `FloatingDownloadBubbleTest` (`UI-G-03 bubble supports RESOLVING...`) | PASS | Added `BubbleState.RESOLVING` with 8s timeout. |
| **UI-G-04** | `acb57000` | `DetectedMediaAdapter.kt`, `DetectedMediaBottomSheetDialog.kt` | `PornhubDetectionRegressionTest` (`UI-G-04 classifies...`) | PASS | Distinct error chips + tap-to-retry for network failures. |
| **UI-G-05** | `65a3950a` | `dimens.xml`, `FloatingDownloadBubble.kt`, `fragment_browser.xml` | `:app:compileGithubDebugKotlin` | PASS | Replaced hardcoded hex colors with Material theme attributes and added `dimens.xml` tokens. |
| **UI-G-06** | `ccb75743` | `FloatingDownloadBubble.kt` | `FloatingDownloadBubbleTest` (`UI-G-06 clampSnapY...`) | PASS | Clamps bubble drag/snap against `systemBars` + `systemGestures` insets. |
| **UI-G-08** | `12dfc1fd` | `fragment_browser.xml`, `BrowserAddressBarStateTest.kt` | `BrowserAddressBarStateTest` (`UI-G-08 RTL query...`) | PASS | Verified LTR URL field + RTL query state preservation. |
| **UI-PH-07** | `cfc4d96b` | `FileUtil.kt`, `NotificationUtil.kt`, `strings.xml` | `PornhubDetectionRegressionTest` (`UI-PH-07 ensureNoMediaInDirectory...`) | PASS | Added `.nomedia` helper and `VISIBILITY_PRIVATE` lock-screen notifications. |
| **UI-PH-08** | `6800a70e` | `DetectedMediaAdapter.kt` | `PornhubDetectionRegressionTest` (`UI-PH-08 maps 403...`) | PASS | Human-readable 403/SSRF/DRM error strings. |
| **UI-PH-01** | `dccb88e9` | `DetectedMediaAdapter.kt`, `item_browser_detected_media.xml` | `PornhubDetectionRegressionTest` (`UI-PH-01 groupCandidatesByVideo...`) | PASS | Grouped variants under one row with `ChipGroup` quality selector, author, source badge, and size. |
| **UI-PH-02** | `b38c5686` | `DetectedMediaBottomSheetDialog.kt`, `dialog_browser_detected_media.xml` | `PornhubDetectionRegressionTest` (`UI-PH-02 shouldShowSinglePreview...`) | PASS | 16:9 preview thumbnail for single candidate. |
| **UI-PH-03** | `c0d2c477` | `DetectedMediaBottomSheetDialog.kt`, `dialog_browser_detected_media.xml` | `PornhubDetectionRegressionTest` (`UI-PH-03 isVerificationWallError...`) | PASS | Non-blocking age-verification/login banner with Open + Rescan. |
| **UI-PH-04** | `4261015b` | `DownloadBottomSheetDialog.kt`, `download_bottom_sheet.xml` | `PornhubDetectionRegressionTest` (`UI-PH-04 extractRefererHost...`) | PASS | Added `Referer: <host>` info chip. |
| **UI-PH-05** | `77589668` | `BrowserEngine.kt`, `WebViewEngineImpl.kt`, `BrowserFragment.kt`, `fragment_browser.xml` | `PornhubDetectionRegressionTest` (`UI-PH-05 AdvertisingBlocklist...`) | PASS | Added `Ad blocked: N` chip + blocked hosts dialog. |
| **UI-PH-06** | `357bfed4` | `DetectedLinksAdapter.kt`, `DetectedLinksBottomSheetDialog.kt`, `BrowserFragment.kt`, `dialog_browser_detected_links.xml` | `PornhubDetectionRegressionTest` (`UI-PH-06 filterLinksByQuality...`) | PASS | Added Select all visible, Select by quality, and Download (N) routing. |
