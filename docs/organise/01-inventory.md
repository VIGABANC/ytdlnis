# Phase 1 — Repository Inventory & Secret Check

**Date**: 2026-12-08  
**Branch**: `chore/organise-repo` (tagged `backup/pre-organise` at `0055a26f`)

---

## 1. Secret & Generated File Check

- **Current tracked files (`git ls-files`)**: **0 matches** for `.jks`, `.keystore`, `.p12`, `local.properties`, `keystore.properties`, `google-services`, `secrets`, `.idea/`, `.gradle/`, `/build/`, `.kotlin/`, or `*.log`.
- **Git history (`git log --all --name-only`)**: `keystore.properties` **was committed in earlier git history** (though currently untracked and ignored via `.gitignore`).  
  > **Action required**: The signing credentials previously in `keystore.properties` must be **rotated**, because they remain in git history. History was not rewritten.
- **Empty folders found**:
  - `app/src/androidTest/java/com/mediasaver/app/browser/engine`
  - `app/src/test/java/com/deniscerri/ytdl/browser`

---

## 2. Top-Level Folder & File Inventory

| Item | Type | Verdict | Notes |
|---|---|---|---|
| `.github/` | Dir | **KEEP** | CI workflows (`android.yml`, `tg-bot.yml`, `update-translators.yml`) |
| `.gradle/`, `.kotlin/`, `build/` | Dir | **GENERATED** | Untracked Gradle/Kotlin build caches |
| `.idea/`, `.vscode/` | Dir | **GENERATED** | Untracked IDE configs (ignored in `.gitignore`) |
| `.junie/` | Dir | **REMOVE-CANDIDATE** | 6 stale Junie planning docs; 0 references in repo |
| `app/` | Dir | **KEEP** | Main Android application module |
| `demo/` | Dir | **KEEP** | Kept per `DECISIONS.md` Item 11 (`Status: KEEP`) |
| `docs/` | Dir | **KEEP** | Evidence trail (`audit/`, `fix/`, `verify/`, `run/`, `browser/`, `superpowers/`, `organise/`). Remove 11 `docs/README-*.md` translations in Phase 5/7. |
| `evidence/` | Dir | **KEEP** | Device verification screenshots/artifacts (untracked, ignored) |
| `fastlane/` | Dir | **KEEP** | F-Droid / store metadata & localized descriptions |
| `gradle/` | Dir | **KEEP** | Gradle wrapper JAR & `gradle-wrapper.properties` |
| `reference/` | Dir | **KEEP (read-only)** | Upstream `ytdlnis` reference (untracked, ignored) |
| `scripts/` | Dir | **KEEP** | Contains `fetch_translators.py`, used by `.github/workflows/update-translators.yml:18` |
| `.gitignore`, `build.gradle`, `gradle.properties`, `gradlew`, `gradlew.bat`, `settings.gradle` | File | **KEEP** | Required build & git configuration |
| `local.properties` | File | **GENERATED** | Untracked SDK path |
| `README.md`, `LICENSE`, `SECURITY.md`, `DECISIONS.md` | File | **KEEP** | Required root files (`README.md` rewritten in Phase 7) |
| `CHANGELOG.md`, `CONTRIBUTING.MD` | File | **MOVE** | Archive to `docs/archive/` (0 build/CI references) |
| `BENCH.md`, `BROWSER_ARCHITECTURE.md`, `BROWSER_QA_MATRIX.md`, `BROWSER_TOOLBAR_MIGRATION.md`, `BROWSER_UNIFY_PLAN.md`, `KMP_MIGRATION_AUDIT.md`, `PLAN.md`, `REPORT.md`, `REPO_AUDIT.md`, `SECURITY_AND_PRIVACY_REVIEW.md`, `YTDLnis_Google_AI_Studio_Prompt_Workflow.md` | File | **MOVE** | Stale planning/audit docs at root (0 build/CI references) -> move to `docs/archive/` |
| `iframe-video.html`, `test-page.html` | File | **REMOVE-CANDIDATE** | Untracked ad-hoc HTML test files at root (0 references) |
| `screens_combined.png`, `screen_bottomnav_review.png`, `screen_fab_review.png`, `screen_homefeed_review.png` | File | **REMOVE-CANDIDATE** | Ad-hoc review screenshots at root (0 references; `*.png` ignored in `.gitignore`) |
