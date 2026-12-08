# MediaSaver

MediaSaver (`com.mediasaver.app`) is an Android video and audio downloader (fork of YTDLnis) built around **yt-dlp**, **NewPipeExtractor**, **FFmpeg**, and an integrated **WebView** browser with media/manifest sniffing and ad/popup blocking.

---

## Features & Supported Sources

- **Home & Search Extraction** ([`ResultRepository.kt`](app/src/main/java/com/mediasaver/app/database/repository/ResultRepository.kt), [`YTDLPUtil.kt`](app/src/main/java/com/mediasaver/app/engine/extractors/ytdlp/YTDLPUtil.kt)): Resolves single videos, playlists, and search queries using yt-dlp extractors and NewPipe services (see [`AllSitesSupportCorpusTest.kt`](app/src/test/java/com/mediasaver/app/browser/AllSitesSupportCorpusTest.kt) for the extractor corpus).
- **In-App Browser & Sniffer** ([`BrowserFragment.kt`](app/src/main/java/com/mediasaver/app/browser/ui/BrowserFragment.kt), [`WebViewEngineImpl.kt`](app/src/main/java/com/mediasaver/app/browser/engine/WebViewEngineImpl.kt)):
  - DOM `<video>`/`<audio>`, OpenGraph, JSON-LD, `flashvars_*`/`playerConfig` ([`PlayerConfigParser.kt`](app/src/main/java/com/mediasaver/app/browser/detection/PlayerConfigParser.kt)), and HLS/DASH manifest parsing ([`ManifestParser.kt`](app/src/main/java/com/mediasaver/app/browser/detection/ManifestParser.kt)).
  - Floating download bubble ([`FloatingDownloadBubble.kt`](app/src/main/java/com/mediasaver/app/browser/ui/FloatingDownloadBubble.kt)) with `IDLE`, `RESOLVING`, `MEDIA_DETECTED`, and `DRAG_HOVER` states.
  - Ad, tracker, popup, and fake-download blocking ([`AdvertisingBlocklist.kt`](app/src/main/java/com/mediasaver/app/browser/detection/AdvertisingBlocklist.kt), [`BrowserBlockingPolicy.kt`](app/src/main/java/com/mediasaver/app/browser/detection/BrowserBlockingPolicy.kt)).
  - Incognito tabs via `WebViewCompat.setProfile` ([`IncognitoProfileUtil.kt`](app/src/main/java/com/mediasaver/app/browser/engine/IncognitoProfileUtil.kt)).
- **Background Downloads & Terminal** ([`DownloadWorker.kt`](app/src/main/java/com/mediasaver/app/work/DownloadWorker.kt), [`TerminalSessionService.kt`](app/src/main/java/com/mediasaver/app/services/TerminalSessionService.kt)): WorkManager download queue, scheduled downloads, custom yt-dlp commands, and an interactive terminal.

---

## Requirements

- **minSdk**: `24` (`app/build.gradle`)
- **targetSdk / compileSdk**: `36` (`app/build.gradle`)
- **JDK**: `17` (`sourceCompatibility` / `targetCompatibility` / `jvmTarget = '17'`)
- **Gradle**: `8.13` (`gradle/wrapper/gradle-wrapper.properties`)
- **Package / applicationId**: `com.mediasaver.app`

---

## Build, Test, Lint, and Install Commands

```bash
# Compile Kotlin
./gradlew :app:compileGithubDebugKotlin --no-daemon

# Run JVM unit tests (5,440 tests across 22 suites)
./gradlew :app:testGithubDebugUnitTest --no-daemon

# Run Android lint
./gradlew :app:lintGithubRelease --no-daemon

# Build debug / release APKs (flavors: github, foss, izzy)
./gradlew :app:assembleGithubDebug --no-daemon
./gradlew :app:assembleGithubRelease --no-daemon

# Install on a connected device
adb install -r app/build/outputs/apk/github/debug/MediaSaver-*-github-debug.apk
```

---

## Project Structure

See [`docs/organise/ARCHITECTURE.md`](docs/organise/ARCHITECTURE.md) for layer rules and dependency boundaries:

```
app/src/main/java/com/mediasaver/app/
├── browser/      # WebView engine, media/link/config/manifest detection, ad blocking, resolver, browser UI
├── core/         # Process execution (RuntimeManager), bundled binary wrappers (FFmpeg, Python, Deno, NodeJS, Aria2c)
├── database/     # Room v30 database (DBManager, DAOs, migrations, repositories, ViewModels)
├── engine/       # yt-dlp, NewPipe, and PO-token extractors (engine/extractors/)
├── receiver/     # Share intents, download notification actions, alarm receivers
├── services/     # TerminalSessionService, BgUtilsPoTokenGeneratorService
├── ui/           # Home, Downloads, DownloadCard sheets, More/Settings, Welcome
├── util/         # FileUtil, FormatUtil, NotificationUtil, ThemeUtil, LocaleUtil, UiUtil
└── work/         # WorkManager workers (DownloadWorker, MoveCacheFilesWorker, background/)
```

---

## Permissions (`app/src/main/AndroidManifest.xml`)

| Permission | Purpose |
|---|---|
| `INTERNET`, `ACCESS_NETWORK_STATE` | Fetch video metadata, streams, and browser pages |
| `WRITE_EXTERNAL_STORAGE`, `READ_EXTERNAL_STORAGE` (`maxSdkVersion="32"`), `READ_MEDIA_VIDEO`, `READ_MEDIA_AUDIO`, `READ_MEDIA_VISUAL_USER_SELECTED`, `MANAGE_EXTERNAL_STORAGE` | Save and manage downloaded media files across Android versions |
| `POST_NOTIFICATIONS`, `POST_PROMOTED_NOTIFICATIONS` | Download progress, completion, and error notifications |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `FOREGROUND_SERVICE_SPECIAL_USE` | Run active downloads and terminal sessions in the background |
| `SCHEDULE_EXACT_ALARM`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Execute scheduled downloads reliably |

---

## Privacy & Storage

- **Local Room DB** (`MediaSaverDatabase`, v30) and **Browser DB** (`browser/data/`): stores download queue, history, templates, cookies (`cookies` table), and non-incognito browser history/bookmarks.
- **Temporary cookies**: WebView cookies for exact-host matches (`DECISIONS.md` Item 13) are written to a temporary Netscape file in `context.cacheDir` during yt-dlp execution and deleted in a `finally` block ([`YTDLPUtil.kt`](app/src/main/java/com/mediasaver/app/engine/extractors/ytdlp/YTDLPUtil.kt)).
- **Thumbnails & Lock Screen**: [`FileUtil.ensureNoMediaInDirectory`](app/src/main/java/com/mediasaver/app/util/FileUtil.kt) creates `.nomedia` markers to exclude cache directories from gallery indexing; [`NotificationUtil`](app/src/main/java/com/mediasaver/app/util/NotificationUtil.kt) uses `VISIBILITY_PRIVATE` with a generic `"Video download"` public title on the lock screen.

---

## Known Limitations

- **Exact-host cookie scoping** (`DECISIONS.md` Item 13 — `BLOCKED`): Cookies from a page host are not forwarded to third-party CDN hosts.
- **Direct-file HEAD size probes** (`DECISIONS.md` Item 14 — `BLOCKED`): File sizes come from extractors only.
- **Signing secret rotation** (`docs/organise/FEATURE_DECISIONS.md`): `keystore.properties` appeared in earlier git history (now untracked and ignored) and must be rotated.
- **On-device verification** (`docs/audit/VERIFICATION.md`): `S01–S20` phone/emulator runs are `BLOCKED` in this environment (`adb devices` has no attached device/emulator).

---

## Credits & License

Forked from **YTDLnis** ([`reference/ytdlnis`](reference/ytdlnis)).  
Licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see [`LICENSE`](LICENSE).
