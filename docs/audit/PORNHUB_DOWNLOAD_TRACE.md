# Pornhub-Like Site Download Pipeline Trace (Phase 3.1)

**Date**: 2026-12-04  
**Scope**: `YTDLPUtil.kt`, `YTDLRequest.kt`, `DownloadItem.kt`, `FileUtil.kt`, `MoveCacheFilesWorker.kt`, `AdaptiveConcurrencyManager.kt`

---

## 1. Exact `List<String>` Args Passed to `ProcessBuilder` (`YTDLRequest.buildCommand()`)

For a download item, `YTDLPUtil.buildYTDLRequest(downloadItem)` constructs:
1. **Top-level `YTDLRequest` (`ytDlRequest`)**:
   - `[--downloader libaria2c.so]` (only if `aria2` pref is true; **false** by default)
   - `--config-locations <cacheDownloads>/<timestamp><uuid>.txt`
   - `--cache-dir <cacheYTDLP>`
   - `--`
   - `<downloadItem.url>` (or `-a <file.txt>` / `<playlistURL>`)
2. **Config file (`--config-locations` contents)**:
   - `--newline`
   - `--plugin-dirs <bundledYtdlpPluginsPath>`
   - `-P <downDir>` (either `targetDir` if `writeDirectly`, or `<cacheDownloads>/<downloadItem.id>`)
   - `-N <concurrentFragments>` (if `concurrent_fragments > 1`; default `8` in `downloading_preferences.xml`)
   - `--retries <retries>`, `--fragment-retries <fragment_retries>` (if set in prefs)
   - `--restrict-filenames` (default true)
   - `--trim-filenames <254 - downDir.length>` (if `trim_filenames` true)
   - `--cookies <cookieFile>` (only if `use_cookies` pref is true)
   - `--write-thumbnail --convert-thumbnails <jpg|...>` (if `downloadItem.SaveThumb` is true)
   - `--embed-thumbnail` / `--write-subs` / `--embed-metadata` (when enabled by prefs / `videoPreferences` / `MetadataTag`)
   - `-f <formatSelector>`
   - `-o <filenameTemplate>.%(ext)s`
   - `[downloadItem.extraCommands]` (if non-blank)

---

## 2. Injection Points

| Item | Extraction (`getFromYTDL`) | Download (`buildYTDLRequest`) |
|---|---|---|
| **Cookie** | Temp Netscape `cookies.txt` via `--cookies` when `cookieHost == queryHost` (`YTDLPUtil.kt:169-180`) | Global `FileUtil.getCookieFile` only when `use_cookies` pref is true (`YTDLPUtil.kt:1149`) |
| **Referer** | `--add-header Referer:<pageUrl>` (`YTDLPUtil.kt:186`) | **MISSING** (`DownloadItem` has no `referer` field) — **PH-DL-02** |
| **User-Agent** | `--add-header User-Agent:<ua>` (`YTDLPUtil.kt:186`) | Not set per-item unless in `extraCommands` |
| **`--concurrent-fragments`** | N/A | `-N <concurrentFragments>` (`YTDLPUtil.kt:1122-1123`), no per-domain override for `phncdn` — **PH-DL-04** |
| **`-P <downloadDir>`** | N/A | `YTDLPUtil.kt:1096-1112, 1784` (`targetDir` vs `cacheDownloads/<id>`) |
| **403 / Retry** | No special 403 fallback | Relies on yt-dlp `--retries` / `--fragment-retries` prefs (`YTDLPUtil.kt:1125-1129`) |
| **HLS flags** | N/A | `--hls-prefer-native` not added for `.m3u8` — **PH-DL-01** |
| **Orphan fragments** | N/A | `FileUtil.moveFile` skips `.part-Frag*` and `.ytdl` (`FileUtil.kt:230`), `MoveCacheFilesWorker` deletes cache children on manual move, but cancel/cleanup does not purge stale `.part`/`.ytdl`/`.frag` older than 24h — **PH-DL-05** |
