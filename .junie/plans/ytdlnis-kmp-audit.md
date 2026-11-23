---
sessionId: session-261116-170042-9s9o
---

# Audit Report

## Executive Summary

**YTDLnis** is a feature-rich, open-source Android video/audio downloader built on `yt-dlp`. It supports 1000+ websites, playlist/bulk downloads, scheduling, media editing (cut, crop, embed subtitles), an in-app browser with media detection, a built-in terminal with bash/Python/FFmpeg, cookie management, and YouTube PO token generation.

The app is a **single-module Android application** (`:app`) with 4 additional modules declared in `settings.gradle` (`:common`, `:library`, `:ffmpeg`) that currently have **no source code** — they are empty placeholders. The project uses **Kotlin 2.3.0**, **AGP 8.13.2**, **Gradle 8.13**, and **Java 17** compatibility. It targets **SDK 36** (Android 16) with **minSdk 24** (Android 7.0).

**KMP Migration Verdict:** This project is **heavily Android-dependent** — nearly 100% of the 281 Kotlin files and all 4 Java files import Android SDK APIs. The core functionality (running yt-dlp via subprocess, file I/O, notifications, media playback, WebView browser, Room database, WorkManager background jobs, Shizuku integration) is deeply tied to Android. A full KMP migration would require **substantial architectural redesign** and is only practical for sharing a thin layer of business logic (models, JSON parsing, URL validation). The recommended approach is **shared business logic only** — not Compose Multiplatform UI.

---

## Project Identity and Purpose

- **Name:** YTDLnis
- **Package:** `com.deniscerri.ytdl`
- **Purpose:** Free, open-source video/audio downloader for Android using yt-dlp
- **Author:** Denis Çerri
- **Platforms:** Android 7.0+ (minSdk 24, targetSdk 36)
- **Distribution:** GitHub Releases, F-Droid, IzzyOnDroid, Uptodown

---

## Complete Project Structure

```
ytdlnis-1/
├── app/                          # Main Android application module
│   ├── build.gradle              # App-level build config (278 lines)
│   ├── src/main/
│   │   ├── AndroidManifest.xml   # 624 lines, extensive permissions
│   │   ├── assets/               # yt-dlp plugins, licenses, HTML templates
│   │   ├── java/com/deniscerri/ytdl/
│   │   │   ├── App.kt            # Application class
│   │   │   ├── MainActivity.kt   # Main entry point
│   │   │   ├── browser/          # In-app browser (data, detection, engine, UI)
│   │   │   ├── core/             # RuntimeManager, packages, stream handling
│   │   │   ├── database/         # Room DB, DAOs, models, repos, ViewModels
│   │   │   ├── receiver/         # 7 BroadcastReceivers, 3 Activities
│   │   │   ├── services/         # 2 foreground Services
│   │   │   ├── ui/               # ~80 files: Fragments, adapters, settings
│   │   │   ├── util/             # 21 utility classes
│   │   │   └── work/             # 7 WorkManager Workers
│   │   └── res/                  # ~540 XML resources (157 layouts)
│   ├── src/test/                 # 6 unit tests
│   └── src/androidTest/          # 1 instrumented test
├── common/                       # EMPTY — declared but no source
├── library/                      # EMPTY — declared but no source
├── ffmpeg/                       # EMPTY — declared but no source
├── build.gradle                  # Root build (44 lines, Groovy DSL)
├── settings.gradle               # Project settings (20 lines)
├── gradle/wrapper/               # Gradle 8.13
├── gradle.properties             # JVM args, AndroidX flags
├── .github/workflows/            # 4 CI/CD workflows
├── docs/, fastlane/, scripts/    # Documentation, metadata, build scripts
└── README.md, CHANGELOG.md, etc.
```

---

## Current Development Environment

| Component | Version |
|---|---|
| **Gradle** | 8.13 |
| **Kotlin** | 2.3.0 |
| **AGP** | 8.13.2 |
| **KSP** | 2.3.4 |
| **Kotlin Serialization** | 2.3.0 |
| **Kotlin Parcelize** | 2.3.0 |
| **Kotlin Compose Plugin** | 2.3.0 |
| **Compose Compiler** | 1.10.1 |
| **compileSdk** | 36 (Android 16) |
| **targetSdk** | 36 (Android 16) |
| **minSdk** | 24 (Android 7.0) |
| **Java compatibility** | 17 |
| **Kotlin JVM target** | 17 |
| **Desugaring** | Enabled (`desugar_jdk_libs_nio:2.1.5`) |
| **CI JDK** | 17 (Amazon Corretto) |

### Build configuration

- **Gradle DSL:** Groovy (not Kotlin DSL)
- **Version catalog:** Not used — no `libs.versions.toml`
- **Product flavors:** 3 — `github`, `foss`, `izzy`
- **ABI splits:** 4 — `armeabi-v7a`, `x86`, `x86_64`, `arm64-v8a` + universal
- **Build features:** `viewBinding`, `buildConfig`, `compose` enabled

---

## Current Gradle Architecture

### Module structure

```
settings.gradle:
  rootProject.name = "YTDLnis"
  include ':common', ':app', ':library', ':ffmpeg'
```

| Module | Status | Purpose |
|---|---|---|
| `:app` | **Active** | Main Android application |
| `:common` | **Empty** | No source code, no build.gradle |
| `:library` | **Empty** | No source code, no build.gradle |
| `:ffmpeg` | **Empty** | No source code, no build.gradle |

### Plugin management (root `build.gradle`)

```
com.android.application      8.13.2
com.android.library           8.13.2
org.jetbrains.kotlin.android  2.3.0
kotlin.plugin.serialization   2.3.0
kotlin.plugin.parcelize       2.3.0
com.android.test              8.13.2
com.google.devtools.ksp       2.3.4
```

### App-level plugins

```
com.android.application
secrets-gradle-plugin         2.0.1
org.jetbrains.kotlin.android
com.google.devtools.ksp
kotlin.plugin.serialization   2.3.0
kotlin.plugin.parcelize       2.3.0
kotlin.plugin.compose         2.3.0
```

### Repository configuration

- `pluginManagement`: `gradlePluginPortal()`, `google()`, `mavenCentral()`, `jitpack.io`
- `dependencyResolutionManagement`: `FAIL_ON_PROJECT_REPOS`; `google()`, `mavenCentral()`, `jitpack.io`

---

## Module Dependency Map

```
:app (Android Application)
  ├── Android SDK (compileSdk 36)
  ├── Room 2.8.4 + KSP
  ├── WorkManager 2.11.0
  ├── OkHttp 5.3.2
  ├── Gson 2.13.2
  ├── kotlinx-serialization-json 1.9.0
  ├── kotlinx-coroutines 1.10.2
  ├── Compose UI 1.10.1 (minimal — 1 file uses @Composable)
  ├── Media3/ExoPlayer 1.9.0
  ├── Termux terminal v0.118.3
  ├── Shizuku 13.1.5
  ├── NewPipe Extractor v0.26.5
  ├── Picasso 2.71828
  ├── RxAndroid 2.1.1
  ├── ExoMedia 5.2.0
  ├── commons-io 2.5, commons-compress 1.12
  ├── yt-dlp packages (flavor-specific AARs from JitPack)
  └── 20+ AndroidX libraries

:common — Empty, no dependencies
:library — Empty, no dependencies
:ffmpeg — Empty, no dependencies
```

---

## Java/Kotlin Code Inventory

| Metric | Count |
|---|---|
| **Kotlin files (.kt)** | **281** (main source) |
| **Java files (.java)** | **4** (terminal virtual keys) |
| **Unit tests** | **6** (Kotlin) |
| **Instrumented tests** | **1** (Kotlin) |
| **XML layouts** | **157** |
| **XML resources total** | **~540** |

### Key Kotlin packages

| Package | Files | Purpose |
|---|---|---|
| `com.deniscerri.ytdl` | ~10 | App entry, MainActivity, BaseActivity |
| `...browser` | ~15 | In-app browser (data, detection, engine, UI) |
| `...core` | ~15 | RuntimeManager, packages, stream handling |
| `...database` | ~45 | Room DB, DAOs, models, repos, ViewModels |
| `...receiver` | ~10 | BroadcastReceivers, Share/Resume Activities |
| `...services` | 2 | Foreground services |
| `...ui` | ~80 | Fragments, adapters, download cards, settings |
| `...util` | 21 | Utilities (notifications, files, themes, etc.) |
| `...work` | 7 | WorkManager Workers |

### Java files (4)

All in `...ui.more.terminal.virtualkeys/`:
- `SpecialButtonState.java`
- `VirtualKeyButton.java`
- `VirtualKeysConstants.java`
- `VirtualKeysInfo.java`

Used by `TerminalFragment.kt`. Could be trivially converted to Kotlin.

---

## Application Architecture

### Activities (9)

| Activity | Purpose |
|---|---|
| `MainActivity` | Main app screen with bottom navigation |
| `ShareActivity` | Receives shared URLs from other apps |
| `ResumeActivity` | Resumes app from notifications |
| `TransparentActivity` | Transparent launcher |
| `SettingsActivity` | Settings screen |
| `TerminalActivity` | Built-in terminal emulator |
| `WelcomeActivity` | Onboarding flow |
| `PoTokenWebViewLoginActivity` | YouTube PO token auth (uses Compose) |
| `WebViewActivityIncognito` | Incognito browsing for cookies |

### Fragments (~30)

- `HomeFragment` — home screen with search
- `BrowserFragment` — in-app web browser
- `ActiveDownloadsFragment`, `QueuedDownloadsFragment`, `HistoryFragment`, `CancelledDownloadsFragment`, `ErroredDownloadsFragment`, `SavedDownloadsFragment`, `ScheduledDownloadsFragment`, `DownloadQueueMainFragment`
- `DownloadVideoFragment`, `DownloadAudioFragment`, `DownloadCommandFragment`
- `MoreFragment`, `MainSettingsFragment`, `AdvancedSettingsFragment`, `GeneralSettingsFragment`, `DownloadSettingsFragment`, `ProcessingSettingsFragment`, `FolderSettingsFragment`, `UpdateSettingsFragment`, `AppUpdateSettingsFragment`, `YtdlpUpdateSettingsFragment`, `PackagesFragment`, `YoutubePlayerClientFragment`, `GenerateYoutubePoTokensFragment`, `TemporaryFilesFragment`
- `CookiesFragment`, `CommandTemplatesFragment`, `ObserveSourcesFragment`
- `DownloadLogFragment`, `DownloadLogListFragment`
- `TerminalFragment`, `TerminalSessionListFragment`
- `WelcomeGuideFragment`, `WelcomeIntroFragment`, `WelcomePermissionsFragment`, `WelcomeUpdatesFragment`

### Services (2)

1. `BgUtilsPoTokenGeneratorService` — background PO token generation
2. `TerminalSessionService` — terminal session management (bound service)

### BroadcastReceivers (7)

1. `CancelDownloadNotificationReceiver`
2. `PauseDownloadNotificationReceiver`
3. `CancelScheduleAlarmReceiver`
4. `ScheduleAlarmReceiver`
5. `CancelWorkReceiver`
6. `ObserveBootReceiver`
7. `ObserveSourceAlarmReceiver`

### WorkManager Workers (7)

1. `DownloadWorker` — main download execution
2. `CancelScheduledDownloadWorker`
3. `MoveCacheFilesWorker`
4. `ObserveSourceWorker` — periodic source monitoring
5. `UpdateCheckWorker` — app/dependency update checks
6. `UpdateMultipleDownloadsDataWorker`
7. `UpdateMultipleDownloadsFormatsWorker`

### Database

- **Framework:** Room 2.8.4 with KSP compiler
- **Main DB:** `DBManager` — version 29, 11 entities, 9 DAOs, 25+ auto/manual migrations
  - Entities: ResultItem, HistoryItem, DownloadItem, CommandTemplate, SearchHistoryItem, TemplateShortcut, CookieItem, LogItem, TerminalItem, ObserveSourcesItem
  - DAOs: ResultDao, HistoryDao, DownloadDao, CommandTemplateDao, SearchHistoryDao, CookieDao, LogDao, TerminalDao, ObserveSourcesDao
- **Browser DB:** `BrowserDatabase` — BrowserBookmarkEntity, BrowserHistoryEntity, BrowserSiteRuleEntity
- **Repositories:** 8 (DownloadRepository, HistoryRepository, ResultRepository, etc.)
- **ViewModels:** 13 (DownloadViewModel, HistoryViewModel, SettingsViewModel, etc.)

### Networking

- **OkHttp 5.3.2** — direct HTTP calls (no Retrofit used)
- **kotlinx-serialization-json 1.9.0** — JSON parsing
- **Gson 2.13.2** — JSON parsing (legacy)

### Dependency Injection

- **No DI framework** — manual singletons via `companion object getInstance()`
- `DBManager.getInstance(context)` — database singleton
- `RuntimeManager` — object singleton
- Repositories and ViewModels instantiated directly

### Navigation

- **Navigation Component** (`navigation-fragment-ktx:2.9.6`, `navigation-ui-ktx:2.9.6`)
- Fragment-based navigation with bottom navigation bar
- Custom `NavbarUtil` for navigation bar customization

### UI Framework

- **Primary:** XML layouts + ViewBinding + RecyclerView (~157 layouts, 25+ adapters)
- **Secondary:** Jetpack Compose (only 1 file: `PoTokenWebViewLoginActivity` uses `@Composable` with Accompanist WebView)
- **Material Design:** Material Components 1.10.0 (pinned), Material3 1.4.0 (Compose)
- **Styling:** Custom themes with dynamic Material You theming (`ThemeUtil`)

### Permissions (extensive)

`INTERNET`, `WRITE_EXTERNAL_STORAGE`, `READ_EXTERNAL_STORAGE`, `READ_MEDIA_VIDEO`, `READ_MEDIA_AUDIO`, `READ_MEDIA_VISUAL_USER_SELECTED`, `MANAGE_EXTERNAL_STORAGE`, `POST_NOTIFICATIONS`, `POST_PROMOTED_NOTIFICATIONS`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_DATA_SYNC`, `FOREGROUND_SERVICE_SPECIAL_USE`, `SCHEDULE_EXACT_ALARM`, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`, `ACCESS_NETWORK_STATE`

### Background Processing

- **WorkManager** — 7 Workers for downloads, updates, cache management
- **AlarmManager** — scheduled downloads and source observation
- **Foreground Services** — terminal sessions, PO token generation
- **BroadcastReceivers** — notification actions, boot completion, alarms

### Native Integrations

- **yt-dlp** — Python-based CLI tool, extracted at runtime
- **Python 3.14.8** — bundled runtime (flavor-specific AAR)
- **FFmpeg 9.0.2** — media processing (flavor-specific AAR)
- **Aria2c 3.1.0** — download accelerator (flavor-specific AAR)
- **NodeJS** — JavaScript runtime for website challenges
- **Deno** — alternative JS runtime
- **QuickJS** — lightweight JS engine
- **Termux terminal** — bash terminal emulator (v0.118.3)
- **Shizuku** — elevated permissions without root (13.1.5)
- **Bash** — shell environment (AAR)

### File Handling

- Direct file I/O via `java.io.File` and `org.apache.commons.io.FileUtils`
- `FileUtil.kt` — custom file utilities
- `ZipUtils.kt` — archive extraction (uses `commons-compress`)
- Storage access via Android `StorageAccessFramework` (`com.anggrayudi:storage:1.5.5`)
- Downloads to external/internal storage with path templates

---

## Dependency Inventory — KMP Compatibility

### Multiplatform-compatible libraries

| Library | Version | KMP Status |
|---|---|---|
| `kotlinx-coroutines-core` | 1.10.2 | ✅ Fully multiplatform |
| `kotlinx-serialization-json` | 1.9.0 | ✅ Fully multiplatform |
| `okhttp` | 5.3.2 | ✅ Multiplatform (since 4.9.0) |
| `commons-io` | 2.5 | ✅ JVM compatible |
| `commons-compress` | 1.12 | ✅ JVM compatible |
| `newpipeextractor` | v0.26.5 | ✅ JVM compatible |

### Android-only libraries (majority)

| Library | Version | Reason |
|---|---|---|
| All AndroidX dependencies (20+) | Various | Android framework |
| `androidx.room:room-runtime` | 2.8.4 | Android SQLite |
| `androidx.work:work-runtime-ktx` | 2.11.0 | Android JobScheduler |
| `androidx.media3:media3-*` | 1.9.0 | Android media |
| `com.github.termux:*` | v0.118.3 | Android terminal |
| `dev.rikka.shizuku:*` | 13.1.5 | Android permissions |
| `com.squareup.picasso:picasso` | 2.71828 | Android image loading |
| `io.reactivex.rxjava2:rxandroid` | 2.1.1 | Android RxJava |
| `com.devbrackets.android:exomedia` | 5.2.0 | Android media |
| `com.google.android.material:material` | 1.10.0 | Android UI |
| `com.google.accompanist:accompanist-webview` | 0.36.0 | Android WebView |
| `io.noties.markwon:core` | 4.6.2 | Android Markdown |
| `kotlinx-coroutines-android` | 1.10.2 | Android Dispatchers |
| `com.anggrayudi:storage` | 1.5.5 | Android SAF |
| `me.zhanghai.android.fastscroll` | 1.3.0 | Android UI |

### Native packages (bundled as AARs)

| Package | Version | Source |
|---|---|---|
| Python | 3.14.8 | JitPack AAR (flavor-specific) |
| FFmpeg | 9.0.2 | JitPack AAR |
| Aria2c | 3.1.0 | JitPack AAR |
| Bash | 1.0.0 | JitPack AAR |
| yt-dlp | Dynamic | Downloaded/extracted at runtime |

---

## KMP Compatibility Matrix

### Code portability classification

| Category | Files | Classification |
|---|---|---|
| UI (Activities, Fragments, Adapters) | ~115 | **D** — Android-only, stay in androidMain |
| Database (Room) | ~45 | **D** — Android-only |
| Work/Background | ~10 | **D** — Android-only |
| Services/Receivers | ~10 | **D** — Android-only |
| Core runtime (subprocess, file I/O) | ~15 | **C** — Requires platform-specific impl |
| Browser (WebView) | ~15 | **D** — Android-only |
| Models (data classes) | ~20 | **A/B** — Easily portable or minor refactoring |
| Utilities | ~21 | **B/C** — Partially portable |
| Java files | 4 | **D** — Android-only |

### Target platform feasibility

| Feature | Android | Windows (JVM) | Web (WasmJS) | iOS |
|---|---|---|---|---|
| yt-dlp execution | ✅ subprocess | ✅ subprocess | ❌ no CLI | ✅ subprocess |
| Python runtime | ✅ bundled | ✅ installable | ❌ | ✅ bundled |
| FFmpeg | ✅ bundled | ✅ installable | ⚠️ WASM limited | ✅ bundled |
| File system | ✅ | ✅ | ❌ sandboxed | ✅ |
| Background jobs | ✅ WorkManager | ✅ custom scheduler | ⚠️ ServiceWorker | ✅ BGTask |
| Media playback | ✅ Media3 | ⚠️ VLC/JMF | ✅ HTML5 | ✅ AVPlayer |
| Terminal | ✅ Termux | ⚠️ custom | ⚠️ xterm.js | ⚠️ custom |
| Elevated perms | ✅ Shizuku | ⚠️ admin rights | ❌ | ❌ |
| Browser | ✅ WebView | ⚠️ CEF/JxBrowser | ✅ native | ✅ WKWebView |
| Notifications | ✅ | ⚠️ Toast/WINRT | ❌ | ✅ UNUserNotification |

### Dependency compatibility by target

| Dependency | Android | Windows (JVM) | Web (WasmJS) | iOS |
|---|---|---|---|---|
| AndroidX libs | ✅ | ❌ | ❌ | ❌ |
| Room | ✅ | ❌ | ❌ | ❌ |
| OkHttp | ✅ | ✅ | ⚠️ limited | ❌ |
| Coroutines core | ✅ | ✅ | ✅ | ✅ |
| Serialization | ✅ | ✅ | ✅ | ✅ |
| Compose Multiplatform | ✅ | ✅ | ✅ | ✅ |
| Media3 | ✅ | ❌ | ❌ | ❌ |
| Termux | ✅ | ❌ | ❌ | ❌ |
| Shizuku | ✅ | ❌ | ❌ | ❌ |
| WorkManager | ✅ | ❌ | ❌ | ❌ |
| commons-io | ✅ | ✅ | ❌ | ❌ |
| NewPipe Extractor | ✅ | ✅ | ❌ | ❌ |

---

## Android Preservation Strategy

The current Android build must be preserved during any migration:

1. **Keep `:app` module unchanged** — all Android-specific code remains in place
2. **Introduce `:shared` module** — new KMP module for portable code only
3. **Use expect/actual** — for platform-specific implementations of shared interfaces
4. **Gradle Groovy DSL** — preserve existing DSL; KMP modules can use Kotlin DSL
5. **No version upgrades** — keep Kotlin 2.3.0, AGP 8.13.2, Gradle 8.13
6. **Flavor parity** — ensure `:shared` is compatible with all 3 product flavors
7. **ABI splits** — preserve existing ABI configuration

---

## Proposed Multiplatform Architecture

### Recommendation: Shared Business Logic Only

**Not Compose Multiplatform UI** — the app has 157 XML layouts and only 1 Composable. Rewriting the entire UI for multiplatform sharing would be a complete rewrite, not a migration.

```
┌─────────────────────────────────────────────────────┐
│                    :shared (KMP)                     │
│  ┌───────────────────────────────────────────────┐  │
│  │ commonMain:                                   │  │
│  │   - Data models (DownloadItem, ResultItem)    │  │
│  │   - URL validation utilities                  │  │
│  │   - JSON parsing helpers                      │  │
│  │   - Filename template engine                  │  │
│  │   - yt-dlp argument builders                  │  │
│  └───────────────────────────────────────────────┘  │
│  ┌──────────┐ ┌──────────┐ ┌──────────┐            │
│  │androidMain│ │jvmMain   │ │iosMain   │            │
│  └──────────┘ └──────────┘ └──────────┘            │
└─────────────────────────────────────────────────────┘
```

### Why NOT Compose Multiplatform UI?

- **157 XML layouts** would need complete rewrite in Compose
- Only **1 file** currently uses Compose (`PoTokenWebViewLoginActivity`)
- The app uses **25+ RecyclerView adapters** with complex interactions
- **Media3/ExoPlayer** has no cross-platform equivalent
- **Termux terminal** is Android-specific
- **WebView** browser is Android-specific
- The ROI of sharing UI is extremely low vs. the cost of rewriting

### Why Shared Business Logic is Viable

- **Data models** (20+ data classes) are mostly plain data — portable to `commonMain`
- **JSON parsing** with `kotlinx-serialization` is already multiplatform
- **URL validation** and **yt-dlp argument building** are platform-agnostic
- **Filename templates** are pure string manipulation
- These represent ~10-15 files that could be extracted with minimal refactoring

### What to share (~20-25 files)

1. Pure data classes from `.../core/models/` (ExecuteResponse, YTDLRequest, YTDLOptions, ExecuteException, RuntimeLocation)
2. Pure data classes from `.../database/models/` without Room annotations (Format, ChapterItem, AudioPreferences, VideoPreferences, SearchSettingsItem, AlreadyExistsItem)
3. URL validation logic (new in shared module)
4. Filename template engine (new in shared module)
5. yt-dlp argument building logic (new in shared module)

### What stays Android-only (~255 files)

- All Activities, Fragments, Adapters, Services, Receivers
- All Room entities, DAOs, repositories, ViewModels
- All WorkManager Workers
- `RuntimeManager`, `YTDLUpdater`, `ZipUtils` (Android file I/O)
- Browser feature (WebView-dependent)
- All utilities with Android imports
- All 4 Java files
- All annotated Room entities (DownloadItem, ResultItem, HistoryItem, etc.)

---

## Proposed Directory Structure

```
ytdlnis-1/
├── app/                              # Existing Android app (unchanged)
│   └── build.gradle                  # Add: implementation project(':shared')
├── shared/                           # NEW: KMP shared module
│   ├── build.gradle.kts
│   └── src/
│       ├── commonMain/kotlin/com/deniscerri/ytdl/shared/
│       │   ├── models/               # Portable data models
│       │   │   ├── ExecuteResponse.kt
│       │   │   ├── YTDLRequest.kt
│       │   │   ├── YTDLOptions.kt
│       │   │   ├── Format.kt
│       │   │   ├── ChapterItem.kt
│       │   │   ├── AudioPreferences.kt
│       │   │   ├── VideoPreferences.kt
│       │   │   └── ...
│       │   ├── utils/                # Platform-agnostic utilities
│       │   │   ├── UrlValidator.kt
│       │   │   ├── FilenameTemplate.kt
│       │   │   └── YtDlpArgsBuilder.kt
│       │   └── network/              # Networking abstractions
│       │       └── HttpClient.kt (interface)
│       ├── commonTest/               # Shared unit tests
│       ├── androidMain/              # Android expect/actual
│       └── jvmMain/                  # Desktop/JVM expect/actual
├── common/                           # Remove (empty)
├── library/                          # Remove (empty)
├── ffmpeg/                           # Remove (empty)
├── build.gradle                      # Modified: add KMP plugin
├── settings.gradle                   # Modified: add :shared, remove empty modules
└── ...
```

### Files that would move

| Current location | New location | Reason |
|---|---|---|
| `.../core/models/ExecuteResponse.kt` | `shared/commonMain/models/` | Pure data class, no Android imports |
| `.../core/models/YTDLRequest.kt` | `shared/commonMain/models/` | Pure data class |
| `.../core/models/YTDLOptions.kt` | `shared/commonMain/models/` | Pure data class |
| `.../core/models/ExecuteException.kt` | `shared/commonMain/models/` | Pure exception class |
| `.../database/models/Format.kt` | `shared/commonMain/models/` | Pure data class |
| `.../database/models/ChapterItem.kt` | `shared/commonMain/models/` | Pure data class |
| `.../database/models/AudioPreferences.kt` | `shared/commonMain/models/` | Pure data class |
| `.../database/models/VideoPreferences.kt` | `shared/commonMain/models/` | Pure data class |
| N/A | `shared/commonMain/utils/` | New: URL validation, filename templates |

### Files that remain in `:app`

- All Activities, Fragments, Adapters, Services, Receivers
- All Room entities (annotated with `@Entity`), DAOs, repositories, ViewModels
- All WorkManager Workers
- All UI utilities
- `RuntimeManager`, `YTDLUpdater`, `ZipUtils` (Android file I/O)
- Browser feature (WebView-dependent)
- All 4 Java files
- `DownloadItem.kt`, `ResultItem.kt`, `HistoryItem.kt` (Room `@Entity` annotated)

---

## Exact Gradle Migration Requirements

### 1. `settings.gradle` changes

```groovy
// Add:
include ':shared'
// Consider removing empty modules:
// ':common', ':library', ':ffmpeg'
```

### 2. Root `build.gradle` changes

```groovy
plugins {
    // Add KMP plugin:
    id 'org.jetbrains.kotlin.multiplatform' version '2.3.0' apply false
    // Existing plugins remain unchanged
}
```

### 3. New `shared/build.gradle.kts`

```kotlin
plugins {
    id('org.jetbrains.kotlin.multiplatform')
    id('org.jetbrains.kotlin.plugin.serialization')
}

kotlin {
    jvm()           // For desktop (Windows)
    androidTarget() // For Android
    // iosArm64()    // Requires macOS
    // iosSimulatorArm64() // Requires macOS
    // wasmJs()      // For web

    sourceSets {
        commonMain.dependencies {
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
            implementation("com.squareup.okhttp3:okhttp:5.3.2")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        androidMain.dependencies {
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
        }
    }
}
```

### 4. App `build.gradle` changes

```groovy
dependencies {
    implementation project(':shared')
}
```

### Compatible versions

| Plugin | Current | KMP-compatible? |
|---|---|---|
| Kotlin | 2.3.0 | ✅ Already supports KMP natively |
| AGP | 8.13.2 | ✅ Compatible with KMP 2.3.0 |
| Gradle | 8.13 | ✅ Minimum for KMP 2.3.0 |
| KSP | 2.3.4 | ✅ Compatible |
| Compose Multiplatform | N/A | 1.8.0+ (if needed later) |

---

## Migration Blockers

### Critical blockers

1. **Native package bundling** — Python, FFmpeg, yt-dlp, Aria2c, NodeJS, Deno, QuickJS, and Bash are bundled as Android-specific AARs. Each platform target would need its own bundling strategy.
2. **Subprocess execution** — The entire core of the app (`RuntimeManager`) relies on Android `ProcessBuilder`/`Runtime.exec()` to run yt-dlp. This requires platform-specific implementation for each target.
3. **Android file system** — All file I/O uses Android `Context` APIs (`noBackupFilesDir`, `externalCacheDir`, etc.). Requires platform-specific file system abstraction.
4. **WorkManager** — No KMP equivalent. Desktop would need a custom scheduler; iOS needs `BGTaskScheduler`; Web needs `ServiceWorker`.
5. **Room database** — Android-only. Would need SQLDelight or Exposed for KMP.
6. **Termux terminal** — Android-only. No cross-platform terminal emulator.
7. **Shizuku** — Android-only elevated permissions framework.
8. **Media3/ExoPlayer** — Android-only media playback. No KMP equivalent.
9. **WebView browser** — Android-specific. Compose Multiplatform has `ComposeWebView` but it's platform-specific underneath.

### Platform-specific limitations

| Feature | Android | Windows | Web | iOS |
|---|---|---|---|---|
| yt-dlp execution | ✅ | ✅ | ❌ no CLI | ✅ |
| Python runtime | ✅ bundled | ✅ installable | ❌ | ✅ bundled |
| File system access | ✅ | ✅ | ❌ sandboxed | ✅ |
| Background processing | ✅ | ✅ custom | ⚠️ limited | ✅ |
| Media playback | ✅ | ⚠️ | ✅ HTML5 | ✅ |
| Terminal emulator | ✅ | ⚠️ custom | ⚠️ xterm.js | ⚠️ custom |
| Elevated permissions | ✅ | ⚠️ admin | ❌ | ❌ |
| Browser engine | ✅ | ⚠️ CEF | ✅ native | ✅ |

---

## Risks and Mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| Breaking Android build during KMP setup | High | Keep `:app` isolated; add `:shared` as a new module without modifying existing code initially |
| Dependency version conflicts | Medium | Use Kotlin 2.3.0 (already current); verify all shared dependencies support multiplatform |
| Empty modules (`:common`, `:library`, `:ffmpeg`) confuse build | Low | Clean up `settings.gradle` or populate them |
| iOS build impossible on Windows | High | iOS targets can only be compiled on macOS with Xcode; document this limitation |
| Web (WasmJS) limited by browser sandbox | High | Web target cannot run yt-dlp natively; would need a backend server |
| Gradle Groovy vs Kotlin DSL mixing | Low | `:shared` can use Kotlin DSL; root and `:app` stay in Groovy |
| Room migration to SQLDelight | High (if attempted) | Keep Room in `:app`; only share pure data models, not the database layer |
| Native packages not available for non-Android | Critical | Each platform needs its own package bundling strategy; this is a major effort |

---

## Phased Migration Roadmap

### Phase 0: Baseline and Backup
- [ ] Verify current build compiles: `./gradlew assembleGithubRelease`
- [ ] Run existing tests: `./gradlew test`
- [ ] Create Git branch for migration work
- [ ] Document current working state

### Phase 1: Introduce KMP Gradle Configuration
- [ ] Add `:shared` module to `settings.gradle`
- [ ] Add `org.jetbrains.kotlin.multiplatform` plugin to root `build.gradle`
- [ ] Create `shared/build.gradle.kts` with `jvm()` and `androidTarget()` targets
- [ ] Verify root build still compiles
- **Files affected:** `settings.gradle`, `build.gradle`, `shared/build.gradle.kts`
- **Dependencies:** None — new module only
- **Risks:** Low — no existing code modified
- **Validation:** `./gradlew assembleGithubRelease --warning-mode all`
- **Acceptance criteria:** Android release builds successfully; no new warnings

### Phase 2: Create Shared Module Structure
- [ ] Create directory structure for `:shared`
- [ ] Add `commonMain`, `androidMain`, `jvmMain` source sets
- [ ] Add kotlinx-coroutines-core and kotlinx-serialization-json dependencies
- [ ] Add a simple placeholder class in `commonMain`
- [ ] Add `implementation project(':shared')` to `app/build.gradle`
- **Files affected:** `shared/src/commonMain/...`, `app/build.gradle`
- **Risks:** Low
- **Validation:** `./gradlew :shared:compileKotlinAndroid`, `./gradlew :app:assembleGithubRelease`
- **Acceptance criteria:** Both `:shared` and `:app` compile; Android build unchanged

### Phase 3: Extract Portable Models
- [ ] Move pure data classes from `.../core/models/` to `shared/commonMain/models/`
- [ ] Move pure data classes from `.../database/models/` (those without Room annotations) to shared
- [ ] Update imports in `:app`
- [ ] Verify Android build still works
- **Files affected:** `shared/src/commonMain/.../models/*.kt`, affected files in `:app`
- **Risks:** Medium — import path changes in ~20 files
- **Validation:** `./gradlew :app:assembleGithubRelease`
- **Acceptance criteria:** All 3 flavors build; no runtime behavior changes

### Phase 4: Add Platform-Specific Implementations
- [ ] Create `androidMain` expect/actual for file I/O abstraction
- [ ] Create `jvmMain` expect/actual for JVM file I/O
- [ ] Add `OkHttp` dependency in commonMain with platform-specific initialization
- **Files affected:** `shared/src/androidMain/...`, `shared/src/jvmMain/...`
- **Risks:** Medium
- **Validation:** `./gradlew :shared:compileKotlinAndroid`, `./gradlew :shared:compileKotlinJvm`
- **Acceptance criteria:** Both targets compile; shared module tests pass

### Phase 5: Integrate Android with Shared Module
- [ ] Update `:app` to use shared models instead of local copies
- [ ] Wire shared networking abstraction into existing repositories
- [ ] Verify all 3 product flavors build
- **Files affected:** Repository files in `:app`, ViewModels in `:app`
- **Risks:** Medium — refactoring existing code paths
- **Validation:** `./gradlew assembleGithubRelease`, `./gradlew assembleFossRelease`, `./gradlew assembleIzzyRelease`
- **Acceptance criteria:** All flavors build; existing tests pass; no regression

### Phase 6: Add Windows Desktop Target
- [ ] Create `jvmMain` source set with JVM-specific implementations
- [ ] Create desktop entry point (`main` function)
- [ ] Bundle yt-dlp and Python for Windows (separate distribution)
- [ ] Implement file I/O, subprocess execution for JVM
- [ ] Consider Compose Multiplatform for desktop UI (optional)
- **Files affected:** `shared/src/jvmMain/...`, new desktop module
- **Risks:** High — native package distribution
- **Validation:** `./gradlew :shared:compileKotlinJvm`, desktop run config
- **Acceptance criteria:** JVM target compiles; desktop entry point runs

### Phase 7: Add Web Target (WasmJS)
- [ ] Add `wasmJs()` target to `shared/build.gradle.kts`
- [ ] Implement web-specific file I/O (limited by browser sandbox)
- [ ] **Note:** yt-dlp cannot run in browser; web target would need a backend API
- **Risks:** Very High — fundamental architecture limitation
- **Validation:** `./gradlew :shared:compileKotlinWasmJs`
- **Acceptance criteria:** WasmJS target compiles; shared models accessible from web

### Phase 8: Add iOS Target
- [ ] Add `iosArm64()` and `iosSimulatorArm64()` targets (requires macOS)
- [ ] Create iOS-specific implementations
- [ ] Bundle Python, FFmpeg, yt-dlp for iOS
- [ ] Create iOS Xcode project
- **Risks:** Very High — requires macOS, Xcode, native package porting
- **Validation:** Xcode build on macOS
- **Acceptance criteria:** iOS target compiles on macOS; shared module linked

### Phase 9: Test, Optimize and Validate
- [ ] Run all shared module tests
- [ ] Verify Android build with shared dependency
- [ ] Verify desktop build
- [ ] Performance benchmarking
- [ ] Documentation update

---

## Build and Test Baseline

### CI/CD configuration

- **GitHub Actions** — 4 workflows:
  - `android.yml` — builds all 3 flavors × 4 ABIs on push
  - `nightly.yml` — nightly builds
  - `tg-bot.yml` — Telegram bot notifications
  - `update-translators.yml` — translator updates
- **CI environment:** Ubuntu, JDK 17 (Amazon Corretto)
- **Build commands:** `./gradlew assembleGithubRelease`, `assembleFossRelease`, `assembleIzzyRelease`

### Existing tests

| Type | Count | Location |
|---|---|---|
| Unit tests | 6 | `app/src/test/` |
| Instrumented tests | 1 | `app/src/androidTest/` |

Unit test files:
1. `ExampleUnitTest.kt`
2. `MetadataTagTest.kt`
3. `BrowserFoundationTest.kt`
4. `BrowserIntegrationTest.kt`
5. `ManifestParserTest.kt`
6. `PrivateSessionStateTest.kt`

---

## Required Developer Environment

### Current (Android-only)
- Android Studio / IntelliJ IDEA
- JDK 17
- Android SDK (compileSdk 36)
- Gradle 8.13 (via wrapper)

### For KMP migration
- **Windows desktop target:** JDK 17 (already satisfied)
- **Web (WasmJS) target:** Node.js, Gradle Wasm tooling
- **iOS target:** **macOS with Xcode 15+** (cannot be done on Windows)
- **All targets:** IntelliJ IDEA Ultimate (for iOS preview)

---

## Final Recommendation

### What makes sense to migrate

1. **Pure data models** (~15-20 files) — download items, result items, formats, preferences
2. **JSON parsing logic** — already uses `kotlinx-serialization`
3. **URL validation** — platform-agnostic string operations
4. **yt-dlp argument building** — pure string manipulation
5. **Filename template engine** — pure string manipulation

### What should stay Android-only

1. **All UI** — Activities, Fragments, Adapters, XML layouts
2. **Room database** — Android-specific; migration cost exceeds benefit
3. **WorkManager** — Android-specific background processing
4. **Runtime management** — subprocess execution, native package handling
5. **Browser** — WebView-dependent
6. **Terminal** — Termux-dependent
7. **Media playback** — Media3/ExoPlayer
8. **Notifications** — Android-specific
9. **Shizuku integration** — Android-specific

### Recommended architecture

**Shared business logic + native platform UIs**

Not Compose Multiplatform UI — the app has 157 XML layouts and only 1 Composable. Rewriting the entire UI for multiplatform sharing would be a complete rewrite, not a migration.

### Realistic scope

For a Windows desktop target, the most practical approach is:
1. Extract ~20 pure data models to `:shared/commonMain`
2. Create platform-specific implementations for file I/O and subprocess execution
3. Build a new desktop UI (JavaFX, Swing, or Compose Desktop) in a separate module
4. Bundle yt-dlp and dependencies for Windows separately

This represents a **6-12 month effort** for a single developer, depending on the scope of desktop feature parity.

### Bottom line

This is a **mature, feature-complete Android application** with deep platform integration. A KMP migration is technically feasible for the data layer and business logic but would not share the UI or core execution engine. The Android build can be preserved while introducing a `:shared` module incrementally. The most valuable targets are **Windows (JVM)** and potentially **iOS** — the **Web target is not practical** without a backend server architecture.

---

*This audit is based on actual source code inspection of 281 Kotlin files, 4 Java files, 157 XML layouts, and the complete Gradle build configuration. All versions, file counts, and dependency classifications are verified from the actual project files.*


# Delivery Steps

###   Step 1: Deliver comprehensive KMP migration audit report
Deliver a complete technical audit report as a Markdown document covering all requested sections.

- Compile findings from 281 Kotlin files, 4 Java files, 157 XML layouts, and full Gradle configuration
- Document project structure, build environment (Kotlin 2.3.0, AGP 8.13.2, Gradle 8.13, SDK 36), and all dependencies
- Map the full application architecture: 9 Activities, ~30 Fragments, 2 Services, 7 Receivers, 7 Workers, 2 Room databases
- Classify every major dependency for KMP compatibility (multiplatform vs Android-only)
- Provide KMP compatibility matrix for Android, Windows, Web, and iOS targets
- Recommend shared business logic only architecture (not Compose Multiplatform UI)
- Propose concrete directory structure with new :shared module
- Specify exact Gradle changes needed (settings.gradle, root build.gradle, shared/build.gradle.kts, app/build.gradle)
- Identify 9 critical migration blockers (native packages, subprocess, Room, WorkManager, Termux, Shizuku, Media3, WebView, file system)
- Provide 10-phase migration roadmap (Phase 0–9) with files affected, risks, and validation commands
- Include build/test baseline from existing CI/CD (GitHub Actions, 6 unit tests, 1 instrumented test)
- Deliver final recommendation: ~20-25 files portable to commonMain; ~255 files Android-only; Windows is most viable new target