# Feature & Structure Decisions

**Date**: 2026-12-08

| Item | Decision | Reason |
|---|---|---|
| `demo/` (Kotlin Multiplatform module) | **KEEP** | `DECISIONS.md` Item 11 explicitly marks `demo/` as `KEEP`. |
| `scripts/fetch_translators.py` | **KEEP** | Referenced by `.github/workflows/update-translators.yml:18`. |
| `fastlane/` | **KEEP** | F-Droid / store metadata for upstream/fork releases. |
| `ui/more/terminal/` & `TerminalSessionService` | **KEEP** | User-visible terminal feature; must not be removed. |
| `browser/detection/AdvertisingBlocklist.kt` & `BrowserBlockingPolicy.kt` | **KEEP** | Active user-facing ad/popup/tracker blocking in the in-app browser. |
| `app/build.gradle` flavors (`github`, `foss`, `izzy`) | **KEEP ALL 3** | `.github/workflows/android.yml` matrix builds `assembleGithubRelease`, `assembleFossRelease`, and `assembleIzzyRelease`. |
| Root stale planning/audit docs (`BENCH.md`, `BROWSER_*.md`, `KMP_MIGRATION_AUDIT.md`, `PLAN.md`, `REPORT.md`, `REPO_AUDIT.md`, `SECURITY_AND_PRIVACY_REVIEW.md`, `YTDLnis_Google_AI_Studio_Prompt_Workflow.md`, `CHANGELOG.md`, `CONTRIBUTING.MD`) | **ARCHIVE** (`docs/archive/`) | Zero build/CI references; archived rather than deleted to preserve history while keeping repo root clean. |
| `docs/README-*.md` (11 translated READMEs) | **REMOVE** | Phase 5 & Phase 7 specify English-only `README.md` and removing translated READMEs. |
| `docs/audit/`, `docs/fix/`, `docs/verify/`, `docs/run/` | **KEEP** | Evidence trail for earlier work. |
| `keystore.properties` in git history | **ROTATE SECRET** | Detected in `git log --all` history (currently untracked and in `.gitignore`). Credentials must be rotated; history not rewritten. |
