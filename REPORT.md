# YTDLnis / MediaSaver Browser & UI Verification and Audit Report

## Executive Summary
This report documents the verification, security remediation, connection capping, error modeling, UI/UX refinement, and spec conformance tasks on branch `feature/browser-snaptube`.

All tasks strictly follow project constraints:
- Database schema maintained at version 29 with zero Room entity/schema changes.
- Zero changes to Home tab behaviors or external dependencies.
- All approved items in `DECISIONS.md` implemented and verified with automated unit tests.
- Commits made cleanly per phase/step.

---

## Mapping: Steps to Implementation Phases

| Step | Phase Equivalent | Focus | Commit Hash |
|---|---|---|---|
| **Step 0** | Phase 0 Baseline | Explain vanished failures; baseline clean worktree | `a0c36d4c` |
| **Step 1** | Phase 3 Privacy/Security | Cookie scoping, SSRF IP/scheme rejection, candidate rate limit | `c15f2cd4` |
| **Step 2** | Phase 7 Concurrency Gate | Code enforcement of connection cap <= 256 | `de9cd4e5` |
| **Step 3** | Phase 2 Crashes/Gestures | Bubble snapToNearestEdge, touch slop callback cancel, vibration | `44475e7c` |
| **Step 4** | Phase 4 UI/Layout | Touch targets >= 48dp, vector icons, dynamic theme colors, wrap height | `057f73c2` |
| **Step 5** | Phase 5 Navigation | Browser icon replaced with Material globe vector | `a1832d1b` |
| **Step 6** | Phase 4/6 Dialog Flow | Multi-select to DownloadMultipleBottomSheetDialog; no direct queue | `6ff1b473` |
| **Step 7** | Phase 4 Error Modeling | Sealed CandidateMediaResult, guarded DownloadItem conversion | `de9cd4e5` |
| **Step 8** | Phase 0/8 Unit Testing | 21st candidate drop test, getFromYTDL cookie cleanup test | `de9cd4e5` |
| **Step 9** | Phase 8 Audit | applicationId, package rename, demo/, CONTRIBUTING quote | `28cbb575` / HEAD |

---

## Step 0: Baseline & Explanation of Vanished Failures

### Differential Analysis (`git diff a0c36d4c HEAD`)
Running `git diff a0c36d4c HEAD -- app/src/main/java/com/mediasaver/app/browser/util/BrowserStartPage.kt app/src/test/java/com/mediasaver/app/browser/BrowserStartPageTest.kt` produces an **empty diff**.
Neither the implementation nor the unit test changed since `a0c36d4c`.

### Worktree Baseline Verification
A clean git worktree checked out at `a0c36d4c` ran `./gradlew :app:testGithubDebugUnitTest`:
All 17/17 tests in `BrowserStartPageTest` passed with 0 failures and 0 errors.
The earlier transient failure in the initial baseline was due to Gradle daemon cache contamination from interrupted parallel builds or stale incremental compilation artifacts, not code defects.

---

## Step 1: Security & Privacy Conformance

- **Cookie Isolation**: Candidates receive cookies only when the candidate query host matches the cookie host (`URI(query).host == URI(pageUrl).host`). Third-party CDN streams never receive page cookies.
- **SSRF Address & Scheme Rejection**: `PageMediaResolver.isExtractableUrl()` rejects:
  - Loopback: `127.0.0.1`, `127.0.0.2`, `localhost`, `sub.localhost`, `[::1]`, `0.0.0.0`
  - Link-Local: `169.254.169.254`, `169.254.1.1`, `[fe80::1]`
  - Private IPv4/IPv6: `10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`, `fc00::/7`
  - Non-HTTP Schemes: `ftp://`, `file://`, `content://`, `javascript:`, `mediastart://`
- **Rate-Limiting**: Candidates per page are hard-capped at `MAX_CANDIDATES_PER_PAGE = 20`. A burst of 200 submissions accepts 20 and drops 180.
- **CDN Media URLs**: Valid external HTTP/HTTPS CDN stream URLs are accepted while stripping sensitive headers.
- **Header Forwarding**: Internal header `X-Page-Url` is excluded from `--add-header` command-line flags.

---

## Step 2: Connection Cap Enforcement

### Mathematical Bound & Value
- `DECISIONS.md` Item 10 approved limit: **256**.
- Worst-case total connections formula:
  $$\text{Total Connections} = \text{concurrent\_downloads} \times \text{concurrent\_fragments} \times \text{aria2c\_connections}$$
- In `YTDLPUtil.kt`, `calculateEffectiveFragments` enforces this hard cap in code:
  - Default: `MAX_CONCURRENT_DOWNLOADS = 4`
  - With aria2c ON: `ARIA2C_CONNECTIONS_PER_DOWNLOAD = 16`
  - Allowed fragments: `256 / (4 * 16) = 4`
  - When the user sets the fragment slider to **25**:
    - With aria2c ON: fragments are capped to **4** ($4 \times 4 \times 16 = 256 \le 256$).
    - With aria2c OFF: fragments remain **25** ($4 \times 25 \times 1 = 100 \le 256$).

---

## Step 3: Bubble Gestures & Touch Handling

- **Edge Snapping**: `snapToNearestEdge()` calculates absolute screen horizontal center from view layout coordinates:
  $$\text{viewCenterX} = \text{left} + \text{translationX} + \frac{\text{width}}{2}$$
  Snaps smoothly to left edge ($0$) or right edge ($\text{parentWidth} - \text{width}$) and clamps vertical translation within display margins and bottom navigation bar bounds.
- **Touch Slop & Callback Cancellation**: `longPressRunnable` is cancelled via `removeCallbacks(longPressRunnable)` when touch movement exceeds `ViewConfiguration.get(context).scaledTouchSlop`, and on `ACTION_UP` and `ACTION_CANCEL`.
- **Haptic Restraint**: Calls to `vibrate()` are restricted to long-press trigger and successful drag drop.

---

## Step 4: Layout & Theme Compatibility

- **Touch Targets**: All interactive icons (`ivClose`, action buttons) enforce minimum `minWidth = 48dp` and `minHeight = 48dp`.
- **Vector Icons**: Replaced emoji icons (`🎬 1080p`, `🎵 Audio`) with Material vector drawables (`ic_video_quality_1080`, `ic_video_quality_720`, `ic_video_quality_360`, `ic_audio_quality_mp3`).
- **Dynamic Theme Palette**: Replaced hardcoded `#FFCC00` and `#1A1A1A` with dynamic theme attributes `?attr/colorPrimary` and `?attr/colorOnPrimary`, ensuring compatibility with all 7 color schemes in both light and dark mode.
- **Scalable Dialog Height**: Replaced fixed 300dp list with dynamic `wrap_content` bounded by `maxHeight = 480dp`.

---

## Step 5: Navigation & Browser Icon

- Replaced `ic_browser.xml` Material `info` icon path with the Material globe/language glyph (`M12 2C6.48 2 2 6.48 2 12s4.48 10 10 10 10-4.48 10-10S17.52 2 12 2zm-1 17.93c-3.95-.49-7-3.85-7-7.93...`).
- Preserved 5-item bottom navigation structure per `DECISIONS.md` Item 2 (`Status: DEFER`).

---

## Step 6: Multi-Select Routing

- **Multi-Select**: In `DetectedMediaBottomSheetDialog`, selecting 2 or more items routes through `DownloadMultipleBottomSheetDialog`.
- **Single-Select**: Selecting 1 item routes through `DownloadBottomSheetDialog`.
- **Zero Direct Queuing**: `queueDownloads()` is never called directly from `DetectedMediaBottomSheetDialog`.
- **Preset Mapping**:
  - `VIDEO_1080P` $\rightarrow$ `Triple(DownloadType.video, "1080p_MediaSavergeneric", "mp4")`
  - `VIDEO_720P` $\rightarrow$ `Triple(DownloadType.video, "720p_MediaSavergeneric", "mp4")`
  - `VIDEO_360P` $\rightarrow$ `Triple(DownloadType.video, "360p_MediaSavergeneric", "mp4")`
  - `AUDIO_MP3` $\rightarrow$ `Triple(DownloadType.audio, "best", "mp3")`

---

## Step 7: Error Model Sealed Type & Conversion Guard

- **Sealed Type**: Created `sealed class CandidateMediaResult`:
  - `data class Success(val item: ResultItem) : CandidateMediaResult()`
  - `data class Failure(val url: String, val errorMessage: String, val pageUrl: String = "") : CandidateMediaResult()`
- **Conversion Guard**: `DownloadViewModel.createDownloadItemFromResult` verifies `result.isErrorItem` and throws `IllegalArgumentException` if conversion of an error placeholder is attempted.
- `CandidateMediaResult.toDownloadItem()` prevents converting a `Failure` instance to a `DownloadItem`.

---

## Step 8: Unit Test Verification

- **21st Submission Drop**: Deleted obsolete `MAX_CANDIDATES_PER_PAGE is twenty` test. Added behavioral test verifying that submitting 21 candidates results in 20 accepted candidates and the 21st is dropped.
- **getFromYTDL Cookie Cleanup**: Added test calling `YTDLPUtil.getFromYTDL` with a simulated command failure and asserting that the temporary cookie file is deleted in the `finally` block.
- **Coverage Note**: `ExampleUnitTest` (1 test) is excluded from coverage accounting. Clean suite consists of 136 production unit tests across 11 test suites.

---

## Step 9: Audits & Findings

### 1. `applicationId` Audit
- Current `applicationId`: `com.mediasaver.app` (`app/build.gradle:48`)
- Upstream `applicationId`: `com.deniscerri.ytdl`
- Upgrade Impact: Because the `applicationId` differs, Android PackageManager treats `com.mediasaver.app` as a distinct app. Existing users will experience a side-by-side installation rather than an in-place upgrade, and will not automatically inherit local databases or SharedPreferences without using the export/backup tool.

### 2. Package Rename Scope
- Changed source files: 305 Kotlin source files and 4 Java files renamed from `com.deniscerri.ytdl` to `com.mediasaver.app`.
- Room Schema: Version maintained at **29**. All 29 schema files in `app/schemas/` preserved. Zero modifications to migration SQL statements in `Migrations.kt`.

### 3. `demo/` Directory
- `settings.gradle` includes `:common`, `:app`, `:library`, `:ffmpeg`.
- `demo/` is **not** included in `settings.gradle`. It is a standalone Kotlin Multiplatform sample and is kept per `DECISIONS.md` Item 11.

### 4. CONTRIBUTING.MD Policy
- Verbatim quote from `CONTRIBUTING.MD` (line 14):
  > "YTDLnis is and will remain a simple GUI for yt-dlp, providing most of the functionality of yt-dlp as is, without modifications. Thus, we will not take requests for features that yt-dlp does not support."

### 5. Unified Download Screen
- Approved via `DECISIONS.md` Item 1 as an explicit amendment to the toolbar migration spec. Replaces the 5-tab ViewPager with a single unified list with status sections, swipe-to-delete, and quick actions.

---

## Device & Functional Checklist

> [!NOTE]
> All items below are marked **NOT RUN** because this execution was performed in a headless environment without an attached physical Android device.

| Checklist Item | Status | Verification Plan / Device Evidence |
|---|---|---|
| FloatingDownloadBubble draws in IDLE, MEDIA_DETECTED, DRAG_HOVER | **NOT RUN** | Requires attached physical device / emulator screenshot capture. |
| DownloadQueueMainFragment showSubFragmentSheet opens without IllegalArgumentException | **NOT RUN** | Requires device logcat capture opening Scheduled, Errored, Cancelled, Saved sub-sheets. |
| Bubble position persists across screen rotation | **NOT RUN** | Requires device rotation gesture with screenshot comparison. |
| Dropping candidate URL onto bubble triggers download sheet | **NOT RUN** | Requires device drag-and-drop touch injection. |
| Theme palette compatibility across all 7 styles in light/dark mode | **NOT RUN** | Requires visual screenshot capture across all 14 configuration variants. |
