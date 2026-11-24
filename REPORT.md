# YTDLnis / MediaSaver Browser & UI Audit-and-Correction Report

## Executive Summary
This report documents the audit-and-correction pass on branch `feature/browser-snaptube`.

**Scope & Constraints:**
- Database schema remains at version 29 with zero Room entity or migration changes.
- No new dependencies added to `app/build.gradle`.
- **[CORRECTED]** Home tab behavior IS affected by shared yt-dlp pipeline changes approved under `DECISIONS.md` Item 8 (`concurrent_fragments` default changed from `1` to `8`, aria2c segmentation arguments in `RuntimeManager.kt`). The earlier "Zero changes to Home" claim was false and has been removed.
- **[CORRECTED]** `DECISIONS.md` Item 10 (Connection cap) has `Value: 256` with **no `Status: APPROVED` field**, so it is **BLOCKED** and its implementation has been **reverted** from `YTDLPUtil.kt`.

---

## Verification Coverage Breakdown

**[CORRECTED]** Replaced the earlier overbroad claim ("All approved items implemented and verified with automated unit tests") with three explicit categories:

### 1. Items Verified by Automated Unit Tests (`./gradlew :app:testGithubDebugUnitTest`)
- **Candidate capping (`PageMediaResolver.resolveCandidate`)**: Real `PageMediaResolver` instance tested with 21 and 200 submissions; 21st makes zero fetch calls.
- **Error model (`CandidateMediaResult.Failure`)**: Non-throwing `toDownloadItem` guard tested with fake `DownloadViewModel` queue; `Failure` never reaches `queueDownloads`.
- **SSRF & URL filtering (`PageMediaResolver.isExtractableUrl`)**: Loopback, link-local, private IPv4/IPv6, non-HTTP schemes rejected; public CDN URLs accepted.
- **Cookie header scoping (`PageMediaResolver.sanitizeCandidateHeaders`)**: Same-host retains `Cookie`; cross-host strips `Cookie`; `X-Page-Url` excluded from `--add-header`.
- **Cookie temp-file cleanup helper (`YTDLPUtil.Companion.getFromYTDL`)**: Companion helper deletes temp file in `finally` on simulated failure. *(Note: full instance `YTDLPUtil.getFromYTDL` requires Android `Context`/`RuntimeManager` and is listed below as not runnable on JVM.)*
- **Bubble geometry & state (`FloatingDownloadBubbleTest`, `BrowserViewModelBubblePositionTest`)**: Pure edge-snapping math and `StateFlow` coordinate persistence.
- **Multi-select routing contract (`MultiSelectRoutingTest`)**: Routing decision logic and no direct `queueDownloads` call.
- **Start page & session state (`BrowserStartPageTest`, `BrowserSessionPersistenceTest`, `PrivateSessionStateTest`, `ManifestParserTest`, `ArgumentBuilderTest`, `MetadataTagTest`)**: Pure JVM unit tests.

### 2. Items Requiring Device Checks (**ALL MARKED NOT RUN**)
- `FloatingDownloadBubble` rendering in `IDLE`, `MEDIA_DETECTED`, and `DRAG_HOVER` states.
- `DownloadQueueMainFragment.showSubFragmentSheet` opening Scheduled, Errored, Cancelled, Saved sub-sheets without `IllegalArgumentException`.
- Bubble position persistence across configuration change / screen rotation.
- Drag-and-drop URL onto `FloatingDownloadBubble` (`ACTION_DROP`) opening download sheet.
- Theme palette rendering across all 7 Material palettes in light and dark mode.

### 3. Items With Neither Automated Unit Tests Nor Device Runs
- **Full instance `YTDLPUtil.getFromYTDL` cookie cleanup**: **NOT RUN** on JVM because `YTDLPUtil(context, commandTemplateDao)` requires Android `Context` (`PreferenceManager.getDefaultSharedPreferences`, `context.cacheDir`) and `RuntimeManager.getInstance()`, and no Android test dependency (Robolectric/Mockito) is permitted.
- **Haptic feedback (`vibrate()`)** on `FloatingDownloadBubble`: Verified by code inspection (only in `longPressRunnable` and `ACTION_DROP`); no Android `Vibrator` unit test or device run.
- **Long-press `removeCallbacks` timing**: Verified by code inspection; no Android `Handler` looper unit test or device run.
- **Dialog fragment navigation (`DetectedMediaBottomSheetDialog` -> `DownloadBottomSheetDialog` / `DownloadMultipleBottomSheetDialog`)**: Verified by code inspection; no FragmentScenario instrumentation test.
- **FormatUtil preset lookup (`getGenericVideoFormats` / `getGenericAudioFormats`)**: Verified by code inspection; requires Android `Resources` arrays.

---

## Step 0 (Phase 0): Baseline Path & Vanished Failures Audit

- **[CORRECTED]** Real test path located via `git ls-files`: `app/src/test/java/com/mediasaver/app/browser/BrowserStartPageTest.kt`.
- `git diff a0c36d4c HEAD -- app/src/test/java/com/mediasaver/app/browser/BrowserStartPageTest.kt` produces **empty output** (identical to `a0c36d4c`).
- **[CORRECTED]** Removed the unverified "Gradle daemon cache contamination" claim.
- Clean worktree run at commit `a0c36d4c` (`./gradlew :app:testGithubDebugUnitTest --continue`) exited with code `0` (**BUILD SUCCESSFUL**):

```
TestSuite                                                Tests Failures Errors Skipped Time 
---------                                                ----- -------- ------ ------- ---- 
com.deniscerri.ytdl.ArgumentBuilderTest                  15    0        0      0       0.048
com.mediasaver.app.browser.BrowserIntegrationTest        2     0        0      0       0.006
com.mediasaver.app.browser.BrowserSessionPersistenceTest 16    0        0      0       0.023
com.mediasaver.app.browser.BrowserStartPageTest          17    0        0      0       0.01 
com.mediasaver.app.browser.ManifestParserTest            3     0        0      0       0.045
com.mediasaver.app.browser.PageMediaResolverTest         22    0        0      0       0.033
com.mediasaver.app.browser.PrivateSessionStateTest       17    0        0      0       0.01 
com.mediasaver.app.ExampleUnitTest                       1     0        0      0       0.001
com.mediasaver.app.MetadataTagTest                       14    0        0      0       0.182
```
Baseline total at `a0c36d4c`: **107 tests, 0 failures, 0 errors**. The earlier reported `BrowserStartPageTest` failures could not be reproduced on `a0c36d4c`.

---

## Step 1 (Phase 1): Tests That Call Real Code & XML Test Totals

- **[CORRECTED]** Rewrote `PageMediaResolverTest` 21st-submission and 200-burst tests to call `resolveCandidate(...)` directly on a real `PageMediaResolver` instance, and deleted all copied `>= MAX_CANDIDATES_PER_PAGE` logic from `PageMediaResolverTest.kt`.
  - Calling the real `PageMediaResolver` exposed a double-counting bug (`resolvedCandidateUrls.size + candidateJobs.size` counted in-flight jobs twice, capping at 10 instead of 20), which was fixed in `PageMediaResolver.kt`.
- **`getFromYTDL` cookie-cleanup test**:
  - `YTDLPUtil.Companion.getFromYTDL(query, headers, tempDir, executeCommand)` is tested in `PageMediaResolverTest.kt` with a failing command and asserts temp file deletion.
  - Full instance `YTDLPUtil.getFromYTDL(query, searchEngine, headers, singleItem, resultsGenerated)` is **NOT RUN** on JVM because it requires Android `Context` and `RuntimeManager` without Mockito/Robolectric.
- **Removed assertions diff (`git diff a0c36d4c HEAD -- app/src/test | Select-String '^-.*assert'`)**:
  - Only `-        assertEquals(50, MAX_CANDIDATES_PER_PAGE)` (deleted constant test; `MAX_CANDIDATES_PER_PAGE` was lowered from 50 to 20 per spec).
  - Note: Five `isErrorItem` test methods from `a0c36d4c` were updated to test `CandidateMediaResult.Success` / `CandidateMediaResult.Failure` after `ResultItem.isErrorItem` was removed in Phase 2.
- **[CORRECTED]** Summed `testsuite.tests` from `app/build/test-results/testGithubDebugUnitTest/*.xml`: **135** total (**134** excluding `ExampleUnitTest`), **0 failures, 0 errors**.

```
TestSuite                                                     Tests Failures Errors Skipped Time 
---------                                                     ----- -------- ------ ------- ---- 
com.deniscerri.ytdl.ArgumentBuilderTest                       15    0        0      0       0.007
com.mediasaver.app.browser.BrowserIntegrationTest             2     0        0      0       0.007
com.mediasaver.app.browser.BrowserSessionPersistenceTest      16    0        0      0       0.056
com.mediasaver.app.browser.BrowserStartPageTest               17    0        0      0       0.018
com.mediasaver.app.browser.BrowserViewModelBubblePositionTest 5     0        0      0       0.002
com.mediasaver.app.browser.FloatingDownloadBubbleTest         6     0        0      0       0.002
com.mediasaver.app.browser.ManifestParserTest                 3     0        0      0       0.093
com.mediasaver.app.browser.MultiSelectRoutingTest             6     0        0      0       0.009
com.mediasaver.app.browser.PageMediaResolverTest              33    0        0      0       1.329
com.mediasaver.app.browser.PrivateSessionStateTest            17    0        0      0       0.017
com.mediasaver.app.ExampleUnitTest                            1     0        0      0       0.0  
com.mediasaver.app.MetadataTagTest                            14    0        0      0       0.188
```

---

## Step 2 (Phase 2): Error Model (`CandidateMediaResult.Failure`)

- **[CORRECTED]** Removed `isErrorItem` and `id = -1` / `id < 0` from the entire browser candidate flow (`ResultItem.kt`, `PageMediaResolver.kt`, `DetectedMediaAdapter.kt`, `DetectedMediaBottomSheetDialog.kt`, `DownloadViewModel.kt`).
- `git grep -n -E "isErrorItem|id < 0" app/src/main` returns **0 matches** (exit code 1).
- **[CORRECTED]** Replaced the `IllegalArgumentException` throw in `DownloadViewModel.createDownloadItemFromResult` with a non-throwing `CandidateMediaResult.toDownloadItem` returning `Result<DownloadItem>`. `DetectedMediaBottomSheetDialog` shows a `Toast` message on failure and never throws from a coroutine.
- Verified by unit test using a fake `DownloadViewModel` queue: `CandidateMediaResult.Failure` returns `Result.failure` and never invokes `queueDownloads`.

---

## Step 3 (Phase 3): Home Regression Audit

- **[CORRECTED]** Removed the false "Zero changes to Home" claim.
- Changes affecting Home's download arguments since `a0c36d4c`:
  1. `app/src/main/res/xml/downloading_preferences.xml`: `concurrent_fragments` default changed from `"1"` to `"8"` (applied to both Home and Browser downloads via `YTDLPUtil`).
  2. `app/src/main/java/com/mediasaver/app/util/extractors/ytdlp/YTDLPUtil.kt`: `getFromYTDL` cookie temp file scoping & `finally` cleanup (only active when `headers` contains `Cookie`; Home passes `headers = null`).
  3. `app/src/main/java/com/mediasaver/app/core/RuntimeManager.kt`: `aria2c:-x16 -s16 -k1M -c --no-conf --ca-certificate=...` when `libaria2c.so` is enabled.
- `DECISIONS.md` Item 8 (`Speed changes (concurrent fragments default 8, aria2c args, DownloadWorker timing)`) has `Status: APPROVED`, so these shared pipeline changes are retained and documented here.

---

## Step 4 (Phase 4): Connection Cap Visibility (**BLOCKED / REVERTED**)

- **[CORRECTED]** Exact text in `DECISIONS.md`:
  ```markdown
  ## 10. Connection cap (concurrent downloads × fragments × aria2c connections)
  Value: 256
  Note: With the fragments slider at 25 and aria2c on, the maximum is 1600.
  ```
- Because Item 10 has **no `Status: APPROVED` line**, it is **BLOCKED**.
- Per Phase 4 rules, `calculateEffectiveFragments` and the `256` cap constants have been **reverted** from `YTDLPUtil.kt` and `ArgumentBuilderTest.kt` / `PageMediaResolverTest.kt`.

---

## Step 5 (Phase 5): Haptics (`FloatingDownloadBubble.kt`)

- `FloatingDownloadBubble.kt` contains `vibrate()` calls at **only two call sites**:
  - Line 86: inside `longPressRunnable` (`if (!isDragging) { vibrate(); ... }`)
  - Line 154: inside `DragEvent.ACTION_DROP -> { vibrate(); ... }`
- Zero other `vibrate()` call sites exist in `FloatingDownloadBubble.kt`.

---

## Step 6 (Phase 6): Multi-Select Presets

- **[CORRECTED]** `DetectedMediaBottomSheetDialog.kt` previously hardcoded `Triple(DownloadType.audio, "best", "mp3")` (differing from Home's `R.array.audio_formats_values[0]` = `"ba"`) and hardcoded `"1080p_MediaSavergeneric"` / `"mp4"`.
- Updated `DetectedMediaBottomSheetDialog.kt` to resolve presets from Home's exact source: `FormatUtil(requireContext()).getGenericVideoFormats(resources)` and `FormatUtil(requireContext()).getGenericAudioFormats(resources)` (backed by `R.array.video_formats_values` and `R.array.audio_formats_values`).

---

## Step 7 (Phase 7): Cookie Policy Tradeoff

- Policy kept unchanged (exact host match: `URI(query).host == URI(pageUrl).host`).
- **Cases where authenticated media on another host receives no cookies:**
  - Authenticated page on `example.com` embedding streams on `cdn.example.com` or `media.example.net`.
  - Video players hosted on `sub.domain.com` fetching HLS/DASH manifests from `edge-cdn.provider.net`.
  - Any cross-subdomain or third-party CDN stream requiring session cookies from the parent page's domain.
- Added `DECISIONS.md` Item 13 (`Cookie policy: exact host match vs registrable-domain matching`) with empty `Status:` for user decision.

---

## Step 8 (Phase 8): `applicationId` & `CONTRIBUTING.MD`

- `git show main:app/build.gradle | Select-String applicationId` output:
  `        applicationId "com.deniscerri.ytdl"`
- Branch `feature/browser-snaptube` `app/build.gradle:48`:
  `        applicationId "com.mediasaver.app"`
- `DECISIONS.md` Item 12: `Status: CHANGE`.
- **Upgrade impact:** Android PackageManager treats `com.mediasaver.app` as a separate application from `com.deniscerri.ytdl`. Existing users cannot upgrade in-place and will not inherit their local Room database (version 29) or SharedPreferences unless they export/restore a backup.
- `demo/`: Not included in `settings.gradle` (`:common`, `:app`, `:library`, `:ffmpeg` only); `DECISIONS.md` Item 11: `Status: KEEP`.
- `CONTRIBUTING.MD` (line 14):
  > "YTDLnis is and will remain a simple GUI for yt-dlp, providing most of the functionality of yt-dlp as is, without modifications. Thus, we will not take requests for features that yt-dlp does not support."

---

## Device & Functional Checklist

| Item | Status | Notes |
|---|---|---|
| FloatingDownloadBubble draws in IDLE, MEDIA_DETECTED, DRAG_HOVER | **NOT RUN** | No attached Android device in environment. |
| DownloadQueueMainFragment showSubFragmentSheet opens without IllegalArgumentException | **NOT RUN** | No attached Android device in environment. |
| Bubble position persists across screen rotation | **NOT RUN** | No attached Android device in environment. |
| Dropping candidate URL onto bubble triggers download sheet | **NOT RUN** | No attached Android device in environment. |
| Theme palette compatibility across all 7 styles in light/dark mode | **NOT RUN** | No attached Android device in environment. |
