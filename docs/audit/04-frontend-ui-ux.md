# 04 — Frontend, UI & UX Audit

> **Scope**: 40 `*Fragment.kt` + 20 `*BottomSheet*`/`*Dialog*` + 15 `*ViewModel.kt` + 166 layouts, Compose usage, duplicated download screens, dead code, commented-out code, accessibility, localization, design system, and Browser UX.

---

## 1. Architecture & UI Stack

- **Mixed ViewModel Reactivity**:
  - **Flow / StateFlow**: `BrowserViewModel`, `DownloadCardViewModel`, `DownloadMultipleCardViewModel`, `FormatViewModel`, `HistoryViewModel`, `ResultViewModel`, `SettingsViewModel`, `TerminalViewModel`.
  - **LiveData-only (`.asLiveData()`)**: `CommandTemplateViewModel`, `CookieViewModel`, `LogViewModel`, `ObserveSourcesViewModel`.
  - **Hybrid**: `DownloadViewModel` mixes `LiveData`/`asLiveData()` and `StateFlow`/`Flow`.
  - **Ad-hoc / Stateless**: `WelcomeViewModel.kt:7-19` uses plain mutable `var` fields (`page`, `updateApp`) with no reactive stream; `YTDLPViewModel.kt:11-37` is a stateless wrapper.
- **ID**: `UI-01` | **Severity**: Medium | **Status**: CONFIRMED
  - **Location**: `app/src/main/java/com/mediasaver/app/ui/more/settings/advanced/generateyoutubepotokens/webview/PoTokenWebViewLoginActivity.kt:205-207,229-262`
  - **Evidence**:
    ```kotlin
    @Composable
    fun WebViewView(url: String, webViewClient: AccompanistWebViewClient) {
        Scaffold(modifier = Modifier.fillMaxSize()) { padding ->
    ```
  - **Impact**: The **entire** Compose compiler plugin, `compose-ui`, `compose-runtime`, `material3-android`, and deprecated `accompanist-webview:0.36.0` are pulled in solely for this single `@Composable` wrapping an imperative Android `WebView` (plus `mutableStateOf`/`mutableStateMapOf` in `TerminalViewModel.kt:13-15` and `TerminalSessionService.kt:14-15,25-26`, and unused `TerminalUtils.kt:31-32`).
  - **Recommended Fix**: **Drop Compose**. Replace `<ComposeView>` in `webview_potoken_activity.xml:50` with `<WebView>` (matching `WebViewActivity.kt`), migrate `TerminalViewModel`/`TerminalSessionService` to `MutableStateFlow`, and remove all Compose + Accompanist dependencies from `app/build.gradle`.

---

## 2. Findings

### Duplicated Screens & Lifecycle Bugs

- **ID**: `UI-02` | **Severity**: High | **Status**: CONFIRMED
  - **Location**: `ui/downloads/CancelledDownloadsFragment.kt:57-115`, `ErroredDownloadsFragment.kt:58-116`, `SavedDownloadsFragment.kt:57-116`, `ScheduledDownloadsFragment.kt:54-112`
  - **Evidence**:
    ```kotlin
    fragmentView = inflater.inflate(R.layout.generic_list, container, false)
    lifecycleScope.launch {
        downloadViewModel.cancelledDownloads.collectLatest { adapter.submitData(it) }
    }
    ```
  - **Impact**: ~1,823 lines of near-identical boilerplate across 4 fragments (plus `GenericDownloadAdapter.kt`, `ScheduledDownloadAdapter.kt`, `QueuedDownloadAdapter.kt`). `ScheduledDownloadsFragment.kt:78-79` also uses `ViewModelProvider(this)` instead of `requireActivity()`. Meanwhile `DownloadQueueMainFragment.kt:314-326` already implements `DECISIONS.md` Item 1 (unified screen with `UnifiedDownloadAdapter`), yet still launches these 4 legacy fragments inside `SubFragmentSheetDialog`.
  - **Recommended Fix**: Replace all 4 fragments + 3 adapters with a single parameterized `DownloadStatusListFragment(statusFilter: DownloadStatus)` and `UnifiedDownloadAdapter` / parameterized `PagingDataAdapter`.

- **ID**: `UI-03` | **Severity**: High | **Status**: CONFIRMED
  - **Location**: `ui/downloadcard/DownloadAudioFragment.kt:57`, `DownloadVideoFragment.kt:59`, `browser/ui/DetectedMediaBottomSheetDialog.kt:48-57`, `browser/ui/TabSwitcherBottomSheetDialog.kt:25-28`
  - **Evidence**:
    ```kotlin
    class DownloadAudioFragment(private var resultItem: ResultItem? = null, ...) : Fragment(), GUISync
    ```
  - **Impact**: Non-default Fragment/BottomSheetDialogFragment constructors throw `Fragment$InstantiationException` on configuration change or Android process death restoration. `DownloadAudioFragment` (529 lines) and `DownloadVideoFragment` (673 lines) also duplicate `shownFields`, Gson cloning, `observeFormatUpdates()`, and `GUISync`.
  - **Recommended Fix**: Use `newInstance(...)` with `Bundle` arguments / `SavedStateHandle` (or shared `BrowserViewModel` for browser sheets), and extract a shared `BaseMediaDownloadFragment` for Audio/Video.

### Dead Code & Commented-Out Code

- **ID**: `UI-04` | **Severity**: Medium | **Status**: CONFIRMED
  - **Location**: `DownloadListFragmentAdapter.kt:8`, `ActiveQueuedDownloadsFragment.kt:30`, `ActiveDownloadsFragment.kt:40`, `QueuedDownloadsFragment.kt:59`, `LogAdapter.kt:13`
  - **Evidence**: `git grep` across `app/src/main` shows 0 references to `DownloadListFragmentAdapter`, `ActiveQueuedDownloadsFragment`, and `LogAdapter`. `fragment_downloads.xml` is only referenced by `ActiveQueuedDownloadsFragment.kt:67`, making `ActiveDownloadsFragment`, `ActiveDownloadAdapter`, `QueuedDownloadsFragment`, and `QueuedDownloadAdapter` transitively unreachable.
  - **Recommended Fix**: Delete these 7 dead classes and `res/layout/fragment_downloads.xml`.

- **ID**: `UI-05` | **Severity**: Low | **Status**: CONFIRMED
  - **Location**: `CutVideoBottomSheetDialog.kt` (109 lines), `HomeFragment.kt` (54), `YTDLPUtil.kt` (30), `HomeAdapter.kt` (27), `TerminalFragment.kt` (20) — **434 commented-code-like lines** total across `app/src/main/java`.
  - **Recommended Fix**: Remove all commented-out code blocks; rely on git history.

### Accessibility, Localization & Design System

- **ID**: `UI-06` | **Severity**: Medium | **Status**: CONFIRMED
  - **Location**: `res/layout/fragment_more.xml:19`, `layout_package_update_snackbar.xml:33`, `layout_update_snackbar.xml:35`, `no_results.xml:17`; `active_download_card.xml:50-51`; `download_card.xml:77`; `FloatingDownloadBubble.kt:98-128`
  - **Evidence**:
    ```kotlin
    // FloatingDownloadBubble.kt:98-128 updates badge count & color, never contentDescription
    ```
  - **Impact**: 4 `ImageView`s lack `contentDescription`, 7 clickable targets are `< 48dp` (`20dp`–`40dp`), and `FloatingDownloadBubble` never updates `contentDescription` dynamically for TalkBack when `mediaCount` or `currentState` changes.
  - **Recommended Fix**: Add `contentDescription` (or `importantForAccessibility="no"` for decorative icons), expand touch targets to `>= 48dp` via `minWidth`/`minHeight` or `TouchDelegate`, and update `FloatingDownloadBubble.contentDescription` on state/count changes.

- **ID**: `UI-07` | **Severity**: Medium | **Status**: CONFIRMED
  - **Location**: `app/build.gradle:163,167`; `res/values-*/strings.xml`; `MainActivity.kt:443`, `DownloadLogFragment.kt:130`, `FileUtil.kt:518,555`
  - **Evidence**:
    ```groovy
    lint { disable 'MissingTranslation', 'RestrictedApi' }
    androidResources { generateLocaleConfig = true }
    ```
  - **Impact**: **16 locale directories** (`aeb`, `ang`, `apc`, `ars`, `b+cdo+Hant`, `be`, `bh`, `bhi`, `egy`, `jrb`, `kmr`, `kn`, `lir`, `mfa`, `om`, `peo`) have `strings.xml` with **0 strings**, yet `generateLocaleConfig = true` advertises them to Android! Additionally, 7 `Toast.makeText` calls use hardcoded English strings (`"Couldn't read file"`, `"Log is deleted!"`, `"Error opening file!"`, `"Error sharing files!"`).
  - **Recommended Fix**: Remove the 16 empty locale directories (or exclude them from `localeConfig`), localize the 7 hardcoded Toasts, and re-enable `MissingTranslation` as a lint warning.

- **ID**: `UI-08` | **Severity**: Low | **Status**: CONFIRMED
  - **Location**: `values/themes.xml:15`, `values-night/themes.xml:15`, `values/colors.xml:1-411`, `values/dimens.xml:1-5`, `FloatingDownloadBubble.kt:123`
  - **Evidence**:
    ```xml
    <item name="android:windowOptOutEdgeToEdgeEnforcement" tools:targetApi="35">true</item>
    ```
  - **Impact**: Opts out of Android 15 edge-to-edge enforcement; `dimens.xml` defines only 2 tokens (`elevation_6dp`, `elevation_2dp`), `values-land/dimens.xml` and `values-w1240dp/dimens.xml` are empty, and `FloatingDownloadBubble.kt:123` hardcodes `Color.parseColor("#E53935")`.
  - **Recommended Fix**: Define spacing/radius/typography tokens in `dimens.xml`, replace hardcoded hex colors with `?attr/colorError` / theme attributes, and plan edge-to-edge migration.

### Browser UX

- **ID**: `UI-09` | **Severity**: Low | **Status**: CONFIRMED
  - **Location**: `BrowserFragment.kt:370-394`, `DetectedMediaBottomSheetDialog.kt:111-118,230-261,335-341`, `ScanLifecycleCoordinator.kt:55-120`
  - **Impact**: The `detect -> select -> download` flow, finite scan FSM (`IDLE -> SCANNING -> SETTLING -> DONE`), empty states, and disabled download button (`selectedCount > 0`) work as designed in `REPORT.md`. Minor dead branch at `DetectedMediaBottomSheetDialog.kt:111-118` (`if (selected.isEmpty())` inside click listener of a disabled button) and non-default constructors (`UI-03`).
