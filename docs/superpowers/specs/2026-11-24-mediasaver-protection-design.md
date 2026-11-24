# MediaSaver Browser Protection and Genuine Media Detection

**Status:** Approved by owner
**Date:** 2026-11-24

## Intent

Upgrade the existing MediaSaver browser so users see a cleaner browsing experience and only high-confidence, playable video download candidates. Keep the feature inside MediaSaver and preserve the existing download manager, yt-dlp/NewPipe extraction path, browser tabs, and app behavior outside the browser.

## Goals

- Replace the WebView implementation with GeckoView behind the existing `BrowserEngine` boundary, preserving the current browser UI and download pipeline.
- Block known advertising, tracking, popup, and video-ad requests using EasyList-compatible rules and EasyPrivacy, with local caching and user-managed updates.
- Apply cosmetic filtering where safe, and expose enablement, list management, whitelist, strict/balanced mode, blocked-request visibility, and media review controls.
- Detect dynamic HTML5 and network media, supported extractor results, and HLS/DASH manifests; present only validated high-confidence genuine video candidates by default.
- Keep browsing classification on-device; do not bypass authentication, DRM, TLS validation, or site access controls.

## Non-goals

- A separate browser application, a replacement download manager, changes to Home behavior, or a migration of the main application database (which remains at version 29).
- Guaranteeing that every advertisement is removed or every site's layout remains unchanged. Site-specific false positives and WebView/GeckoView limitations must be visible and testable, not hidden behind a claim of perfect compatibility.
- Rewriting or stripping streaming manifests to remove suspected ad periods. Identify markers and suppress ad segments as independent download candidates without altering playback or timing.
- DRM circumvention or downloading protected streams.

## Constraints and current architecture

- `BrowserEngine` exposes a view, navigation methods, JavaScript evaluation, and media/result flows. `BrowserTabManager` currently constructs `WebViewEngineImpl` directly and owns WebView-specific private-profile handling; both areas must be adapted for GeckoView sessions and runtime lifecycle.
- `WebViewEngineImpl` currently owns request interception, DOM media detection, `ManifestParser`, and `PageMediaResolver`. `PageMediaResolver` delegates to `ResultRepository`; URL requests currently use `singleItem=false`, and Home may select NewPipe for YouTube. Add a metadata-only mode through this shared repository and existing `YTDLPUtil` builder to use yt-dlp `-J --no-playlist` for browser URL metadata, without changing Home's normal extractor preference or creating a second extractor implementation. Preserve candidate-cookie host scoping and do not create a parallel downloader.
- The current tree has sealed `CandidateMediaResult.Success`/`Failure` outcomes and guarded download conversion, but raw detected links can still be wrapped as `Success` without confidence assessment. Preserve that model and add classification before raw links or media can become successful candidates or reach the download sheet; uncertain/error candidates belong only in the optional review/debug surface.
- GeckoView and its Mozilla Maven repository are not currently configured. Adding its native artifacts materially affects build time and APK size across the `github`, `foss`, and `izzy` flavors and the four configured ABIs.
- The project already has OkHttp and WorkManager; use these for list updates rather than adding a second network stack. Keep filter matching and request callbacks off the Android UI thread. Request-blocking callbacks must use a preloaded in-memory rule index and must not wait for network or disk I/O.
- The preceding task marked metadata and request-level blocking as blocked, and item 13 already names cookie policy. This request now approves metadata under item 16 and request-level blocking under item 15; item 13 cookie-policy changes and item 14 direct-file probes remain blocked. Record the GeckoView artifact in `DECISIONS.md` before adding the dependency. No dependency may be added before that decision is recorded.

## Approaches considered

1. **Keep Android WebView:** Lowest integration and APK cost, and it reuses the current engine; however, WebView has no extension API and incomplete request visibility, so it cannot meet the requested network-level and cosmetic-filtering scope reliably. Not selected.
2. **GeckoView plus a bundled WebExtension:** Selected by the owner. It offers browser extension APIs and a clean engine boundary while requiring a substantial tab/session migration, larger binaries, and an exact API/packaging compatibility check.
3. **GeckoView plus a MediaSaver-owned partial filter matcher:** Avoids importing a mature extension but would require independently implementing and maintaining EasyList syntax, cosmetic rules, and list behavior; this is a poor fit for the requested broad compatibility. Not selected unless the compatibility gate below rules out the bundled extension and the owner approves a revised design.

## Proposed design

### Engine and session integration

- Add a GeckoView-backed `BrowserEngine` implementation. Use a shared `GeckoRuntime` where supported and a `GeckoSession` per MediaSaver tab; preserve attach/detach and close semantics when `BrowserFragment` is recreated.
- Adapt `BrowserTabManager` to create, select, and destroy Gecko sessions. Define and test normal/private session separation and private-data cleanup before removing the existing WebView profile guard. Private browsing must not persist history, detected-request logs, or candidate-review data.
- Keep `BrowserFragment`, navigation state, detected-media/result flows, `PageMediaResolver`, and `BrowserBatchEnqueuer` engine-agnostic. Keep the existing yt-dlp page resolver as the preferred rich metadata source for supported sites. Implement existing page-script needs (media/link detection and start-page messaging) through the built-in WebExtension/native-message channel; do not assume arbitrary embedder JavaScript evaluation is a supported GeckoView API.
- Preserve strict TLS error handling, safe URL validation, and candidate-cookie host scoping. Do not pass private-session cookies to yt-dlp.

### Ad filtering and list management

- Bundle a built-in GeckoView WebExtension based on a pinned official uBlock Origin stable source release, rather than treating a signed desktop `.xpi` as an unpacked GeckoView extension. Build/install it through GeckoView's built-in-extension route only after the exact stable GeckoView release passes the compatibility proof below.
- The extension owns request-level blocking and cosmetic filtering. Load EasyList and EasyPrivacy from their official sources; retain the last valid local list if an update fails. Use the existing OkHttp/WorkManager stack for conditional background updates, enforce bounded downloads, and never send visited URLs or browsing history to list providers.
- EasyList and EasyPrivacy are dual licensed under GPL version 3 or later and CC BY-SA 3.0 or later, unless a specific file states otherwise. Include upstream attribution and the applicable license texts in the shipped notices; verify the exact source files and licenses when packaging.
- Add a browser protection controls surface reachable from the existing browser overflow/settings entry point. It must include ad blocking (on by default), video-ad filtering, automatic list updates, list enable/update status, trusted-site whitelist, balanced/strict modes, blocked-request view, and media review/debug controls. Keep strict mode opt-in; use balanced mode by default to reduce breakage.
- Persist settings and filter state locally. A whitelist applies to the selected site only and must not disable genuine-media classification globally. Record blocked-request details locally with bounded retention; never persist those logs for private tabs.
- The extension may not silently weaken TLS checks, override DRM or site permissions, or remove essential login, navigation, video-player, or comment resources through broad cosmetic selectors. Cosmetic rules should follow supported list syntax and be disableable per site.

### Media detection and classification

- Normalize all candidate sources into one domain model: the existing yt-dlp/NewPipe resolver, `<video>` `currentSrc`/`src`, `<source>` nodes, dynamic DOM updates, WebExtension-observed media requests, and recognized HLS/DASH manifests. Preserve page URL, media URL, source, MIME/format, title, resolution, duration, thumbnail, and available extractor metadata. Preserve exact/approximate/unknown file-size semantics from the extractor (`~` for approximate, dash for unknown); do not add a direct-file probe in this scope.
- Add a deterministic classifier with confidence and reason codes. Combine DOM player context, relationship to the current page, extractor metadata, media/request type, MIME/signature evidence when available, first-/third-party relationship, known ad/tracker rules, VAST/VMAP/campaign markers, and manifest ad markers. Duration and file extension are never standalone decisions.
- Hard-reject known tracking pixels, audio-only resources, thumbnails, invalid/unplayable URLs, DRM-protected media, and confidently identified advertising resources. Do not reject short duration by itself. Show only high-confidence candidates in the normal download list; hide uncertain items unless review mode is enabled. Extraction failures are not download candidates.
- Keep candidate deduplication and resource caps. Prevent a media URL already classified as advertising from reaching `PageMediaResolver` or the download UI. The default candidate state must not expose direct stream downloads for uncertain resources.
- Parse HLS master/media playlists and DASH MPDs safely. Recognize HLS interstitial/SCTE-35/cue markers and DASH ad-marked periods/events when identifiable; do not rewrite manifests or expose transport segments as independent videos. Use a secure XML parser with external entities disabled.

### Compatibility and licensing gate

Before integrating the browser replacement, build a small disposable proof with the exact pinned GeckoView stable artifact and the official unpacked uBlock Origin build. Confirm on the target minSdk and supported ABIs that the extension installs as a built-in extension, `webRequest` blocking can cancel a known test request, cosmetic rules run, extension enable/disable works, and native messaging needed for MediaSaver controls is supported. Confirm list updates and extension permission handling without bypassing Gecko's blocklist/security checks. If any required API or packaging path is unsupported, stop and return with the evidence; do not silently substitute a weaker engine or claim full blocking.

### Testing and acceptance

- Unit tests: ad rules/list parsing behavior used by the shipped engine; URL/scheme validation; classifier positive, negative, and uncertain cases; same-host ads versus content; legitimate short videos; duplicate detection; audio-only/thumbnail rejection; HLS interstitial/SCTE-35 markers; DASH ad periods; DRM detection; secure XML parsing; and cookie host scoping.
- Engine/extension instrumentation: blocked known ad request, unlisted request pass-through, blocking disabled pass-through, whitelisted-site behavior, cosmetic selector safety, dynamic video insertion, extension startup/update failure, redirects, private-tab cleanup, and a real HLS/DASH playback path where test infrastructure permits.
- Regression tests: existing browser integration, session persistence, start-page, media resolver, and download pipeline tests; all configured flavor debug builds and unit tests.
- Device matrix: normal HTML5 video, a legitimate short video, multiple real videos, HLS, DASH, pre-roll/mid-roll, banner/popup, dynamic player, third-party embed, and same-host ad/content cases. Compare request block counts, verified candidate counts, playback, and layout with protection on/off. The previous shell could not find `adb` on PATH; verify the SDK-local executable and attached-device state before device testing.
- Done means the exact GeckoView/extension gate passes; normal app functionality and download routing pass regression tests; rule and classifier tests pass; no uncertain candidate appears as a verified download by default; all three flavors build; and device results or an explicit not-run reason are reported. Do not claim universal ad removal or zero site breakage.

## Open implementation calls

- Pin the exact GeckoView stable version and supported ABI packaging only after the compatibility proof; measure APK deltas for each flavor.
- Verify uBlock Origin's exact source build, extension permissions, bundled-resource route, and current license notices against that pinned GeckoView version.
- Use fixed classifier fixtures and measured false-positive/false-negative review to set the initial high-confidence threshold; preserve the rule that uncertain media stays hidden by default.
- Before implementation, update `DECISIONS.md` to explicitly approve this scope and name the GeckoView artifact (and any other new dependency). Keep the main database at version 29.