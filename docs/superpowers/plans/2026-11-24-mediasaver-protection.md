# MediaSaver Browser Protection and Genuine Media Detection Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Replace the browser's extension-limited WebView path with a GeckoView-backed browser that blocks known ads and shows only high-confidence, playable video candidates.

**Architecture:** Add GeckoView behind `BrowserEngine`, preserve MediaSaver's page extraction and download manager, and use a bundled uBlock Origin WebExtension for request and cosmetic filtering. Add local protection/list controls and a deterministic Kotlin media classifier that gates all DOM, network, manifest, and extractor candidates before resolution or display.

**Tech Stack:** Kotlin/JVM 17, Android minSdk 24 / compileSdk 36, GeckoView `org.mozilla.geckoview:geckoview:160.0.20261116130455`, uBlock Origin `1.77.0`, EasyList/EasyPrivacy, AndroidX Room, WorkManager `2.11.0`, OkHttp `5.3.2`, JUnit 4, AndroidX instrumentation.

**Spec:** `docs/superpowers/specs/2026-11-24-mediasaver-protection-design.md`

## Global Constraints

- Record approval and name `org.mozilla.geckoview:geckoview:160.0.20261116130455` plus its exact transitive dependency graph in `DECISIONS.md` before adding the dependency; do not add another dependency without an explicit decision entry.
- Keep the main application database at version 29 and do not change Home behavior; the separate browser database may be migrated only with a tested migration.
- Ad blocking and video-ad filtering are on by default in balanced mode; strict mode is opt-in. Balanced applies EasyList/EasyPrivacy with their exceptions; strict additionally enables the bundled uBlock Origin default protection lists and stricter third-party cosmetic/network rules while preserving the explicit site whitelist. Uncertain media stays out of the verified-download list unless review mode is enabled.
- Keep request matching local and in-memory; never send visited URLs/history to list providers. Do not persist private-tab request or candidate logs, forward private cookies, weaken TLS validation, bypass authentication, or bypass DRM.
- Preserve the current tracked `CandidateMediaResult`/resolver/UI implementation as the starting tree. The only pre-existing modified path is `.gitignore`; do not change or stage it. Stage only explicitly listed phase files and never use broad staging.
- The previous task requires commit checkpoints before and after each phase. After the approved baseline checkpoint, commit only the paths belonging to each phase and record each hash.
- EasyList and EasyPrivacy ship with applicable license text and attribution; verify every packaged source file's license. Do not claim universal ad removal or zero site breakage.
- The browser replacement is gated on an exact-version device proof for extension installation, request blocking, cosmetic filtering, settings messaging, and private sessions. If the gate fails, stop and report instead of silently substituting a weaker implementation.

## Review Focus

- Same-host advertising and legitimate short videos can share URL/MIME signals; pin tests proving that duration and extension alone never decide the classification. (Task 5.)
- A failed, truncated, or oversized list update must not replace the last known-good rules; test atomic cache replacement and bounded reads. (Task 4.)
- Private-tab requests, page scripts, cookies, and candidate logs must not leak into regular tabs or persistent storage; test session isolation and cleanup. (Tasks 1–2 and 7.)
- Malformed HLS/DASH metadata and DRM markers must not crash parsing, rewrite playback, or expose ad segments as videos; test malformed and protected fixtures. (Task 5.)
- Blocked or uncertain candidates must never reach `PageMediaResolver` or download conversion; test the resolver and `CandidateMediaResult` boundary. (Tasks 5–6.)

---

### Task 0: Establish the Current-Tree Baseline and Decision Gate

**Files:**
- Read: `DECISIONS.md`
- Read: `.gitignore` status only to confirm the pre-existing modification remains untouched.

**Interfaces:**
- Consumes: the current checkout, including the tracked sealed `CandidateMediaResult` migration.
- Produces: a recorded baseline proving whether the current tree is safe to extend.

- [ ] **Step 1: Run all three debug assemblies serially**

Run in PowerShell:

```powershell
.\gradlew.bat 'assembleGithubDebug' 'assembleFossDebug' 'assembleIzzyDebug' '--max-workers=1' '--console=plain'
```

Expected: `BUILD SUCCESSFUL`; preserve the raw log and note any pre-existing warning.

- [ ] **Step 2: Run all three unit-test suites serially**

Run:

```powershell
.\gradlew.bat 'testGithubDebugUnitTest' 'testFossDebugUnitTest' 'testIzzyDebugUnitTest' '--max-workers=1' '--console=plain'
```

Expected: all tasks succeed; record suite and package totals from XML reports. If a Home-related test fails, stop and report before feature work.

- [ ] **Step 3: Confirm decision entries before dependency work**

Update `DECISIONS.md` to approve item 16 (extractor-sourced metadata display/accuracy), item 15 (request-level ad blocking), and name GeckoView `org.mozilla.geckoview:geckoview:160.0.20261116130455` plus its exact Gradle transitive graph. Keep item 13 (cookie-policy change) and item 14 (direct-file probe) blocked; retain the exact-host cookie rule and do not add a HEAD probe. Record that uBlock Origin is bundled rather than adding `adblock-rust`/JNI.

- [ ] **Step 4: Confirm the path-specific commit boundary**

Confirm `.gitignore` remains the only pre-existing modified path. Keep it unstaged; never use `git add .` or commit that unrelated edit.

- [ ] **Step 5: Record the clean baseline checkpoint**

After the baseline, decision entries, and plan are approved, commit only `DECISIONS.md`, `docs/superpowers/specs/2026-11-24-mediasaver-protection-design.md`, and `docs/superpowers/plans/2026-11-24-mediasaver-protection.md` before Task 1; record the full hash. Leave `.gitignore` unstaged.

### Task 1: Prove GeckoView and uBlock Origin Compatibility

**Files:**
- Modify: `settings.gradle`
- Modify: `app/build.gradle`
- Create: `app/src/main/assets/browser/extensions/ublock/` (official unpacked build from uBlock Origin `1.77.0`; include its license, tag, source commit, and attribution)
- Create: `app/src/androidTest/java/com/mediasaver/app/browser/engine/GeckoViewProtectionProofTest.kt`
- Create: `app/src/androidTest/java/com/mediasaver/app/browser/engine/GeckoViewProtectionTestPage.kt` (local loopback fixture server)
- Create: `app/src/main/assets/browser/filters/easylist.txt`
- Create: `app/src/main/assets/browser/filters/easyprivacy.txt`
- Create: `app/src/main/assets/browser/filters/NOTICE.txt` (exact applicable license text and attribution)

**Interfaces:**
- Consumes: the approved dependency decision from Task 0.
- Produces: proof that GeckoView `160.0.20261116130455` supports a built-in uBlock Origin extension, synchronously blocks a test request, runs a cosmetic rule, accepts a native settings message and local filter-list update, and supports a private session on minSdk 24 while sharing global protection rules.

- [ ] **Step 1: Add the approved GeckoView dependency and test scaffold**

Add Mozilla's Maven repository and `org.mozilla.geckoview:geckoview:160.0.20261116130455`. Run the app dependency report and confirm the resolved graph matches item 15, including the approved Media3 `1.11.1` upgrade, and resolves for all four configured ABIs before adding engine code.

- [ ] **Step 2: Add instrumentation tests for the compatibility gate**

Test `easyListKnownHostIsBlockedAndUnlistedHostPasses`, `blockingDisabledPassesMatchingRequest`, `cosmeticRuleChangesFixturePage`, `nativeMessageChangesProtectionSetting`, `updatedFilterListAppliesWithoutReload`, and `privateSessionSharesGlobalRulesButKeepsTabLogsIsolated`. Serve all requests from a loopback fixture; assert blocked-request count and content markers.

- [ ] **Step 3: Run the tests to verify the gate is not yet satisfied**

Run:

```powershell
.\gradlew.bat 'connectedGithubDebugAndroidTest' '--console=plain'
```

Expected before implementation: tests fail because GeckoView/extension integration is absent. If ADB/device is unavailable, record that the runtime gate is unverified; do not treat compilation as a pass.

- [ ] **Step 4: Add and pin the official extension and filter assets**

Verify uBlock Origin `1.77.0` source commit and exact licenses, record them in `DECISIONS.md`, then package the reviewed unpacked build with EasyList and EasyPrivacy snapshots and exact notices. Do not package a signed desktop `.xpi` as the built-in extension.

- [ ] **Step 5: Implement only the proof runtime and extension bridge**

Create the minimal Gecko runtime/session fixture and extension registration/message adapter required by the tests, using GeckoView 160's `installBuiltIn` API. Keep request callbacks on the extension's in-memory path; do not wait for app network or disk work during a request.

- [ ] **Step 6: Run the compatibility gate and all flavor assemblies**

Run:

```powershell
.\gradlew.bat 'connectedGithubDebugAndroidTest' '--console=plain'
.\gradlew.bat 'assembleGithubDebug' 'assembleFossDebug' 'assembleIzzyDebug' '--max-workers=1' '--console=plain'
```

Expected: all six extension assertions pass and all configured debug flavors build. If the gate fails, stop here and report the unsupported API/package path; do not proceed with the engine replacement.

- [ ] **Step 7: Commit the verified proof phase**

Commit only this task's dependency, assets, proof adapter, and tests; record the commit hash.

### Task 2: Replace the WebView Engine and Preserve Tab Lifecycles

**Files:**
- Modify: `app/src/main/java/com/mediasaver/app/browser/engine/BrowserEngine.kt`
- Create: `app/src/main/java/com/mediasaver/app/browser/engine/GeckoViewEngineImpl.kt`
- Modify: `app/src/main/java/com/mediasaver/app/browser/engine/BrowserTabManager.kt`
- Modify: `app/src/main/java/com/mediasaver/app/browser/ui/BrowserFragment.kt`
- Modify: `app/src/main/java/com/mediasaver/app/browser/ui/TabSwitcherBottomSheetDialog.kt`
- Modify: `app/src/main/java/com/mediasaver/app/App.kt`
- Modify: `app/src/main/AndroidManifest.xml` only if the proven GeckoView private-session design requires it
- Modify: `app/src/test/java/com/deniscerri/ytdl/browser/BrowserSessionPersistenceTest.kt`
- Create: `app/src/androidTest/java/com/mediasaver/app/browser/engine/GeckoViewEngineLifecycleTest.kt`

**Interfaces:**
- Consumes: Task 1's proven Gecko runtime and extension controller.
- Produces: `GeckoViewEngineImpl : BrowserEngine`, one `GeckoSession` per tab, a shared runtime where supported, page messaging through the built-in extension, and private session cleanup.

- [ ] **Step 1: Add failing lifecycle tests**

Test `tabViewReattachesWithoutReload`, `navigationStateTracksBackAndReload`, `closingTabClosesItsSession`, and `privateTabSharesGlobalPolicyButDoesNotPersistTabData`. Retain the current tab count limit and tab selection semantics.

- [ ] **Step 2: Run the lifecycle tests and verify failure**

Run:

```powershell
.\gradlew.bat 'connectedGithubDebugAndroidTest' '-Pandroid.testInstrumentationRunnerArguments.class=com.mediasaver.app.browser.engine.GeckoViewEngineLifecycleTest' '--console=plain'
```

Expected: the new engine lifecycle tests fail before the Gecko-backed implementation exists.

- [ ] **Step 3: Implement GeckoView navigation and view lifecycle**

Implement the existing `BrowserEngine` contract with GeckoView delegates for URL/title/progress/security/back state. Route link/media scripts and start-page messaging through the built-in extension/native-message channel; do not depend on unsupported arbitrary embedder JavaScript evaluation.

- [ ] **Step 4: Switch `BrowserTabManager` and app lifecycle**

Create one session per tab, preserve attach/detach across `BrowserFragment` view recreation, close sessions on tab removal, isolate private browsing, and remove WebView-specific startup/profile cleanup only after GeckoView cleanup tests pass. Rename `attachWebView`/`detachWebView` to engine-neutral names if call sites are migrated together.

- [ ] **Step 5: Run lifecycle and existing browser regression tests**

Run:

```powershell
.\gradlew.bat 'connectedGithubDebugAndroidTest' '-Pandroid.testInstrumentationRunnerArguments.class=com.mediasaver.app.browser.engine.GeckoViewEngineLifecycleTest' '--console=plain'
.\gradlew.bat 'testGithubDebugUnitTest' '--console=plain'
```

Expected: start-page, session persistence, back navigation, and private-tab tests pass without changes to Home or the download pipeline.

- [ ] **Step 6: Commit the engine phase**

Commit only engine/session and test paths; record the hash.

### Task 3: Add Protection Settings and Per-Site Controls

**Files:**
- Create: `app/src/main/java/com/mediasaver/app/browser/protection/BrowserProtectionSettings.kt`
- Create: `app/src/main/java/com/mediasaver/app/browser/protection/BrowserProtectionSettingsStore.kt`
- Create: `app/src/main/java/com/mediasaver/app/browser/protection/BlockedRequest.kt`
- Modify: `app/src/main/java/com/mediasaver/app/browser/data/BrowserSiteRuleEntity.kt`
- Modify: `app/src/main/java/com/mediasaver/app/browser/data/BrowserDao.kt`
- Modify: `app/src/main/java/com/mediasaver/app/browser/data/BrowserDatabase.kt`
- Modify: `app/src/main/java/com/mediasaver/app/browser/data/BrowserRepository.kt`
- Create: `app/src/main/java/com/mediasaver/app/browser/protection/ProtectionExtensionController.kt`
- Create: `app/src/test/java/com/mediasaver/app/browser/protection/BrowserProtectionSettingsStoreTest.kt`
- Create: `app/src/androidTest/java/com/mediasaver/app/browser/data/BrowserDatabaseMigrationTest.kt`

**Interfaces:**
- Consumes: Task 1's native extension messaging and Task 2's Gecko session/runtime controller.
- Produces: `BrowserProtectionSettings(adBlockingEnabled, videoAdFilteringEnabled, automaticUpdatesEnabled, mode)` with defaults `true`, `true`, `true`, and `BALANCED`; per-origin whitelist; and bounded in-memory `StateFlow<List<BlockedRequest>>`.

- [ ] **Step 1: Add tests for defaults, mode, whitelist, and private isolation**

Test `newInstallEnablesBalancedProtection`, `strictModeIsOptIn`, `whitelistNormalizesOnlyHttpOrigin`, and `privateTabDoesNotPersistBlockedRequestLog`. Add a Room v1-to-v2 migration test if the site-rule schema is extended.

- [ ] **Step 2: Run tests to verify failure**

Run the targeted JVM test class and Android migration test. Expected: the new settings API/migration assertions fail before implementation.

```powershell
.\gradlew.bat 'testGithubDebugUnitTest' '--tests' 'com.mediasaver.app.browser.protection.BrowserProtectionSettingsStoreTest' '--console=plain'
.\gradlew.bat 'connectedGithubDebugAndroidTest' '-Pandroid.testInstrumentationRunnerArguments.class=com.mediasaver.app.browser.data.BrowserDatabaseMigrationTest' '--console=plain'
```

- [ ] **Step 3: Implement settings persistence and extension synchronization**

Persist global switches locally, store only per-site origin overrides in the browser database, and send changes to the extension over the verified message bridge. Bound blocked-request logs in memory; never write private-tab entries.

- [ ] **Step 4: Run settings and migration tests**

Run the same two commands from Step 2. Expected: all defaults, origin normalization, upgrade preservation, and private-log non-persistence assertions pass.

### Task 4: Implement Filter-List Management and Updates

**Files:**
- Create: `app/src/main/java/com/mediasaver/app/browser/protection/FilterList.kt`
- Create: `app/src/main/java/com/mediasaver/app/browser/protection/FilterListRepository.kt`
- Create: `app/src/main/java/com/mediasaver/app/browser/protection/FilterListUpdateWorker.kt`
- Modify: `app/src/main/java/com/mediasaver/app/browser/protection/ProtectionExtensionController.kt`
- Modify: `app/src/main/assets/browser/filters/easylist.txt`
- Modify: `app/src/main/assets/browser/filters/easyprivacy.txt`
- Modify: `app/src/main/assets/browser/filters/NOTICE.txt`
- Create: `app/src/test/java/com/mediasaver/app/browser/protection/FilterListRepositoryTest.kt`
- Create: `app/src/test/resources/browser/filters/valid-list.txt`

**Interfaces:**
- Consumes: Task 3's settings and extension controller.
- Produces: `FilterListRepository.listState(): Flow<List<FilterList>>`, `suspend fun updateList(id: String): Result<FilterList>`, and an idempotent WorkManager update job that validates bounded HTTPS responses before notifying the extension.

- [ ] **Step 1: Add fake-transport tests**

Test `bundledListsLoadOffline`, `successfulUpdateReplacesCachedListAtomically`, `failedUpdateRetainsLastKnownGoodList`, `oversizedResponseIsRejected`, and `disabledListIsNotApplied`. Inject a fake transport; do not add a test networking dependency.

- [ ] **Step 2: Run the repository tests to verify failure**

Run the targeted test:

```powershell
.\gradlew.bat 'testGithubDebugUnitTest' '--tests' 'com.mediasaver.app.browser.protection.FilterListRepositoryTest' '--console=plain'
```

Expected: tests fail before the repository/worker exists.

- [ ] **Step 3: Implement local list snapshots, updates, and license notices**

Use the official EasyList and EasyPrivacy sources; bundle reviewed baseline snapshots, keep update cache in app-private storage, cap response bytes, validate list identity/content, and swap the file only after validation. Copy the exact applicable license text and author attribution into the shipped notice. Send only updated list/config data to the extension; never include browsing URLs/history.

- [ ] **Step 4: Implement the WorkManager trigger and update status**

Schedule an idempotent update according to the auto-update preference; a network failure must leave the bundled/cached list active. Surface last success/failure and allow a user-triggered update.

- [ ] **Step 5: Run filter-list tests and validate extension consumption**

Run:

```powershell
.\gradlew.bat 'testGithubDebugUnitTest' '--tests' 'com.mediasaver.app.browser.protection.FilterListRepositoryTest' '--console=plain'
.\gradlew.bat 'connectedGithubDebugAndroidTest' '-Pandroid.testInstrumentationRunnerArguments.class=com.mediasaver.app.browser.engine.GeckoViewProtectionProofTest' '--console=plain'
```

Expected: repository tests pass and the device proof confirms the updated local rule becomes effective without a page reload or UI-thread work.

- [ ] **Step 6: Commit the filter-list phase**

Commit list assets, notices, worker, repository, extension sync, and tests; record the hash.

### Task 5: Build the Confidence-Scored Media and Manifest Classifier

**Files:**
- Create: `app/src/main/java/com/mediasaver/app/browser/model/MediaCandidateEvidence.kt`
- Create: `app/src/main/java/com/mediasaver/app/browser/model/MediaClassification.kt`
- Create: `app/src/main/java/com/mediasaver/app/browser/model/MediaFileSize.kt`
- Create: `app/src/main/java/com/mediasaver/app/browser/detection/MediaClassifier.kt`
- Modify: `app/src/main/java/com/mediasaver/app/browser/detection/ManifestParser.kt`
- Modify: `app/src/main/java/com/mediasaver/app/browser/model/CandidateMediaResult.kt`
- Modify: `app/src/test/java/com/deniscerri/ytdl/browser/ManifestParserTest.kt`
- Create: `app/src/test/java/com/deniscerri/ytdl/browser/MediaClassifierTest.kt`
- Create: `app/src/test/resources/browser/media-candidates.json`

**Interfaces:**
- Consumes: Task 3's site settings and Task 4's locally available filter verdicts; existing `DetectedMedia`, `ResultItem`, `CandidateMediaResult`, and `ManifestParser` data.
- Produces: `MediaClassifier.classify(evidence: MediaCandidateEvidence): MediaClassification`, with `decision` (`GENUINE`, `AD`, `UNCERTAIN`), score `0..100`, and reason codes. `HIGH_CONFIDENCE_THRESHOLD` starts at 80; only `GENUINE` at/above threshold may proceed by default. `MediaFileSize` carries bytes plus `EXACT`, `APPROX`, or `UNKNOWN`; compound sizes are exact only when every part is exact, approximate when all parts are known but at least one is approximate, and unknown if any part is unknown.

- [ ] **Step 1: Add fixture-based failing classifier tests**

Cover a supported extractor result, a page-associated `<video>`, a legitimate short video, multiple videos, same-host ad/content, known ad-rule match, VAST/VMAP/tracking URL, third-party promotion, audio-only media, thumbnail, invalid/unplayable URL, DRM, and ambiguous media. Add fixed extractor JSON fixtures for exact size, approximate-only size, mixed compound size, and no size. Assert that extension/MIME/duration alone never returns `GENUINE` and approximate/unknown sizes are never represented as exact.

- [ ] **Step 2: Add failing HLS/DASH marker tests**

Cover HLS `EXT-X-DATERANGE` interstitial/SCTE-35/cue-out/cue-in markers, DASH ad-marked period/event descriptors, normal periods, DRM, malformed input, and secure XML parsing with external entities disabled. Assert manifests remain unchanged and ad segments are not standalone candidates.

- [ ] **Step 3: Run classifier and manifest tests to verify failure**

Run the two targeted JVM test classes:

```powershell
.\gradlew.bat 'testGithubDebugUnitTest' '--tests' 'com.mediasaver.app.browser.MediaClassifierTest' '--console=plain'
.\gradlew.bat 'testGithubDebugUnitTest' '--tests' 'com.mediasaver.app.browser.ManifestParserTest' '--console=plain'
```

Expected: new model/parser behavior is absent and the new assertions fail.

- [ ] **Step 4: Implement deterministic scoring and hard vetoes**

Use multiple independent positive/negative signals; preserve reason codes for review/debug mode. Hard-reject audio-only, pixel/thumbnail, invalid, DRM, and confidently identified advertising resources. Do not hard-reject a short duration by itself; keep uncertain media hidden.

- [ ] **Step 5: Extend HLS/DASH inspection without rewriting playback**

Parse supported ad markers and DRM metadata; do not strip periods/segments or expose transport segments as videos. Preserve existing manifest variant/resolution behavior.

- [ ] **Step 6: Run classifier, manifest, and existing resolver tests**

Run the same two targeted commands from Step 3. Expected: fixed-fixture tests pass, existing normal HLS/DASH/DRM tests remain green, and malformed manifests fail closed without crashing.

### Task 6: Gate Detection and Download UI on Classification

**Files:**
- Modify: `app/src/main/java/com/mediasaver/app/browser/detection/MediaDetector.kt`
- Modify: `app/src/main/java/com/mediasaver/app/browser/engine/GeckoViewEngineImpl.kt`
- Modify: `app/src/main/java/com/mediasaver/app/browser/resolve/PageMediaResolver.kt`
- Modify: `app/src/main/java/com/mediasaver/app/database/repository/ResultRepository.kt`
- Modify: `app/src/main/java/com/mediasaver/app/util/extractors/ytdlp/YTDLPUtil.kt`
- Modify: `app/src/main/java/com/mediasaver/app/browser/model/CandidateMediaResult.kt`
- Modify: `app/src/main/java/com/mediasaver/app/browser/ui/DetectedMediaBottomSheetDialog.kt`
- Modify: `app/src/main/java/com/mediasaver/app/browser/ui/DetectedMediaAdapter.kt`
- Modify: `app/src/main/res/layout/item_browser_detected_media.xml`
- Create: `app/src/main/java/com/mediasaver/app/browser/ui/BrowserProtectionSettingsBottomSheetDialog.kt`
- Create: `app/src/main/res/layout/dialog_browser_protection_settings.xml`
- Create: `app/src/main/java/com/mediasaver/app/browser/ui/BlockedRequestsAdapter.kt`
- Modify: `app/src/main/res/layout/fragment_browser.xml` only if an existing anchor requires it
- Modify: `app/src/main/res/values/strings.xml`
- Modify: `app/src/main/java/com/mediasaver/app/browser/ui/BrowserFragment.kt`
- Create: `app/src/test/java/com/mediasaver/app/browser/ui/CandidateDisplayPolicyTest.kt`
- Create: `app/src/test/java/com/mediasaver/app/browser/PageMetadataRequestTest.kt`

**Interfaces:**
- Consumes: Tasks 2–5 extension event, settings, filter list, and classifier APIs.
- Produces: `ResultRepository.getResultsFromSource(..., metadataOnly: Boolean = false)`; when true, it routes through existing `YTDLPUtil` with `-J --no-playlist` and does not change ordinary Home extractor selection. Also produces one candidate flow in which `CandidateMediaResult.Success` contains only verified candidates by default, `CandidateMediaResult.Uncertain` is non-downloadable and hidden unless review mode is enabled, and `Failure` cannot reach download conversion. Display available title, resolution, format, duration, thumbnail, and exact/approx/unknown size (`~` for approximate, `-` for unknown).

- [ ] **Step 1: Add failing resolver/display boundary tests**

Test `browserMetadataUsesYtDlpSingleJsonNoPlaylist`, `normalHomeSearchKeepsConfiguredExtractor`, `blockedRequestNeverCallsPageMediaResolver`, `uncertainCandidateHiddenByDefault`, `reviewModeShowsUncertainWithReasons`, `uncertainCandidateCannotBecomeDownloadItem`, `failureCannotBecomeDownloadItem`, `audioOnlyCandidateNeverAppearsAsVideo`, `rawDetectedLinkIsNotAutomaticallySuccess`, and `verifiedRowShowsAvailableMetadataAndHonestSizeLabel`.

- [ ] **Step 2: Run the targeted tests to verify failure**

Run:

```powershell
.\gradlew.bat 'testGithubDebugUnitTest' '--tests' 'com.mediasaver.app.browser.ui.CandidateDisplayPolicyTest' '--console=plain'
```

Expected: raw detected links and/or unclassified results currently bypass the intended confidence policy, and new assertions fail.

- [ ] **Step 3: Classify before resolution and preserve sealed failure handling**

Feed extension DOM/network events, supported extractor results, and manifests through `MediaClassifier` before calling `PageMediaResolver`. Route browser metadata through `getResultsFromSource(..., metadataOnly = true)`; the existing shared `YTDLPUtil` builder must emit `-J --no-playlist` for these URL requests while ordinary Home calls remain unchanged. A blocked request must never reach the sniffer/resolver; only high-confidence playable video becomes `Success`; uncertain evidence becomes a non-downloadable `Uncertain` result.

- [ ] **Step 4: Add protection controls and request/candidate review surfaces**

Add the existing browser overflow action for protection settings; expose on/off, video-ad filtering, auto-update, list state/update, balanced/strict, per-site whitelist, bounded blocked-request history, detected genuine candidates, and an explicit uncertain-review path. Show title, resolution, format, duration, thumbnail, and size only when extractor metadata provides them; prefix approximate sizes with `~` and display `-` for unknown. User-triggered incorrect-block reporting must remain local or use an explicit share action; do not send browsing data to a service.

- [ ] **Step 5: Run display, resolver, and download regression tests**

Run:

```powershell
.\gradlew.bat 'testGithubDebugUnitTest' '--tests' 'com.mediasaver.app.browser.ui.CandidateDisplayPolicyTest' '--console=plain'
```

Expected: ordinary verified candidates still route through the same download dialogs/manager; uncertain, ad, failed, audio-only, and thumbnail entries cannot queue downloads.

- [ ] **Step 6: Commit the candidate/UI integration phase**

Commit only classifier integration/UI/resources and their tests; record the hash.

### Task 7: End-to-End Validation and Phase Report

**Files:**
- Modify: `app/src/androidTest/java/com/mediasaver/app/browser/engine/GeckoViewProtectionProofTest.kt`
- Create: `app/src/androidTest/java/com/mediasaver/app/browser/MediaDetectionCompatibilityTest.kt`
- Modify: existing browser integration/session tests as needed
- Create: `docs/superpowers/reports/2026-11-24-mediasaver-protection-validation.md`

**Interfaces:**
- Consumes: completed engine, extension, list, classifier, manifest, and UI integration.
- Produces: reproducible build/test totals, per-scenario blocked-request and verified-candidate counts, compatibility notes, blocked items/reasons, and phase commit hashes.

- [ ] **Step 1: Run all flavor builds and serial unit tests**

Run:

```powershell
.\gradlew.bat 'assembleGithubDebug' 'assembleFossDebug' 'assembleIzzyDebug' '--max-workers=1' '--console=plain'
.\gradlew.bat 'testGithubDebugUnitTest' 'testFossDebugUnitTest' 'testIzzyDebugUnitTest' '--max-workers=1' '--console=plain'
```

Expected: all succeed; record raw output and test totals. Diagnose and fix failures caused by this work; do not weaken/delete tests.

- [ ] **Step 2: Run the device matrix with protection off and on**

Check normal HTML5, legitimate short video, multiple videos, HLS, DASH, pre-roll/mid-roll, banner/popup, dynamic insertion, third-party player, same-host ads/content, redirect behavior, and cross-host cookie isolation; include one ad-heavy page with protection toggled off/on. Record blocked-request and verified-candidate counts for both modes, plus playback/layout breakage. If no device is attached, mark `NOT RUN` with the exact ADB/device blocker.

- [ ] **Step 3: Audit safety and distribution**

Verify no private logs/cookies persist, no TLS validation was disabled, no DRM/authentication is bypassed, and EasyList/EasyPrivacy/uBlock Origin notices include exact licenses and attribution. Measure APK size changes for each flavor/ABI.

- [ ] **Step 4: Produce the final report and commit the final phase**

List all applied/blocked decision entries, output totals, phase hashes, device counts or `NOT RUN`, and sites with playback/layout regressions. Commit only the report and this phase's test changes; leave `.gitignore` untouched.