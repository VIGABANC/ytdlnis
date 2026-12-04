<h1 align="center">
	<img src="fastlane/metadata/android/en-US/images/icon.png" width="25%" /> <br>
	YTDLnis / MediaSaver
</h1>

<div align="center">
	English
	&nbsp;&nbsp;| &nbsp;&nbsp;
	<a href="docs/README-sq.md">Shqip</a>
	&nbsp;&nbsp;| &nbsp;&nbsp;
	<a href="docs/README-az.md">Azərbaycanca</a>
	&nbsp;&nbsp;| &nbsp;&nbsp;
	<a href="docs/README-tr.md">Türkçe</a>
	&nbsp;&nbsp;| &nbsp;&nbsp;
	<a href="docs/README-id.md">Indonesia</a>
	&nbsp;&nbsp;| &nbsp;&nbsp;
	<a href="docs/README-pt.md">Português</a>
	&nbsp;&nbsp;| &nbsp;&nbsp;
	<a href="docs/README-es.md">Español</a>
	&nbsp;&nbsp;| &nbsp;&nbsp;
	<a href="docs/README-ja.md">Japanese</a>
	&nbsp;&nbsp;| &nbsp;&nbsp;
	<a href="docs/README-zh_CN.md">简体中文</a>
	&nbsp;&nbsp;| &nbsp;&nbsp;
	<a href="docs/README-ro.md">Română</a>
	&nbsp;&nbsp;| &nbsp;&nbsp;
	<a href="docs/README-ar.md">العربية</a>
	&nbsp;&nbsp;| &nbsp;&nbsp;
	<a href="docs/README-ru.md">Русский</a>
</div>

<h3 align="center">
	A powerful, free, and open-source video/audio downloader and media sniffer for Android 7.0+ (API 24-36) powered by yt-dlp, NewPipeExtractor, and AndroidX WebKit.
</h3>
<h4 align="center">
	Created by Denis Çerri
</h4>

<div align="center">

[![GitHub Releases](https://custom-icon-badges.herokuapp.com/badge/Download-blue?style=for-the-badge&logo=download&logoColor=white)](https://github.com/deniscerri/ytdlnis/releases/latest)
[![F-Droid](https://custom-icon-badges.herokuapp.com/badge/FDroid-violet?style=for-the-badge&logo=download&logoColor=white)](https://f-droid.org/en/packages/com.deniscerri.ytdl)
[![IzzyOnDroid repository](https://custom-icon-badges.herokuapp.com/badge/IzzyOnDroid%20Repo-red?style=for-the-badge&logo=download&logoColor=white)](https://apt.izzysoft.de/packages/com.deniscerri.ytdl)
[![Uptodown](https://custom-icon-badges.herokuapp.com/badge/UpToDown-green?style=for-the-badge&logo=download&logoColor=white)](https://ytdlnis.en.uptodown.com/android/download)

![CI](https://github.com/deniscerri/ytdlnis/actions/workflows/android.yml/badge.svg?branch=main&event=pull)
[![Preview release](https://img.shields.io/github/release/deniscerri/ytdlnis.svg?maxAge=3600&include_prereleases&label=preview)](https://github.com/deniscerri/ytdlnis/releases) 
[![Downloads](https://img.shields.io/github/downloads/deniscerri/ytdlnis/total?style=flat-square)](https://github.com/deniscerri/ytdlnis/releases) 
[![Translation status](https://hosted.weblate.org/widgets/ytdlnis/-/svg-badge.svg)](https://hosted.weblate.org/engage/ytdlnis/?utm_source=widget) 
[![community](https://img.shields.io/badge/Discord-YTDLnis-blueviolet?style=flat-square&logo=discord)](https://discord.gg/WW3KYWxAPm) 
[![community](https://img.shields.io/badge/Telegram-YTDLnis-blue?style=flat-square&logo=telegram)](https://t.me/ytdlnis)
[![community](https://img.shields.io/badge/Telegram-Updates-red?style=flat-square&logo=telegram)](https://t.me/ytdlnis_updates)
[![website](https://img.shields.io/badge/Website-orange?style=flat-square&logo=youtube)](https://ytdlnis.org)
![GitHub Sponsor](https://img.shields.io/github/sponsors/deniscerri?label=Sponsor&logo=GitHub)

### Only the links above are verified sources of YTDLnis. Everything else is unofficial.

</div>

---

## 📑 Table of Contents

- [💡 Features](#-features)
  - [⬇️ Downloading & Extraction](#️-downloading--extraction)
  - [🌐 In-App Browser & Media Sniffing](#-in-app-browser--media-sniffing)
  - [✂️ Post-Processing & Audio/Video Editing](#️-post-processing--audiovideo-editing)
  - [🧑‍💻 Power User Tools & Terminal](#-power-user-tools--terminal)
  - [🎨 Design, Personalization & UI](#-design-personalization--ui)
- [🏗️ Technical Architecture & Stack](#️-technical-architecture--stack)
- [📂 Codebase Structure & File-by-File Analysis](#-codebase-structure--file-by-file-analysis)
  - [1. Application Core & Lifecycle](#1-application-core--lifecycle)
  - [2. In-App Browser Subsystem](#2-in-app-browser-subsystem)
  - [3. Core Engine & Package Orchestration](#3-core-engine--package-orchestration)
  - [4. Database & Persistence Layer](#4-database--persistence-layer)
  - [5. Background Work & Services](#5-background-work--services)
  - [6. Extraction & Media Processing Utilities](#6-extraction--media-processing-utilities)
  - [7. User Interface (UI) Components](#7-user-interface-ui-components)
  - [8. Receivers & Intent Integration](#8-receivers--intent-integration)
- [🧩 Plugin Support & External Packages](#-plugin-support--external-packages)
- [🛠️ Building & Testing from Source](#️-building--testing-from-source)
- [📲 Screenshots](#-screenshots)
- [🤖 Automation & Third-Party Integration](#-automation--third-party-integration)
  - [Package Names](#package-names)
  - [Explicit Component Actions](#explicit-component-actions)
  - [Intent Download Automation (Tasker / Automate / Shortcuts)](#intent-download-automation-tasker--automate--shortcuts)
- [🔍 Signature Verification](#-signature-verification)
- [💬 Community & Support](#-community--support)
- [😇 Contributing & Translations](#-contributing--translations)
- [📄 License & Trademark Notice](#-license--trademark-notice)
- [🙏 Acknowledgements](#-acknowledgements)

---

## 💡 Features

### ⬇️ Downloading & Extraction
- **Massive Site Compatibility:** Download audio, video, or run custom CLI commands across [1000+ websites](https://github.com/yt-dlp/yt-dlp/blob/master/supportedsites.md) supported by `yt-dlp` alongside `NewPipeExtractor`.
- **System Share Sheet Integration:** Share a link from any app (YouTube, browser, social media) to trigger the interactive bottom sheet card without launching the full application.
- **Quick Download Mode:** Instant download presets for audio or video without waiting for metadata or format trees to load.
- **Playlists & Bulk Processing:** Edit items individually or batch-edit download type, quality format, target path, filename template, and metadata tags; sort by author, title, duration, or date.
- **Batch Text File Import:** Process `.txt` files containing batches of URLs, playlist links, or search queries sequentially.
- **Queue & Scheduling:** Flexible queue management with custom scheduling by date and time (`AlarmScheduler`), concurrent download limits, and automatic retry.
- **Pause, Resume & Gestures:** Pause and resume active downloads; re-download failed or cancelled items with intuitive swipe gestures.
- **Source Observation (`ObserveSources`):** Monitor YouTube channels, playlists, or RSS feeds in the background and automatically download newly released content with synchronization options.
- **Duplicate & Error Resilience:** Automatic duplicate detection (`AlreadyExistsItem`), with failed metadata fetches saved for one-tap retry.
- **Cloud & External Storage:** Full support for Android Storage Access Framework (SAF), SD cards, USB OTG, and cloud storage providers (e.g., Nextcloud).
- **Live Notifications:** Full Android 16 progress tracking with dynamic status updates, action buttons (pause, cancel), and download speed indicators.

### 🌐 In-App Browser & Media Sniffing
- **Snaptube-like Sniffing Pipeline:** Automatic **detect → select → download** workflow while browsing websites.
- **Multi-Tab Web Browser:** Integrated directly into the navigation system with multi-tab management (`TabSwitcherBottomSheetDialog`), active tab switching, desktop mode, SSL security indicators, and responsive Back/Forward toolbar controls (with automatic overflow fallback when the address field would drop below `128dp`).
- **Address Bar State Machine (`BrowserAddressBarState`):** Pure-Kotlin `VIEWING` / `EDITING` / `SUBMITTING` state machine keeping user-typed URLs safe from background page-load overwrites while syncing Back/Forward and SPA history updates (`doUpdateVisitedHistory`).
- **Multi-Tier Media & Link Detection (`MediaDetector`, `LinkDetector`):**
  - Scans DOM elements (`<video>`, `<audio>`, `<source>`).
  - Extracts OpenGraph metadata (`og:video`, `og:audio`) and Schema.org JSON-LD `VideoObject` definitions.
  - Monitors dynamically loaded media elements via `MutationObserver` and collects page links (`DetectedLinksBottomSheetDialog`).
  - Intercepts network stream requests in real time.
- **Manifest Stream Parsing (`ManifestParser`):** Automatically detects and parses **HLS (`.m3u8`)** and **DASH (`.mpd`)** manifests, presenting resolutions, bitrates, and audio streams without cluttering lists with segmented chunk files (`.ts` / `.m4s`).
- **DRM & Encryption Safeguards:** Identifies Widevine, PlayReady, and CENC encryption indicators with clear protective markers.
- **Unified Detection & Download Pipeline:** Full **100% feature parity with Home**. Tapping the draggable `FloatingDownloadBubble` (`IDLE`, `MEDIA_DETECTED`, `DRAG_HOVER` states, or dropping a URL onto it) routes into `DetectedMediaBottomSheetDialog` / `DownloadBottomSheetDialog` (or `DownloadMultipleBottomSheetDialog` for multi-select with `FormatUtil` presets) powered by `PageMediaResolver` (`MAX_CANDIDATES_PER_PAGE = 20`, SSRF filtering, `CandidateMediaResult` error model) and `ResultRepository` (`yt-dlp` / `NewPipeExtractor`).
- **Session Cookie Synchronization:** `WebViewEngineImpl` extracts active session cookies via `CookieManager` and forwards them to `yt-dlp` via `--add-header` using exact-host matching (`URI(query).host == URI(pageUrl).host`) and scoped temp-file cleanup, while preserving incognito privacy isolation.
- **Private / Incognito Browsing:** Isolated multi-profile incognito engine powered by `WebViewFeature.MULTI_PROFILE` (`IncognitoProfileUtil`), preventing history logging, cookie leakage, and performing cold-start cleanup of stale private sessions.
- **Dedicated Browser Database:** Separate Room database (`browser_database.db`) storing user bookmarks, history, and per-site configurations (desktop mode, custom user agents).
- **Staged GeckoView Ad-Blocking Support:** `org.mozilla.geckoview:geckoview:160.0.20261116130455` is configured in Gradle for upcoming request-level ad blocking, while `WebViewEngineImpl` remains the active `BrowserEngine` implementation.

### ✂️ Post-Processing & Audio/Video Editing
- **Precise Video Cutting:** Cut videos by custom timestamps or chapter markers with unlimited cut intervals, with optional merging into a single output file.
- **Video Cropping:** Crop video frame dimensions directly from the download sheet.
- **Chapter Splitting:** Automatically split downloaded media into individual tracks or files based on video chapters.
- **SponsorBlock Integration:** Query the SponsorBlock API to strip sponsor segments, intros, outros, or mark them as chapters.
- **Embedded & Burned Subtitles:** Download and embed multi-language soft subtitles or burn hard subtitles directly into the video stream.
- **Synced Lyrics Integration:** Query synced or plain lyrics from [lrclib.net](https://lrclib.net), preview and calibrate offset timing, embed into audio ID3 tags, or export as `.lrc` files.
- **Metadata Tagging:** Embed rich metadata (cover art, album, artist, release date, track number, synopsis, description) with customizable regex matching.
- **Compatible Mode:** Automatic re-encoding via FFmpeg to universal formats (e.g., H.264 / AAC in MP4) for legacy devices and car audio systems.
- **Custom Filename Templates:** Live preview templates with dynamic variables (`%(title)s`, `%(uploader)s`, `%(resolution)s`, etc.) and automated subfolder organization.

### 🧑‍💻 Power User Tools & Terminal
- **Integrated Linux Terminal:** Full Termux-based emulator (`terminal-view`, `terminal-emulator`) bundled with bash, Python, pip, FFmpeg, and yt-dlp.
- **Virtual Keys Row:** Dedicated soft keyboard extension with navigation arrows, Ctrl, Alt, Tab, Esc, and custom shortcuts.
- **Command Templates:** Build, save, test, and export customized yt-dlp CLI command templates with syntax highlighting.
- **Cookie Management:** Log in to services through the built-in browser to capture session cookies for downloading private, age-restricted, or member-only content; supports Netscape `cookies.txt` import/export.
- **YouTube Proof-of-Origin (PO) Token Support:**
  - Built-in Node/BGUtils background service (`BgUtilsPoTokenGeneratorService`).
  - Web-based WebView login challenge solver.
  - NewPipeExtractor PO token generator integration.
- **Alternative Extraction Engines:** Switch between `yt-dlp` and `NewPipeExtractor` as the primary metadata extraction pipeline.
- **Pluggable JavaScript Runtimes:** QuickJS, Deno (v2.x), and NodeJS runtimes for executing complex website challenges and signature decryptions.
- **Shizuku Support:** Privileged system operations without requiring full root access.

### 🎨 Design, Personalization & UI
- **Material You (Material 3):** Full dynamic Monet color palette extraction from wallpaper, AMOLED pure black theme, and customizable accent tones.
- **Customizable Navigation:** Reorder or toggle tabs in the bottom navigation bar and navigation rail (Home, Downloads, Browser, More).
- **Incognito & Privacy Mode:** One-tap toggle to suspend history recording, search tracking, and logging.
- **Comprehensive Logging:** Real-time stdout/stderr log viewer for yt-dlp executions with exportable logs.
- **Full Backup & Restore:** Complete backup and restoration (`BackupSettingsUtil`) of preferences, history, command templates, cookies, and scheduled tasks directly from settings or the first-run onboarding screen.
- **Storage Management:** Built-in cache cleaner to purge temporary segments, download fragments, and leftover files.

---

## 🏗️ Technical Architecture & Stack

| Component | Specification |
|---|---|
| **Application Architecture** | Single-module Android (`:app` on disk; `settings.gradle` also lists `:common`, `:library`, `:ffmpeg`) with MVVM, Repository Pattern, and Kotlin Coroutines/Flow |
| **Application ID & Version** | `com.mediasaver.app` (`versionName` `1.0.0`, `versionCode` `1000000`) |
| **Android SDK Targets** | Compile SDK `36` (Android 16), Target SDK `36`, Minimum SDK `24` (Android 7.0) |
| **Toolchain & Compilers** | Gradle `8.13`, Android Gradle Plugin (AGP) `8.13.2`, Kotlin `2.3.0`, KSP `2.3.4`, Java `17` |
| **User Interface** | Material Design Components `1.10.0`, Jetpack Compose `1.10.1` (`material3-android` `1.4.0`), ViewBinding, Navigation Component `2.9.6` |
| **Web & Sniffing Engine** | AndroidX WebKit `1.17.0` (`WebViewEngineImpl`), decoupled `BrowserEngine` interface, multi-profile WebView; GeckoView `160.0.20261116130455` staged in Gradle |
| **Persistence (Room ORM)** | Room `2.8.4`: `MediaSaverDatabase` (v29 schema, auto & manual migrations) for downloader; `BrowserDatabase` (v1) for browser data |
| **Background Processing** | AndroidX WorkManager `2.11.0` (Coroutine Workers), Foreground Services (`DATA_SYNC`, `SPECIAL_USE`), AlarmManager, `WorkerEventBus` |
| **Media Playback** | AndroidX Media3 / ExoPlayer `1.9.0` (Core, DASH, HLS, RTSP, UI) |
| **Terminal Subsystem** | Termux suite (`terminal-view`, `termux-shared`, `terminal-emulator` v0.118.3) with virtual keys |
| **Product Flavors** | `github` (bundled packages), `foss` (F-Droid pure open-source), `izzy` (IzzyOnDroid distribution) |
| **ABI Architectures** | Split APKs & Universal: `arm64-v8a`, `armeabi-v7a`, `x86_64`, `x86` |

---

## 📂 Codebase Structure & File-by-File Analysis

```
ytdlnis-1/
├── app/                                    # Main Android Application Module
│   ├── build.gradle                        # Application build configuration, dependencies, ABI splits & flavors
│   ├── proguard-rules.pro                  # ProGuard / R8 code obfuscation & shrinking rules
│   ├── schemas/                            # Room database schema JSON exports (v1 through v29)
│   ├── src/
│   │   ├── main/
│   │   │   ├── AndroidManifest.xml         # Manifest with service declarations, activities, queries, and permissions
│   │   │   ├── assets/                     # Packaged Python/yt-dlp assets, licenses, browser_start_page.html, po_token.html
│   │   │   ├── java/com/mediasaver/app/    # Primary Kotlin & Java codebase
│   │   │   └── res/                        # UI layouts, menus, drawables, animations, and 50+ localizations
│   │   ├── github/                         # Flavor-specific manifest and configurations for GitHub builds
│   │   ├── test/                           # Unit test suite (13 test files covering browser, resolver, manifests, args, tags)
│   │   └── androidTest/                    # Instrumented Android testing suite
├── demo/                                   # Standalone Kotlin Multiplatform (KMP) demo project (not in root settings.gradle)
├── docs/                                   # Documentation, multi-language guides, and browser/superpowers specs
├── evidence/                               # Device test matrix state (STATE.md) and verification captures
├── fastlane/                               # Fastlane metadata, store descriptions, and promotional screenshots
├── scripts/                                # Maintenance scripts (e.g., fetch_translators.py for Weblate)
├── build.gradle                            # Root buildscript, dependency versions, and global plugin configuration
├── settings.gradle                         # Project definitions (Root project: MediaSaver; includes :common, :app, :library, :ffmpeg)
└── gradle.properties                       # JVM memory allocations, AndroidX flags, and KSP daemon settings
```

### 1. Application Core & Lifecycle
- `App.kt` — Application entry point initializing runtime packages, creating notification channels, setting up default SharedPreferences, applying themes (`ThemeUtil`), executing cold-start cleanup of stale private browser profiles via `IncognitoProfileUtil`, and registering observation alarms.
- `MainActivity.kt` — Primary activity hosting the Jetpack Navigation controller (`NavHostFragment`), dynamic bottom navigation bar/rail (`NavbarUtil`), badge counters for active downloads, Shizuku binding, APK install launcher, and intent routing.
- `ui/BaseActivity.kt` — Abstract base activity managing locale overrides, dynamic theme application, and window edge-to-edge insets.

### 2. In-App Browser Subsystem
Located in `app/src/main/java/com/mediasaver/app/browser/`:
- **`engine/`**
  - `BrowserEngine.kt` — Decoupled interface defining navigation states, media detection flows, loading controls, desktop mode toggles, and JavaScript evaluation.
  - `WebViewEngineImpl.kt` — AndroidX WebKit implementation of `BrowserEngine` managing `WebViewClient`, `WebChromeClient`, `doUpdateVisitedHistory`, incognito multi-profiles (`ProfileStore`), request interception for manifests, and DOM script injection.
  - `BrowserTabManager.kt` — Tab manager handling tab lifecycles, active tab selection (`getActiveEngine()`), closing, and session preservation.
  - `IncognitoProfileUtil.kt` — Single source of truth for private browsing profile identifiers (`ytdlnis_private_` and `MediaSaver_private_`), isolation, and stale profile deletion.
- **`detection/`**
  - `MediaDetector.kt` — Injected JavaScript bridge (`AndroidMediaDetector`) receiving batch detections of DOM `<video>`/`<audio>`, OpenGraph tags, JSON-LD `VideoObject`s, and `MutationObserver` triggers.
  - `LinkDetector.kt` — Injected JavaScript bridge collecting anchor/media page links (`DetectedLink`) for bulk inspection.
  - `ManifestParser.kt` — High-performance stream manifest parser for HLS (`.m3u8`) and DASH (`.mpd`), extracting quality variants, audio tracks, bandwidths, codecs, and DRM indicators.
- **`resolve/`**
  - `PageMediaResolver.kt` — Unified bridge resolving active browser page URLs through `ResultRepository` (`yt-dlp` / `NewPipeExtractor`) with SSRF URL filtering, exact-host cookie scoping, `MAX_CANDIDATES_PER_PAGE = 20` capping, and `CandidateMediaResult` error handling.
- **`data/`**
  - `BrowserDatabase.kt` — Room database (`browser_database.db`) maintaining bookmarks, browsing history, and site-specific rules.
  - `BrowserDao.kt`, `BrowserBookmarkEntity.kt`, `BrowserHistoryEntity.kt`, `BrowserSiteRuleEntity.kt`, `BrowserRepository.kt` — DAOs, entities, and repository abstraction for browser persistence.
- **`model/`**
  - `BrowserTab.kt`, `BrowserAddressBarState.kt`, `BrowserNavigationState.kt`, `DetectedMedia.kt`, `DetectedLink.kt`, `CandidateMediaResult.kt`, `MediaKind.kt`, `DetectionSource.kt` — Data models representing tabs, address bar state machine (`VIEWING`/`EDITING`/`SUBMITTING`), sniffed media/links, resolution results, and navigation state.
- **`ui/`**
  - `BrowserFragment.kt` — User interface featuring URL/search bar, responsive Back/Forward controls (with overflow fallback), reload, tab count chip, desktop toggle, and `FloatingDownloadBubble` trigger.
  - `FloatingDownloadBubble.kt` — Draggable floating download trigger (`IDLE`, `MEDIA_DETECTED`, `DRAG_HOVER`) communicating detected media count, supporting URL drag-and-drop, and persisting position in `BrowserViewModel`.
  - `BrowserViewModel.kt` — ViewModel managing tab states, bubble position `StateFlow`, history/bookmarks queries, page resolution, and active engine bindings.
  - `DetectedMediaBottomSheetDialog.kt` & `DetectedMediaAdapter.kt` — Bottom sheet displaying detected media items with DRM error indicators, single-item routing into `DownloadBottomSheetDialog`, and multi-select routing into `DownloadMultipleBottomSheetDialog`.
  - `DetectedLinksBottomSheetDialog.kt` & `DetectedLinksAdapter.kt` — Bottom sheet displaying detected page links from `LinkDetector`.
  - `TabSwitcherBottomSheetDialog.kt` — Bottom sheet for switching, opening, and closing normal/private browser tabs.
- **`util/`**
  - `BrowserStartPage.kt` — Start-page URL handling and presentation helpers.

### 3. Core Engine & Package Orchestration
Located in `app/src/main/java/com/mediasaver/app/core/`:
- `RuntimeManager.kt` — Central runtime controller managing environment variables (`PATH`, `LD_LIBRARY_PATH`, `PYTHONHOME`), binary permissions (`chmod 755`), process execution via `ProcessBuilder`, stdout/stderr stream piping, and runtime package lifecycles.
- `YTDLUpdater.kt` — Handles automated and manual updates of the yt-dlp executable across stable, nightly, master, or custom repository channels.
- `ZipUtils.kt` — Archive extraction utility for unpacking runtime binaries and Python environments.
- **`packages/`**
  - `PackageBase.kt` — Abstract base class for runtime packages, managing installation status, binary locations, and version verifications.
  - `Python.kt` — Python 3.14 runtime bundled with `curl-cffi` for bypassing anti-bot TLS fingerprinting.
  - `FFmpeg.kt` — FFmpeg 9.0.2 audio/video processing and multiplexing binary.
  - `Aria2c.kt` — Multi-connection download accelerator engine.
  - `NodeJS.kt`, `Deno.kt`, `QuickJS.kt` — JavaScript runtimes executed to solve YouTube signature cipher and token challenges.
- **`stream/`**
  - `StreamGobbler.kt` & `StreamProcessExtractor.kt` — Asynchronously consumes process stdout and stderr, parsing yt-dlp progress lines (percentage, speed, ETA, size) into structured updates.
- **`models/`**
  - `YTDLRequest.kt`, `YTDLOptions.kt`, `ExecuteResponse.kt`, `ExecuteException.kt`, `RuntimeLocation.kt` — Request specifications, CLI arguments builders, and response wrappers.

### 4. Database & Persistence Layer
Located in `app/src/main/java/com/mediasaver/app/database/`:
- `DBManager.kt` — Room database (`MediaSaverDatabase` v29) configuring DAOs, multi-instance invalidation, and migration pipelines.
- `Migrations.kt` — Schema migration definitions spanning 29 database revisions (handling path array formats, column additions, cookie states, and observe rules).
- `Converters.kt` — Room type converters for Gson JSON serialization, lists, and enums.
- **`dao/`**
  - `DownloadDao.kt` — Queries, inserts, and paginated flows (`PagingSource`) for active and queued downloads.
  - `HistoryDao.kt` — Completed and failed download history records with search and filter capabilities.
  - `ObserveSourcesDao.kt` — CRUD operations for monitored channels and playlist observation rules.
  - `CookieDao.kt` — Session cookie storage grouped by domain.
  - `CommandTemplateDao.kt` — Custom yt-dlp command templates with regex matching rules.
  - `LogDao.kt` — Per-item execution and debugging log storage.
  - `SearchHistoryDao.kt`, `TerminalDao.kt`, `ResultDao.kt` — Persistence for search suggestions, terminal session history, and cached query results.
- **`models/`**
  - `DownloadItem.kt`, `HistoryItem.kt`, `Format.kt`, `ChapterItem.kt`, `CookieItem.kt`, `CommandTemplate.kt`, `LogItem.kt`, `ObserveSourcesItem.kt`, etc.

### 5. Background Work & Services
Located in `app/src/main/java/com/mediasaver/app/services/` and `.../work/`:
- `DownloadService.kt` — Foreground execution service managing active downloads, CPU wakelocks, live progress notifications, and process cancellation.
- `BgUtilsPoTokenGeneratorService.kt` — Local Node/JS service hosting the YouTube Proof-of-Origin (PO) token generator.
- `TerminalSessionService.kt` — Bound service managing long-running terminal emulator sessions in the background.
- `DownloadWorker.kt` & `YTDLPCoroutineWorker.kt` — WorkManager workers handling queued and background downloads with automatic retry policies.
- `ObserveSourceWorker.kt` — Scheduled periodic worker querying channels/playlists for newly published media.
- `UpdateCheckWorker.kt` — Periodic worker checking GitHub releases for app and yt-dlp binary updates.
- `MoveCacheFilesWorker.kt` & `CleanUpLeftoverDownloads.kt` — Housekeeping workers transferring downloaded files to final storage destinations and cleaning temporary cache files.

### 6. Extraction & Media Processing Utilities
Located in `app/src/main/java/com/mediasaver/app/util/`:
- **`extractors/`**
  - `ytdlp/YTDLPUtil.kt` — Extensive yt-dlp argument assembly (`concurrent_fragments` default `8`), format sorting, metadata JSON dump parsing, scoped cookie temp-file cleanup, and command building.
  - `ytdlp/AdaptiveConcurrencyManager.kt` — Adaptive download concurrency controller (`ADAPTIVE`, `BALANCED`, `FAST`) responding to thermal, memory, and network conditions.
  - `newpipe/NewPipeUtil.kt` & `NewPipeDownloaderImpl.kt` — Native metadata extraction fallback using TeamNewPipe's `NewPipeExtractor`.
  - `newpipe/potoken/` (`NewPipePoTokenGenerator.kt`, `PoTokenWebView.kt`, `JavascriptUtil.kt`) — Solves YouTube bot detection challenges via automated WebView scripts.
  - `BgUtilsPoTokenGeneratorUtil.kt` — Manages communication with the local BGUtils token generator server.
  - `LrcLibUtil.kt` — Connects to lrclib.net to search, fetch, and align synced lyrics.
  - `YoutubeApiUtil.kt`, `GoogleApiUtil.kt`, `NetworkUtil.kt` — Network helpers, connectivity observers, and API callers.
- **General Utilities**
  - `FileUtil.kt` & `FormatUtil.kt` — File naming, SAF URI conversion, MIME detection, bitrate formatting, generic format presets, and size formatting.
  - `NotificationUtil.kt` — Manages Android notification channels, custom remote views, and live progress indicators.
  - `WorkerEventBus.kt` — Shared `MutableSharedFlow` event bus broadcasting `DownloadWorker.WorkerProgress` updates to the UI.
  - `BackupSettingsUtil.kt` — Serializes and restores application settings, templates, cookies, and history to/from JSON files.
  - `ThemeUtil.kt` & `NavbarUtil.kt` — Dynamic color palette application, navigation bar/rail visibility, and layout configuration.
  - `AlarmScheduler.kt` & `ObserveAlarmScheduler.kt` — Exact scheduling via Android `AlarmManager`.
  - `TemporaryFilesUtil.kt` & `ApkInstallUtil.kt` — Cache file maintenance and in-app APK installer launcher.

### 7. User Interface (UI) Components
Located in `app/src/main/java/com/mediasaver/app/ui/`:
- **`home/`** — Search bar, URL paste detection, clipboard auto-query, format presets, and search suggestions.
- **`downloads/`** — Unified single-page download manager (`DownloadQueueMainFragment`, `UnifiedDownloadAdapter`) displaying active/paused/queued and completed downloads together, with global resume/pause/clear actions and `SubFragmentSheetDialog` sheets for Scheduled, Errored, Cancelled, and Saved items.
- **`downloadcard/`** — Versatile bottom sheet dialogs:
  - `DownloadBottomSheetDialog.kt` — Format selection, audio/video stream picker, subtitle track selector, and template preview.
  - `DownloadMultipleBottomSheetDialog.kt` & `ConfigureDownloadBottomSheetDialog.kt` — Batch item configuration.
  - `CutVideoBottomSheetDialog.kt` — Visual timestamp range slider for cutting videos.
  - `ObserveSourcesBottomSheetDialog.kt` — Configuration sheet for subscribing to channel/playlist updates.
- **`more/`**
  - `terminal/` (`TerminalActivity.kt`, `TerminalFragment.kt`, `VirtualKeysView.kt`) — Full-screen terminal emulator with custom virtual keys.
  - `cookies/` (`CookiesFragment.kt`) — Cookie extractor, web login session recorder, and Netscape format editor.
  - `settings/` — Categorized preference fragments (General, Downloading, Processing, Folder, Updating, Advanced).
- **`welcome/`** (`WelcomeActivity.kt`) — First-run onboarding setup wizard requesting permissions, configuring storage, extracting runtimes, and restoring backups.

### 8. Receivers & Intent Integration
Located in `app/src/main/java/com/mediasaver/app/receiver/`:
- `ShareActivity.kt` — Handles incoming `ACTION_SEND` and `ACTION_SEND_MULTIPLE` intents from other applications.
- `QuickDownloadActivity.kt` — Headless activity executing downloads immediately based on user defaults without presenting UI.
- `NotificationActionReceiver.kt`, `PauseDownloadNotificationReceiver.kt`, `CancelDownloadNotificationReceiver.kt` — Handles user interactions with notification buttons.
- `ObserveBootReceiver.kt`, `ScheduleAlarmReceiver.kt`, `ObserveSourceAlarmReceiver.kt` — Reschedules alarms and observation workers upon device reboot.

---

## 🧩 Plugin Support & External Packages

YTDLnis and MediaSaver support dynamically loadable runtime packages, allowing users to upgrade, downgrade, or swap components independently of the main APK:
- **Python:** Python runtime bundled with `curl-cffi`
- **FFmpeg:** Modern media multiplexer and transcode engine
- **Aria2c:** High-performance multi-connection download utility
- **JS Runtimes:** NodeJS, Deno, and QuickJS engines

Package updates can be installed from the official repository [ytdlnis-packages](https://github.com/deniscerri/ytdlnis-packages/) or managed directly within the application under **Settings → Updating → Packages**.

---

## 🛠️ Building & Testing from Source

### Prerequisites
- Android Studio Ladybug / Meerkat or Android SDK Command-Line Tools
- Java Development Kit (JDK) 17
- Android SDK Platforms 24 through 36

### Build Commands

```bash
# Clone the repository
git clone https://github.com/deniscerri/ytdlnis.git
cd ytdlnis

# Build specific flavors (Debug APKs)
./gradlew :app:assembleGithubDebug   # Full flavor with bundled binaries
./gradlew :app:assembleFossDebug     # F-Droid compatible open-source build
./gradlew :app:assembleIzzyDebug     # IzzyOnDroid release variant

# Build Release APKs (requires signing configuration in keystore.properties)
./gradlew :app:assembleGithubRelease

# Run the complete unit test suite
./gradlew :app:testGithubDebugUnitTest
```

---

## 📲 Screenshots

<div>
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/01.png" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/02.png" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/03.png" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/04.png" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/05.png" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/06.png" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/07.png" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/08.png" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/09.png" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/10.png" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/11.png" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/12.png" width="30%" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/13.png" width="90%" />
</div>

---

## 🤖 Automation & Third-Party Integration

### Package Names
The application namespace and `applicationId` is `com.mediasaver.app` (changed from `com.deniscerri.ytdl` on `main`; existing `com.deniscerri.ytdl` installs cannot upgrade in-place and require backup/restore to migrate local data).

### Explicit Component Actions
The following intent filter actions are exported for third-party launcher or automation integration:
- `com.mediasaver.app.SettingsActivity` (formerly `ytdlnis.settings.SettingsActivity`)
- `com.mediasaver.app.TerminalActivity` (formerly `ytdlnis.TerminalActivity`)
- `com.mediasaver.app.WebViewActivity` (formerly `ytdlnis.WebViewActivity`)
- `com.mediasaver.app.PoTokenWebViewLoginActivity` (formerly `ytdlnis.PoTokenWebViewLoginActivity`)
- `com.mediasaver.app.ResumeActivity` (formerly `ytdlnis.ResumeActivity`)

### Intent Download Automation (Tasker / Automate / Shortcuts)
You can trigger downloads programmatically without user intervention using Android intents.

**Intent Parameters:**
- `TYPE`: `audio` | `video` | `command`
- `BACKGROUND`: `true` | `false` (When set to `true`, starts downloading directly in background without opening bottom sheet cards)
- `android.intent.extra.TEXT`: Target URL string

#### Tasker Configuration Example (Background Audio Download):
1. **Action:** `android.intent.action.SEND`
2. **Category:** `Default`
3. **MIME Type:** `text/*`
4. **Extra:** `android.intent.extra.TEXT:<TARGET_URL>`
5. **Extra:** `TYPE:audio`
6. **Extra:** `BACKGROUND:true`
7. **Package:** `com.mediasaver.app` (or `com.deniscerri.ytdl`)

---

## 🔍 Signature Verification

Official builds are signed with the following certificate fingerprint. If the fingerprint does not match, your package has been modified by an unauthorized distributor:

```
Signer #1 certificate DN: CN=Denis Cerri, OU=Personal, O=Personal, L=Albania, ST=Albania, C=AL
Signer #1 certificate SHA-256 digest: 263645cb5272eb290759fe1f59149ae24df6ce171e9f6666eead981d3fc64c95
Signer #1 certificate SHA-1 digest: 2fec9c2fcef68d29a60857e185c795fec5f56fb6
Signer #1 certificate MD5 digest: 429d0c6315d2f99650f66cc44cf5a794
```

---

## 💬 Community & Support

Join the community for news, updates, and troubleshooting:
- [Discord Server](https://discord.gg/WW3KYWxAPm)
- [Telegram Discussion Group](https://t.me/ytdlnis)
- [Telegram Announcements Channel](https://t.me/ytdlnis_updates)

---

## 😇 Contributing & Translations

Contributions are always welcome! Please see [CONTRIBUTING.MD](CONTRIBUTING.MD) for development guidelines.

Help localize YTDLnis into your language on Weblate:

<div align="center">
<a href="https://hosted.weblate.org/engage/ytdlnis/">
	<img src="https://hosted.weblate.org/widgets/ytdlnis/-/strings/open-graph.png" alt="Translation status" />
</a>
<br><br>
<a href="https://hosted.weblate.org/engage/ytdlnis/">
	<img src="https://hosted.weblate.org/widgets/ytdlnis/-/multi-auto.svg" alt="Translation status" />
</a>
</div>

---

## 📄 License & Trademark Notice

Licensed under the **[GNU General Public License v3.0 (GPLv3)](LICENSE)**.

> **Trademark Notice:**
> Except for source code licensed under GPLv3, all third parties are strictly prohibited from using the "YTDLnis" name or branding as a downloader application, including in forks, derivative works, or unofficial binary distributions.

---

## 💰 Donate

If you enjoy this project and want to support its ongoing development:

<div align="center">
<a href="https://www.buymeacoffee.com/deniscerri">
	<img src="https://raw.githubusercontent.com/WSTxda/WSTxda/main/images/BMC.svg" alt="Donate with Buy Me a Coffee" height="70" />
</a>
</div>

---

## 🙏 Acknowledgements

- **[yt-dlp](https://github.com/yt-dlp/yt-dlp)** and its community for maintaining the backbone extraction engine.
- **[NewPipe / TeamNewPipe](https://github.com/TeamNewPipe/NewPipeExtractor)** for the high-speed Java/Kotlin metadata extractor.
- **[Termux](https://github.com/termux/termux-app)** for providing the terminal emulation foundation.
- **[youtubedl-android](https://github.com/yausername/youtubedl-android)** for pioneering yt-dlp on Android.
- **[Seal](https://github.com/JunkFood02/Seal)** for design inspirations and UI conventions.
- **[dvd](https://github.com/yausername/dvd)** for early Android yt-dlp implementation examples.
- **[decipher3114](https://github.com/decipher3114)** for the application icon design.
- **Weblate translators** and all open-source contributors who have made this project accessible worldwide.
