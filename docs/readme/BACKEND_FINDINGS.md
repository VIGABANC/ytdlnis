# Backend findings

Statuses distinguish code evidence from device behavior. `CONFIRMED` means the cited code or documentation demonstrates the issue; `UNVERIFIED` means the requested runtime behavior was not observed.

| ID | Severity | Feature / area | File:line and evidence | Impact | Suggested fix | Status |
|---|---|---|---|---|---|---|
| BE-01 | High | Download queue / threading | `app/src/main/java/com/mediasaver/app/work/DownloadWorker.kt:232,317` starts detached `CoroutineScope(Dispatchers.IO)` work | Cancellation may not stop child work reliably | Tie work to worker scope and test cancellation | CONFIRMED |
| BE-02 | Medium | Queue / preferences | `app/src/main/java/com/mediasaver/app/work/DownloadWorker.kt:134` asserts the `download_delay` preference is non-null | Null or malformed settings can fail before the download starts; the slot count is already clamped at lines 178-181 | Parse the preference defensively and test malformed values | CONFIRMED |
| BE-03 | Medium | Queue / blocking | `app/src/main/java/com/mediasaver/app/util/DownloadQueueUtil.kt:82,97,118,145,166` uses `runBlocking` | Callers can stall while DB work completes | Expose suspend operations or controlled dispatch | CONFIRMED |
| BE-04 | High | Database / history | `app/src/main/java/com/mediasaver/app/database/DBManager.kt:101-117` opens `MediaSaverDatabase` and references legacy name | Upgrade preservation requires migration proof | Instrument upgrade from old database | UNVERIFIED |
| BE-05 | High | Runtime packages / terminal | `app/build.gradle` declares flavor-specific binary packages; `core/RuntimeManager.kt` and `services/TerminalSessionService.kt` execute them | Package provenance and integrity on update remain unproved | Record digest and update verification tests | UNVERIFIED |
| BE-06 | Medium | URL/search extraction | `engine/extractors/ytdlp/YTDLPUtil.kt`, `database/repository/ResultRepository.kt` route extraction | Live source failures and timeout handling untested | Fixture and device failure tests | UNVERIFIED |
| BE-07 | Medium | Browser / private mode | `browser/ui/BrowserFragment.kt`, `browser/engine/IncognitoProfileUtil.kt` implement browser state | Cookie isolation and process death untested on phone | Test profile isolation and restoration | UNVERIFIED |
| BE-08 | Medium | Scheduling / notifications | `util/AlarmScheduler.kt`, `util/NotificationUtil.kt` provide scheduling and alerts | Current Android permission behavior untested | Run alarm/notification matrix on current API | UNVERIFIED |
| BE-09 | Medium | Backup / storage | `util/BackupSettingsUtil.kt:84-278` builds JSON arrays; `util/FileUtil.kt:153,227` uses SAF `DocumentFile` | Restore and low-storage behavior untested | Round-trip and insufficient-space tests | UNVERIFIED |
| BE-10 | Medium | Privacy / secrets | `SECURITY.md:13,27` names YTDLnis, while `app/build.gradle` sets MediaSaver application ID | Published privacy identity is inconsistent | Audit security and store metadata against runtime behavior | CONFIRMED |

## Device scenario matrix

No device appeared in `adb devices -l`, so all scenarios below are `UNVERIFIED` for each README feature. This includes normal path, extraction or network failure, cancel, process kill during download, no network, low storage, and two concurrent downloads. Scenario IDs `DS-01` through `DS-07` correspond to those conditions in that order. For features without a download action, use the analogous feature action and mark non-applicable cases explicitly during the device run. No pass or fail is inferred from the existing repository screenshots.
