---
sessionId: session-261116-231504-b4ih
---

# Requirements

### Overview & Goals

Make the YTDLnis-derived Android application feel extremely fast, responsive, lightweight, and efficient across four key areas:

1. **Download Performance**: Ultra-fast downloads for large video/audio files, including multiple simultaneous downloads.
2. **Browser Performance**: Ultra-fast browser with quick startup, navigation, and tab switching.
3. **App Responsiveness**: Fast startup, smooth UI, and efficient background operations.
4. **Resource Safety**: Controlled memory, battery, and network usage without sacrificing reliability.

### Scope

**In Scope:**
- Protocol-aware downloader selection (yt-dlp native vs aria2c)
- Adaptive concurrency control for parallel downloads
- Optimized yt-dlp arguments (concurrent fragments, retries, buffering)
- WebView startup optimization using `startUpWebView()`
- Speculative loading (preconnect, bounded prefetch, QUIC hints)
- Browser tab reuse and memory-aware suspension
- App startup optimization (deferred initialization, Baseline Profiles)
- UI responsiveness (throttled progress updates, efficient RecyclerView)
- File I/O optimization (streaming writes, integrity verification)
- Automated tests and Macrobenchmark infrastructure

**Out of Scope:**
- Modifying `DBManager.kt` or database schemas
- Redesigning the entire UI
- Replacing yt-dlp with another tool
- Introducing mandatory external dependencies
- Circumventing DRM or service restrictions
- Proxy or IP rotation to evade throttling

### User Stories

- As a user downloading large videos, I want downloads to start quickly and run at maximum sustainable speed so I wait less time.
- As a user browsing websites, I want the browser to open instantly and pages to load quickly so I can find media fast.
- As a user switching between tabs, I want tab switching to be instant so my workflow is not interrupted.
- As a user with limited battery, I want high performance without excessive battery drain or thermal issues.
- As a user on a metered connection, I want downloads to respect my network settings while still being fast.

### Acceptance Criteria

- Download startup latency measured and improved where possible
- Sustained download throughput benchmarked with before/after results
- Downloader selection is protocol-aware (HLS/DASH → native, direct HTTP → aria2c if compatible)
- Concurrency is adaptive based on network, CPU, memory, and thermal conditions
- aria2c used only when compatible and beneficial, with automatic fallback
- Download reliability not degraded (no increased failure rate)
- Browser initialization optimized with `startUpWebView()`
- Website navigation benchmarked with preconnect and prefetch
- Tab switching remains fast with WebView reuse
- Search and media detection still work correctly
- Browser state persistence preserved (P0-3)
- App startup and UI responsiveness measured and improved
- Memory consumption controlled under load
- Battery impact not significantly worsened
- All existing features remain functional
- `DBManager.kt` remains untouched
- All tests pass
- Android build succeeds
- `git diff --check` passes

# Technical Design

### Current Implementation

**Download Engine:**
- `DownloadViewModel.kt` (1262 lines): Manages download queue, status transitions, and WorkManager integration.
- `DownloadRepository.kt` (321 lines): Database access, paging, and `startDownloadWorker()` for WorkManager.
- `DownloadWorker.kt` (580 lines): Core download execution. Uses `YTDLPUtil` to build yt-dlp requests, runs via `RuntimeManager.execute()`, handles progress, file moves, and notifications.
- `YTDLPUtil.kt` (1808 lines): Builds yt-dlp command-line arguments. Supports aria2c toggle (`--downloader libaria2c.so`), concurrent fragments (`-N`), buffer size, retries, and many user preferences.
- `RuntimeManager.kt` (759 lines): Manages Python, FFmpeg, aria2c, Node.js, Deno packages. Executes processes via `execute()` with progress callbacks.

**Browser:**
- `BrowserViewModel.kt` (31 lines): Activity-scoped ViewModel holding `BrowserTabManager` and `BrowserRepository`.
- `BrowserTabManager.kt` (173 lines): Manages tabs (max 20), creates/destroys `WebViewEngineImpl` instances, handles private browsing profiles.
- `WebViewEngineImpl.kt` (340 lines): Creates and configures WebView, handles navigation, media detection injection, and yt-dlp extraction for supported sites.
- `MediaDetector.kt`: JavaScript-based media detection via `addJavascriptInterface`.

**App Startup:**
- `App.kt` (144 lines): Initializes notification channels, libraries (`RuntimeManager.init()`), and observe sources on background thread.
- `MainActivity.kt` (532 lines): Sets up navigation, ViewModels, and runtime loading dialog.

**Key Bottlenecks Identified:**
1. **Download startup**: Python + yt-dlp initialization on every download. No metadata caching.
2. **Fixed concurrency**: `concurrent_downloads` preference is static; no adaptive behavior.
3. **No protocol-aware downloader selection**: aria2c is a simple toggle, not intelligent.
4. **WebView creation on demand**: No `startUpWebView()` pre-initialization.
5. **No speculative loading**: No preconnect, prefetch, or QUIC hints.
6. **Tab recreation risk**: `BrowserTabManager` destroys WebViews on tab close; no suspension.
7. **UI progress spam**: Every yt-dlp output line triggers UI update via `WorkerEventBus`.
8. **No Baseline Profile**: App lacks AOT compilation hints for startup optimization.

### Key Decisions

1. **Protocol-aware downloader selection**: Use yt-dlp native for HLS/DASH (where concurrent fragments help most). Use aria2c only for direct HTTP/FTP where server supports range requests. Auto-detect and fall back.

2. **Adaptive concurrency**: Monitor network throughput, CPU, memory, and thermal conditions to adjust parallel download count dynamically. Three modes: Adaptive (default), Balanced, Fast.

3. **WebView startup optimization**: Call `WebViewCompat.startUpWebView()` in `App.onCreate()` to pre-initialize WebView on background thread. Add preconnect for Google and frequent sites.

4. **Bounded speculative loading**: Preconnect (low cost) for known origins. Prefetch (max 2) for likely navigation targets. No prerendering (too memory-intensive for this use case).

5. **Throttled progress updates**: Batch progress updates to 500ms intervals to reduce UI thread load.

6. **Baseline Profile**: Add Baseline Profile generation for critical startup paths to improve cold startup by ~25-40%.

### Proposed Changes

#### 1. Protocol-Aware Downloader Selection

**New file: `util/extractors/ytdlp/DownloaderSelector.kt`**
- Detects protocol from yt-dlp format info (HLS/m3u8, DASH/mpd, direct HTTP/FTP).
- For HLS/DASH: use native yt-dlp downloader with optimized concurrent fragments.
- For direct HTTP/FTP: check server range request support; if supported and aria2c available, use aria2c.
- Automatic fallback to native yt-dlp when aria2c unavailable or server incompatible.
- Preserves existing user toggle as override.

**Modified: `YTDLPUtil.kt buildYTDLRequest()`**
- Replace simple aria2c toggle with `DownloaderSelector` decision.
- Add `--external-downloader-args` for aria2c connection settings when used.

#### 2. Optimized yt-dlp Arguments

**Modified: `YTDLPUtil.kt`**
- Default concurrent fragments (`-N`): 1 → 2 (adaptive based on mode).
- Add `--http-chunk-size` only when user selects "Fast" mode and benchmarks justify it.
- Optimize retry settings: reduce aggressive retry loops, add exponential backoff.
- Add metadata extraction caching: reuse valid format data from `ResultRepository` instead of re-extracting.

**New preference: `download_performance_mode`**
- Values: `adaptive` (default), `balanced`, `fast`.
- Controls concurrent fragments, retry aggressiveness, and buffer size.

#### 3. Adaptive Concurrency Engine

**New file: `util/AdaptiveConcurrencyManager.kt`**
- Monitors: network throughput (via `ConnectivityManager.getNetworkCapabilities()`), CPU usage, available memory (`ActivityManager.getMemoryInfo()`), thermal status (`BatteryManager.THERMAL_STATUS`).
- Calculates optimal concurrent download count (1-4 range for mobile).
- Reduces concurrency under thermal throttling or low memory.
- Increases concurrency on Wi-Fi with high throughput and cool device.

**Modified: `DownloadWorker.kt`**
- Replace fixed `concurrent_downloads` preference with `AdaptiveConcurrencyManager`.
- Add throughput measurement per download to adjust dynamically.
- Implement priority-based scheduling: user-active downloads get higher priority.

#### 4. WebView Startup Optimization

**Modified: `App.kt onCreate()`**
- Call `WebViewCompat.startUpWebView(context, receiver)` early in app lifecycle.
- Wait for `WebViewOutcomeReceiver.onSuccess()` before creating WebView instances.

**Modified: `WebViewEngineImpl.kt`**
- Check startup completion before accessing WebView APIs.
- Add `Profile.preconnect()` for Google and frequent media sites.
- Implement bounded prefetch (max 2) for likely navigation targets.
- Add QUIC hints for supported origins.

**New file: `browser/util/BrowserSpeculativeLoader.kt`**
- Manages preconnect, prefetch, and QUIC hints.
- Bounded cache: max 2 prefetches, TTL 5 minutes.
- Feature detection for AndroidX WebKit APIs.

#### 5. Browser Tab & Cache Optimization

**Modified: `BrowserTabManager.kt`**
- Implement memory-aware tab suspension: call `saveState()` on inactive tabs when memory is low.
- Restore suspended tabs on reactivation.
- Preserve active tab WebView without suspension.

**Modified: `WebViewEngineImpl.kt`**
- Add renderer crash recovery via `onRenderProcessGone()`.
- Optimize cache behavior: never clear all cache on navigation.
- Use bounded cache sizes for local resources.

#### 6. App Startup & UI Optimization

**Modified: `App.kt`**
- Defer nonessential initialization (notification channels, observe sources) to background coroutine.
- Move `RuntimeManager.init()` to lazy initialization (on first download/search).

**Modified: `MainActivity.kt`**
- Remove synchronous database calls from `onCreate()`.
- Defer ViewModel initialization until first fragment is shown.

**New module: `:benchmark`**
- Add Macrobenchmark module for measuring:
  - Cold/warm/hot startup time
  - Browser navigation latency
  - Download queue scrolling performance
- Add Baseline Profile generator for critical paths.

**Modified: Download list adapters**
- Throttle progress updates to 500ms intervals in `WorkerEventBus`.
- Use DiffUtil for efficient RecyclerView updates.

#### 7. File I/O & Progress Optimization

**Modified: `DownloadWorker.kt`**
- Stream downloaded data directly to storage (already mostly done via yt-dlp).
- Avoid loading complete files into RAM during post-processing.
- Add file integrity verification (checksum or size check) after download.
- Batch progress updates to reduce UI thread load.

**Modified: `WorkerEventBus`**
- Add throttling: coalesce progress updates within 500ms windows.
- Use `Dispatchers.IO` for heavy parsing in progress callbacks.

### Architecture Diagram

```mermaid
graph LR
    A[App onCreate] --> B[startUpWebView]
    A --> C[Defer RuntimeManager.init]
    B --> D[WebView Ready]
    D --> E[Preconnect Google]
    E --> F[Browser Fragment]
    F --> G{Navigation?}
    G -->|Likely| H[Prefetch URL]
    G -->|User Click| I[Load URL]
    J[Download Request] --> K[DownloaderSelector]
    K -->|HLS/DASH| L[yt-dlp Native + Concurrent Fragments]
    K -->|Direct HTTP| M{Range Requests?}
    M -->|Yes + aria2c| N[aria2c Multi-Connection]
    M -->|No| L
    L --> O[Download]
    N --> O
    O --> P[AdaptiveConcurrencyManager]
    P --> Q{Conditions?}
    Q -->|Good| R[Increase Concurrency]
    Q -->|Bad| S[Reduce Concurrency]
    R --> O
    S --> O
```

### Data Models / Contracts

**DownloaderSelector Output:**
```kotlin
data class DownloaderDecision(
    val downloader: DownloaderType,  // NATIVE, ARIA2C
    val concurrentFragments: Int,    // 1-16
    val externalArgs: List<String>,  // aria2c-specific args
    val reason: String               // for logging/debugging
)

enum class DownloaderType {
    NATIVE,    // yt-dlp native downloader
    ARIA2C     // aria2c external downloader
}
```

**AdaptiveConcurrencyManager Output:**
```kotlin
data class ConcurrencyConfig(
    val maxConcurrentDownloads: Int,  // 1-4
    val mode: PerformanceMode,         // ADAPTIVE, BALANCED, FAST
    val thermalThrottled: Boolean,     // true if reducing due to heat
    val memoryPressure: Boolean,       // true if reducing due to memory
    val networkType: NetworkType,      // WIFI, METERED, UNKNOWN
)

enum class PerformanceMode {
    ADAPTIVE,   // automatic based on conditions
    BALANCED,   // moderate settings
    FAST        // aggressive settings (user opt-in)
}
```

**BrowserSpeculativeLoader:**
```kotlin
interface SpeculativeLoader {
    fun preconnect(origin: String)
    fun prefetch(url: String): Boolean  // returns true if accepted
    fun addQuicHints(origins: Set<String>)
    fun clear()  // on low memory
}
```

### Components

| Component | Type | Changes |
|-----------|------|---------|  
| `DownloaderSelector.kt` | New | Protocol-aware downloader selection logic |
| `AdaptiveConcurrencyManager.kt` | New | Dynamic concurrency control |
| `BrowserSpeculativeLoader.kt` | New | Preconnect, prefetch, QUIC hints |
| `YTDLPUtil.kt` | Modified | Use DownloaderSelector, optimized defaults |
| `DownloadWorker.kt` | Modified | Adaptive concurrency, throttled progress |
| `App.kt` | Modified | WebView startup, deferred init |
| `WebViewEngineImpl.kt` | Modified | Startup callback, cache optimization |
| `BrowserTabManager.kt` | Modified | Tab suspension, memory awareness |
| `WorkerEventBus` | Modified | Throttled progress updates |
| `:benchmark` module | New | Macrobenchmark + Baseline Profile |

### File Structure

```
app/src/main/java/com/mediasaver/app/
├── util/
│   ├── extractors/ytdlp/
│   │   ├── DownloaderSelector.kt          [NEW]
│   │   └── YTDLPUtil.kt                   [MODIFIED]
│   ├── AdaptiveConcurrencyManager.kt      [NEW]
│   └── WorkerEventBus.kt                  [MODIFIED]
├── browser/
│   └── util/
│       └── BrowserSpeculativeLoader.kt    [NEW]
│   └── engine/
│       ├── WebViewEngineImpl.kt           [MODIFIED]
│       └── BrowserTabManager.kt           [MODIFIED]
├── App.kt                                 [MODIFIED]
├── MainActivity.kt                        [MODIFIED]
└── work/
    └── DownloadWorker.kt                  [MODIFIED]

benchmark/                                 [NEW MODULE]
├── build.gradle
└── src/main/java/
    └── BaselineProfileGenerator.kt
    └── ColdStartupBenchmark.kt
    └── BrowserNavigationBenchmark.kt
```

### Risks

1. **aria2c compatibility**: Not all servers support range requests. Mitigation: automatic fallback to native downloader.
2. **Thermal throttling**: Aggressive downloads may overheat device. Mitigation: `AdaptiveConcurrencyManager` monitors thermal status and reduces concurrency.
3. **Memory pressure**: Multiple WebViews and downloads may cause OOM. Mitigation: tab suspension, bounded prefetch, adaptive concurrency.
4. **WebView API compatibility**: `startUpWebView()` and speculative loading require AndroidX WebKit 1.16+. Mitigation: feature detection with fallback.
5. **Server throttling**: Aggressive downloads may trigger rate limiting. Mitigation: download delay between downloads, conservative defaults.
6. **Baseline Profile compatibility**: Requires AGP 8.0+ and physical device for generation. Mitigation: optional module, falls back gracefully.
7. **Breaking existing functionality**: Changes to `YTDLPUtil.kt` may affect existing downloads. Mitigation: preserve all existing preferences and behavior as defaults.

# Testing

### Validation Approach

Validate performance improvements through:
1. **Unit tests** for new components (DownloaderSelector, AdaptiveConcurrencyManager).
2. **Instrumentation tests** for WebView startup and browser behavior.
3. **Macrobenchmark tests** for app startup, navigation, and scrolling.
4. **Manual benchmarks** for download throughput on release builds.

### Key Scenarios

**Download Engine:**
- Protocol detection: HLS/DASH → native downloader, direct HTTP → aria2c if compatible.
- aria2c unavailable fallback: should fall back to native without error.
- Unsupported range request fallback: should use native downloader.
- Correct headers and cookies propagation to aria2c.
- Retry behavior: exponential backoff, no aggressive loops.
- Pause and resume: preserve progress and file integrity.
- Parallel queue behavior: adaptive concurrency adjusts correctly.
- Progress update batching: UI updates throttled to 500ms intervals.
- File integrity: downloaded files match expected size/checksum.

**Browser:**
- WebView startup initialization: `startUpWebView()` called before WebView creation.
- Browser navigation: preconnect reduces navigation latency.
- WebView reuse: tabs switch without recreation.
- Cache behavior: normal browsing cache preserved, no stale content.
- Speculative loading feature fallback: graceful degradation on older devices.
- Media detection: still works correctly after optimizations.
- Private profile isolation: private tabs use separate profile.
- Renderer process recovery: handles crashes and recovers.

**App:**
- Startup and navigation regressions: app starts and navigates correctly.
- UI responsiveness: no main-thread blocking during downloads.
- Background download continuity: downloads continue during navigation.
- Memory-safe lifecycle behavior: no leaks under tab switching.

### Edge Cases

- **No aria2c binary**: DownloaderSelector should detect and use native.
- **Server rejects range requests**: Fallback to native downloader.
- **Thermal throttling**: Concurrency reduced to 1, download continues slowly.
- **Low memory**: Tabs suspended, prefetch disabled, concurrency reduced.
- **Metered network**: Respects user preference, may reduce concurrency.
- **WebView API unsupported**: Feature detection falls back to normal behavior.
- **Download resume**: Partial files handled correctly, no corruption.
- **Concurrent fragment limit**: Server supports max N fragments, yt-dlp respects it.
- **Duplicate downloads**: No duplicate jobs created for same URL.
- **Cancelled downloads**: Clean cleanup, no orphaned processes or files.

### Test Changes

**New Tests:**
- `DownloaderSelectorTest.kt`: Unit tests for protocol detection and fallback.
- `AdaptiveConcurrencyManagerTest.kt`: Unit tests for concurrency calculation.
- `BrowserSpeculativeLoaderTest.kt`: Instrumentation tests for preconnect/prefetch.
- `BaselineProfileGenerator.kt`: Generates Baseline Profile for critical paths.
- `ColdStartupBenchmark.kt`: Measures cold/warm/hot startup time.
- `BrowserNavigationBenchmark.kt`: Measures navigation and tab switching.

**Existing Tests:**
- Verify all existing tests still pass after changes.
- Add regression tests for P0-1, P0-2, P0-3 browser fixes.

### Test Constraints

- Use instrumentation tests for real Android WebView and storage behavior.
- Do not claim real network speed improvements using mocks.
- Use release or profileable builds for benchmarks (not debug).
- Use same device, Android version, network, URLs, and formats for before/after comparison.
- Report median and percentile results, not single runs.
- Confirm `DBManager.kt` was not modified via `git diff --check`.

# Delivery Steps

### * Step 1: Research & baseline audit
Complete web research, audit current bottlenecks, and establish performance baselines.
- Document current yt-dlp arguments, concurrent fragment settings, and aria2c integration in `YTDLPUtil.kt`.
- Measure baseline download startup latency, throughput, and browser startup time on a release build.
- Create `PERFORMANCE_BASELINE.md` with before/after measurements template.
- Confirm which yt-dlp options are user-configurable vs hardcoded.

###   Step 2: Protocol-aware downloader selection
Implement intelligent downloader selection based on protocol and server capabilities.
- Create `DownloaderSelector.kt` in `util/extractors/ytdlp/` to detect protocol (HLS/DASH vs direct HTTP/FTP).
- Add server range request detection for aria2c compatibility.
- Modify `YTDLPUtil.kt buildYTDLRequest()` to use selector for downloader choice.
- Add automatic fallback to native yt-dlp when aria2c is unavailable or incompatible.
- Preserve existing user toggle for aria2c as override.

### ✓ Step 3: Optimized yt-dlp arguments
Tune yt-dlp download arguments for better performance based on research.
- Update default concurrent fragments (`-N`) from 1 to adaptive value (2-4 for mobile).
- Optimize retry and fragment retry settings in `YTDLPUtil.kt`.
- Add `--http-chunk-size` only when justified by benchmarks.
- Implement metadata extraction caching to avoid duplicate extractions.
- Add `--concurrent-fragments` preference with sensible defaults (Adaptive, Balanced, Fast).

### ✓ Step 4: Adaptive concurrency engine
Implement intelligent concurrency control for parallel downloads.
- Create `AdaptiveConcurrencyManager.kt` in `util/` to monitor network throughput, CPU, memory, and thermal conditions.
- Modify `DownloadWorker.kt` to use adaptive concurrency instead of fixed `concurrent_downloads` preference.
- Add throughput measurement per download to adjust concurrency dynamically.
- Implement priority-based scheduling: active user downloads get higher priority.
- Add download delay between downloads to prevent server throttling.

### * Step 5: WebView startup optimization
Optimize browser startup using WebViewCompat.startUpWebView().
- Modify `App.kt onCreate()` to call `WebViewCompat.startUpWebView()` early.
- Wait for startup callback before creating WebView instances in `WebViewEngineImpl.kt`.
- Add preconnect for Google and frequent sites using `Profile.preconnect()`.
- Implement bounded prefetch (max 2) for likely navigation targets.
- Add QUIC hints for supported origins.
- Preserve existing multi-profile private browsing behavior.

###   Step 6: Browser tab & cache optimization
Optimize browser tab management and caching for faster navigation.
- Modify `BrowserTabManager.kt` to reuse WebView instances instead of recreation.
- Implement memory-aware tab suspension using `saveState()` for inactive tabs when memory is low.
- Optimize cache behavior: never clear all cache on navigation, use bounded cache sizes.
- Add renderer crash recovery in `WebViewEngineImpl.kt`.
- Preserve existing P0-3 browser session persistence.

###   Step 7: App startup & UI optimization
Optimize app startup and UI responsiveness.
- Defer nonessential initialization in `App.kt` and `MainActivity.kt` (e.g., library init, notification channels).
- Add Baseline Profile generation for critical startup paths.
- Optimize RecyclerView updates in download list using DiffUtil.
- Throttle progress updates in `DownloadWorker.kt` to reduce UI thread load.
- Add Macrobenchmark module for measuring startup and navigation performance.

###   Step 8: File I/O & progress optimization
Optimize file writing and progress reporting for downloads.
- Modify `DownloadWorker.kt` to stream downloaded data directly to storage.
- Avoid loading complete files into RAM during post-processing.
- Implement batched progress updates (throttled to 500ms intervals) in `WorkerEventBus`.
- Add file integrity verification after download completion.
- Preserve Storage Access Framework compatibility and download resume capability.

###   Step 9: Testing & benchmarks
Add automated tests and benchmark infrastructure.
- Create unit tests for `DownloaderSelector.kt` (protocol detection, fallback behavior).
- Add tests for `AdaptiveConcurrencyManager.kt` (concurrency limits, thermal throttling).
- Create instrumentation tests for WebView startup and tab switching.
- Add Macrobenchmark tests for app startup, browser navigation, and download queue scrolling.
- Verify DBManager.kt is untouched via git diff check.
- Document final before/after measurements in `PERFORMANCE_BASELINE.md`.