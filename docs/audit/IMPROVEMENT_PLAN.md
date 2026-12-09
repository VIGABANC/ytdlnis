# Prioritized Improvement & Upgrade Plan

> **Sequencing Principle**: Security, data-loss, and broken-release fixes first; each step is independently mergeable with passing `:app:testGithubDebugUnitTest` and `:app:lintGithubRelease`. Respects `DECISIONS.md` `BLOCKED` (Items 13 & 14) and `KEEP` (Item 11 `demo/`).

---

## Phase A — Critical (Security / Data Loss / Broken Release)

| ID | Item | Effort | Risk | Files Touched | Acceptance Test | Rollback Plan |
|---|---|---|---|---|---|---|
| **A1** | **Sign release builds & fix CI secrets** (`BLD-01`, `SEC-09`) | S | Low | `app/build.gradle`, `.github/workflows/android.yml`, `.github/workflows/tg-bot.yml` | Configure `signingConfigs.release` in `app/build.gradle`, pass CI secrets via `env:`, pin `appleboy/telegram-action` to a commit SHA, and add `testGithubDebugUnitTest` + `lintGithubRelease` CI jobs. Verify `apksigner verify` on release APK. | Revert workflow & Gradle signing block; keep `signingConfigs.debug` intact. |
| **A2** | **Preserve `YTDLnisDatabase` on upgrade** (`CORE-07`) | S | Medium | `app/src/main/java/com/mediasaver/app/database/DBManager.kt` | Before `Room.databaseBuilder(..., "MediaSaverDatabase")`, if `YTDLnisDatabase` exists and `MediaSaverDatabase` does not, rename/copy DB + `-wal`/`-shm`. Add unit/instrumented migration test. | Revert helper; no schema version change. |
| **A3** | **Harden WebView `@JavascriptInterface` & `WebSettings`** (`SEC-01`, `SEC-02`, `SEC-03`) | M | Medium | `WebViewEngineImpl.kt`, `MediaDetector.kt`, `LinkDetector.kt`, `SECURITY_AND_PRIVACY_REVIEW.md` | Migrate `StartPageBridge` and detectors to `WebViewCompat.addWebMessageListener` with `allowedOriginRules`; ignore untrusted `pageUrl` in `MediaDetector`; set `allowFileAccess=false`, `allowContentAccess=false`, `mixedContentMode=NEVER_ALLOW`. Run browser unit tests + manual WebView QA. | Keep `addJavascriptInterface` behind feature flag if old WebView compatibility issues arise. |
| **A4** | **Verify SHA-256 digests on runtime packages & app updates** (`SEC-06`) | M | Medium | `PackageBase.kt`, `GithubRelease.kt`, `UpdateUtil.kt`, `ApkInstallUtil.kt`, `BgUtilsPoTokenGeneratorUtil.kt` | Add SHA-256 checksum verification before installing APKs/binaries; download APKs to app-private `filesDir`/`cacheDir`; guard `release.assets.isNotEmpty()`; update/confirm `UpdateUtil.RELEASES_URL` & `PackageBase.githubRepo`. | Allow fallback flag only for signed-APK OS verification if upstream release lacks checksums. |
| **A5** | **Fix Manifest bogus permission & privacy policy** (`MAN-01`, `MAN-02`, `SEC-08`) | S | Low | `app/src/main/AndroidManifest.xml`, `SECURITY.md` | Remove bogus `ACTION_OPEN_DOCUMENT` `<uses-permission>`, add `android:maxSdkVersion="29"` to `WRITE_EXTERNAL_STORAGE`, and update `SECURITY.md` to match actual MediaSaver permissions & network calls. | Revert manifest/markdown commit. |

---

## Phase B — High (Stability & Security Hardening)

| ID | Item | Effort | Risk | Files Touched | Acceptance Test | Rollback Plan |
|---|---|---|---|---|---|---|
| **B1** | **Prevent yt-dlp URL argument injection** (`CORE-05`) | S | Low | `core/models/YTDLRequest.kt`, `ArgumentBuilderTest.kt` | Add `"--"` before `urls` in `YTDLRequest.buildCommand()`. Add unit test in `ArgumentBuilderTest` for URLs starting with `"-"`. | Revert single line in `YTDLRequest.kt`. |
| **B2** | **Fix `DownloadWorker` negative `take()` crash & unstructured coroutines** (`CORE-02`, `CORE-03`, `CORE-04`) | M | Medium | `DownloadWorker.kt`, `DownloadQueueUtil.kt`, `MainActivity.kt` | Clamp `concurrentDownloads.coerceAtLeast(0)`; replace per-line `CoroutineScope(Dispatchers.IO).launch` with bounded `Channel` in `workerScope`; fix `MainActivity.kt:492` to use `lifecycleScope` + `Dispatchers.Main` for `Snackbar`; convert `DownloadQueueUtil` `runBlocking` to `suspend`. | Revert per-file; `DownloadQueueUtilTest` must pass. |
| **B3** | **Fix manual Room migrations** (`CORE-08`) | S | Low | `database/Migrations.kt` | Close `Cursor`s with `.use {}` and use bound parameters `?` in `Migration(13,14)` and `Migration(20,21)`. | Revert `Migrations.kt`. |
| **B4** | **Eliminate high-risk `!!` & unsafe pref parsing** (`CORE-09`) | M | Low | `DownloadWorker.kt`, `AlarmScheduler.kt`, `UiUtil.kt`, `ShareActivity.kt`, `DownloadViewModel.kt`, `SettingsViewModel.kt` | Replace `getString(...)!!` and unguarded `.toFloat()`/`.toInt()` with safe defaults + `toFloatOrNull()`/`toIntOrNull()`. Add unit tests for malformed `download_delay` and `schedule_start`. | Revert per-file. |
| **B5** | **Add DNS-resolution SSRF check** (`SEC-05`) | S | Low | `PageMediaResolver.kt`, `PageMediaResolverTest.kt` | Resolve `InetAddress.getAllByName(host)` on IO and reject loopback/link-local/site-local IPs. Add unit test with `127.0.0.1.nip.io` / mocked resolver. | Revert `isBlockedIpAddress` change. |
| **B6** | **Upgrade `commons-compress` (1.12 → 1.27+) & `commons-io` (2.5 → 2.18+)** | S | Low | `build.gradle`, `app/build.gradle`, `ZipUtils.kt` | Bump versions and test archive extraction in `ZipUtils` / `RuntimeManager`. | Pin previous version if API break occurs. |
| **B7** | **Fix Fragment/BottomSheet non-default constructors** (`UI-03`) | M | Medium | `DownloadAudioFragment.kt`, `DownloadVideoFragment.kt`, `DetectedMediaBottomSheetDialog.kt`, `TabSwitcherBottomSheetDialog.kt` | Move constructor args to `Bundle` / `newInstance()` or shared `ViewModel`. Test rotation & process-death restoration. | Revert per-fragment. |

---

## Phase C — Medium (Maintainability & Architecture)

| ID | Item | Effort | Risk | Files Touched | Acceptance Test | Rollback Plan |
|---|---|---|---|---|---|---|
| **C1** | **Unify duplicated download-list fragments & adapters** (`UI-02`, `DUP-01`) | L | Medium | `Cancelled/Errored/Saved/ScheduledDownloadsFragment.kt`, `Generic/ScheduledDownloadAdapter.kt`, `DownloadQueueMainFragment.kt` | Parameterize a single `DownloadStatusListFragment` + shared adapter (`DECISIONS.md` Item 1). Verify all queue/history/saved/scheduled tabs. | Keep legacy fragments until QA passes, then delete. |
| **C2** | **Drop Compose & Accompanist WebView** (`UI-01`, `DUP-02`) | M | Low | `app/build.gradle`, `PoTokenWebViewLoginActivity.kt`, `webview_potoken_activity.xml`, `TerminalViewModel.kt`, `TerminalSessionService.kt`, `TerminalUtils.kt` | Replace `ComposeView` with `<WebView>`, migrate `mutableStateOf` to `MutableStateFlow`, remove Compose plugin & deps. Verify `PoTokenWebViewLoginActivity` & `TerminalFragment`. | Revert commit. |
| **C3** | **Remove dead code & unused dependencies** (`UI-04`, `BLD`) | S | Low | `app/build.gradle`, `DownloadListFragmentAdapter.kt`, `ActiveQueuedDownloadsFragment.kt`, `ActiveDownloadsFragment.kt`, `QueuedDownloadsFragment.kt`, `Active/QueuedDownloadAdapter.kt`, `LogAdapter.kt`, `fragment_downloads.xml` | Delete dead classes/layout; remove `rxandroid`, `legacy-support-v4`, `core-splashscreen`, `secrets-gradle-plugin`, duplicate `preference-ktx`; move `junit-ktx` to `androidTestImplementation`; declare or remove `afollestad` `MDUtil` usage. Build all 3 flavors. | `git revert`. |
| **C4** | **Retire `exomedia` & consolidate JSON/WebView helpers** (`DUP-02`, `DUP-04`) | M | Low | `app/build.gradle`, `res/drawable/`, `Media3` usages | Copy the 4 `exomedia_ic_*` drawables into `res/drawable/`, remove `exomedia:5.2.0`; extract shared `WebViewHardeningUtil`. | Revert commit. |
| **C5** | **Split `UiUtil.kt` (3,463) & `YTDLPUtil.kt` (1,943)** | L | Medium | `UiUtil.kt`, `YTDLPUtil.kt`, callers | Extract focused single-responsibility classes (`DialogUtil`, `ThemeUtil`, `YtdlpCommandBuilder`, etc.) with no behavior change. | Split one cohesive group per PR. |
| **C6** | **Standardize logging & encrypt PoToken/cookie prefs** (`CORE-10`, `SEC-07`) | M | Low | `AppLogger` (new), `GenerateYoutubePoTokensFragment.kt`, `YoutubePlayerClientFragment.kt`, `PoTokenWebView.kt` | Replace `printStackTrace()` / empty catches; store PoTokens in `EncryptedSharedPreferences`; remove hardcoded `GOOGLE_API_KEY`. | Revert per-module. |

---

## Phase D — Low (Polish & Repo Hygiene)

| ID | Item | Effort | Risk | Files Touched | Acceptance Test | Rollback Plan |
|---|---|---|---|---|---|---|
| **D1** | **Clean up 16 empty locales & hardcoded Toasts** (`UI-07`) | S | Low | `res/values-*/strings.xml`, `app/build.gradle`, `MainActivity.kt`, `DownloadLogFragment.kt`, `FileUtil.kt` | Remove 16 empty `values-*/strings.xml`, localize 7 Toasts, re-enable `MissingTranslation` as lint warning. | Revert commit. |
| **D2** | **Deduplicate launcher icons/dimens & remove commented code** (`UI-05`) | S | Low | `res/mipmap-anydpi-v26/`, `values-land/dimens.xml`, `CutVideoBottomSheetDialog.kt`, `HomeFragment.kt`, etc. | Remove identical empty `dimens.xml` and 434 commented-out lines. | `git revert`. |
| **D3** | **Repo hygiene** | S | Low | `.idea/`, `.kotlin/errors/*.log`, `docs/browser/logs/`, root `*.md` / `*.png` | `git rm --cached` ignored artifacts; archive root working docs/screenshots under `docs/archive/`. | `git revert`. |

---

## Phase E — UI/UX Polish

| ID | Item | Effort | Risk | Files Touched | Acceptance Test | Rollback Plan |
|---|---|---|---|---|---|---|
| **E1** | **Accessibility fixes** (`UI-06`) | S | Low | `fragment_more.xml`, `no_results.xml`, `layout_*_snackbar.xml`, `active_download_card.xml`, `download_card.xml`, `FloatingDownloadBubble.kt` | Add `contentDescription` / `importantForAccessibility`, ensure `>= 48dp` touch targets, announce bubble count/state in TalkBack. | Revert commit. |
| **E2** | **Design system tokens & edge-to-edge** (`UI-08`) | M | Low | `values/dimens.xml`, `values/colors.xml`, `values/themes.xml`, `FloatingDownloadBubble.kt` | Define spacing/radius tokens, replace hardcoded `#E53935` with theme attr, plan Android 15 edge-to-edge opt-in. | Revert commit. |

---

## Documentation audit additions (pending device evidence)

These IDs supplement the older plan. `DS-01` through `DS-07` are defined in [backend findings](../readme/BACKEND_FINDINGS.md); UI captures are specified in [UI findings](../readme/UI_FINDINGS.md). Items based only on missing device evidence remain proposals, not confirmed app defects.
Correction to older A5: the current `app/src/main/AndroidManifest.xml` does **not** contain an `ACTION_OPEN_DOCUMENT` `<uses-permission>` declaration. Recheck the other A5 claims independently before acting on them.

### A. Critical — broken or unsafe

| ID | Item | Effort | Risk | Files touched | Proof scenario | Rollback |
|---|---|---|---|---|---|---|
| A8 | Prove upgrade preserves the old database before release (`BE-04`) | M | Medium | `database/DBManager.kt`, migration tests | DS-04 plus upgrade fixture | Restore prior database-open path and test fixture |

### B. High — broken features

| ID | Item | Effort | Risk | Files touched | Proof scenario | Rollback |
|---|---|---|---|---|---|---|
| B8 | Bind download subprocess observation to worker cancellation (`BE-01`) | M | Medium | `work/DownloadWorker.kt`, worker tests | DS-03, DS-04, DS-07 | Revert worker-scoping change |
| B9 | Verify package integrity and update failure handling (`BE-05`) | M | Medium | `core/RuntimeManager.kt`, `core/packages/PackageBase.kt`, update tests | DS-02, DS-05 | Restore prior package version and installer path |
| B10 | Establish private-mode isolation on WebViews without `MULTI_PROFILE` (`BE-12`) | M | Medium | `browser/engine/WebViewEngineImpl.kt`, browser isolation tests | DS-01 with private/normal cookie separation | Disable private-mode entry on unsupported WebViews if isolation cannot be verified |
| B11 | Make runtime subprocess execution cancellation-aware (`BE-14`) | M | Medium | `core/RuntimeManager.kt`, `work/DownloadWorker.kt`, process tests | DS-03, DS-04 and DS-07; cancel or kill a running subprocess and verify process exit plus queue state | Restore the synchronous execution path while retaining existing process cleanup |
| B12 | Preserve exception type and cause in crash logs (`BE-15`) | S | Low | `util/CrashListener.kt`, log detail UI, crash test | DS-01, trigger a controlled BrowserFragment crash and verify class, cause and frames are readable | Revert crash-log serialization while retaining existing log rows |

### C. Medium — UX gaps and inconsistencies

| ID | Item | Effort | Risk | Files touched | Proof scenario | Rollback |
|---|---|---|---|---|---|---|
| C7 | Validate empty/error feedback and overlays before changing UI (`UI-01`–`UI-06`) | M | Low | `ui/home/`, `ui/downloads/`, `browser/ui/`, layouts | DS-01, DS-02 and four-state capture matrix | Revert only screens that regress |
| C8 | Localize the browser start-page search prompt (`UI-11`) | S | Low | `app/src/main/assets/browser_start_page.html`, browser start-page loader, strings | DS-01 in French and Arabic | Restore original start-page asset and loader |
| C9 | Correct browser dark address-bar text/background contrast (`UI-12`) | S | Low | `browser/ui/BrowserFragment.kt`, browser toolbar layout/theme | DS-01 in dark mode with measured contrast | Restore prior color attributes |
| C10 | Refresh status-bar icon appearance after theme changes (`UI-14`) | S | Low | `MainActivity.kt`, theme resources, other activities if affected | DS-01, switch dark to light while Settings is open and confirm visible icons | Restore previous system-bar handling |
| C11 | Localize the terminal welcome instructions (`UI-15`) | S | Low | `ui/more/terminal/MkSession.kt`, strings | DS-01, open a fresh terminal in French and Arabic | Restore previous banner text |
| C12 | Repair shared dark empty-state colors (`UI-16`) | S | Low | `res/layout/no_results.xml`, `res/drawable/ic_no_results.xml`, themes | DS-01, open an empty queue in light, dark, 1.3 and French/Arabic states | Restore previous empty-state attributes |
| C13 | Fix Cookies toolbar in large-font mode (`UI-17`) | S | Medium | `res/layout/fragment_cookies.xml`, inset handling | DS-01, open Cookies at font scale 1.3 and confirm title and back icon stay within the toolbar | Restore prior toolbar sizing and inset behavior |
| C14 | Fix Command templates large-font toolbar and chip overflow (`UI-18`) | S | Medium | `res/layout/fragment_command_templates.xml`, inset handling | DS-01, open Command templates at font scale 1.3 and verify heading, back icon and all actions | Restore prior toolbar and chip layout |
| C15 | Fix Observe sources large-font toolbar clipping (`UI-19`) | S | Medium | `res/layout/fragment_observe_sources.xml`, inset handling | DS-01, open Observe sources at font scale 1.3 and verify heading, back icon and New source action | Restore prior toolbar sizing and inset behavior |
| C16 | Fix Logs large-font toolbar clipping (`UI-20`) | S | Medium | `res/layout/fragment_download_log_list.xml`, inset handling | DS-01, open Logs at font scale 1.3 and verify heading, back icon and log card | Restore prior toolbar sizing and inset behavior |

### D. Low — polish

| ID | Item | Effort | Risk | Files touched | Proof scenario | Rollback |
|---|---|---|---|---|---|---|
| D4 | Align privacy identity and permission explanation with code (`BE-10`) | S | Low | `SECURITY.md`, fastlane metadata | DS-01 privacy review | Restore previous copy if legally required |
| D5 | Warn that JSON backups may include cookies (`BE-11`) | S | Low | `util/BackupSettingsUtil.kt`, backup UI strings, privacy text | DS-01 export/restore with cookie section | Revert warning copy while retaining the backup format |

### E. Upgrade — candidate improvements

| ID | Candidate and decision | Cost | Risk | Files touched | Proof scenario | Rollback |
|---|---|---|---|---|---|---|
| E3 | Audit Android 16 edge-to-edge insets because the API 36 opt-out is disabled (`UI-07`); fix observed overlap | M | Insets and sheet regressions | `app/src/main/java/com/mediasaver/app/MainActivity.kt`, themes, fragments, sheets | DS-01 plus four-state capture matrix | Revert per-screen inset changes while keeping platform compatibility |
| E4 | Retain existing optional dynamic color, change only if contrast testing finds a problem (`UI-09`) | S | Theme inconsistency | `util/ThemeUtil.kt`, themes | DS-01 plus contrast capture | Restore prior accent behavior |
| E5 | Verify predictive back and notification states on API 36 (`UI-08`, `UI-10`); reject redesign if current behavior passes | M | Navigation or alert regressions | `browser/ui/BrowserFragment.kt`, `ui/welcome/WelcomeActivity.kt`, `util/NotificationUtil.kt` | DS-01, DS-03 and four-state capture | Revert only failing integration changes |
