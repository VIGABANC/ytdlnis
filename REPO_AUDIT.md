# Repository Audit Report — YTDLnis+ Browser Extension

**Audit Date:** November 16, 2026  
**Reference Commit:** `17ba89dcb6527d2eac1215edb839ac2f6eae3c69`  
**Current Branch:** `feature/browser-snaptube`  

---

## 1. Build Environment & Baseline Facts
- **HEAD Commit:** `17ba89d` (Merge pull request #1497 from weblate/weblate-ytdlnis-strings)
- **Modules in settings.gradle:** `:app`, `:common`, `:library`, `:ffmpeg`
- **Gradle Version:** Gradle 8.13 (wrapper)
- **Android Gradle Plugin (AGP):** 8.13.2
- **Kotlin Version:** 2.3.0
- **KSP Version:** 2.3.4
- **Compile SDK / Target SDK:** 36 / 36
- **Min SDK:** 24
- **JVM Target:** Java 17
- **Material Components:** Strictly pinned to `'1.10.0'` in `app/build.gradle`
- **Room Database:** Version `29`, named `YTDLnisDatabase` in `DBManager.kt`
- **Dependency Resolution Mode:** `RepositoriesMode.FAIL_ON_PROJECT_REPOS` in `settings.gradle`. All repository declarations must be in `settings.gradle`.
- **Baseline Test Execution:** `.\gradlew.bat :app:testGithubDebugUnitTest` executed and passed cleanly (`BUILD SUCCESSFUL in 5m 3s`, 30 actionable tasks).

---

## 2. Navigation & Application Architecture
- **Application Class:** `com.deniscerri.ytdl.App` (`app/src/main/java/com/deniscerri/ytdl/App.kt`). Initializes libraries, themes, and notification channels in `applicationScope`.
- **Main Activity:** `com.deniscerri.ytdl.MainActivity` (`app/src/main/java/com/deniscerri/ytdl/MainActivity.kt`). Manages `BottomNavigationView` / `NavigationBarView`, `NavHostFragment`, and `navController`.
- **Navigation Graph:** `app/src/main/res/navigation/nav_graph.xml`.
  - Start destination: dynamic via `NavbarUtil.getStartFragmentId(this)`.
  - Existing destinations: `homeFragment`, `historyFragment`, `moreFragment`, `downloadQueueMainFragment`, `terminalActivity`, `cookiesFragment`, etc.
- **Navigation Bar Configuration:** `com.deniscerri.ytdl.util.NavbarUtil`.
  - `navItems`: `Home -> R.id.homeFragment`, `History -> R.id.historyFragment`, `Queue -> R.id.downloadQueueMainFragment`, `Terminal -> R.id.terminalActivity`, `More -> R.id.moreFragment`.
  - Menu: `app/src/main/res/menu/bottom_nav_menu.xml`.
  - Browser destination can be seamlessly registered in `nav_graph.xml`, `bottom_nav_menu.xml`, and `NavbarUtil.kt`.

---

## 3. Existing WebView & Incognito Flows
- `com.deniscerri.ytdl.ui.more.cookies.WebViewActivity` and `WebViewActivityIncognito`:
  - Dedicated cookie-extraction activity allowing users to log into services (like YouTube) and extract cookies for yt-dlp.
  - `WebViewActivityIncognito` runs in a separate process (`:incognito_process`) and sets `WebView.setDataDirectorySuffix("incognito_store")`.
  - **Preservation requirement:** Must remain intact and untouched for cookie export/import. The new browser will live in its own package `com.deniscerri.ytdl.browser.*`.

---

## 4. Persistence Architecture
- **Existing Room Database:** `com.deniscerri.ytdl.database.DBManager` (version 29). Manages 10 entities: `ResultItem`, `HistoryItem`, `DownloadItem`, `CommandTemplate`, `SearchHistoryItem`, `TemplateShortcut`, `CookieItem`, `LogItem`, `TerminalItem`, `ObserveSourcesItem`.
- **Rule:** Rule 6 of the project constraints strictly forbids editing `DBManager.kt`, its schema, or its migrations.
- **Browser Persistence:** A dedicated Room database `BrowserDatabase` (e.g. `browser_database.db`) will be implemented under `com.deniscerri.ytdl.browser.data` to store:
  - `BrowserBookmarkEntity`
  - `BrowserHistoryEntity`
  - `BrowserSiteRuleEntity`
  - (No sensitive cookies, authorization headers, or ephemeral media URLs stored).

---

## 5. Download Pipeline & Queue Integration
- **`ResultViewModel.parseQueries`:**
  - Located at `app/src/main/java/com/deniscerri/ytdl/database/viewmodel/ResultViewModel.kt#L340`.
  - Invokes `repository.getResultsFromSource(inputQuery, resetResults)` on `Dispatchers.IO` with bounded semaphore concurrency (`Semaphore(10)`).
- **`DownloadViewModel.turnResultItemsToProcessingDownloads`:**
  - Located at `app/src/main/java/com/deniscerri/ytdl/database/viewmodel/DownloadViewModel.kt#L721`.
  - Converts `ResultItem`s into `DownloadItem`s and persists to `repository.insertAll(chunked)`.
- **`DownloadViewModel.queueDownloads` & `DownloadQueueUtil.enqueue`:**
  - Located at `DownloadViewModel.kt#L878` and `DownloadQueueUtil.kt#L38`.
  - Handles duplicate detection via `prevent_duplicate_downloads` preference, assigns queue orders, and enqueues to `DownloadWorker`.
- **`DownloadWorker` Concurrency:**
  - Reads `sharedPreferences.getInt("concurrent_downloads", 1)` (`DownloadWorker.kt#L165`). Worker default fallback is `1`. Browser controls must respect and preserve this preference.

---

## 6. Dependencies & Capabilities
- **WebKit:** `androidx.webkit:webkit:1.17.0` is already in `app/build.gradle`.
- **Media3 / ExoPlayer:** `androidx.media3:media3-exoplayer:1.9.0`, `media3-exoplayer-hls:1.9.0`, `media3-exoplayer-dash:1.9.0` are already present for HLS/DASH manifest handling.
- **ViewBinding & Material:** Fully enabled; Material 1.10.0 pinned.

