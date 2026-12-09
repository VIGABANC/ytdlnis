# Backend findings

Statuses distinguish code evidence from device behavior. `CONFIRMED` means the cited code or documentation demonstrates the issue; `UNVERIFIED` means the requested runtime behavior was not observed.

| ID | Severity | Feature / area | File:line and evidence | Impact | Suggested fix | Status |
|---|---|---|---|---|---|---|
| BE-01 | High | Download queue / threading | `app/src/main/java/com/mediasaver/app/work/DownloadWorker.kt:232,317` starts detached `CoroutineScope(Dispatchers.IO)` work | Cancellation may not stop child work reliably | Tie work to worker scope and test cancellation | CONFIRMED |
| BE-02 | Medium | Queue / preferences | `app/src/main/java/com/mediasaver/app/work/DownloadWorker.kt:134-136` asserts `download_delay` is non-null, splits it, then calls `toFloat()` twice without validation | Null or malformed settings fail before download starts; slot count is separately clamped at lines 178-181 | Parse both bounds defensively and test malformed values | CONFIRMED |
| BE-03 | Medium | Queue / blocking | `app/src/main/java/com/mediasaver/app/util/DownloadQueueUtil.kt:82,97,118,145,166` uses `runBlocking` | Callers can stall while DB work completes | Expose suspend operations or controlled dispatch | CONFIRMED |
| BE-04 | High | Database / history | `app/src/main/java/com/mediasaver/app/database/DBManager.kt:101-117` opens `MediaSaverDatabase` and references legacy name | Upgrade preservation requires migration proof | Instrument upgrade from old database | UNVERIFIED |
| BE-05 | High | Runtime packages / terminal | `app/build.gradle` declares flavor-specific binary packages; `core/RuntimeManager.kt` and `services/TerminalSessionService.kt` execute them | Package provenance and integrity on update remain unproved | Record digest and update verification tests | UNVERIFIED |
| BE-06 | Medium | URL/search extraction | `engine/extractors/ytdlp/YTDLPUtil.kt`, `database/repository/ResultRepository.kt` route extraction | Live source failures and timeout handling untested | Fixture and device failure tests | UNVERIFIED |
| BE-07 | Medium | Browser / private mode | `browser/ui/BrowserFragment.kt`, `browser/engine/IncognitoProfileUtil.kt` implement browser state | Cookie isolation and process death untested on phone | Test profile isolation and restoration | UNVERIFIED |
| BE-08 | Medium | Scheduling / notifications | `util/AlarmScheduler.kt`, `util/NotificationUtil.kt` provide scheduling and alerts | Current Android permission behavior untested | Run alarm/notification matrix on current API | UNVERIFIED |
| BE-09 | Medium | Backup / storage | `util/BackupSettingsUtil.kt:84-278` builds JSON arrays; `util/FileUtil.kt:153,227` uses SAF `DocumentFile` | Restore and low-storage behavior untested | Round-trip and insufficient-space tests | UNVERIFIED |
| BE-10 | Medium | Privacy / secrets | `SECURITY.md:13,27` names YTDLnis, while `app/build.gradle` sets MediaSaver application ID | Published privacy identity is inconsistent | Audit security and store metadata against runtime behavior | CONFIRMED |
| BE-11 | Medium | Backup / privacy | `app/src/main/java/com/mediasaver/app/util/BackupSettingsUtil.kt:48-80,210-221` accepts JSON restore and includes a `cookies` section in backups | A user-exported backup can contain cookie records; treating the file as harmless settings data would be misleading | Warn before export, document sensitive contents, and verify restore ownership | CONFIRMED |
| BE-12 | Medium | Browser / private mode | `app/src/main/java/com/mediasaver/app/browser/engine/WebViewEngineImpl.kt:153-159` assigns an isolated profile only when `MULTI_PROFILE` is supported; lines 178-184 change cache/form behavior otherwise | Private-mode isolation on unsupported WebView versions is not established | Verify fallback cookie/storage behavior and disable private mode if isolation cannot be guaranteed | UNVERIFIED |
| BE-13 | Low | URL extraction failure feedback | `HomeFragment.kt:320-346` sends extraction errors to `UiUtil.handleNoResults`; an API 34 emulator run with `https://example.com` showed “Unsupported URL” with continue and log actions | The suspected missing failure message is not reproduced for this input; behavior for other failures remains open | Retain this path and test timeout, offline and extractor failures separately | REFUTED |
| BE-14 | Medium | Download subprocess blocking | `RuntimeManager.kt:579-605` starts a process, joins both stream processors, and calls `waitFor()` synchronously; `DownloadWorker.kt:297-305` invokes `RuntimeManager.execute` from `runWork()` without an explicit dispatcher boundary | A worker thread can remain blocked for the full subprocess lifetime and cancellation depends on the separate process-destroy path | Make the execution API suspend/cancellation-aware or isolate it on a bounded IO dispatcher and test cancellation | CONFIRMED |
| BE-15 | Medium | Crash logging / diagnostics | `CrashListener.kt:14-35` stores only `Throwable.message` followed by stack frames; the emulator database query of `logs` found `null` followed by `BrowserFragment.getBinding(BrowserFragment.kt:35)` → `updateForwardButtonVisibility(BrowserFragment.kt:260)` → `setupControls$lambda$9(BrowserFragment.kt:344)`, also visible in [the crash-detail capture](ui/logs-crash-detail-emulator.png) | The crash record omits the exception class and cause, making triage harder; the observed entry confirms a BrowserFragment binding crash occurred during this run | Persist the exception class, cause chain and structured stack trace, then reproduce and classify the BrowserFragment failure | CONFIRMED |

## README feature coverage

| README feature | Backend findings |
|---|---|
| URL and search extraction | BE-02, BE-06, BE-13, BE-14 |
| Browser detection, blocking and private mode | BE-07, BE-12 |
| Download queue and scheduling | BE-01, BE-02, BE-03, BE-04, BE-08, BE-14 |
| History, preferences and backup | BE-04, BE-09, BE-10, BE-11 |
| Terminal and runtime packages | BE-05, BE-14, BE-15 |

## Device scenario matrix

An API 34 emulator later booted and the debug APK installed. `DS-02` has a partial extraction-failure observation for an unsupported URL (BE-13), but the full scenario matrix remains `UNVERIFIED` across features. The scenarios are normal path, extraction or network failure, cancel, process kill during download, no network, low storage, and two concurrent downloads. Scenario IDs `DS-01` through `DS-07` correspond to those conditions in that order. For features without a download action, use the analogous feature action and mark non-applicable cases explicitly during the device run. No pass or fail is inferred from installation or screenshots alone.
