# Download Manager Redesign Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox syntax for tracking.

**Goal:** Make one persisted download task flow drive the manager and badge, improve metadata and progress presentation, and increase measured transfer throughput without bypassing DRM.

**Architecture:** Extend the existing Room-backed `downloads` entity and WorkManager/embedded yt-dlp pipeline rather than creating a parallel queue. The UI observes Room for durable state and throttled progress snapshots; completed history remains the existing archive until a later migration can safely unify records. Keep adaptive transfer changes inside the existing runtime request/worker path.

**Tech Stack:** Kotlin, Room, Flow, WorkManager, embedded yt-dlp runtime, Android Views/Material components, Gradle unit tests.

**Spec:** User request in the active conversation.

## Global Constraints

- Do not change browser scroll detection rules.
- Do not bypass DRM.
- Preserve unrelated code and existing download controls.
- Run `git status` before changes; checkpoint `933010fc` is already committed.
- Work one task at a time; run relevant tests and a debug build after each task, then commit.
- Install with `./gradlew installFossDebug` when buildable; report device limitations.
- Benchmark the same three files and Wi-Fi before and after speed changes; never invent results.

## Review Focus

- Room migration preserves existing rows and defaults new progress fields safely.
- Worker restart does not mark a partial file complete or duplicate an active task.
- Stale progress events cannot overwrite a newer task state.
- Metadata fallback rejects site/URL placeholders and does not use broad cookie headers for third-party thumbnails.
- Concurrency limits remain bounded and unsupported/DRM streams fail with an explicit supported error.

## File Map

- `database/models/DownloadItem.kt`, `database/DBManager.kt`, `database/dao/DownloadDao.kt`, repository/viewmodel: durable task and progress state.
- `work/DownloadWorker.kt`, `engine/extractors/ytdlp/YTDLPUtil.kt`, `engine/extractors/ytdlp/AdaptiveConcurrencyManager.kt`: transfer and retry behavior.
- `ui/downloads/DownloadQueueMainFragment.kt`, `UnifiedDownloadAdapter.kt`, their layouts/resources: task presentation and controls.
- Browser metadata resolver/adapter files only for title/thumb handoff; do not edit detector rules.
- Focused unit tests under `app/src/test` for task state, fallback, and adaptive behavior.

### Task 1: Durable progress and shared queue state

**Files:** DownloadItem, Room migration, DownloadDao/Repository/ViewModel, DownloadWorker, manager UI, relevant unit tests.

- [ ] Add failing tests for durable progress fields/status transitions and manager count source.
- [ ] Verify RED.
- [ ] Add Room fields for bytes, total, speed, ETA, and failure text with a migration; update the worker to persist throttled progress and resume active partial downloads through the existing WorkManager path.
- [ ] Bind manager summaries and tab/badge counts to a shared Room-derived task flow. Keep history compatibility.
- [ ] Verify tests and `./gradlew assembleFossDebug`.
- [ ] Commit this task.

### Task 2: Metadata quality and thumbnails

**Files:** existing resolver and download-item creation paths, adapter, image loading path, tests.

- [ ] Add failing tests for title and thumbnail precedence and placeholder replacement.
- [ ] Verify RED.
- [ ] Resolve metadata in the existing resolver path, persist successful updates, use the existing image library/cache, and apply page headers only to the matching image domain.
- [ ] Add YouTube thumbnail fallback from video ID and retain icon fallback.
- [ ] Verify tests and `./gradlew assembleFossDebug`.
- [ ] Commit this task.

### Task 3: Measure and improve transfer throughput

**Files:** YTDLPUtil, DownloadWorker, AdaptiveConcurrencyManager, preferences, benchmark notes/tests.

- [ ] Establish a reproducible baseline with three identical files on one Wi-Fi network; record command/version, elapsed time, and average MB/s.
- [ ] Add failing tests for adaptive concurrency bounds, 429/403 reduction, and retry backoff.
- [ ] Verify RED.
- [ ] Add protocol-aware yt-dlp fragment concurrency and bounded direct-file range behavior only where supported by existing engine APIs. Cap total connections at 32, pre-resolve three queued tasks, keep merge outside download slots, throttle progress to 2 Hz.
- [ ] Benchmark concurrency 4/8/16 and direct ranges against the baseline; keep only measured wins.
- [ ] Verify tests and `./gradlew assembleFossDebug`.
- [ ] Commit this task.

### Task 4: Queue controls and Material 3 manager

**Files:** settings resources, queue repository/worker, manager fragment/adapter/layouts, UI tests.

- [ ] Add failing tests for queue limit 1–5/default 3 and immediate re-evaluation after a setting change.
- [ ] Verify RED.
- [ ] Add batch size selection, Wi-Fi-only/speed/default quality options, per-item pause/resume/cancel/retry/move-to-top, and automatic queued starts.
- [ ] Redesign tabs, summary, cards, empty/error states, and single pause/resume action with accessible touch targets and navigation-bar insets.
- [ ] Verify tests and `./gradlew assembleFossDebug`.
- [ ] Commit this task.

### Task 5: Final device verification

- [ ] Run the full requested unit test suite and `./gradlew installFossDebug`.
- [ ] Verify 27-item batch, network cut, app kill/resume, and changing concurrency limit on a connected device.
- [ ] Record which sites and files were tried, before/after measured speed, and unverified conditions.
- [ ] Commit verification notes if they add durable project value.
