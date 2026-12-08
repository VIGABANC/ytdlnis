# Package & File Move Plan (Phase 3.4)

**Date**: 2026-12-08

## Package Moves (Phase 4 — One Commit per Move)

| Step | Source Path | Target Path | Rationale |
|---|---|---|---|
| **M1** | `app/src/main/java/com/mediasaver/app/browser/PageContextClassifier.kt` | `app/src/main/java/com/mediasaver/app/browser/detection/PageContextClassifier.kt` | Colocate URL/page context classifier with `MediaDetector`, `LinkDetector`, `PlayerConfigParser`, `ManifestParser`, `AdvertisingBlocklist`, and `BrowserBlockingPolicy` inside `browser.detection`. |
| **M2** | `app/src/main/java/com/mediasaver/app/util/extractors/**` | `app/src/main/java/com/mediasaver/app/engine/extractors/**` | Move yt-dlp, NewPipe, and PO-token extractors out of `util/` into the `engine/` layer alongside `core/`. |

> **Note on `database/`, `core/`, `work/`, `receiver/`, `services/`**: Keeping their existing top-level package names (`com.mediasaver.app.database`, `com.mediasaver.app.core`, `com.mediasaver.app.work`, `com.mediasaver.app.receiver`, `com.mediasaver.app.services`) avoids unnecessary churn in Room `schemas/`, `WorkManager` persisted class names, and `AndroidManifest.xml` exported `Activity`/`Receiver` names, while `ARCHITECTURE.md` documents their layer roles.

## Root & Doc Cleanup Moves (Phase 5)

| Source | Target | Rationale |
|---|---|---|
| Stale root `.md` planning/audit files (`BENCH.md`, `BROWSER_ARCHITECTURE.md`, `BROWSER_QA_MATRIX.md`, `BROWSER_TOOLBAR_MIGRATION.md`, `BROWSER_UNIFY_PLAN.md`, `KMP_MIGRATION_AUDIT.md`, `PLAN.md`, `REPORT.md`, `REPO_AUDIT.md`, `SECURITY_AND_PRIVACY_REVIEW.md`, `YTDLnis_Google_AI_Studio_Prompt_Workflow.md`, `CHANGELOG.md`, `CONTRIBUTING.MD`) | `docs/archive/` | Zero build/CI references; keeps root clean while preserving historical context. |
| `.junie/plans/*` | Remove (after verifying 0 references) | Stale external agent plan files. |
| `docs/README-*.md` (11 files) | Remove | Phase 5/7 requires English-only `README.md`. |
| `iframe-video.html`, `test-page.html`, `screens_combined.png`, `screen_*.png` | Remove (untracked) | Ad-hoc local test/review artifacts with 0 references. |
| Empty dirs (`app/src/androidTest/java/com/mediasaver/app/browser/engine`, `app/src/test/java/com/deniscerri/ytdl/browser`) | Remove | Empty directories. |
