# Engine Decision Record: In-App Browser Engine Architecture

**Status:** PROPOSED (Pending Owner Decision)  
**Date:** November 16, 2026  
**Repository:** `VIGABANC/ytdlnis`  
**Branch:** `feature/browser-snaptube`  

---

## 1. Requirement & Workflow Gate Definition

Quoting **Section 3 & Section 8 (Engine Decision Gate)** of `YTDLnis_Google_AI_Studio_Prompt_Workflow.md`:

> **Engine decision gate:**
> - **Preferred:** GeckoView, if a small proof-of-concept builds for minSdk 24, opens real sites, manages sessions/tabs, installs a tiny bundled test extension, and passes messages to Kotlin.
> - **Fallback MVP:** Android WebView using the already-present AndroidX WebKit dependency, if GeckoView integration is blocked. Clearly document that WebView has a more limited extension/ad-blocking story and may offer less reliable detection. Do not claim full Snaptube parity in this fallback.
> - Keep a `BrowserEngine` interface so the UI and detection domain do not depend directly on GeckoView or WebView.
>
> | Gate | Must be true before proceeding |
> |---|---|
> | **G2 — Engine** | GeckoView or WebView decision is supported by a working proof-of-concept and documented limitations. |

---

## 2. Option A: Android WebView MVP (Current State)

### Current Implementation Status
The repository currently implements `WebViewEngineImpl` (`app/src/main/java/com/deniscerri/ytdl/browser/engine/WebViewEngineImpl.kt`) using `androidx.webkit:webkit:1.17.0` (already declared in `app/build.gradle:175`).

### Verified Capabilities & Technical Limits
1. **Extension Support:**
   - Android WebView has **no WebExtension API**. Desktop/Firefox extensions (such as packaged uBlock Origin `.xpi` or manifest-based add-ons) cannot be installed or executed.
2. **Ad-Blocking Capabilities:**
   - Ad-blocking cannot use declarative NetRequest or WebExtension blocking filters. It must rely on request URL intercept via `shouldInterceptRequest` matching against blocklists (EasyList/host rules) or CSS injection via JavaScript.
3. **Media Detection:**
   - Uses DOM querying and `MutationObserver` injected via `evaluateJavascript` or `onPageStarted`/`onPageFinished`.
   - Network media sniffing is limited to URLs requested directly by the WebView that trigger `shouldInterceptRequest` (media streaming chunks from native media players or service workers can bypass this).
4. **Private/Incognito Isolation Requirements:**
   - Current implementation in WIP branch uses `androidx.webkit:webkit:1.17.0` with `WebViewFeature.MULTI_PROFILE`, `ProfileStore`, and `WebViewCompat.setProfile(webView, "ytdlnis_private_session")`.
   - Minimum requirement: UNVERIFIED: minimum version not confirmed by official androidx.webkit javadoc (runtime check via `WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)` is mandatory).
5. **Behavior on Devices Without `MULTI_PROFILE`:**
   - On older Android System WebView implementations without multi-profile support, true profile isolation cannot be provided by Android WebView without spawning a separate Android OS process.
   - Current codebase implements PROVISIONAL fallback behavior (private tabs disabled with toast warning), pending owner decision below.

---

## 3. Option B: Mozilla GeckoView Proof-of-Concept

### Current Status in Repository
- **Current status in repo:** **NONE**.
- There is no GeckoView dependency in `app/build.gradle`.
- There is no Mozilla Maven repository (`https://maven.mozilla.org/maven2/`) in `settings.gradle`.
- There are no bundled WebExtension assets in `app/src/main/assets`.

### Verified Technical Parameters (from Official Mozilla Documentation)
- **Maven Coordinates:** `org.mozilla.geckoview:geckoview-omni` (or channel-specific `geckoview-release` / `geckoview-beta` / `geckoview-nightly`).
  - [Mozilla GeckoView Overview](https://firefox-source-docs.mozilla.org/mobile/android/geckoview/index.html)
  - [GeckoView WebExtensions Guide](https://firefox-source-docs.mozilla.org/mobile/android/geckoview/consumer/web-extensions.html)
- **Supported minSdk:** minSdk 24 (compatible with YTDLnis `minSdk 24`).
- **WebExtension Installation:** Unpacked extension assets in `resource://android/assets/...` registered via `WebExtensionController.ensureBuiltIn()` or `.installBuiltIn()`.
- **Native Messaging:** Bi-directional JSON messaging via `WebExtension.Port` and `WebExtension.MessageDelegate`.
- **APK Size & ABI Impact:** **UNMEASURED** in this repository. Upstream GeckoView documentation and community measurements indicate native `.so` libraries add approximately 40–60 MB per ABI (multiplying overall universal APK size significantly).

---

## 4. Architectural Recommendation

**Recommendation: Approve Option A (Android WebView MVP) with strict `MULTI_PROFILE` enforcement.**

### Reasons:
1. **Zero APK bloat:** Retains current APK size across all three flavors (`github`, `foss`, `izzy`).
2. **Build and runtime stability:** AndroidX WebKit compiles and runs reliably on AGP 8.13.2, Kotlin 2.3.0, and minSdk 24.
3. **Decoupled Architecture:** The UI (`BrowserFragment`), tab manager (`BrowserTabManager`), detection models (`DetectedMedia`), and batch enqueuer (`BrowserBatchEnqueuer`) interface only with `BrowserEngine`. If GeckoView is implemented later, it replaces or supplements `WebViewEngineImpl` without touching the application's UI or download pipelines.

---

## 5. DECISION REQUIRED FROM OWNER

Before proceeding beyond the provisional implementation, please confirm decisions on the following two questions:

1. **Which engine path is approved for the MVP?**
   - **Option A (Recommended):** Android WebView (AndroidX WebKit 1.17.0) with documented limitations (no WebExtensions; ad blocking via URL interception).
   - **Option B:** Halt browser UI and implement the full GeckoView PoC first (including Mozilla Maven repo, 40MB+ per-ABI native binaries, and test WebExtension).

2. **On devices where `WebViewFeature.MULTI_PROFILE` is unsupported, how should private browsing behave?**
   - Note: The current implementation in `BrowserTabManager` and `BrowserFragment` is marked **PROVISIONAL** (currently enforcing Choice (a)).
   - **Choice (a) (Provisional default):** Disable the "New Private Tab" action and display a toast: *"Private browsing requires Android System WebView with multi-profile support."*
   - **Choice (b):** Allow opening private tabs but display a persistent prominent banner warning: *"Limited Isolation: Storage and cookies cannot be completely isolated on this device"*.
