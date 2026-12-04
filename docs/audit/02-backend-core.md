# 02 — Backend & Core Audit

> **Scope**: `App.kt`, `MainActivity.kt`, `core/RuntimeManager.kt`, `core/packages/*`, `util/extractors/ytdlp/YTDLPUtil.kt`, `util/extractors/newpipe/*`, `work/DownloadWorker.kt`, `work/background/*`, `database/DBManager.kt`, `Migrations.kt`, `dao/*`, `repository/*`, `viewmodel/*`, `services/*`, `receiver/*`.

---

## 1. End-to-End Data Flow: "User Pastes URL" → "File on Disk"

1. **URL Entry & Quick Dispatch** — `ui/home/HomeFragment.kt:743-787`
   - Reads `searchView.editText.text` into `queryList` (`HomeFragment.kt:743-745`) and invokes `startSearch()` (`759`).
   - If `quick_download` is enabled or `preferred_download_type == "command"` for a single URL, opens `downloadBottomSheetDialog` (`769-772`) or directly calls `downloadViewModel.queueDownloads(listOf(downloadItem))` (`779`).
   - Otherwise delegates to `resultViewModel.parseQueries(queryList) {}` (`783, 786`).
2. **Metadata Extraction** — `ResultViewModel.kt` → `ResultRepository.kt` → `NewPipeUtil.kt` / `YTDLPUtil.kt`
   - `ResultViewModel.parseQueries` (`ResultViewModel.kt:341-353`) runs `parseQueriesImpl` on `Dispatchers.IO` (`277-321`) bounded by `Semaphore(10)` (`292`), calling `repository.getResultsFromSource(inputQuery, resetResults)` (`300`).
   - `ResultRepository.getResultsFromSource` (`ResultRepository.kt:422-452`) classifies the input via `getQueryType` (`454-469`). When `youtube_data_fetching_extractor == "NEWPIPE"` (`51`), it tries `NewPipeUtil` (`NewPipeUtil.kt:52-60`) and falls back to `ytdlpUtil.getFromYTDL(...)` (`ResultRepository.kt:181, 296`), which executes `RuntimeManager.getInstance().execute(request, processId)` (`YTDLPUtil.kt:220-221`) and persists `ResultItem` rows to `resultDao`.
3. **Queueing & Deduplication** — `DownloadViewModel.kt` → `DownloadQueueUtil.kt` → `DownloadRepository.kt`
   - User confirms download (`HomeFragment.kt:779, 807, 930`), calling `DownloadViewModel.queueDownloads` (`DownloadViewModel.kt:882-892`) → `DownloadQueueUtil.enqueue` (`DownloadQueueUtil.kt:38-208`).
   - `DownloadQueueUtil` sets `Queued`/`Scheduled` status, checks duplicates (`76-178`), updates Room via `repository.updateAll(queuedItems)` (`203`), and calls `repository.startDownloadWorker(queued, context)` (`204`), which enqueues `DownloadWorker` via `WorkManager.enqueueUniqueWork` (`DownloadRepository.kt:291-301`).
4. **Download Execution & File Move** — `DownloadWorker.kt` → `YTDLPUtil.kt` → `RuntimeManager.kt` → `FileUtil.kt`
   - `DownloadWorker.runWork` (`DownloadWorker.kt:83-599`) collects `dao.getQueuedScheduledDownloadsUntil(...)` (`109-113, 139`).
   - Calls `ytdlpUtil.buildYTDLRequest(downloadItem)` (`DownloadWorker.kt:218`, `YTDLPUtil.kt:1037`), setting `-P downDir.absolutePath` (`1387, 1784, 1808`) to `targetDir` or `cacheDir/<id>` (`1100-1112`).
   - Executes `RuntimeManager.getInstance().execute(request, ...)` (`DownloadWorker.kt:292-297`) → `ProcessBuilder(fullCommand).start()` (`RuntimeManager.kt:579-592`).
   - On success (`DownloadWorker.kt:319`), moves files from cache to `downloadLocation` via `FileUtil.moveFile(...)` (`370-375`, `FileUtil.kt:217`), triggers media scan (`444`), and inserts `HistoryItem` (`472-488`).

---

## 2. Findings

### Concurrency & Coroutines

- **ID**: `CORE-01` | **Severity**: High | **Status**: CONFIRMED
  - **Location**: `app/src/main/java/com/mediasaver/app/MainActivity.kt:492-515`
  - **Evidence**:
    ```kotlin
    CoroutineScope(SupervisorJob()).launch {
        ...
        Snackbar.make(findViewById(R.id.frame_layout), message, Snackbar.LENGTH_LONG).apply {
    ```
  - **Impact**: `CoroutineScope(SupervisorJob())` defaults to `Dispatchers.Default` and is not tied to `lifecycleScope`, so UI calls (`Snackbar.make(...).show()`) execute on a background worker thread and leak past `MainActivity` destruction.
  - **Recommended Fix**: Use `lifecycleScope.launch(Dispatchers.IO)` for DB queries and `withContext(Dispatchers.Main)` before creating/showing `Snackbar`.

- **ID**: `CORE-02` | **Severity**: High | **Status**: CONFIRMED
  - **Location**: `app/src/main/java/com/mediasaver/app/work/DownloadWorker.kt:312-317` (and `227-236`)
  - **Evidence**:
    ```kotlin
    CoroutineScope(Dispatchers.IO).launch {
        if (logDownloads) logRepo.update(line, logItem.id)
        logString.append("$line\n")
    }
    ```
  - **Impact**: Spawns an unbounded detached coroutine on every stdout line of `yt-dlp`, creating a data race on non-thread-safe `StringBuilder` (`logString`), out-of-order log DB writes, and work continuing after `DownloadWorker` cancellation.
  - **Recommended Fix**: Use a bounded `Channel` / `workerScope` actor or `Synchronized` buffer flushed periodically within `workerScope`.

- **ID**: `CORE-03` | **Severity**: High | **Status**: CONFIRMED
  - **Location**: `app/src/main/java/com/mediasaver/app/work/DownloadWorker.kt:174-183`
  - **Evidence**:
    ```kotlin
    var concurrentDownloads = concurrencyConfig.maxConcurrentDownloads - running.size
    ...
    items.take(concurrentDownloads).filter { it.id !in running }
    ```
  - **Impact**: `AdaptiveConcurrencyManager` (`AdaptiveConcurrencyManager.kt:60-90`) can dynamically lower `maxConcurrentDownloads` (e.g., thermal throttling from 3 to 1 while 3 jobs are active), making `concurrentDownloads < 0` and crashing `items.take(concurrentDownloads)` with `IllegalArgumentException`. Also, the UI setting `concurrent_downloads` (`downloading_preferences.xml:120`) is ignored.
  - **Recommended Fix**: Guard with `concurrentDownloads.coerceAtLeast(0)` (or `if (concurrentDownloads <= 0) return@collect`), and reconcile/remove the dead `concurrent_downloads` UI preference.

- **ID**: `CORE-04` | **Severity**: Medium | **Status**: CONFIRMED
  - **Location**: `app/src/main/java/com/mediasaver/app/util/DownloadQueueUtil.kt:82,97,118,145,166` (and 19 other `runBlocking` calls across 7 files)
  - **Evidence**:
    ```kotlin
    val id = runBlocking {
        repository.insert(download)
    }
    ```
  - **Impact**: 24 `runBlocking` occurrences exist across `RuntimeManager.kt:115`, `DownloadQueueUtil.kt:82,97,118,145,166`, `NewPipePoTokenGenerator.kt:65,90`, `YTDLPUtil.kt:236,242`, `UpdateMultipleDownloadsDataWorker.kt:55`, `UpdateMultipleDownloadsFormatsWorker.kt:68`, `DownloadWorker.kt:284,331,555` (plus unused imports in `ResultRepository.kt:31`, `DownloadViewModel.kt:62`). `runBlocking` inside `workerScope.launch` (`DownloadWorker.kt:284,331,555`) blocks dispatcher threads and defeats cooperative cancellation; `DownloadQueueUtil` blocks callers if invoked from `Main`.
  - **Recommended Fix**: Convert `DownloadQueueUtil` methods to `suspend` and replace `runBlocking` in `DownloadWorker` / `CoroutineWorker` subclasses with direct `suspend` calls.

### Process Execution & Argument Injection

- **ID**: `CORE-05` | **Severity**: High | **Status**: CONFIRMED
  - **Location**: `app/src/main/java/com/mediasaver/app/core/models/YTDLRequest.kt:48-54`
  - **Evidence**:
    ```kotlin
    commandList.addAll(options.buildOptions())
    commandList.addAll(customCommandList)
    commandList.addAll(urls)
    ```
  - **Impact**: `urls` are appended without a `--` end-of-options delimiter. An untrusted URL starting with `-` (e.g., via `ShareActivity` intent or browser link) is parsed by `yt-dlp` as a CLI option (e.g. `--exec`, `-o`, `--external-downloader-args`).
  - **Recommended Fix**: Insert `commandList.add("--")` before `commandList.addAll(urls)` (when `urls.isNotEmpty()` and not already present in `customCommandList`).

- **ID**: `CORE-06` | **Severity**: Medium | **Status**: CONFIRMED
  - **Location**: `app/src/main/java/com/mediasaver/app/core/RuntimeManager.kt:504,517,547,561`
  - **Evidence**:
    ```kotlin
    val fullCommand = mutableListOf<String>(pythonLocation.executable.absolutePath)
    fullCommand.addAll(command.split(" "))
    ```
  - **Impact**: Naive `command.split(" ")` in `executePython`, `executeNode`, `executeNpm`, and `executeDeno` breaks quoted arguments and file paths containing spaces.
  - **Recommended Fix**: Use a shell-aware tokenizer (e.g. `Commandline.translateCommandline` or an explicit `List<String>` overload).

### Database & Migrations

- **ID**: `CORE-07` | **Severity**: Critical | **Status**: CONFIRMED
  - **Location**: `app/src/main/java/com/mediasaver/app/database/DBManager.kt:101`
  - **Evidence**:
    ```kotlin
    DBManager::class.java,
    "MediaSaverDatabase"
    ```
  - **Impact**: Renamed from `"YTDLnisDatabase"` (confirmed against `REPO_AUDIT.md:20` and `reference/ytdlnis/.../DBManager.kt:101`) with no file-rename or migration step. Any existing `"com.mediasaver.app"` install that previously used `"YTDLnisDatabase"` silently creates an empty `"MediaSaverDatabase"` and loses all history, queue, templates, cookies, and observe-sources data.
  - **Recommended Fix**: Before `Room.databaseBuilder(...)`, check if `context.getDatabasePath("YTDLnisDatabase")` exists while `MediaSaverDatabase` does not, and atomically rename/copy it (including `-wal` and `-shm` files).

- **ID**: `CORE-08` | **Severity**: High | **Status**: CONFIRMED
  - **Location**: `app/src/main/java/com/mediasaver/app/database/Migrations.kt:17-28,35-45`
  - **Evidence**:
    ```kotlin
    val cursor = database.query("SELECT * FROM history")
    ...
    database.execSQL("UPDATE history SET downloadPath = '${newPath}' WHERE id = $id")
    ```
  - **Impact**: Both `Migration(13, 14)` (`18,23`) and `Migration(20, 21)` (`36,42`) leak unclosed `Cursor` objects and use SQL string concatenation instead of bound parameters. `Migration(21, 22)` through `Migration(25, 26)` (`48-79`) use static `ALTER TABLE` statements and are safe.
  - **Recommended Fix**: Wrap `database.query(...)` in `.use { cursor -> ... }` and use `database.execSQL("UPDATE history SET ... WHERE id = ?", arrayOf(value, id))`.

### Null Safety (`!!`), Error Handling & Preferences

- **ID**: `CORE-09` | **Severity**: High | **Status**: CONFIRMED
  - **Location**: `app/src/main/java/com/mediasaver/app/work/DownloadWorker.kt:134-136` (and `AlarmScheduler.kt:39-42`, `UiUtil.kt:3281-3297`)
  - **Evidence**:
    ```kotlin
    val downloadDelay = sharedPreferences.getString("download_delay", "0-0")!!
    val minDelay = downloadDelay.split("-")[0].toFloat()
    val maxDelay = downloadDelay.split("-")[1].toFloat()
    ```
  - **Impact**: Across `app/src/main/java`, there are **852 `!!` occurrences** (440 on lines touching prefs, intents, URIs, cursors, or DB/network objects). `download_delay`, `schedule_start`/`schedule_end`, and dialog numeric inputs crash with `NullPointerException`, `IndexOutOfBoundsException`, or `NumberFormatException` on malformed/empty values.
  - **Recommended Fix**: Replace `!!` with `?: default` and `.toFloatOrNull()` / `.toIntOrNull()` with range clamping.

- **ID**: `CORE-10` | **Severity**: Medium | **Status**: CONFIRMED
  - **Location**: Multiple files (`161` `catch(Exception|Throwable)`, `17` empty catches, `39` `printStackTrace()`)
  - **Evidence**:
    - `app/src/main/java/com/mediasaver/app/core/packages/PackageBase.kt:169`: `} catch (e: Exception) {}`
    - `app/src/main/java/com/mediasaver/app/MainActivity.kt:516`: `} catch (err: Exception) {}`
    - `app/src/main/java/com/mediasaver/app/work/DownloadWorker.kt:408`: `e.printStackTrace()`
  - **Impact**: Silent failures hide root causes in production; `printStackTrace()` bypasses structured logging and `LogItem` persistence.
  - **Recommended Fix**: Introduce a thin `AppLogger` wrapper (tagged `Log.e`/`Log.w` + optional `CrashListener`/`LogRepository` sink, stripping sensitive tokens) and eliminate empty `catch` blocks.

---

## 3. Verification of Existing Docs Claims (Backend/Core)

| Document Claim | Status | Evidence |
|---|---|---|
| `REPO_AUDIT.md:20`: Room DB named `YTDLnisDatabase` | **REFUTED** | `DBManager.kt:101` now uses `"MediaSaverDatabase"`. |
| `REPO_AUDIT.md:69`: `DownloadWorker` reads `concurrent_downloads` | **REFUTED** | `DownloadWorker.kt:104,173` uses `AdaptiveConcurrencyManager`; `concurrent_downloads` is unused. |
| `REPO_AUDIT.md:60-66`: `ResultViewModel.parseQueries` (`Semaphore(10)`), `DownloadViewModel`, `DownloadQueueUtil.enqueue` | **CONFIRMED** | `ResultViewModel.kt:292,300`, `DownloadViewModel.kt:882`, `DownloadQueueUtil.kt:38`. |
| `DECISIONS.md:30-32` (Item 8): Speed changes (`DownloadWorker` timing / concurrency) | **CONFIRMED** | `AdaptiveConcurrencyManager` + `DownloadWorker.kt:173-183`. |
