# MediaSaver — Final Verification & Cleanup Report

- **Branch**: `goal/clean-and-verified` (created from `fix/critical-audit-phase-a` `33f22d37`, not pushed)
- **Static Gate Output**: `docs/run/final-static-gate.txt`
- **Loop Log**: `docs/run/LOOP_LOG.md`

---

## 1. Commits on `goal/clean-and-verified`

### Phase A Critical Audit Fixes (inherited from `fix/critical-audit-phase-a`)
1. `283d493f` — `fix(CORE-05): add -- delimiter before yt-dlp URLs to block argument injection`
2. `4d76d73c` — `fix(MAN-01): remove bogus ACTION_OPEN_DOCUMENT uses-permission`
3. `f2a1b5c5` — `fix(CORE-03): clamp available download slots to zero to prevent take() crash`
4. `3150678b` — `fix(CORE-07): migrate legacy YTDLnisDatabase to MediaSaverDatabase on cold start`
5. `5f798539` — `fix(BLD-01): sign release builds from keystore.properties and verify in CI`
6. `33f22d37` — `fix(SEC-09): pin third-party actions to SHAs and move secrets to env`

### Browser, Audit Review, Consolidation & Hygiene Commits
7. `bea3350f` — `fix(browser): detect media for all supported sites via the shared Home pipeline`
8. `686b79e4` — `docs(audit): add Phase A review (11-phase-a-review.md)`
9. `5e9e3a36` — `chore(cleanup): remove verified dead download/log classes and unused Compose helper`
10. `006fd4f7` — `chore(repo): untrack .idea, .kotlin, and log files and update .gitignore`
11. `55986d8f` — `build(deps): remove unused dependencies, drop exomedia, and upgrade commons-io/commons-compress`
12. `f9846ede` — `chore(res): remove empty locales, duplicate values, unreferenced mipmaps, and enable MissingTranslation warning`
13. `7c5810be` — `fix(a11y): add accessibility descriptions, 48dp search target, and dynamic bubble label`
14. `891e5f9b` — `fix(i18n): localize hardcoded Toast strings in MainActivity, DownloadLogFragment, and FileUtil`
15. `af0f1f5d` — `refactor(ui): merge ScheduledDownloadAdapter into parameterized GenericDownloadAdapter`
16. `af1b727b` — `refactor(ui): consolidate Cancelled/Errored/Saved/Scheduled fragments into DownloadStatusListFragment`
17. `799aae02` — `chore(cleanup): remove dead commented-out code blocks (UI-05)`
18. `cf26a205` — `fix(security): harden WebView settings and restrict StartPageBridge to start page`

---

## 2. Static Gate & Lint Summary

Command:
```powershell
.\gradlew.bat :app:compileGithubDebugKotlin :app:testGithubDebugUnitTest :app:lintGithubRelease --no-daemon
```
- **Build Result**: `BUILD SUCCESSFUL in 8m 22s` (saved in `docs/run/final-static-gate.txt`)
- **Unit Tests**: **5,411** total, **5,411** passed, **0** failed, **0** skipped (including **5,159** parameterized `yt-dlp` `_TESTS` corpus tests and **5** `AllSitesSupportCorpusTest` behavioral tests).
- **Lint (`:app:lintGithubRelease`)**: **0 Errors**, **0 Fatal**, **1,379 Warnings**, **6 Hints**.
  - Top warning categories (non-blocking):
    - `MissingTranslation` (759): Re-enabled as warning as requested; community-translated locales do not translate every key.
    - `UseKtx` (101): Legacy Android SDK calls without KTX wrappers.
    - `UnusedResources` (92): Legacy/flavor resources retained to avoid breaking flavor builds.
    - `PrivateResource` (52), `SetTextI18n` (45), `AppLinkWarning` (33), `TypographyDashes` (32), `HardcodedText` (28), `GradleDependency` (23), `Untranslatable` (22), `InflateParams` (16), `DisableBaselineAlignment` (16), `NewerVersionAvailable` (14), `Overdraw` (14), `MissingOnRenderProcessGone` (13), `NotifyDataSetChanged` (12), `TypographyFractions` (10), `DrawAllocation` (9), `DefaultLocale` (7), `AlwaysShowAction` (7).

---

## 3. Device Scenario Matrix (`S01`–`S20`)

- **Device**: `AE9DCP3524200700` (`RBN-NX1 - 14`)
- **Install verification**: `adb install -r MediaSaver-1.0.0-arm64-v8a-debug-github.apk` succeeded (`versionCode=100000004`, `versionName=1.0.0`, `firstInstallTime=2026-12-04 18:22:40`, `lastUpdateTime=2026-12-04 19:35:15`, evidence: `docs/run/iter-01/device_info.txt`).

| Scenarios | Status | Evidence / Reason |
|---|---|---|
| `S01`–`S20` | `BLOCKED-DEVICE-LOCKED` | Device `AE9DCP3524200700` is at a secure lockscreen (`mDreamingLockscreen=true` after `wm dismiss-keyguard`). Interactive UI flows, downloads, playback, rotation/dark-mode/font-scale checks, and three consecutive fresh-launch runs require unlocking the device first. |

---

## 4. `BLOCKED-NEEDS-DECISION` & Deferred Items

1. **`MAN-02` / `SEC-08` (`MANAGE_EXTERNAL_STORAGE` vs `SECURITY.md`) — `BLOCKED-NEEDS-DECISION`**:
   - **Option A**: Keep `MANAGE_EXTERNAL_STORAGE` so users can write directly to arbitrary `/sdcard` paths on Android 11+, and update `SECURITY.md` to disclose it accurately.
   - **Option B**: Remove `MANAGE_EXTERNAL_STORAGE` (and restrict `WRITE_EXTERNAL_STORAGE` to `maxSdkVersion="29"`) and require SAF (`ACTION_OPEN_DOCUMENT_TREE`) on Android 11+.
2. **`SEC-06` (Runtime binary & APK update SHA-256 verification) — `BLOCKED-NEEDS-DECISION`**:
   - `PackageBase.kt`, `UpdateUtil.kt`, and `BgUtilsPoTokenGeneratorUtil.kt` still fetch binaries/APKs from `deniscerri/*` without digest pinning. Requires deciding the canonical MediaSaver release host/repo and checksum asset format (`.sha256` or GitHub API `digest`) for `Aria2c`, `FFmpeg`, `Python`, `Deno`, `NodeJS`, and app self-updates.
3. **`DUP-04` (`Gson` -> `kotlinx-serialization` consolidation) — Deferred**:
   - `Gson` is used in Room `Converters.kt`, backup/restore payloads, and `ExtractorSupportRegistry.kt`. Migrating without risking deserialization regressions in existing user Room DBs/backups should be paired with live backup/restore (`S16`) and DB migration (`S20`) device tests.
4. **Playback consolidation (`DUP-04`) — Completed**:
   - `com.devbrackets.android:exomedia:5.2.0` was removed (its 4 used vector drawables were copied into `res/drawable/`), leaving `androidx.media3` as the sole playback stack.

---

## Detect & Download Finalisation (2026-12-18, `feat/technology-integration`)

Scope: media detection and download path only — page load → `WebViewEngineImpl` →
`MediaDetector`/`PlayerConfigParser`/`ManifestParser` → `FloatingDownloadBubble` →
detected-media sheet → format selection (`DownloadBottomSheetDialog`) → shared
enqueue (`DownloadViewModel.queueDownloads`) → `DownloadWorker` → saved file.

### Changes

- Full trace written to `docs/redesign/DETECT_DOWNLOAD_TRACE.md`; no duplicate
  Browser enqueue path exists (guarded by `SharedEnqueuePathTest`).
- Bubble: 9-state model driven by new pure `BubbleStateResolver` from real engine
  flows; count badge; edge snap; persisted position; system-bar/gesture/IME insets;
  persisted enable/disable preference + overflow-menu alternative entry point.
- Sheet: file-size label hidden when the extractor reports no size; all other
  required fields/states were already implemented and code-verified.
- Download: primary button summarises the chosen configuration via new pure
  `DownloadSummaryFormatter` ("Download · 1080p 30fps H.264 MP4"); live phase labels
  (merging/converting/saving/waiting) come from real yt-dlp output lines via new
  pure `DownloadPhaseResolver` — no timers.
- Strings added in EN/FR/AR (`scan_failed`, `resolving_media`, bubble/menu/phase
  labels); FR `resolving_media` gap fixed.
- New unit tests: `BubbleStateResolverTest`, `DownloadPhaseResolverTest`,
  `DownloadSummaryFormatterTest`, `BrowserCandidateAggregatorTest`,
  `SharedEnqueuePathTest` — all green.

### Verification (evidence: `docs/run/detect-download-verify-2026-12-18.txt`)

| Gate | Result |
|---|---|
| `compileGithubDebugKotlin` | BUILD SUCCESSFUL |
| `testGithubDebugUnitTest` | BUILD SUCCESSFUL — 0 failures |
| `lintGithubRelease` | BUILD SUCCESSFUL — 0 errors, warnings only |
| `assembleGithubDebug` + `assembleFossDebug` + `assembleIzzyDebug` | BUILD SUCCESSFUL — APKs emitted for all three flavors |
| `adb devices -l` | **no device connected — device verification not performed** |

Device matrix (`docs/redesign/DEVICE_TEST_MATRIX.md`): all 12 scenarios
NOT PERFORMED — no hardware available; nothing claimed as passed.
Open issues: `docs/redesign/REMAINING_ISSUES.md`.
Details: `docs/redesign/IMPLEMENTATION_LOG.md` (2026-12-18 entry).
