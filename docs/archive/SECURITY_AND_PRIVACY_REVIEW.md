# Security and Privacy Review — YTDLnis+ Browser Feature

## 1. TLS & Certificate Integrity
- **Check:** Handling of invalid, expired, or self-signed TLS certificates.
- **Finding:** In `WebViewEngineImpl.kt`, `onReceivedSslError` invokes `handler?.cancel()` and sets `isSecure = false`. It **never** invokes `handler?.proceed()`. Silent SSL bypass is strictly prohibited.

## 2. JavaScript Interface Sandboxing
- **Check:** Vulnerability of `@JavascriptInterface` bridge.
- **Finding:** `MediaDetector.onMediaBatch` only parses JSON strings into strictly typed `DetectedMedia` data classes. No reflection, file execution, or internal API exposure exists on the bridge.

## 3. Credential & Cookie Scoping
- **Check:** Protection against leaking cookies or Authorization headers across origins.
- **Finding:** No authentication tokens or cookies are serialized into `DetectedMedia` or persisted in `BrowserDatabase`. Cookies remain strictly scoped to origin web sessions managed by AndroidX WebKit.

## 4. Incognito / Private Session Isolation
- **Check:** Isolation of browsing history, cache, and cookies in private mode.
- **Finding:**
  - Private tabs set `cacheMode = LOAD_NO_CACHE` and disable cookie persistence.
  - `BrowserRepository.recordVisit` explicitly checks `if (isIncognito) return` and writes nothing to `BrowserHistoryEntity`.
  - Closing private tabs or exiting removes all in-memory tab state.

## 5. DRM & Protected Media Handling
- **Check:** DRM bypass or circumvention risks.
- **Finding:** The detection engine explicitly identifies Widevine, PlayReady, `cenc`, and encrypted media streams. When detected, items are marked `isProtected = true`. Checkboxes and batch download triggers are disabled in the UI. No attempt is made to bypass DRM or extract decryption keys.

## 6. Input Validation & Bounded Limits
- **Check:** Denial-of-service via massive page scans or infinite loops.
- **Finding:**
  - Max detected candidates per tab capped at 200 items.
  - Max open browser tabs bounded to 20 tabs.
  - Mutation observer debounced at 1,000ms.
  - Concurrency settings clamped between 1 and 10.

