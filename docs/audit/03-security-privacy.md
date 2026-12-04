# 03 — Security & Privacy Audit

> **Scope**: `com.mediasaver.app.browser.*`, `WebViewSettings` / SSL / Incognito, cookie scoping, SSRF guard, runtime binary & APK update integrity, PoToken storage, `SECURITY.md` vs implementation, and `.github/workflows/*.yml`.

---

## 1. Findings

### In-App Browser & `@JavascriptInterface` Exposure

- **ID**: `SEC-01` | **Severity**: Critical | **Status**: CONFIRMED
  - **Location**: `app/src/main/java/com/mediasaver/app/browser/engine/WebViewEngineImpl.kt:156-159,533-539`; `MediaDetector.kt:17-109`; `LinkDetector.kt:11-52`
  - **Evidence**:
    ```kotlin
    webView.addJavascriptInterface(mediaDetector, "AndroidMediaDetector")
    webView.addJavascriptInterface(mediaDetector, "AndroidPlayerConfigDetector")
    webView.addJavascriptInterface(linkDetector, "AndroidLinkDetector")
    webView.addJavascriptInterface(StartPageBridge(), "AndroidBridge")
    ```
  - **Impact**: All 4 JS bridges are injected into **every** origin loaded in the WebView:
    1. `MediaDetector.onMediaBatch(json)` (`MediaDetector.kt:17-93`) accepts attacker-controlled `pageUrl` (`23`), triggering `extractWebViewCookies(media.pageUrl)` (`WebViewEngineImpl.kt:440-444`) for arbitrary victim URLs and allowing injection of up to 200 fake/spoofed `DetectedMedia` items per tab (`430`). (Cross-host cookie exfiltration to `yt-dlp` is mitigated by `PageMediaResolver.sanitizeCandidateHeaders`, which strips `Cookie` if `streamHost != pageHost`.)
    2. `StartPageBridge.navigate(input)` (`WebViewEngineImpl.kt:533-539`) is exposed to all web pages, not just `mediastart://newtab`, allowing any page to force-navigate the tab.
    3. `LinkDetector.onLinkBatch` (`LinkDetector.kt:11-52`) overwrites `_detectedLinksFlow` without `isExtractableUrl` validation.
    4. `MediaDetector.onDebug` (`MediaDetector.kt:95-98`) allows arbitrary logcat flooding.
  - **Recommended Fix**: Migrate `StartPageBridge` and detector bridges to `WebViewCompat.addWebMessageListener` with strict `allowedOriginRules` (restricting `StartPageBridge` to `mediastart://newtab` / local origin only), and ignore untrusted `pageUrl` in `MediaDetector` in favor of the WebView's actual current URL.

- **ID**: `SEC-02` | **Severity**: Medium | **Status**: CONFIRMED
  - **Location**: `app/src/main/java/com/mediasaver/app/browser/engine/WebViewEngineImpl.kt:139-155,260-268`
  - **Evidence**:
    ```kotlin
    javaScriptEnabled = true
    domStorageEnabled = true
    databaseEnabled = true
    ```
  - **Impact**: `allowFileAccess`, `allowContentAccess`, `allowFileAccessFromFileURLs`, `allowUniversalAccessFromFileURLs`, `mixedContentMode`, and `safeBrowsingEnabled` are not explicitly hardened (relying on API-level defaults, where `allowContentAccess` defaults `true` and `allowFileAccess` defaults `true` on API < 30). `onReceivedSslError` (`260-268`) is **safe**: it calls `handler?.cancel()` and sets `isSecure = false`, never `handler?.proceed()`.
  - **Recommended Fix**: Explicitly set `allowFileAccess = false`, `allowContentAccess = false`, `mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW`, and `safeBrowsingEnabled = true` (API 26+).

### Incognito Isolation

- **ID**: `SEC-03` | **Severity**: High | **Status**: CONFIRMED
  - **Location**: `app/src/main/java/com/mediasaver/app/browser/engine/WebViewEngineImpl.kt:133-155,442,515-528`; `BrowserTabManager.kt:29-48,111-123`
  - **Evidence**:
    ```kotlin
    internal fun extractWebViewCookies(url: String): String? {
        return try { CookieManager.getInstance().getCookie(url) } ...
    ```
  - **Impact**: `BrowserTabManager` requires `WebViewFeature.MULTI_PROFILE` (`canCreatePrivateTab()`, throwing `UnsupportedOperationException` if unsupported—no silent fallback) and deletes the ephemeral `ytdlnis_private_<uuid>` profile on close (`111-123`) and cold start (`App.kt:118-137`). `BrowserRepository.recordVisit`/`addBookmark` (`15-18,40-41`) skip incognito. However:
    1. `extractWebViewCookies` (`515-528`) calls `CookieManager.getInstance()` (default profile) rather than a `Profile`-scoped `CookieManager` (skipped for incognito at `442, 464`).
    2. `WebViewEngineImpl` does **not** disable `CookieManager.setAcceptCookie`, `saveFormData`, `domStorageEnabled`, or `databaseEnabled` in incognito (contrary to `SECURITY_AND_PRIVACY_REVIEW.md:18`).
  - **Recommended Fix**: Disable `saveFormData` and `domStorageEnabled` (or document `MULTI_PROFILE` isolation accurately in `SECURITY_AND_PRIVACY_REVIEW.md`).

### Cookie Scoping & SSRF Guard

- **ID**: `SEC-04` | **Severity**: Info (Policy Conflict) | **Status**: CONFIRMED
  - **Location**: `PageMediaResolver.kt:382-393`; `YTDLPUtil.kt:164-175,1874-1903`; `DECISIONS.md:49-52`
  - **Evidence**:
    ```kotlin
    val isSameHost = streamHost != null && pageHost != null && streamHost == pageHost
    if (!isSameHost) { // strips Cookie and X-Page-Url
    ```
  - **Impact**: `PageMediaResolver` and `YTDLPUtil` both enforce exact-host matching (`streamHost == pageHost` / `cookieHost == queryHost`), matching `DECISIONS.md` Item 13 (**BLOCKED**—do not change policy). However, `YTDLPUtil.writeCookiesToTempFile` (`1898`) writes Netscape cookie lines with `includeSubdomains = TRUE` (`www.` stripped), which is slightly broader than exact-host if `yt-dlp` follows a subdomain redirect.
  - **Recommended Fix**: Keep exact-host policy per `DECISIONS.md` Item 13; optionally tighten `writeCookiesToTempFile` `includeSubdomains` to `FALSE` for exact-host fidelity.

- **ID**: `SEC-05` | **Severity**: High | **Status**: CONFIRMED
  - **Location**: `app/src/main/java/com/mediasaver/app/browser/resolve/PageMediaResolver.kt:435-445`
  - **Evidence**:
    ```kotlin
    if (!isIpv6 && !isIpv4 && !isNumeric) {
        // Regular hostname (e.g. example.com, cdn.foo.bar) — allowed
        return false
    }
    ```
  - **Impact**: `isExtractableUrl` validates IP literals and `.localhost`/`.local`/`.internal`/`.lan` suffixes (`421-428`), but skips DNS resolution for regular hostnames. A domain resolving to `127.0.0.1` or `169.254.169.254` (e.g. `*.nip.io` or DNS rebinding) bypasses the guard and is passed to `yt-dlp`.
  - **Recommended Fix**: Resolve `InetAddress.getAllByName(host)` on IO before passing to `yt-dlp` and reject any loopback, link-local, site-local, or multicast address (noting TOCTOU remains unless `yt-dlp` also pins/blocks private IPs).

### Runtime Binary & APK Update Integrity

- **ID**: `SEC-06` | **Severity**: Critical | **Status**: CONFIRMED
  - **Location**: `app/src/main/java/com/mediasaver/app/core/packages/PackageBase.kt:216-246,304`; `UpdateUtil.kt:181-221`; `ApkInstallUtil.kt:109-298`; `BgUtilsPoTokenGeneratorUtil.kt:78-84`
  - **Evidence**:
    ```kotlin
    val firstAsset = release.assets.first()
    ... // downloaded to FileUtil.getDefaultApksPath() with NO SHA-256 or signature check
    ```
  - **Impact**:
    1. `PackageBase.downloadReleaseApk` and `UpdateUtil.downloadReleaseApk` download `release.assets.first()` to shared external storage (`FileUtil.getDefaultApksPath()`, `FileUtil.kt:468-470`) with **zero SHA-256/digest verification** (`GithubReleaseAsset` has no `digest` field) and no `assets.isNotEmpty()` guard (`304`).
    2. Storing APKs in shared external storage before `ApkInstallUtil` installs them creates a TOCTOU window.
    3. `BgUtilsPoTokenGeneratorUtil.kt:78-84,112,125` downloads `master.zip` without hash pinning and runs unpinned `pip install -U` / `npm install`.
    4. All package repos (`Aria2c.kt:9`, `Deno.kt:9`, `FFmpeg.kt:9`, `NodeJS.kt:9`, `Python.kt:11`) and app updates (`UpdateUtil.kt:229`) still point to upstream `deniscerri/*` rather than `VIGABANC/ytdlnis` / MediaSaver.
  - **Recommended Fix**: Verify SHA-256 digests (from release checksums or GitHub API `digest`), download APKs into app-private `filesDir`/`cacheDir` (`FileProvider`), and update/verify `UpdateUtil.RELEASES_URL` and `PackageBase.githubRepo`.

### Secrets, PoToken Storage & Privacy Policy

- **ID**: `SEC-07` | **Severity**: Medium | **Status**: CONFIRMED
  - **Location**: `GenerateYoutubePoTokensFragment.kt:335-340`; `YoutubePlayerClientFragment.kt:76,106`; `PoTokenWebView.kt:215-227,299`; `NewPipePoTokenGenerator.kt:108-114`
  - **Evidence**:
    ```kotlin
    sharedPreferences.edit().putString("youtube_generated_po_tokens", ...).apply()
    ```
  - **Impact**: YouTube PO tokens, `visitorData`, and extracted cookies (`PoTokenWebViewLoginActivity.kt:124-137` -> Room `CookieItem` + `cacheDir/cookies.txt`) are stored in **plaintext** (`PreferenceManager`, Room DB, cache file) with zero `EncryptedSharedPreferences`/`KeyStore` usage. `PoTokenWebView.kt:299` also contains a hardcoded `GOOGLE_API_KEY`.
  - **Recommended Fix**: Encrypt sensitive token/cookie preferences with Android Keystore (`EncryptedSharedPreferences` or Tink) and remove or externalize hardcoded API keys.

- **ID**: `SEC-08` | **Severity**: High | **Status**: CONFIRMED
  - **Location**: `SECURITY.md:17-20` vs `AndroidManifest.xml:13-28,544-584` & `app/src/github/AndroidManifest.xml:3`
  - **Evidence**:
    ```markdown
    YTDLnis only requires media access as a permission to transfer files to the device...
    ```
  - **Impact**: `SECURITY.md` is stale (branded YTDLnis) and contradicts actual manifest permissions (`MANAGE_EXTERNAL_STORAGE`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `SCHEDULE_EXACT_ALARM`, `REQUEST_INSTALL_PACKAGES`, `BOOT_COMPLETED`, `ShizukuProvider`) and network endpoints (`youtube.com/api/jnn/v1/*`, `pip`/`npm`, `lrclib.net`, GitHub API). `fastlane/metadata/android/en-US/full_description.txt` is much more accurate.
  - **Recommended Fix**: Rewrite `SECURITY.md` for MediaSaver to accurately disclose all permissions, network endpoints, and local data storage.

### CI/CD Security

- **ID**: `SEC-09` | **Severity**: Critical | **Status**: CONFIRMED
  - **Location**: `.github/workflows/android.yml:46-55,100-106`; `.github/workflows/tg-bot.yml:49`
  - **Evidence**:
    ```yaml
    echo "${{ secrets.BASE_64_SIGNING_KEY }}" | base64 -d > app/release_keystore.jks
    ...
    uses: appleboy/telegram-action@master
    ```
  - **Impact**:
    1. Inline `${{ secrets.* }}` interpolation in `run:` (`android.yml:48,50`) risks shell injection/secret exposure.
    2. `appleboy/telegram-action@master` (`android.yml:102`) is an unpinned third-party action receiving `TELEGRAM_TO` and `TELEGRAM_TOKEN`.
    3. `android.yml` builds release APKs without running unit tests (`testGithubDebugUnitTest`) or lint (`lintGithubRelease`), and the keystore it writes is never wired to `buildTypes.release` (`app/build.gradle:71-77`).
    4. `tg-bot.yml:49` references `deniscerri/ytdlnis/main/app/src/main/ic_launcher-playstore.png`.
  - **Recommended Fix**: Pass secrets via `env:`, pin all third-party actions to full commit SHAs, add test/lint CI jobs, and wire `signingConfigs.release` in `app/build.gradle`.

---

## 2. Verification of `SECURITY_AND_PRIVACY_REVIEW.md` Claims

| Claim | Status | Reality in Code |
|---|---|---|
| `onReceivedSslError` cancels and never calls `proceed()` (`:5`) | **CONFIRMED** | `WebViewEngineImpl.kt:260-268` calls `handler?.cancel()`. |
| `@JavascriptInterface` only parses JSON in `MediaDetector.onMediaBatch`, no internal API exposure (`:9`) | **REFUTED** | Exposes 4 bridges (`AndroidMediaDetector`, `AndroidPlayerConfigDetector`, `AndroidLinkDetector`, `AndroidBridge`) to all origins; `onMediaBatch` accepts attacker `pageUrl` for cookie lookup; `StartPageBridge.navigate` forces navigation. |
| No tokens/cookies serialized into `DetectedMedia` or `BrowserDatabase` (`:13`) | **CONFIRMED** | `BrowserDatabase` stores only history/bookmarks/site rules. |
| Private tabs disable cookie persistence (`:18`) | **REFUTED** | `CookieManager.setAcceptCookie(false)` is never called; relies on `WebViewCompat.setProfile` ephemeral deletion. |
| `BrowserRepository.recordVisit` returns early if incognito (`:19`) | **CONFIRMED** | `BrowserRepository.kt:15-18`. |
| DRM streams marked `isProtected = true` and disabled (`:24`) | **CONFIRMED** | `DetectedMedia` / `DetectedMediaAdapter` disable protected items. |
| Caps: 200 items/tab, 20 tabs, 1000ms debounce, 1-10 concurrency (`:29-32`) | **PARTIAL / STALE** | `WebViewEngineImpl.kt:430` caps at 200, `BrowserTabManager` caps tabs, `ScanConfig` uses 1,500ms quiet window & 20-candidate scan cap, `AdaptiveConcurrencyManager` caps downloads at 1..4. |
