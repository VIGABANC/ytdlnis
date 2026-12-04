# 01 — Build, Dependencies, Inventory & Repo Hygiene

## 1. Build System & Gradle Configuration

- **Settings (`settings.gradle:17-19`)**: `rootProject.name = "MediaSaver"`, `include ':app'`, `RepositoriesMode.FAIL_ON_PROJECT_REPOS`. *(Refutes `REPO_AUDIT.md:11` and `KMP_MIGRATION_AUDIT.md:7,47-49` claiming `:common`, `:library`, `:ffmpeg` are included.)*
- **Root `build.gradle:32-40`**: AGP `8.13.2`, Kotlin `2.3.0`, KSP `2.3.4`, `serialization` `2.3.0`, `parcelize` `2.3.0`. Legacy unused `ext` vars (`agp_version = '8.1.0'`, `agp_version1 = '7.4.2'`, `jacksonVer = '2.9.8'`, `oldytdlAndroidVer = '0.14.0'`) at lines `8-21`.
- **App `app/build.gradle:28-54`**: `namespace = 'com.mediasaver.app'`, `applicationId 'com.mediasaver.app'`, `compileSdk = 36`, `minSdk 24`, `targetSdk 36`, `versionName '1.0.0'`.
- **Deprecated / Redundant Gradle DSL**:
  - `app/build.gradle:3`: `com.google.android.libraries.mapsplatform.secrets-gradle-plugin:2.0.1` applied with **no `secrets {}` block**.
  - `app/build.gradle:8,144-146`: `kotlin.plugin.compose:2.3.0` alongside deprecated `composeOptions { kotlinCompilerExtensionVersion = '1.10.1' }`.
  - `app/build.gradle:102-118`: deprecated `android.applicationVariants.configureEach`.
  - `app/build.gradle:132-134`: deprecated `kotlinOptions { jvmTarget = '17' }`.
  - `app/build.gradle:154-161`: deprecated `packagingOptions` (use `packaging`).
  - `app/build.gradle:202,208`: duplicate `implementation 'androidx.preference:preference-ktx:1.2.1'`.
  - `app/build.gradle:206`: `androidx.test.ext:junit-ktx:1.3.0` in `implementation` instead of `testImplementation`/`androidTestImplementation`.

## 2. Signing & Release Build Verification

- **ID**: `BLD-01` | **Severity**: Critical | **Status**: CONFIRMED
  - **Location**: `app/build.gradle:31-46,71-85`; `.github/workflows/android.yml:46-51`
  - **Evidence**: `keystore.properties` only configures `signingConfigs.debug` (`app/build.gradle:37-44`, and calls `properties.load(...)` twice at `34,36`). `buildTypes.release` (`71-77`) has **no `signingConfig`**.
  - **Impact**: Every CI release APK (`assembleGithubRelease`, `assembleFossRelease`, `assembleIzzyRelease`) is **unsigned**, even though CI decodes `BASE_64_SIGNING_KEY` and writes `keystore.properties`.
  - **Recommended Fix**: Define `signingConfigs.release` from `keystore.properties` (or env vars) and set `signingConfig = signingConfigs.release` in `buildTypes.release`.

## 3. Dependency Audit

| Dependency | Version | Code Refs | XML Refs | Status |
|---|---|---:|---:|---|
| `io.reactivex.rxjava2:rxandroid` | 2.1.1 | 0 | 0 | **UNUSED** |
| `androidx.legacy:legacy-support-v4` | 1.0.0 | 0 | 0 | **UNUSED** |
| `androidx.core:core-splashscreen` | 1.2.0 | 0 | 0 | **UNUSED** |
| `com.devbrackets.android:exomedia` | 5.2.0 | 6 | 6 | **DUPLICATE / NEAR-UNUSED** (only `exomedia_ic_*` drawables used; playback is `media3`) |
| `androidx.media3:media3-*` | 1.9.0 | 7 | 3 | Active playback stack (duplicated by `exomedia`) |
| `androidx.preference:preference-ktx` | 1.2.1 | 120 | 0 | **DUPLICATE** declaration (`app/build.gradle:202,208`) |
| `androidx.test.ext:junit-ktx` | 1.3.0 | 1 | 0 | **MIS-SCOPED** (`implementation` instead of `androidTestImplementation`) |
| `com.google.code.gson:gson` | 2.13.2 | 6 | 0 | **DUPLICATE** JSON stack (alongside `kotlinx-serialization-json`) |
| `org.jetbrains.kotlinx:kotlinx-serialization-json` | 1.9.0 | 9 | 0 | Active JSON stack |
| `org.apache.commons:commons-compress` | 1.12 | 1 | 0 | **OUTDATED / CVE** (2016 release; upgrade to 1.27+) |
| `commons-io:commons-io` | 2.5 | 4 | 0 | **OUTDATED / CVE** (2016 release; upgrade to 2.18+) |
| `com.squareup.picasso:picasso` + `picasso-transformations` | 2.71828 / 2.4.0 | 4 | 0 | **OUTDATED** (2018; unmaintained) |
| `com.afollestad.materialdialogs` | (transitive) | 7 | 0 | **UNDECLARED-BUT-IMPORTED** (`MDUtil.getStringArray` / `textChanged`) |
| `androidx.compose.*` + `accompanist-webview` | 1.10.1 / 0.36.0 | 6 | 1 | Single `@Composable` (`PoTokenWebViewLoginActivity`); `accompanist-webview` deprecated |
| `dev.rikka.shizuku:api` & `provider` | 13.1.5 | 1 | 1 | Used in `ApkInstallUtil.kt` + `AndroidManifest.xml` |
| `secrets-gradle-plugin` | 2.0.1 | 0 | 0 | **UNUSED** plugin (no `secrets {}` block) |

## 4. Oversized Files (> 800 Lines) & Split Proposals

| File | Lines | Split Proposal |
|---|---:|---|
| `app/src/main/java/com/mediasaver/app/database/viewmodel/DownloadViewModel.kt` | 1282 | Split into `DownloadQueueViewModel`, `DownloadHistoryViewModel`, and `DownloadBatchConfigViewModel`. |
| `app/src/main/java/com/mediasaver/app/ui/downloadcard/CutVideoBottomSheetDialog.kt` | 833 | Extract `VideoPreviewPlayerController` and `CutRangeValidator`. |
| `app/src/main/java/com/mediasaver/app/ui/downloadcard/DownloadMultipleBottomSheetDialog.kt` | 1463 | Extract `BatchFormatConfigurator`, `BatchPathConfigurator`, and `BatchQueueActionHandler`. |
| `app/src/main/java/com/mediasaver/app/ui/downloads/HistoryFragment.kt` | 833 | Merge into parameterized `DownloadStatusListFragment`. |
| `app/src/main/java/com/mediasaver/app/ui/home/HomeFragment.kt` | 1256 | Extract `HomeSearchCoordinator`, `HomeSelectionActionMode`, and `HomeQuickDownloadHandler`. |
| `app/src/main/java/com/mediasaver/app/util/Extensions.kt` | 805 | Split into `ViewExtensions`, `ContextExtensions`, `StringExtensions`, `FlowExtensions`. |
| `app/src/main/java/com/mediasaver/app/util/NotificationUtil.kt` | 960 | Split into `NotificationChannelManager`, `DownloadProgressNotifier`, `WorkerNotificationBuilder`. |
| `app/src/main/java/com/mediasaver/app/util/UiUtil.kt` | 3463 | Split into `DialogUtil`, `ThemeUtil`, `ClipboardUtil`, `FilenameTemplateUtil`, `ShareIntentUtil`, `FormatDisplayUtil`. |
| `app/src/main/java/com/mediasaver/app/util/extractors/ytdlp/YTDLPUtil.kt` | 1943 | Split into `YtdlpMetadataExtractor`, `YtdlpCommandBuilder`, `YtdlpCookieHelper`, `YtdlpFormatMapper`. |
| `app/src/test/java/com/mediasaver/app/browser/PornhubDetectionTest.kt` | 1019 | Split by fixture category (DOM, playerConfig, URL normalization). |

## 5. Resources & Localization Summary

- **Base `values/strings.xml`**: **747** strings.
- **`values-*` directories**: **98** total; **16** have `strings.xml` with **0 strings** (`aeb`, `ang`, `apc`, `ars`, `b+cdo+Hant`, `be`, `bh`, `bhi`, `egy`, `jrb`, `kmr`, `kn`, `lir`, `mfa`, `om`, `peo`).
- **Unused resources**: **41** `R.string.*` keys and **22** `R.drawable.*`/`R.mipmap.*` names have 0 references in `app/src`.
- **Duplicate files (MD5)**: **11** identical file groups (2 empty `strings.xml` groups totaling 16 files, 7 `mipmap-anydpi-v26/ic_launcher_*` groups, `values-land/dimens.xml` == `values-w1240dp/dimens.xml`, `values-sw600dp/attrs.xml` == `values-sw600dp-land/attrs.xml`).

## 6. Manifest Audit (`app/src/main/AndroidManifest.xml`)

- **ID**: `MAN-01` | **Severity**: Critical | **Status**: CONFIRMED
  - **Location**: `app/src/main/AndroidManifest.xml:18`
  - **Evidence**: `<uses-permission android:name="android.permission.ACTION_OPEN_DOCUMENT" />`
  - **Impact**: `ACTION_OPEN_DOCUMENT` is an Intent action, not a runtime/manifest permission; this is a bogus `<uses-permission>` entry.
  - **Recommended Fix**: Remove line 18.
- **ID**: `MAN-02` | **Severity**: High | **Status**: CONFIRMED
  - **Location**: `app/src/main/AndroidManifest.xml:6,13-15`
  - **Evidence**: `WRITE_EXTERNAL_STORAGE` lacks `maxSdkVersion="29"` (or `28`); `MANAGE_EXTERNAL_STORAGE` is requested despite `SECURITY.md:20` claiming media-only access and `FileUtil` supporting SAF.
  - **Recommended Fix**: Add `android:maxSdkVersion="29"` to `WRITE_EXTERNAL_STORAGE` and either justify `MANAGE_EXTERNAL_STORAGE` in `SECURITY.md` or gate it behind SAF-only builds.
- **Exported Components**: `MainActivity` (`exported=true`), `ShareActivity` (`exported=true`, 30+ `VIEW` host filters), `TransparentActivity` (`exported=true`), `SettingsActivity` (`exported=true`), `TerminalActivity` (`exported=true`), 7 `activity-alias` entries (`exported=true`), `ObserveBootReceiver` (`exported=true`), `ShizukuProvider` (`exported=true`, guarded by `INTERACT_ACROSS_USERS_FULL`). Note: `CancelDownloadNotificationReceiver`, `CancelWorkReceiver`, `PauseDownloadNotificationReceiver`, `CancelScheduleAlarmReceiver`, `ScheduleAlarmReceiver` (`538-542`) and `WebViewActivityIncognito` (`529`) omit `android:exported` (safe only because they have no `<intent-filter>`).

## 7. Repo Hygiene

- **Tracked files matching `.gitignore`**: `.idea/` (4 files), `.kotlin/errors/*.log` (8 files), `docs/browser/logs/` (6 files).
- **Root clutter**: 23 root files including 10+ ad-hoc markdowns (`BENCH.md`, `BROWSER_*.md`, `REPORT.md`, `PLAN.md`, `REPO_AUDIT.md`, `KMP_MIGRATION_AUDIT.md`, `YTDLnis_Google_AI_Studio_Prompt_Workflow.md`) and 4 root `.png` screenshots (`screens_combined.png`, `screen_*_review.png`).
- **Translated READMEs**: 11 translated `docs/README-*.md` files plus `README.md` and `demo/README.md`.

## 8. Complete Kotlin/Java File Inventory (324 Files)

| Lines | Layer | File |
|---:|---|---|
| 22 | `test` | `app/src/androidTest/java/com/mediasaver/app/ExampleInstrumentedTest.kt` |
| 154 | `app` | `app/src/main/java/com/mediasaver/app/App.kt` |
| 525 | `app` | `app/src/main/java/com/mediasaver/app/MainActivity.kt` |
| 271 | `app` | `app/src/main/java/com/mediasaver/app/browser/PageContextClassifier.kt` |
| 16 | `browser` | `app/src/main/java/com/mediasaver/app/browser/data/BrowserBookmarkEntity.kt` |
| 61 | `browser` | `app/src/main/java/com/mediasaver/app/browser/data/BrowserDao.kt` |
| 37 | `browser` | `app/src/main/java/com/mediasaver/app/browser/data/BrowserDatabase.kt` |
| 15 | `browser` | `app/src/main/java/com/mediasaver/app/browser/data/BrowserHistoryEntity.kt` |
| 55 | `browser` | `app/src/main/java/com/mediasaver/app/browser/data/BrowserRepository.kt` |
| 14 | `browser` | `app/src/main/java/com/mediasaver/app/browser/data/BrowserSiteRuleEntity.kt` |
| 166 | `browser` | `app/src/main/java/com/mediasaver/app/browser/detection/AdvertisingBlocklist.kt` |
| 94 | `browser` | `app/src/main/java/com/mediasaver/app/browser/detection/LinkDetector.kt` |
| 127 | `browser` | `app/src/main/java/com/mediasaver/app/browser/detection/ManifestParser.kt` |
| 339 | `browser` | `app/src/main/java/com/mediasaver/app/browser/detection/MediaDetector.kt` |
| 382 | `browser` | `app/src/main/java/com/mediasaver/app/browser/detection/PlayerConfigParser.kt` |
| 34 | `browser` | `app/src/main/java/com/mediasaver/app/browser/engine/BrowserEngine.kt` |
| 172 | `browser` | `app/src/main/java/com/mediasaver/app/browser/engine/BrowserTabManager.kt` |
| 31 | `browser` | `app/src/main/java/com/mediasaver/app/browser/engine/IncognitoProfileUtil.kt` |
| 575 | `browser` | `app/src/main/java/com/mediasaver/app/browser/engine/WebViewEngineImpl.kt` |
| 19 | `browser` | `app/src/main/java/com/mediasaver/app/browser/lifecycle/ScanConfig.kt` |
| 71 | `browser` | `app/src/main/java/com/mediasaver/app/browser/lifecycle/ScanDiagnostics.kt` |
| 192 | `browser` | `app/src/main/java/com/mediasaver/app/browser/lifecycle/ScanLifecycleCoordinator.kt` |
| 19 | `browser` | `app/src/main/java/com/mediasaver/app/browser/lifecycle/ScanState.kt` |
| 78 | `browser` | `app/src/main/java/com/mediasaver/app/browser/model/BrowserAddressBarState.kt` |
| 12 | `browser` | `app/src/main/java/com/mediasaver/app/browser/model/BrowserNavigationState.kt` |
| 20 | `browser` | `app/src/main/java/com/mediasaver/app/browser/model/BrowserTab.kt` |
| 33 | `browser` | `app/src/main/java/com/mediasaver/app/browser/model/CandidateMediaResult.kt` |
| 24 | `browser` | `app/src/main/java/com/mediasaver/app/browser/model/DetectedLink.kt` |
| 47 | `browser` | `app/src/main/java/com/mediasaver/app/browser/model/DetectedMedia.kt` |
| 19 | `browser` | `app/src/main/java/com/mediasaver/app/browser/model/DetectionSource.kt` |
| 10 | `browser` | `app/src/main/java/com/mediasaver/app/browser/model/MediaKind.kt` |
| 483 | `browser` | `app/src/main/java/com/mediasaver/app/browser/resolve/PageMediaResolver.kt` |
| 568 | `browser` | `app/src/main/java/com/mediasaver/app/browser/ui/BrowserFragment.kt` |
| 33 | `browser` | `app/src/main/java/com/mediasaver/app/browser/ui/BrowserViewModel.kt` |
| 49 | `browser` | `app/src/main/java/com/mediasaver/app/browser/ui/DetectedLinksAdapter.kt` |
| 76 | `browser` | `app/src/main/java/com/mediasaver/app/browser/ui/DetectedLinksBottomSheetDialog.kt` |
| 170 | `browser` | `app/src/main/java/com/mediasaver/app/browser/ui/DetectedMediaAdapter.kt` |
| 347 | `browser` | `app/src/main/java/com/mediasaver/app/browser/ui/DetectedMediaBottomSheetDialog.kt` |
| 517 | `browser` | `app/src/main/java/com/mediasaver/app/browser/ui/FloatingDownloadBubble.kt` |
| 148 | `browser` | `app/src/main/java/com/mediasaver/app/browser/ui/TabSwitcherBottomSheetDialog.kt` |
| 100 | `browser` | `app/src/main/java/com/mediasaver/app/browser/util/BrowserStartPage.kt` |
| 784 | `app` | `app/src/main/java/com/mediasaver/app/core/RuntimeManager.kt` |
| 124 | `app` | `app/src/main/java/com/mediasaver/app/core/YTDLUpdater.kt` |
| 65 | `app` | `app/src/main/java/com/mediasaver/app/core/ZipUtils.kt` |
| 7 | `core` | `app/src/main/java/com/mediasaver/app/core/models/ExecuteException.kt` |
| 9 | `core` | `app/src/main/java/com/mediasaver/app/core/models/ExecuteResponse.kt` |
| 12 | `core` | `app/src/main/java/com/mediasaver/app/core/models/RuntimeLocation.kt` |
| 62 | `core` | `app/src/main/java/com/mediasaver/app/core/models/YTDLOptions.kt` |
| 55 | `core` | `app/src/main/java/com/mediasaver/app/core/models/YTDLRequest.kt` |
| 12 | `core` | `app/src/main/java/com/mediasaver/app/core/packages/Aria2c.kt` |
| 12 | `core` | `app/src/main/java/com/mediasaver/app/core/packages/Deno.kt` |
| 13 | `core` | `app/src/main/java/com/mediasaver/app/core/packages/FFmpeg.kt` |
| 84 | `core` | `app/src/main/java/com/mediasaver/app/core/packages/NodeJS.kt` |
| 361 | `core` | `app/src/main/java/com/mediasaver/app/core/packages/PackageBase.kt` |
| 15 | `core` | `app/src/main/java/com/mediasaver/app/core/packages/Python.kt` |
| 12 | `core` | `app/src/main/java/com/mediasaver/app/core/packages/QuickJS.kt` |
| 31 | `core` | `app/src/main/java/com/mediasaver/app/core/stream/StreamGobbler.kt` |
| 110 | `core` | `app/src/main/java/com/mediasaver/app/core/stream/StreamProcessExtractor.kt` |
| 96 | `database` | `app/src/main/java/com/mediasaver/app/database/Converters.kt` |
| 114 | `database` | `app/src/main/java/com/mediasaver/app/database/DBManager.kt` |
| 95 | `database` | `app/src/main/java/com/mediasaver/app/database/Migrations.kt` |
| 48 | `database` | `app/src/main/java/com/mediasaver/app/database/Pagination.kt` |
| 97 | `database/dao` | `app/src/main/java/com/mediasaver/app/database/dao/CommandTemplateDao.kt` |
| 45 | `database/dao` | `app/src/main/java/com/mediasaver/app/database/dao/CookieDao.kt` |
| 460 | `database/dao` | `app/src/main/java/com/mediasaver/app/database/dao/DownloadDao.kt` |
| 116 | `database/dao` | `app/src/main/java/com/mediasaver/app/database/dao/HistoryDao.kt` |
| 60 | `database/dao` | `app/src/main/java/com/mediasaver/app/database/dao/LogDao.kt` |
| 39 | `database/dao` | `app/src/main/java/com/mediasaver/app/database/dao/ObserveSourcesDao.kt` |
| 104 | `database/dao` | `app/src/main/java/com/mediasaver/app/database/dao/ResultDao.kt` |
| 25 | `database/dao` | `app/src/main/java/com/mediasaver/app/database/dao/SearchHistoryDao.kt` |
| 48 | `database/dao` | `app/src/main/java/com/mediasaver/app/database/dao/TerminalDao.kt` |
| 5 | `database` | `app/src/main/java/com/mediasaver/app/database/enums/DownloadType.kt` |
| 144 | `database` | `app/src/main/java/com/mediasaver/app/database/enums/MetadataTag.kt` |
| 10 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/AlreadyExistsItem.kt` |
| 21 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/AudioPreferences.kt` |
| 15 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/ChapterItem.kt` |
| 26 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/CommandTemplate.kt` |
| 9 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/CommandTemplateExport.kt` |
| 14 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/CookieItem.kt` |
| 6 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/DownloadIdFormat.kt` |
| 55 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/DownloadItem.kt` |
| 25 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/DownloadItemConfigureMultiple.kt` |
| 27 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/DownloadItemSimple.kt` |
| 11 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/DownloadSizeMetadata.kt` |
| 42 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/Format.kt` |
| 31 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/GithubRelease.kt` |
| 28 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/HistoryItem.kt` |
| 16 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/LogItem.kt` |
| 10 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/PackageItem.kt` |
| 25 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/RestoreAppDataItem.kt` |
| 32 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/ResultItem.kt` |
| 11 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/SearchHistoryItem.kt` |
| 16 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/SearchSettingsItem.kt` |
| 10 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/SearchSuggestionItem.kt` |
| 13 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/TemplateShortcut.kt` |
| 14 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/TerminalItem.kt` |
| 27 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/VideoPreferences.kt` |
| 9 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/YoutubeGeneratePoTokenItem.kt` |
| 14 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/YoutubePlayerClientItem.kt` |
| 42 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/observeSources/ObserveSourcesItem.kt` |
| 10 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/observeSources/ObserveSourcesMonthlyConfig.kt` |
| 9 | `database/model` | `app/src/main/java/com/mediasaver/app/database/models/observeSources/ObserveSourcesWeeklyConfig.kt` |
| 76 | `database/repo` | `app/src/main/java/com/mediasaver/app/database/repository/CommandTemplateRepository.kt` |
| 103 | `database/repo` | `app/src/main/java/com/mediasaver/app/database/repository/CookieRepository.kt` |
| 322 | `database/repo` | `app/src/main/java/com/mediasaver/app/database/repository/DownloadRepository.kt` |
| 181 | `database/repo` | `app/src/main/java/com/mediasaver/app/database/repository/HistoryRepository.kt` |
| 46 | `database/repo` | `app/src/main/java/com/mediasaver/app/database/repository/LogRepository.kt` |
| 61 | `database/repo` | `app/src/main/java/com/mediasaver/app/database/repository/ObserveSourcesRepository.kt` |
| 489 | `database/repo` | `app/src/main/java/com/mediasaver/app/database/repository/ResultRepository.kt` |
| 26 | `database/repo` | `app/src/main/java/com/mediasaver/app/database/repository/SearchHistoryRepository.kt` |
| 195 | `database/vm` | `app/src/main/java/com/mediasaver/app/database/viewmodel/CommandTemplateViewModel.kt` |
| 240 | `database/vm` | `app/src/main/java/com/mediasaver/app/database/viewmodel/CookieViewModel.kt` |
| 43 | `database/vm` | `app/src/main/java/com/mediasaver/app/database/viewmodel/DownloadCardViewModel.kt` |
| 97 | `database/vm` | `app/src/main/java/com/mediasaver/app/database/viewmodel/DownloadMultipleCardViewModel.kt` |
| 1282 | `database/vm` | `app/src/main/java/com/mediasaver/app/database/viewmodel/DownloadViewModel.kt` |
| 349 | `database/vm` | `app/src/main/java/com/mediasaver/app/database/viewmodel/FormatViewModel.kt` |
| 210 | `database/vm` | `app/src/main/java/com/mediasaver/app/database/viewmodel/HistoryViewModel.kt` |
| 81 | `database/vm` | `app/src/main/java/com/mediasaver/app/database/viewmodel/LogViewModel.kt` |
| 102 | `database/vm` | `app/src/main/java/com/mediasaver/app/database/viewmodel/ObserveSourcesViewModel.kt` |
| 542 | `database/vm` | `app/src/main/java/com/mediasaver/app/database/viewmodel/ResultViewModel.kt` |
| 297 | `database/vm` | `app/src/main/java/com/mediasaver/app/database/viewmodel/SettingsViewModel.kt` |
| 135 | `database/vm` | `app/src/main/java/com/mediasaver/app/database/viewmodel/TerminalViewModel.kt` |
| 20 | `database/vm` | `app/src/main/java/com/mediasaver/app/database/viewmodel/WelcomeViewModel.kt` |
| 38 | `database/vm` | `app/src/main/java/com/mediasaver/app/database/viewmodel/YTDLPViewModel.kt` |
| 37 | `app` | `app/src/main/java/com/mediasaver/app/receiver/CancelDownloadNotificationReceiver.kt` |
| 31 | `app` | `app/src/main/java/com/mediasaver/app/receiver/CancelScheduleAlarmReceiver.kt` |
| 15 | `app` | `app/src/main/java/com/mediasaver/app/receiver/CancelWorkReceiver.kt` |
| 33 | `app` | `app/src/main/java/com/mediasaver/app/receiver/ObserveBootReceiver.kt` |
| 30 | `app` | `app/src/main/java/com/mediasaver/app/receiver/ObserveSourceAlarmReceiver.kt` |
| 41 | `app` | `app/src/main/java/com/mediasaver/app/receiver/PauseDownloadNotificationReceiver.kt` |
| 91 | `app` | `app/src/main/java/com/mediasaver/app/receiver/ResumeActivity.kt` |
| 38 | `app` | `app/src/main/java/com/mediasaver/app/receiver/ScheduleAlarmReceiver.kt` |
| 245 | `app` | `app/src/main/java/com/mediasaver/app/receiver/ShareActivity.kt` |
| 77 | `app` | `app/src/main/java/com/mediasaver/app/receiver/TransparentActivity.kt` |
| 159 | `app` | `app/src/main/java/com/mediasaver/app/services/BgUtilsPoTokenGeneratorService.kt` |
| 155 | `app` | `app/src/main/java/com/mediasaver/app/services/TerminalSessionService.kt` |
| 100 | `app` | `app/src/main/java/com/mediasaver/app/ui/BaseActivity.kt` |
| 167 | `ui` | `app/src/main/java/com/mediasaver/app/ui/adapter/ActiveDownloadAdapter.kt` |
| 195 | `ui` | `app/src/main/java/com/mediasaver/app/ui/adapter/ActiveDownloadMinifiedAdapter.kt` |
| 180 | `ui` | `app/src/main/java/com/mediasaver/app/ui/adapter/AlreadyExistsAdapter.kt` |
| 294 | `ui` | `app/src/main/java/com/mediasaver/app/ui/adapter/ConfigureMultipleDownloadsAdapter.kt` |
| 90 | `ui` | `app/src/main/java/com/mediasaver/app/ui/adapter/CookieAdapter.kt` |
| 206 | `ui` | `app/src/main/java/com/mediasaver/app/ui/adapter/DownloadLogsAdapter.kt` |
| 104 | `ui` | `app/src/main/java/com/mediasaver/app/ui/adapter/FormatAdapter.kt` |
| 276 | `ui` | `app/src/main/java/com/mediasaver/app/ui/adapter/GenericDownloadAdapter.kt` |
| 375 | `ui` | `app/src/main/java/com/mediasaver/app/ui/adapter/HistoryPaginatedAdapter.kt` |
| 241 | `ui` | `app/src/main/java/com/mediasaver/app/ui/adapter/HomeAdapter.kt` |
| 38 | `ui` | `app/src/main/java/com/mediasaver/app/ui/adapter/IconsSheetAdapter.kt` |
| 68 | `ui` | `app/src/main/java/com/mediasaver/app/ui/adapter/LogAdapter.kt` |
| 72 | `ui` | `app/src/main/java/com/mediasaver/app/ui/adapter/NavBarOptionsAdapter.kt` |
| 185 | `ui` | `app/src/main/java/com/mediasaver/app/ui/adapter/ObserveSourcesAdapter.kt` |
| 116 | `ui` | `app/src/main/java/com/mediasaver/app/ui/adapter/PackageReleaseAdapter.kt` |
| 97 | `ui` | `app/src/main/java/com/mediasaver/app/ui/adapter/PackagesAdapter.kt` |
| 142 | `ui` | `app/src/main/java/com/mediasaver/app/ui/adapter/PlaylistAdapter.kt` |
| 294 | `ui` | `app/src/main/java/com/mediasaver/app/ui/adapter/QueuedDownloadAdapter.kt` |
| 24 | `ui` | `app/src/main/java/com/mediasaver/app/ui/adapter/SafeGridLayoutManager.kt` |
| 267 | `ui` | `app/src/main/java/com/mediasaver/app/ui/adapter/ScheduledDownloadAdapter.kt` |
| 133 | `ui` | `app/src/main/java/com/mediasaver/app/ui/adapter/SearchSuggestionsAdapter.kt` |
| 38 | `ui` | `app/src/main/java/com/mediasaver/app/ui/adapter/SortableTextItemAdapter.kt` |
| 198 | `ui` | `app/src/main/java/com/mediasaver/app/ui/adapter/TemplatesAdapter.kt` |
| 74 | `ui` | `app/src/main/java/com/mediasaver/app/ui/adapter/TerminalSessionsAdapter.kt` |
| 146 | `ui` | `app/src/main/java/com/mediasaver/app/ui/adapter/YoutubePlayerClientAdapter.kt` |
| 189 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloadcard/AddExtraCommandsDialog.kt` |
| 17 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloadcard/BackgroundToForegroundPageTransformer.kt` |
| 262 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloadcard/ConfigureDownloadBottomSheetDialog.kt` |
| 833 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloadcard/CutVideoBottomSheetDialog.kt` |
| 529 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloadcard/DownloadAudioFragment.kt` |
| 702 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloadcard/DownloadBottomSheetDialog.kt` |
| 330 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloadcard/DownloadCommandFragment.kt` |
| 98 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloadcard/DownloadFragmentAdapter.kt` |
| 1463 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloadcard/DownloadMultipleBottomSheetDialog.kt` |
| 673 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloadcard/DownloadVideoFragment.kt` |
| 181 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloadcard/DownloadsAlreadyExistDialog.kt` |
| 490 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloadcard/FormatSelectionBottomSheetDialog.kt` |
| 8 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloadcard/GUISync.kt` |
| 541 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloadcard/LyricsBottomSheetDialog.kt` |
| 158 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloadcard/MetadataBottomSheetDialog.kt` |
| 590 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloadcard/ObserveSourcesBottomSheetDialog.kt` |
| 526 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloadcard/ResultCardDetailsDialog.kt` |
| 413 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloadcard/SelectPlaylistItemsDialog.kt` |
| 379 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloadcard/crop/CropOverlayView.kt` |
| 599 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloadcard/crop/CropVideoBottomSheetDialog.kt` |
| 155 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloads/ActiveDownloadsFragment.kt` |
| 322 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloads/ActiveQueuedDownloadsFragment.kt` |
| 458 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloads/CancelledDownloadsFragment.kt` |
| 22 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloads/DownloadListFragmentAdapter.kt` |
| 344 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloads/DownloadQueueMainFragment.kt` |
| 466 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloads/ErroredDownloadsFragment.kt` |
| 833 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloads/HistoryFragment.kt` |
| 516 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloads/QueuedDownloadsFragment.kt` |
| 453 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloads/SavedDownloadsFragment.kt` |
| 446 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloads/ScheduledDownloadsFragment.kt` |
| 124 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloads/SubFragmentSheetDialog.kt` |
| 254 | `ui` | `app/src/main/java/com/mediasaver/app/ui/downloads/UnifiedDownloadAdapter.kt` |
| 136 | `ui` | `app/src/main/java/com/mediasaver/app/ui/home/FailedFetchesBottomSheetDialog.kt` |
| 1256 | `ui` | `app/src/main/java/com/mediasaver/app/ui/home/HomeFragment.kt` |
| 138 | `ui` | `app/src/main/java/com/mediasaver/app/ui/home/UpdatesDialog.kt` |
| 462 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/CommandTemplatesFragment.kt` |
| 185 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/MoreFragment.kt` |
| 219 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/ObserveSourcesFragment.kt` |
| 333 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/cookies/CookiesFragment.kt` |
| 301 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/cookies/WebViewActivity.kt` |
| 4 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/cookies/WebViewActivityIncognito.kt` |
| 365 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/downloadLogs/DownloadLogFragment.kt` |
| 296 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/downloadLogs/DownloadLogListFragment.kt` |
| 130 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/BaseSettingsFragment.kt` |
| 96 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/DefaultPreferenceActions.kt` |
| 376 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/MainSettingsFragment.kt` |
| 6 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/NonSearchablePreference.kt` |
| 31 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/PreferenceActivityResultDelegate.kt` |
| 25 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/SettingHost.kt` |
| 7 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/SettingModule.kt` |
| 210 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/SettingsActivity.kt` |
| 118 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/SettingsRegistry.kt` |
| 136 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/TranslatorsDialog.kt` |
| 47 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/advanced/AdvancedSettingsFragment.kt` |
| 173 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/advanced/AdvancedSettingsModule.kt` |
| 389 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/advanced/YoutubePlayerClientFragment.kt` |
| 452 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/advanced/generateyoutubepotokens/GenerateYoutubePoTokensFragment.kt` |
| 278 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/advanced/generateyoutubepotokens/webview/PoTokenWebViewLoginActivity.kt` |
| 36 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/downloading/DownloadSettingsFragment.kt` |
| 319 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/downloading/DownloadSettingsModule.kt` |
| 84 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/folder/FolderSettingsFragment.kt` |
| 315 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/folder/FolderSettingsModule.kt` |
| 37 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/folder/temporary/DangerButtonPreference.kt` |
| 30 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/folder/temporary/SizePreference.kt` |
| 17 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/folder/temporary/TemporaryFilesFragment.kt` |
| 125 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/folder/temporary/TemporaryFilesModule.kt` |
| 31 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/folder/temporary/TemporaryFilesSummaryPreference.kt` |
| 49 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/general/GeneralSettingsFragment.kt` |
| 460 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/general/GeneralSettingsModule.kt` |
| 40 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/processing/ProcessingSettingsFragment.kt` |
| 235 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/processing/ProcessingSettingsModule.kt` |
| 223 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/search/SettingsSearchAdapter.kt` |
| 223 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/updating/PackagesFragment.kt` |
| 107 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/updating/UpdateChannelPreference.kt` |
| 40 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/updating/UpdateSettingsFragment.kt` |
| 144 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/updating/UpdateSettingsModule.kt` |
| 155 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/updating/UpdateStatusCardPreference.kt` |
| 34 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/updating/app/AppUpdateSettingsFragment.kt` |
| 152 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/updating/app/AppUpdateSettingsModule.kt` |
| 34 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/updating/ytdlp/YtdlpUpdateSettingsFragment.kt` |
| 189 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/settings/updating/ytdlp/YtdlpUpdateSettingsModule.kt` |
| 62 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/terminal/KeyShortcutHandler.kt` |
| 354 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/terminal/MkSession.kt` |
| 140 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/terminal/ShortcutBinding.kt` |
| 102 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/terminal/TerminalActivity.kt` |
| 131 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/terminal/TerminalBackEnd.kt` |
| 411 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/terminal/TerminalFragment.kt` |
| 103 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/terminal/TerminalSessionListFragment.kt` |
| 232 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/terminal/TerminalUtils.kt` |
| 43 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/terminal/virtualkeys/SpecialButton.kt` |
| 55 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/terminal/virtualkeys/SpecialButtonState.java` |
| 71 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/terminal/virtualkeys/TerminalViewClient.kt` |
| 168 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/terminal/virtualkeys/VirtualKeyButton.java` |
| 245 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/terminal/virtualkeys/VirtualKeysConstants.java` |
| 202 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/terminal/virtualkeys/VirtualKeysInfo.java` |
| 72 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/terminal/virtualkeys/VirtualKeysListener.kt` |
| 411 | `ui` | `app/src/main/java/com/mediasaver/app/ui/more/terminal/virtualkeys/VirtualKeysView.kt` |
| 158 | `ui` | `app/src/main/java/com/mediasaver/app/ui/welcome/WelcomeActivity.kt` |
| 21 | `ui` | `app/src/main/java/com/mediasaver/app/ui/welcome/WelcomeGuideFragment.kt` |
| 67 | `ui` | `app/src/main/java/com/mediasaver/app/ui/welcome/WelcomeIntroFragment.kt` |
| 297 | `ui` | `app/src/main/java/com/mediasaver/app/ui/welcome/WelcomePermissionsFragment.kt` |
| 171 | `ui` | `app/src/main/java/com/mediasaver/app/ui/welcome/WelcomeUpdatesFragment.kt` |
| 146 | `app` | `app/src/main/java/com/mediasaver/app/util/AlarmScheduler.kt` |
| 299 | `app` | `app/src/main/java/com/mediasaver/app/util/ApkInstallUtil.kt` |
| 281 | `app` | `app/src/main/java/com/mediasaver/app/util/BackupSettingsUtil.kt` |
| 230 | `app` | `app/src/main/java/com/mediasaver/app/util/BgUtilsPoTokenGeneratorUtil.kt` |
| 41 | `app` | `app/src/main/java/com/mediasaver/app/util/CrashListener.kt` |
| 209 | `app` | `app/src/main/java/com/mediasaver/app/util/DownloadQueueUtil.kt` |
| 158 | `app` | `app/src/main/java/com/mediasaver/app/util/DragSelectTouchListener.kt` |
| 805 | `app` | `app/src/main/java/com/mediasaver/app/util/Extensions.kt` |
| 575 | `app` | `app/src/main/java/com/mediasaver/app/util/FileUtil.kt` |
| 412 | `app` | `app/src/main/java/com/mediasaver/app/util/FormatUtil.kt` |
| 48 | `app` | `app/src/main/java/com/mediasaver/app/util/IncognitoViewInflater.kt` |
| 68 | `app` | `app/src/main/java/com/mediasaver/app/util/LocaleUtil.kt` |
| 139 | `app` | `app/src/main/java/com/mediasaver/app/util/NavbarUtil.kt` |
| 960 | `app` | `app/src/main/java/com/mediasaver/app/util/NotificationUtil.kt` |
| 41 | `app` | `app/src/main/java/com/mediasaver/app/util/ObserveAlarmScheduler.kt` |
| 69 | `app` | `app/src/main/java/com/mediasaver/app/util/TemporaryFilesUtil.kt` |
| 220 | `app` | `app/src/main/java/com/mediasaver/app/util/ThemeUtil.kt` |
| 3463 | `app` | `app/src/main/java/com/mediasaver/app/util/UiUtil.kt` |
| 235 | `app` | `app/src/main/java/com/mediasaver/app/util/UpdateUtil.kt` |
| 65 | `app` | `app/src/main/java/com/mediasaver/app/util/VideoPlayerUtil.kt` |
| 14 | `app` | `app/src/main/java/com/mediasaver/app/util/WorkerEventBus.kt` |
| 19 | `util` | `app/src/main/java/com/mediasaver/app/util/extractors/GoogleApiUtil.kt` |
| 146 | `util` | `app/src/main/java/com/mediasaver/app/util/extractors/LrcLibUtil.kt` |
| 71 | `util` | `app/src/main/java/com/mediasaver/app/util/extractors/NetworkUtil.kt` |
| 138 | `util` | `app/src/main/java/com/mediasaver/app/util/extractors/YoutubeApiUtil.kt` |
| 127 | `util` | `app/src/main/java/com/mediasaver/app/util/extractors/newpipe/NewPipeDownloaderImpl.kt` |
| 447 | `util` | `app/src/main/java/com/mediasaver/app/util/extractors/newpipe/NewPipeUtil.kt` |
| 131 | `util` | `app/src/main/java/com/mediasaver/app/util/extractors/newpipe/potoken/JavascriptUtil.kt` |
| 124 | `util` | `app/src/main/java/com/mediasaver/app/util/extractors/newpipe/potoken/NewPipePoTokenGenerator.kt` |
| 318 | `util` | `app/src/main/java/com/mediasaver/app/util/extractors/newpipe/potoken/PoTokenWebView.kt` |
| 230 | `util` | `app/src/main/java/com/mediasaver/app/util/extractors/ytdlp/AdaptiveConcurrencyManager.kt` |
| 1943 | `util` | `app/src/main/java/com/mediasaver/app/util/extractors/ytdlp/YTDLPUtil.kt` |
| 31 | `app` | `app/src/main/java/com/mediasaver/app/work/CancelScheduledDownloadWorker.kt` |
| 616 | `app` | `app/src/main/java/com/mediasaver/app/work/DownloadWorker.kt` |
| 85 | `app` | `app/src/main/java/com/mediasaver/app/work/MoveCacheFilesWorker.kt` |
| 44 | `app` | `app/src/main/java/com/mediasaver/app/work/WorkManagerExtensions.kt` |
| 59 | `app` | `app/src/main/java/com/mediasaver/app/work/YTDLPCoroutineWorker.kt` |
| 50 | `work` | `app/src/main/java/com/mediasaver/app/work/background/CleanUpLeftoverDownloads.kt` |
| 168 | `work` | `app/src/main/java/com/mediasaver/app/work/background/ObserveSourceWorker.kt` |
| 119 | `work` | `app/src/main/java/com/mediasaver/app/work/background/UpdateCheckWorker.kt` |
| 79 | `work` | `app/src/main/java/com/mediasaver/app/work/background/UpdateMultipleDownloadsDataWorker.kt` |
| 94 | `work` | `app/src/main/java/com/mediasaver/app/work/background/UpdateMultipleDownloadsFormatsWorker.kt` |
| 224 | `test` | `app/src/test/java/com/mediasaver/app/ArgumentBuilderTest.kt` |
| 120 | `test` | `app/src/test/java/com/mediasaver/app/DownloadQueueUtilTest.kt` |
| 16 | `test` | `app/src/test/java/com/mediasaver/app/ExampleUnitTest.kt` |
| 114 | `test` | `app/src/test/java/com/mediasaver/app/MetadataTagTest.kt` |
| 58 | `test` | `app/src/test/java/com/mediasaver/app/browser/BrowserIntegrationTest.kt` |
| 264 | `test` | `app/src/test/java/com/mediasaver/app/browser/BrowserSessionPersistenceTest.kt` |
| 136 | `test` | `app/src/test/java/com/mediasaver/app/browser/BrowserStartPageTest.kt` |
| 63 | `test` | `app/src/test/java/com/mediasaver/app/browser/BrowserViewModelBubblePositionTest.kt` |
| 148 | `test` | `app/src/test/java/com/mediasaver/app/browser/FloatingDownloadBubbleTest.kt` |
| 67 | `test` | `app/src/test/java/com/mediasaver/app/browser/ManifestParserTest.kt` |
| 74 | `test` | `app/src/test/java/com/mediasaver/app/browser/MultiSelectRoutingTest.kt` |
| 658 | `test` | `app/src/test/java/com/mediasaver/app/browser/PageMediaResolverTest.kt` |
| 1019 | `test` | `app/src/test/java/com/mediasaver/app/browser/PornhubDetectionTest.kt` |
| 163 | `test` | `app/src/test/java/com/mediasaver/app/browser/PrivateSessionStateTest.kt` |
| 159 | `test` | `app/src/test/java/com/mediasaver/app/browser/ScanLifecycleCoordinatorTest.kt` |
| 194 | `test` | `app/src/test/java/com/mediasaver/app/browser/SearchCardPipelineTest.kt` |
| 214 | `test` | `app/src/test/java/com/mediasaver/app/browser/YouTubeFixtureTest.kt` |
| 85 | `test` | `app/src/test/java/com/mediasaver/app/browser/model/BrowserAddressBarStateTest.kt` |
