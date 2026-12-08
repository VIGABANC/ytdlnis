# MediaSaver Target Architecture

**Date**: 2026-12-08  
**Package root**: `com.mediasaver.app`

---

## 1. Layer Architecture & Allowed Dependencies

```
┌──────────────────────────────────────────────────────────┐
│  ui/          (Screens, BottomSheets, Adapters, Theme)   │
│  browser/     (WebView, Detection, Blocking, Resolver)   │
└───────────────┬──────────────────────────┬───────────────┘
                │                          │
                ▼                          ▼
┌───────────────────────────┐  ┌───────────────────────────┐
│  work/                    │  │  platform/ (services,     │
│  (WorkManager workers)    │  │  receivers, notifications)│
└───────────────┬───────────┘  └───────────┬───────────────┘
                │                          │
                ▼                          ▼
┌──────────────────────────────────────────────────────────┐
│  data/ (database/)  (Room DB, DAOs, Repositories, VMs)   │
└───────────────────────────┬──────────────────────────────┘
                            │
                            ▼
┌──────────────────────────────────────────────────────────┐
│  engine/ (core/ + extractors/)                           │
│  (yt-dlp, NewPipe, RuntimeManager, Packages, Streams)    │
└───────────────────────────┬──────────────────────────────┘
                            │
                            ▼
┌──────────────────────────────────────────────────────────┐
│  util/        (Pure generic helpers: FileUtil,           │
│                FormatUtil, Extensions, LocaleUtil)       │
└──────────────────────────────────────────────────────────┘
```

### Allowed Dependency Rules
- **`ui/`** → `browser/`, `data/` (`database/`), `engine/` (`core/`), `util/`
- **`browser/`** → `data/` (`database/`), `engine/` (`core/`), `util/` (must NOT depend on `ui/` fragments)
- **`work/`** → `data/` (`database/`), `engine/` (`core/`), `platform/`, `util/`
- **`platform/` (`receiver/`, `services/`)** → `data/` (`database/`), `work/`, `engine/` (`core/`), `util/`
- **`data/` (`database/`)** → `engine/` (`core/`, `extractors/`), `util/`
- **`engine/` (`core/`, `extractors/`)** → `util/` (must NOT depend on `ui/` or `browser/`)
- **`util/`** → Android SDK / stdlib only (no `ui/` or `browser/` dependencies)

---

## 2. God Object Audit (Documented Only — Not Split Here)

| File | Current Responsibilities | Target Destination |
|---|---|---|
| `util/UiUtil.kt` (~3,300+ lines) | Dialog builders, clipboard helpers, update prompts, theme/display metrics helpers, download card helpers, sharing helpers | Split into `ui/common/DialogHelpers.kt`, `util/ClipboardUtil.kt`, `util/DisplayMetricsUtil.kt` |
| `util/extractors/ytdlp/YTDLPUtil.kt` (~1,970 lines) | yt-dlp command building, info-json parsing, format parsing, cookie temp-file lifecycle, playlist/YouTube feed fetching | Split into `engine/ytdlp/YtdlpCommandBuilder.kt`, `engine/ytdlp/YtdlpJsonParser.kt`, `engine/ytdlp/YtdlpCookieStore.kt` |
| `util/FileUtil.kt` (~610 lines) | SAF/DocumentFile moving, cache path resolution, `.nomedia` creation, fragment cleanup, file sharing, MIME/size formatting | Split into `util/StoragePathUtil.kt`, `util/SafMoveUtil.kt`, `util/CacheCleanupUtil.kt` |
