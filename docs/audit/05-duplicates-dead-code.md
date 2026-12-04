# 05 — Duplicates & Dead Code Audit

> **Scope**: 12-line normalized clone detection across `app/src/main/java`, duplicated logic & feature stacks, dead code, and duplicated resources.

---

## 1. Top 30 Clone Pairs (12-Line Normalized Windows)

| Rank | Shared Windows | File A | File B |
|---:|---:|---|---|
| 1 | 139 | `ui/downloads/CancelledDownloadsFragment.kt` | `ui/downloads/ErroredDownloadsFragment.kt` |
| 2 | 117 | `ui/downloads/CancelledDownloadsFragment.kt` | `ui/downloads/ScheduledDownloadsFragment.kt` |
| 3 | 107 | `ui/downloads/ErroredDownloadsFragment.kt` | `ui/downloads/SavedDownloadsFragment.kt` |
| 4 | 99 | `ui/downloadcard/DownloadAudioFragment.kt` | `ui/downloadcard/DownloadVideoFragment.kt` |
| 5 | 95 | `ui/downloads/CancelledDownloadsFragment.kt` | `ui/downloads/SavedDownloadsFragment.kt` |
| 6 | 93 | `ui/adapter/GenericDownloadAdapter.kt` | `ui/adapter/ScheduledDownloadAdapter.kt` |
| 7 | 87 | `ui/downloads/SavedDownloadsFragment.kt` | `ui/downloads/ScheduledDownloadsFragment.kt` |
| 8 | 78 | `ui/downloads/ErroredDownloadsFragment.kt` | `ui/downloads/ScheduledDownloadsFragment.kt` |
| 9 | 69 | `ui/adapter/QueuedDownloadAdapter.kt` | `ui/adapter/ScheduledDownloadAdapter.kt` |
| 10 | 58 | `ui/adapter/GenericDownloadAdapter.kt` | `ui/adapter/QueuedDownloadAdapter.kt` |
| 11 | 47 | `ui/adapter/GenericDownloadAdapter.kt` | `ui/adapter/HistoryPaginatedAdapter.kt` |
| 12 | 47 | `ui/adapter/HistoryPaginatedAdapter.kt` | `ui/adapter/ScheduledDownloadAdapter.kt` |
| 13 | 46 | `ui/downloads/ErroredDownloadsFragment.kt` | `ui/downloads/QueuedDownloadsFragment.kt` |
| 14 | 45 | `ui/downloads/QueuedDownloadsFragment.kt` | `ui/downloads/SavedDownloadsFragment.kt` |
| 15 | 43 | `ui/downloads/ErroredDownloadsFragment.kt` | `ui/downloads/HistoryFragment.kt` |
| 16 | 42 | `ui/downloads/QueuedDownloadsFragment.kt` | `ui/downloads/ScheduledDownloadsFragment.kt` |
| 17 | 40 | `ui/downloads/CancelledDownloadsFragment.kt` | `ui/downloads/QueuedDownloadsFragment.kt` |
| 18 | 38 | `ui/downloads/HistoryFragment.kt` | `ui/downloads/ScheduledDownloadsFragment.kt` |
| 19 | 36 | `ui/downloads/CancelledDownloadsFragment.kt` | `ui/downloads/HistoryFragment.kt` |
| 20 | 34 | `ui/downloadcard/DownloadMultipleBottomSheetDialog.kt` | `ui/downloads/QueuedDownloadsFragment.kt` |
| 21 | 34 | `ui/downloadcard/ResultCardDetailsDialog.kt` | `ui/downloads/QueuedDownloadsFragment.kt` |
| 22 | 33 | `ui/downloadcard/DownloadMultipleBottomSheetDialog.kt` | `ui/downloadcard/ResultCardDetailsDialog.kt` |
| 23 | 30 | `ui/downloads/QueuedDownloadsFragment.kt` | `ui/more/settings/advanced/YoutubePlayerClientFragment.kt` |
| 24 | 28 | `ui/adapter/DownloadLogsAdapter.kt` | `ui/adapter/TemplatesAdapter.kt` |
| 25 | 28 | `ui/downloads/HistoryFragment.kt` | `ui/downloads/QueuedDownloadsFragment.kt` |
| 26 | 27 | `ui/more/CommandTemplatesFragment.kt` | `ui/more/cookies/CookiesFragment.kt` |
| 27 | 25 | `ui/downloads/HistoryFragment.kt` | `ui/downloads/SavedDownloadsFragment.kt` |
| 28 | 23 | `ui/adapter/HistoryPaginatedAdapter.kt` | `ui/adapter/QueuedDownloadAdapter.kt` |
| 29 | 23 | `ui/downloadcard/DownloadMultipleBottomSheetDialog.kt` | `ui/downloads/HistoryFragment.kt` |
| 30 | 23 | `ui/downloadcard/ResultCardDetailsDialog.kt` | `ui/downloads/CancelledDownloadsFragment.kt` |

---

## 2. Duplicated Logic & Feature Stacks

- **ID**: `DUP-01` | **Severity**: Medium | **Status**: CONFIRMED
  - **Location**: `ui/downloads/{Cancelled,Errored,Saved,Scheduled,Queued}DownloadsFragment.kt`, `ui/adapter/{Generic,Scheduled,Queued}DownloadAdapter.kt`
  - **Impact**: Massive structural duplication across download list screens and adapters (see `UI-02`).
  - **Recommended Fix**: Consolidate into one parameterized `DownloadListFragment` and shared `DownloadItemViewHolder` / `DiffUtil` / formatting helpers.

- **ID**: `DUP-02` | **Severity**: Medium | **Status**: CONFIRMED
  - **Location**: 4 separate `WebView` stacks: `WebViewEngineImpl.kt` (Browser), `WebViewActivity.kt` / `WebViewActivityIncognito.kt` (Cookies), `PoTokenWebView.kt` (NewPipe PoToken), `PoTokenWebViewLoginActivity.kt` (Compose Accompanist WebView).
  - **Recommended Fix**: Drop `PoTokenWebViewLoginActivity`'s Compose wrapper (`UI-01`), share WebView hardening/configuration helper across `WebViewActivity`, `WebViewActivityIncognito`, and `WebViewEngineImpl`.

- **ID**: `DUP-03` | **Severity**: Medium | **Status**: CONFIRMED
  - **Location**: `NotificationUtil.kt` (960 lines), `UiUtil.kt` (3,463 lines), `Extensions.kt` (805 lines)
  - **Impact**: Repeated notification builder boilerplate, dialog builders, and inline size/duration/filename formatting across adapters (`GenericDownloadAdapter.kt:80-83`, `ScheduledDownloadAdapter.kt:91-94`, `QueuedDownloadAdapter.kt:94-97`).
  - **Recommended Fix**: Extract `FormatDisplayUtil` (size/duration/title truncation), `NotificationChannelHelper`, and split `UiUtil.kt` by domain.

- **ID**: `DUP-04` | **Severity**: Medium | **Status**: CONFIRMED
  - **Location**: Dual playback stacks (`exomedia:5.2.0` vs `media3:1.9.0`) and dual JSON stacks (`gson:2.13.2` vs `kotlinx-serialization-json:1.9.0`).
  - **Recommended Fix**: Remove `exomedia` (copy the 4 `ic_*` vector drawables into `res/drawable/`); standardize new code on `kotlinx-serialization` and gradually retire `Gson`.

---

## 3. Dead Code & Duplicated Resources

- **Dead Code** (0 references in `app/src/main`):
  - `DownloadListFragmentAdapter.kt:8`
  - `ActiveQueuedDownloadsFragment.kt:30` (and transitively `fragment_downloads.xml`, `ActiveDownloadsFragment.kt`, `ActiveDownloadAdapter.kt`, `QueuedDownloadsFragment.kt`, `QueuedDownloadAdapter.kt`)
  - `LogAdapter.kt:13`
  - `TerminalUtils.kt:31-32` (`getComposeColor()`)
- **Duplicated Resource Files (MD5)**:
  - **16 empty `values-*/strings.xml`** (14 identical in one MD5 group + 2 identical in another).
  - **7 identical `mipmap-anydpi-v26/ic_launcher_*` groups** (e.g. `ic_launcher_blue.xml`, `ic_launcher_round_blue.xml`, `ic_launcher_themed.xml`, `ic_launcher_round_themed.xml` all identical).
  - **`values-land/dimens.xml` == `values-w1240dp/dimens.xml`** (both empty `<resources></resources>`).
  - **`values-sw600dp/attrs.xml` == `values-sw600dp-land/attrs.xml`** (identical).
  - **41 unused `R.string.*`** and **22 unused `R.drawable.*` / `R.mipmap.*`** entries.
