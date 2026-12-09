# MediaSaver

MediaSaver is an Android audio and video downloader using [yt-dlp and NewPipe](app/build.gradle), with an [in-app browser](app/src/main/res/navigation/nav_graph.xml).

## Features

Status reflects evidence in this checkout; none is verified on a device in this run.

| Feature | Status | Evidence |
|---|---|---|
| URL and search extraction | Code only | [Home](app/src/main/java/com/mediasaver/app/ui/home/HomeFragment.kt), [extractor](app/src/main/java/com/mediasaver/app/engine/extractors/ytdlp/YTDLPUtil.kt) |
| Browser detection, blocking and private mode | Unit tested | [Browser](app/src/main/java/com/mediasaver/app/browser/ui/BrowserFragment.kt), [tests](app/src/test/java/com/mediasaver/app/browser/) |
| Download queue and scheduling | Code only | [Worker](app/src/main/java/com/mediasaver/app/work/DownloadWorker.kt), [scheduler](app/src/main/java/com/mediasaver/app/util/AlarmScheduler.kt) |
| History, preferences and backup | Code only | [Database](app/src/main/java/com/mediasaver/app/database/DBManager.kt), [backup](app/src/main/java/com/mediasaver/app/util/BackupSettingsUtil.kt) |
| Terminal and runtime packages | Code only | [Service](app/src/main/java/com/mediasaver/app/services/TerminalSessionService.kt), [runtime](app/src/main/java/com/mediasaver/app/core/RuntimeManager.kt) |

## Screens

The [navigation graphs](app/src/main/res/navigation/) define Home, Browser, History, More, queue, logs, cookies, command templates, settings and terminal destinations. [Welcome](app/src/main/java/com/mediasaver/app/ui/welcome/WelcomeActivity.kt) is a separate activity. Device screenshots could not be taken; see [UI findings](docs/readme/UI_FINDINGS.md).

## Supported sources

The [bundled extractor list](app/src/main/assets/ytdlp_extractors.json) and [test corpus](app/src/test/resources/ytdlp_test_corpus.json) provide source data. Regenerate a report from those files after extractor updates; corpus entries are test inputs, not a guarantee that a live site works. See [source audit](docs/fix/browser-all-sites.md).

## Requirements

[Build settings](app/build.gradle) specify API 24 minimum, API 36 target/compile, Java/Kotlin 17, version 1.0.0 and `github`, `foss`, `izzy` flavors. The [wrapper](gradle/wrapper/gradle-wrapper.properties) uses Gradle 8.13. Building requires Java 17 and an Android SDK.

## Build, install, test and lint

The checked Gradle task inventory, build, test and lint commands are in [BUILD_EVIDENCE.md](docs/readme/BUILD_EVIDENCE.md). Installation needs a connected device, which was absent during this run; no successful install is claimed.

## Architecture

[Home](app/src/main/java/com/mediasaver/app/ui/home/HomeFragment.kt) accepts input; the [result repository](app/src/main/java/com/mediasaver/app/database/repository/ResultRepository.kt) and [extractor](app/src/main/java/com/mediasaver/app/engine/extractors/ytdlp/YTDLPUtil.kt) resolve it; the [Room database](app/src/main/java/com/mediasaver/app/database/DBManager.kt) holds queue state; [DownloadWorker](app/src/main/java/com/mediasaver/app/work/DownloadWorker.kt) runs the download; [FileUtil](app/src/main/java/com/mediasaver/app/util/FileUtil.kt) handles output paths. This is a code trace, not a device-verified end-to-end path.

## Project structure

The current [source tree](app/src/main/java/com/mediasaver/app/) contains `browser/` (WebView), `core/` (runtimes), `database/` (Room), `engine/` (extractors), `receiver/` (system actions), `services/` (long-running work), `ui/` (screens), `util/` (helpers), and `work/` (workers). See [resources](app/src/main/res/) and [tests](app/src/test/).

## Permissions

The [manifest](app/src/main/AndroidManifest.xml) declares the following groups; the code references below establish intended use, while device behavior remains unverified.

| Permission | Intended use | Evidence |
|---|---|---|
| `INTERNET`, `ACCESS_NETWORK_STATE` | Fetch and connectivity | [Extractor](app/src/main/java/com/mediasaver/app/engine/extractors/ytdlp/YTDLPUtil.kt) |
| Storage and media read, `MANAGE_EXTERNAL_STORAGE` | Access files and output | [FileUtil](app/src/main/java/com/mediasaver/app/util/FileUtil.kt) |
| `POST_NOTIFICATIONS`, `POST_PROMOTED_NOTIFICATIONS` | Download alerts | [NotificationUtil](app/src/main/java/com/mediasaver/app/util/NotificationUtil.kt) |
| Foreground service permissions | Downloads and terminal | [Worker](app/src/main/java/com/mediasaver/app/work/DownloadWorker.kt), [service](app/src/main/java/com/mediasaver/app/services/TerminalSessionService.kt) |
| `SCHEDULE_EXACT_ALARM`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Scheduled work | [AlarmScheduler](app/src/main/java/com/mediasaver/app/util/AlarmScheduler.kt) |

The manifest also has an `ACTION_OPEN_DOCUMENT` permission-shaped entry; its need is unverified and [planned for review](docs/audit/IMPROVEMENT_PLAN.md).

## Privacy and storage

[Room](app/src/main/java/com/mediasaver/app/database/DBManager.kt) uses `MediaSaverDatabase` version 30. [Default preferences](app/src/main/java/com/mediasaver/app/util/FileUtil.kt) store paths; [backup code](app/src/main/java/com/mediasaver/app/util/BackupSettingsUtil.kt) serializes preferences and selected records as JSON. [DocumentFile](app/src/main/java/com/mediasaver/app/util/FileUtil.kt) handles SAF URIs. [SECURITY.md](SECURITY.md) still names YTDLnis; see [backend findings](docs/readme/BACKEND_FINDINGS.md).

## Known problems

Device scenarios are unverified. Queue blocking calls, detached coroutines and runtime package integrity need review; see [backend findings](docs/readme/BACKEND_FINDINGS.md) and [UI findings](docs/readme/UI_FINDINGS.md).

## Roadmap

See the [improvement plan](docs/audit/IMPROVEMENT_PLAN.md).

## Contributing

Use the [issue templates](.github/ISSUE_TEMPLATE/) with reproduction steps and non-sensitive logs. Consult the [evidence](docs/readme/BUILD_EVIDENCE.md) and findings first.

## Credits and license

Derived from [YTDLnis](reference/ytdlnis/). The repository [LICENSE](LICENSE) is GNU General Public License version 3.

## Process notes

The requested `create-readme` skill could not be fetched. [SKILL_STEPS.md](docs/readme/SKILL_STEPS.md) records `BLOCKED-SKILL` and the requested fallback.
