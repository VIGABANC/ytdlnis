# MediaSaver

MediaSaver is an Android audio and video downloader using [yt-dlp and NewPipe](app/build.gradle), with an [in-app browser](app/src/main/res/navigation/nav_graph.xml).

## Features

Status reflects feature evidence in this checkout; emulator installation and screen captures do not verify a download end to end.

| Feature | Status | Evidence |
|---|---|---|
| URL and search extraction | Code only | [Home](app/src/main/java/com/mediasaver/app/ui/home/HomeFragment.kt), [extractor](app/src/main/java/com/mediasaver/app/engine/extractors/ytdlp/YTDLPUtil.kt) |
| Browser detection, blocking and private mode | Unit tested | [Browser](app/src/main/java/com/mediasaver/app/browser/ui/BrowserFragment.kt), [tests](app/src/test/java/com/mediasaver/app/browser/) |
| Download queue and scheduling | Code only | [Worker](app/src/main/java/com/mediasaver/app/work/DownloadWorker.kt), [scheduler](app/src/main/java/com/mediasaver/app/util/AlarmScheduler.kt) |
| History, preferences and backup | Code only | [Database](app/src/main/java/com/mediasaver/app/database/DBManager.kt), [backup](app/src/main/java/com/mediasaver/app/util/BackupSettingsUtil.kt) |
| Terminal and runtime packages | Code only | [Service](app/src/main/java/com/mediasaver/app/services/TerminalSessionService.kt), [runtime](app/src/main/java/com/mediasaver/app/core/RuntimeManager.kt) |

## Screens

The [main graph](app/src/main/res/navigation/nav_graph.xml), [settings graph](app/src/main/res/navigation/settings_nav.xml), [share graph](app/src/main/res/navigation/share_nav_graph.xml), and [terminal graph](app/src/main/res/navigation/terminal_graph.xml) define these destinations:

- Home: URL/search entry and extracted results.
- Browser: browsing and media detection.
- History: prior downloads.
- More: entry to secondary tools.
- Download queue: active and scheduled items.
- Download log list: download log entries.
- Download log detail: one log record.
- Cookies: saved browser cookies.
- Command templates: saved command data.
- Observed sources: monitored source entries.
- Main settings: settings category entry point.
- Appearance settings: theme and appearance preferences.
- Processing settings: processing preferences.
- Folder settings: download-folder preferences.
- Temporary files: temporary-file management.
- Download settings: download preferences.
- Update settings: update category entry point.
- yt-dlp update settings: yt-dlp update controls.
- App update settings: app update controls.
- Packages: runtime package management.
- Advanced settings: advanced options.
- YouTube player clients: saved YouTube clients.
- Generate YouTube PO tokens: token-generation flow.
- Terminal session list: terminal sessions.
- Terminal session: interactive terminal.
- Result details: extracted-result details dialog.
- Download configuration: single-item download configuration.
- Multiple-download configuration: multi-item download configuration.
- Trim video: trim configuration dialog.
- Configure download: download option configuration.
- Observe-source configuration: source observation setup dialog.
- Existing-download warning: duplicate destination warning.
- Playlist selection: playlist item selection from share flow.
- Welcome: separate [activity](app/src/main/java/com/mediasaver/app/ui/welcome/WelcomeActivity.kt).

These are code-defined destinations. Current API 34 emulator captures include [Home light](docs/readme/ui/home-light-emulator.png), [dark](docs/readme/ui/home-dark-emulator.png), [font 1.3](docs/readme/ui/home-font13-emulator.png) and [French](docs/readme/ui/home-fr-emulator.png), plus the [Settings](docs/readme/ui/settings-light-emulator.png) and [Terminal](docs/readme/ui/terminal-light-emulator.png) state sets; see [UI findings](docs/readme/UI_FINDINGS.md) for incomplete coverage. A physical phone was not available.

## Supported sources

The [generated corpus index](docs/readme/SUPPORTED_SOURCES.md) lists 1,523 unique extractor keys from the checked-in [test corpus](app/src/test/resources/ytdlp_test_corpus.json). Regenerate it after corpus updates with `python docs/readme/generate_supported_sources.py` (run for this README). The [bundled pattern set](app/src/main/assets/ytdlp_extractors.json) can differ from the fixture list; neither proves that a live site works. See the [source audit](docs/fix/browser-all-sites.md).

## Requirements

[Build settings](app/build.gradle) specify API 24 minimum, API 36 target/compile, Java/Kotlin 17, version 1.0.0 and `github`, `foss`, `izzy` flavors. Default version code is 1000000 before ABI overrides. The [wrapper](gradle/wrapper/gradle-wrapper.properties) uses Gradle 8.13. Building requires Java 17 and an Android SDK; see the [code evidence inventory](docs/readme/CODE_EVIDENCE.md).

## Build, install, test and lint

The following repository-relative commands were run and their output was checked; the full record is in [BUILD_EVIDENCE.md](docs/readme/BUILD_EVIDENCE.md), including the [saved Gradle task output](docs/readme/gradle-tasks.txt).

```text
node -v                                      # v26.12.1
npx -v                                       # 11.20.0
./gradlew :app:tasks --no-daemon              # passed
./gradlew :app:assembleGithubDebug :app:testGithubDebugUnitTest :app:lintGithubDebug --no-daemon
                                             # BUILD SUCCESSFUL; 60 tasks
python docs/readme/generate_supported_sources.py
                                             # 1,523 extractor keys generated
adb install -r app/build/outputs/apk/github/debug/MediaSaver-1.0.0-x86_64-debug-github.apk
                                             # Success on the API 34 emulator
adb shell monkey -p com.mediasaver.app 1    # launch event sent
```

Physical-phone and API 36 validation remain pending.

## Architecture

[Home](app/src/main/java/com/mediasaver/app/ui/home/HomeFragment.kt) accepts input; the [result repository](app/src/main/java/com/mediasaver/app/database/repository/ResultRepository.kt) and [extractor](app/src/main/java/com/mediasaver/app/engine/extractors/ytdlp/YTDLPUtil.kt) resolve it; the [Room database](app/src/main/java/com/mediasaver/app/database/DBManager.kt) holds queue state; [DownloadWorker](app/src/main/java/com/mediasaver/app/work/DownloadWorker.kt) runs the download; [FileUtil](app/src/main/java/com/mediasaver/app/util/FileUtil.kt) handles output paths. This is a code trace, not a device-verified end-to-end path.

## Project structure

The following tree is derived from the current checkout; generated build/cache directories are omitted.

```text
.
├── app/
│   ├── src/main/java/com/mediasaver/app/
│   │   ├── browser/       WebView, detection and private tabs
│   │   ├── core/          runtime packages and subprocess execution
│   │   ├── database/      Room database, repositories and view models
│   │   ├── engine/        yt-dlp, NewPipe and network extractors
│   │   ├── receiver/      alarms, shares and notification actions
│   │   ├── services/      terminal and background services
│   │   ├── ui/            activities, fragments, sheets and adapters
│   │   ├── util/          storage, backup, theme and notification helpers
│   │   └── work/          WorkManager workers
│   ├── src/main/res/      layouts, navigation, strings and themes
│   ├── src/test/          JVM tests and extractor corpus
│   └── build.gradle       Android variants and dependencies
├── demo/                  separate sample build
├── docs/                  architecture, audit and evidence records
├── fastlane/              store metadata and release assets
├── gradle/wrapper/        Gradle wrapper configuration
├── scripts/               repository maintenance scripts
├── .github/               CI workflows and issue templates
├── build.gradle           root build configuration
├── settings.gradle        root module inclusion
├── gradlew, gradlew.bat   build launchers
├── README.md              this overview
├── SECURITY.md            security-reporting policy
└── LICENSE                GPL-3.0 license text
```

The full source tree is under [app/src/main/java/com/mediasaver/app/](app/src/main/java/com/mediasaver/app/); resources are under [app/src/main/res/](app/src/main/res/) and tests under [app/src/test/](app/src/test/).

## Permissions

The [manifest](app/src/main/AndroidManifest.xml) declares the following groups; the code references below establish intended use, while device behavior remains unverified.

| Permission | Intended use | Evidence |
|---|---|---|
| `INTERNET` | Fetch media and pages | [Extractor](app/src/main/java/com/mediasaver/app/engine/extractors/ytdlp/YTDLPUtil.kt) |
| `ACCESS_NETWORK_STATE` | Network type and metered state | [Concurrency manager](app/src/main/java/com/mediasaver/app/engine/extractors/ytdlp/AdaptiveConcurrencyManager.kt), [repository](app/src/main/java/com/mediasaver/app/database/repository/DownloadRepository.kt) |
| `WRITE_EXTERNAL_STORAGE` | Legacy direct storage | [FileUtil](app/src/main/java/com/mediasaver/app/util/FileUtil.kt); current necessity pending |
| `READ_EXTERNAL_STORAGE` (through API 32) | Read existing media | [FileUtil](app/src/main/java/com/mediasaver/app/util/FileUtil.kt) |
| `MANAGE_EXTERNAL_STORAGE` | Broad file access | [FileUtil](app/src/main/java/com/mediasaver/app/util/FileUtil.kt); necessity pending |
| `POST_NOTIFICATIONS` | Download alerts | [NotificationUtil](app/src/main/java/com/mediasaver/app/util/NotificationUtil.kt) |
| `POST_PROMOTED_NOTIFICATIONS` | Promoted download alerts on API 36 | [NotificationUtil](app/src/main/java/com/mediasaver/app/util/NotificationUtil.kt) |
| `FOREGROUND_SERVICE` | Long-running work | [Worker](app/src/main/java/com/mediasaver/app/work/DownloadWorker.kt) |
| `FOREGROUND_SERVICE_DATA_SYNC` | Active download service type | [Manifest](app/src/main/AndroidManifest.xml), [worker](app/src/main/java/com/mediasaver/app/work/DownloadWorker.kt) |
| `FOREGROUND_SERVICE_SPECIAL_USE` | Terminal service type | [Manifest](app/src/main/AndroidManifest.xml), [service](app/src/main/java/com/mediasaver/app/services/TerminalSessionService.kt) |
| `SCHEDULE_EXACT_ALARM` | Timed downloads | [AlarmScheduler](app/src/main/java/com/mediasaver/app/util/AlarmScheduler.kt) |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Battery exemption request from settings or welcome | [Welcome](app/src/main/java/com/mediasaver/app/ui/welcome/WelcomePermissionsFragment.kt), [settings](app/src/main/java/com/mediasaver/app/ui/more/settings/general/GeneralSettingsModule.kt) |

The [manifest](app/src/main/AndroidManifest.xml) also declares `READ_MEDIA_VIDEO`, `READ_MEDIA_AUDIO` and `READ_MEDIA_VISUAL_USER_SELECTED`; a [source search](docs/readme/CODE_EVIDENCE.md) found no request or check for these permissions, so they are omitted from the use table. The manifest does not declare `ACTION_OPEN_DOCUMENT` as a permission; the older [plan](docs/audit/IMPROVEMENT_PLAN.md) has a stale claim about it. The remaining storage permissions need API-specific necessity checks.

## Privacy and storage

[Room](app/src/main/java/com/mediasaver/app/database/DBManager.kt) uses `MediaSaverDatabase` version 30. [Default preferences](app/src/main/java/com/mediasaver/app/util/FileUtil.kt) store paths; [backup code](app/src/main/java/com/mediasaver/app/util/BackupSettingsUtil.kt) serializes preferences and selected records as JSON, including an optional cookies section. Treat exported backups as sensitive. [DocumentFile](app/src/main/java/com/mediasaver/app/util/FileUtil.kt) handles SAF URIs. See [SECURITY.md](SECURITY.md) and [backend findings](docs/readme/BACKEND_FINDINGS.md).

## Known problems

Most device scenarios are unverified; an API 34 emulator did show the [unsupported-URL error state](docs/readme/ui/home-unsupported-url-emulator.png), a [status-bar contrast issue after a theme switch](docs/readme/ui/settings-theme-switch-emulator.png), a [dark empty-queue contrast issue](docs/readme/ui/queue-dark-emulator.png), [Cookies toolbar overlap at font scale 1.3](docs/readme/ui/cookies-font13-emulator.png), [Command templates chip/title clipping at font scale 1.3](docs/readme/ui/templates-font13-emulator.png), [Observe sources toolbar clipping at font scale 1.3](docs/readme/ui/observe-font13-emulator.png), and [Logs toolbar clipping at font scale 1.3](docs/readme/ui/logs-font13-emulator.png). The emulator also contains a [crash detail with a null exception message](docs/readme/ui/logs-crash-detail-emulator.png). TalkBack, Arabic RTL, measured touch-target/contrast coverage, API 36 edge-to-edge/predictive-back, dynamic-colour transitions and notification promotion remain unverified. Queue scheduling and subprocess cancellation now have structured paths and tests; device behavior and the configured app-update repository remain pending. See [backend findings](docs/readme/BACKEND_FINDINGS.md) and [UI findings](docs/readme/UI_FINDINGS.md).

## Roadmap

See the [improvement plan](docs/audit/IMPROVEMENT_PLAN.md).

## Contributing

Use the [issue templates](.github/ISSUE_TEMPLATE/) with reproduction steps and non-sensitive logs. Consult the [build evidence](docs/readme/BUILD_EVIDENCE.md), [code inventory](docs/readme/CODE_EVIDENCE.md) and findings first.

## Credits and license

Derived from [YTDLnis](https://github.com/deniscerri/ytdlnis). The repository [LICENSE](LICENSE) is GNU General Public License version 3.

## Process notes

The requested `create-readme` skill could not be fetched. [SKILL_STEPS.md](docs/readme/SKILL_STEPS.md) records `BLOCKED-SKILL` and the requested fallback.
