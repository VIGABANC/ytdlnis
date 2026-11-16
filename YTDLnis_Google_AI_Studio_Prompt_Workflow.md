# YTDLnis+ — Google AI Studio Implementation Workflow

**Goal:** Extend the existing `VIGABANC/ytdlnis` Android project with a real in-app browser and a Snaptube-like **detect → select → download** experience, while preserving YTDLnis' existing downloader, queue, playlist support, and user data.

**Target repository:** https://github.com/VIGABANC/ytdlnis.git  
**Target branch:** `feature/browser-snaptube` (create this branch before making changes)  
**Reference revision checked:** `main` at `17ba89dcb6527d2eac1215edb839ac2f6eae3c69` (15 Nov 2026)  
**Workflow:** Google AI Studio for repository analysis, architecture, and small controlled code changes; Android Studio/Gradle on the PC for the real build, tests, emulator, and device validation.

---

## 0. Important: how to use Google AI Studio with this repository

This is an existing Android application, not a new app to generate from scratch. Its current project is a multi-module Gradle project (`app`, `common`, `library`, `ffmpeg`) that uses Kotlin, XML resources, Fragments, ViewBinding, Navigation Component, and some Compose.

Google AI Studio has a general Build-mode GitHub import feature. However, Google's **native Android app builder** currently documents important constraints: one activity, one module, Jetpack Compose only, no XML layouts, no NDK/native code, and ZIP-only export (no GitHub export for Android projects). Therefore:

- **Do not ask AI Studio to create a replacement Android app.**
- **Do not select the Android app generator and ask it to recreate YTDLnis.** That would produce a different architecture and could lose existing features.
- In Build mode, try **Add files (+) → Import from GitHub** and select `VIGABANC/ytdlnis`. Treat the imported repository as source context for additive changes, not proof that AI Studio can build this legacy multi-module Android project.
- If AI Studio rejects the repository, converts it to a Compose starter, hides the Gradle modules, or cannot preserve its file tree, stop the import attempt. Use the fallback below: in AI Studio Chat/Prompting, attach only the source files relevant to the current phase and require exact file patches. Apply those patches to your local clone in Android Studio.
- Do not push AI-generated changes directly to `main`. Work only on `feature/browser-snaptube`, review every changed file, and build locally before committing.
- AI Studio's preview is **not** a substitute for building this particular YTDLnis project. The authoritative build/test result is the local Gradle output from the actual repository.

### Reliable fallback when repository import is not suitable

For each phase, attach a small set of relevant source files (usually 3–8 files, not the whole repository) and paste that phase's prompt. Tell Gemini to return:

1. The exact repository-relative file paths to add or edit.
2. A unified diff for existing files, or the complete contents for each new file.
3. Any dependency/version/API assumptions, with official documentation links.
4. Unit tests and the exact Gradle command to run locally.
5. A list of files it deliberately did **not** change.

Apply the patch locally, run the build/tests, then continue to the next prompt. Never paste secrets, signing keys, `keystore.properties`, private cookies, personal downloads, or `local.properties` into AI Studio.

---

## 1. Repository facts verified before implementation

These facts were checked against the current `VIGABANC/ytdlnis` `main` source. The agent must re-check the current checked-out branch before relying on them because upstream can change.

| Area | Verified current source | Implementation consequence |
|---|---|---|
| Repository | `VIGABANC/ytdlnis`, default branch `main`; current main revision starts `17ba89d` | Use this repository, not the old `deniscerri/ytdlnis` URL as the target remote. |
| Gradle modules | `:app`, `:common`, `:library`, `:ffmpeg` | Do not turn the project into a single-module starter. |
| Android build | AGP `8.13.2`; Kotlin `2.3.0`; compile/target SDK `36`; min SDK `24`; Java/JVM target `17` | Do not upgrade the build stack during the first implementation phases. |
| KSP | `2.3.4` in the root Gradle plugins block | Do not copy a different KSP version from an old plan. |
| UI | Fragments, ViewBinding, Navigation Component; Compose is enabled | Build browser screens in the existing UI style unless the audit proves a specific isolated Compose component is a better fit. |
| Material | Material Components `1.10.0`, pinned with `strictly '1.10.0'` | Do not casually upgrade Material Components or use APIs absent from the pinned version. |
| Room | Existing `DBManager` uses database version `29`, named `YTDLnisDatabase` | Do not add browser entities to `DBManager` or alter its migrations. Use a separate browser database if persistence is required. |
| Existing WebView | `WebViewActivity.kt` and `WebViewActivityIncognito.kt` are present under the cookies UI | These are existing cookie/login flows, not a complete tabbed browser. Preserve them. |
| Existing WebKit | `androidx.webkit:webkit:1.17.0` and `accompanist-webview:0.36.0` are already declared | Check whether they can support a limited MVP before adding another engine. Do not assume WebView supports browser extensions. |
| Existing batch flow | `DownloadViewModel.turnResultItemsToProcessingDownloads(...)`, `DownloadViewModel.queueDownloads(...)`, `DownloadQueueUtil.enqueue(...)`, `DownloadWorker`, `DownloadMultipleBottomSheetDialog`, and `SelectPlaylistItemsDialog` exist | Reuse and adapt existing downloader/batch logic. Do not create a second download worker or a parallel queue. |
| Concurrency | `DownloadWorker` reads `concurrent_downloads` from preferences; current fallback default is `1` | A browser slider must read/write the existing preference. Do not silently change the user's default. |
| Navigation | Bottom navigation currently includes Home, Downloads/History, More, Queue, and Terminal (Terminal is hidden in the default menu) | Add Browser through the real navigation/menu/customizable-nav flow found during audit. |
| Existing flavors | `github`, `foss`, `izzy` | Preserve all three flavors and their dependency differences. |

### Important corrections to the supplied draft

- The uploaded draft stops partway through the Batch Sheet section. This document supplies a complete staged workflow rather than assuming the missing sections were present.
- The draft's broad architecture is retained, but its “one-line hooks only” rule is relaxed to **small, reviewed integration edits**. Navigation, Gradle dependency declaration, application startup, and menu registration may need coordinated edits; pretending every integration can be one line is unsafe.
- Do not hard-code the claim that GeckoView `webRequest` will provide all network events. Verify the exact APIs supported by the chosen GeckoView version before depending on them. DOM/resource observation and yt-dlp page resolution must remain viable without that layer.
- Do not treat a signed `.xpi` as interchangeable with an unpacked GeckoView built-in extension. Verify the packaging/install route for uBlock Origin against the exact GeckoView release before bundling it. Keep ad blocking optional until a proof-of-concept works.
- The concurrency control should initially reflect the current saved `concurrent_downloads` preference (whose worker fallback is `1`), rather than silently forcing the default to `3`.
- `Select all` should mean all currently visible, filtered, eligible items. Protected or unsupported items must remain disabled and excluded.

---

## 2. Product target

Build a browser experience inspired by the **workflow** of Snaptube, but use original branding, icons, layouts, and copy. Do not copy Snaptube assets or imply affiliation.

### Core browser experience

- Browser home/start page with an address/search field, paste action, editable site shortcuts, recent tabs, bookmarks, and recent downloads.
- In-app browser with HTTPS lock/site identity, address entry, loading progress, back/forward, reload/stop, home, tab switcher, overflow menu, and fullscreen handling.
- Multiple normal tabs and a genuinely isolated private/incognito mode. Private browsing must not persist history, bookmarks, or normal-session cookies.
- Bookmarks, browser history, site permissions/rules, and optional restore-last-tabs.
- Safe URL handling, permission prompts, download/error states, and clear handling of unsupported schemes.

### Core media experience — the main differentiator

- Detect eligible video/audio media from a page using more than one independent method.
- Show a visible count chip, for example `12 found`.
- Open a media tray with thumbnails where available, title, site, type, duration, file size/quality when known, and a selection checkbox.
- Support Select all, clear, invert, filters, sorting, and a bounded manual “Scan page” action. Advanced range/swipe selection can be added after the basic tray is stable.
- Parse HLS/DASH manifests into meaningful selectable formats/variants. Do not show every `.ts`/`.m4s` segment as a separate video.
- Resolve supported page URLs through YTDLnis' existing yt-dlp path.
- Send confirmed items into the existing YTDLnis result/download pipeline and queue. Show batch progress without creating a second worker system.
- Never bypass DRM, Widevine, EME, paywalls, authentication controls, or other access restrictions. Clearly mark protected/unsupported content and disable download actions for it.

### Suggested priority

1. Working browser shell and navigation.
2. Tabs and private mode.
3. DOM media detection and detected-media tray.
4. Existing yt-dlp page resolution.
5. Select-many and batch enqueue through the existing downloader.
6. HLS/DASH format support and bounded page scan.
7. Bookmarks/history/site rules.
8. uBlock Origin integration, only after a GeckoView extension proof-of-concept succeeds.
9. Polish, accessibility, performance, regression, and release packaging.

---

## 3. Engine decision: do a proof-of-concept before committing

The preferred full-browser candidate is **GeckoView**, because Mozilla documents bundled WebExtensions and native messaging between an extension and the Android embedder. GeckoView's official documentation describes `installBuiltIn` / `ensureBuiltIn`, and the extension-to-app messaging bridge.

However, do not assume every Firefox desktop WebExtension API works in GeckoView or Firefox for Android. In particular, network capture through `webRequest` must be tested against the exact version selected. The browser must not depend on that API for all detection.

### Engine decision gate

- **Preferred:** GeckoView, if a small proof-of-concept builds for minSdk 24, opens real sites, manages sessions/tabs, installs a tiny bundled test extension, and passes messages to Kotlin.
- **Fallback MVP:** Android WebView using the already-present AndroidX WebKit dependency, if GeckoView integration is blocked. Clearly document that WebView has a more limited extension/ad-blocking story and may offer less reliable detection. Do not claim full Snaptube parity in this fallback.
- Keep a `BrowserEngine` interface so the UI and detection domain do not depend directly on GeckoView or WebView.
- Add uBlock Origin only after verifying licensing, supported GeckoView extension APIs, packaging, installation, and runtime behavior. Do not silently substitute another blocker or download untrusted extension builds.

---

## 4. Safe setup before the first prompt

On your Windows PC, use a terminal in the folder where you keep Android projects:

```powershell
git clone https://github.com/VIGABANC/ytdlnis.git
cd ytdlnis
git checkout main
git pull --ff-only
git switch -c feature/browser-snaptube
git status --short
```

Open that folder in Android Studio. Before changing anything, build the existing project. The expected flavor/build task is likely `assembleGithubDebug`, but verify available tasks if Gradle reports a different task name:

```powershell
.\gradlew.bat :app:assembleGithubDebug
.\gradlew.bat :app:testGithubDebugUnitTest
```

If the test task name is unavailable, run `.\gradlew.bat :app:tasks --all` and select the matching `testGithub...` task. Save the full build/test output. Do not begin feature work until the untouched baseline builds or the existing baseline failure is recorded.

Create a checkpoint before each major phase:

```powershell
git status --short
git add -A
git commit -m "chore: checkpoint before browser implementation"
```

Only commit when the working tree contains changes you intend to keep. Never add secrets or local signing files.

---

## 5. AI Studio operating rules

1. Use one AI Studio project/chat for this implementation where possible so the agent can retain the architecture decisions.
2. Paste **Prompt 0 (Master Instructions)** first.
3. Paste only one numbered phase prompt at a time. Do not paste all prompts together.
4. Review the proposed file list before accepting large edits.
5. Keep each phase small enough to inspect and build locally.
6. If the model loses context, reattach `REPO_AUDIT.md`, `BROWSER_ARCHITECTURE.md`, the current phase's source files, and the latest test output.
7. If AI Studio cannot edit the imported Kotlin/XML files safely, ask for patches and apply them locally. Do not let it scaffold a second app.
8. After each phase, ask for a verification report. Then run Gradle yourself and paste the real error output into the next prompt if a fix is needed.

---

# 6. Copy-paste prompt sequence

## Prompt 0 — Master Instructions (paste first)

```text
You are the senior Android architect and Kotlin engineer assigned to extend an EXISTING repository, not create a new app.

TARGET REPOSITORY:
https://github.com/VIGABANC/ytdlnis.git
TARGET BRANCH:
feature/browser-snaptube
PRODUCT GOAL:
Add a polished in-app browser with a Snaptube-like detect → select → download workflow while preserving all existing YTDLnis features.

NON-NEGOTIABLE RULES:
1. Treat the checked-out/imported repository as the source of truth. Inspect actual files before making claims or edits. Never invent class names, methods, Gradle versions, layouts, navigation IDs, or APIs.
2. Do not generate a replacement app. Do not convert this project to Compose-only, a single module, a new package tree, or a different architecture.
3. Preserve the existing Gradle modules, flavors, application behavior, download engine, queue, database, translations, and existing cookie-login flows.
4. The current source was checked around commit 17ba89d. Re-check the current branch because it may have changed. The observed stack is AGP 8.13.2, Kotlin 2.3.0, KSP 2.3.4, compile/target SDK 36, min SDK 24, JVM 17, Room DB version 29, Material Components 1.10.0 strictly pinned. Do not upgrade versions unless a verified blocker requires it and I approve the migration.
5. Prefer new files under app/src/main/java/com/deniscerri/ytdl/browser/ and new resources prefixed browser_. Make only the smallest necessary integration edits to existing files. Do not perform unrelated refactors or formatting sweeps.
6. Do not modify database/DBManager.kt or its schema/migrations. Persist browser bookmarks/history/site rules in a separate browser database or another isolated storage solution after comparing the options.
7. Reuse YTDLnis' existing yt-dlp resolution, ResultItem, DownloadViewModel, DownloadQueueUtil, DownloadWorker, download settings, and batch UI. Never create a second download worker or parallel queue.
8. Browser detection must not rely on an unverified WebExtension API. Verify GeckoView API support for the exact version. DOM detection and existing yt-dlp page resolution must work even if webRequest capture is unavailable.
9. Never bypass DRM, EME, Widevine, paywalls, authentication barriers, or access controls. Label protected/unsupported media and disable download actions for it.
10. Handle cookies and authorization headers as secrets. Keep them scoped to the originating site, never leak them to a different host, and never log them. Private mode must not persist browsing history or share normal-session cookies.
11. Do not copy Snaptube branding, trademarks, icons, screenshots, or proprietary assets. Create original UI styling and assets.
12. Keep the fork compliant with its GPL-3.0 obligations, preserve upstream license/copyright notices, and document source-distribution requirements for any build distributed.
13. Do not claim that code compiles or tests pass unless you actually ran them in an environment that can build this exact multi-module Android project. If you cannot run Gradle, say so clearly and provide the exact local command.

WORKING METHOD FOR EVERY PHASE:
A. Inspect the relevant current files and report the facts you found.
B. State the exact files you propose to add/edit and why.
C. Implement only the scope of the current prompt. Do not silently expand scope.
D. Provide a concise diff summary and complete contents for new files.
E. Add/update unit tests for the logic introduced in this phase.
F. List risks, API/version assumptions, and manual device checks still required.
G. Stop and wait for the next phase prompt. Never implement future phases early.

If you cannot edit the imported repository files directly, return exact repository-relative paths and unified diffs for existing files plus complete contents for new files. Do not output pseudocode where compilable Kotlin/XML is requested.

Acknowledge these rules and begin only the phase I explicitly request next.
```

## Prompt 1 — Audit the actual repository (no code changes)

```text
PHASE 0 — REPOSITORY AUDIT ONLY. Do not modify any file and do not add dependencies.

Inspect the current repository branch and produce REPO_AUDIT.md with:
1. Exact HEAD commit, current branch, working-tree status if available, module list, and actual Gradle/AGP/Kotlin/KSP/SDK/JVM versions.
2. Existing app startup/application class, MainActivity, navigation graph, bottom navigation menus, large-screen navigation menu, and customizable navigation registration.
3. Existing browser/WebView/cookie/incognito activities and their current responsibilities.
4. Existing persistence patterns, Room DBManager version/entities/migrations, SharedPreferences/Preferences/DataStore helpers, and whether there is an existing isolated browser store.
5. Exact source paths and signatures for ResultViewModel.parseQueries, ResultViewModel.insert, DownloadViewModel.turnResultItemsToProcessingDownloads, DownloadViewModel.queueDownloads, DownloadQueueUtil.enqueue, DownloadWorker concurrency handling, duplicate handling, and the existing multi-download/playlist dialogs.
6. Existing lifecycle, coroutine, ViewModel construction, navigation argument, and test conventions.
7. Every existing dependency relevant to WebView, WebKit, GeckoView, ExoPlayer/Media3, WorkManager, Room, and Material Components.
8. The precise minimal integration points needed for a Browser destination and engine initialization.

For every important finding, cite the exact repository-relative file path and symbol or line range. Distinguish verified facts from assumptions. Identify outdated statements in the supplied build plan. Do not write feature code. Finish with a list of source files I should attach for Phase 1.
```

## Prompt 2 — Browser-engine feasibility spike (no production UI)

```text
PHASE 1 — ENGINE FEASIBILITY. First inspect the repository and REPO_AUDIT.md. Do not implement the browser UI yet.

Compare GeckoView with the existing Android WebView/WebKit setup for this exact project (minSdk 24, existing Gradle configuration, flavors github/foss/izzy, current dependency-resolution policy).

For GeckoView, verify using current official Mozilla documentation:
- Current Maven repository and artifact coordinates.
- A version compatible with minSdk 24 and this project's Android/Gradle/Kotlin constraints.
- Runtime/session/view lifecycle and multiple-session approach.
- Built-in WebExtension install/ensureBuiltIn flow.
- Native messaging from extension/background/content script to the Android app.
- Whether the exact WebExtension APIs needed for media detection are supported in GeckoView. Specifically verify webRequest availability and do not assume Firefox desktop support means Android/GeckoView support.
- Whether uBlock Origin can be packaged and installed in a supported way. Determine whether an unpacked built-in extension or an official XPI install is appropriate; do not claim a signed XPI can simply be passed to installBuiltIn.
- APK size, ABI, flavor, and repository impacts.

Create a tiny isolated proof-of-concept plan (and code only if it can be tested safely) that opens a page, creates a session, installs a tiny test extension, sends one JSON message to Kotlin, and handles lifecycle cleanup.

Decision output:
A. GeckoView recommended, with verified evidence and exact dependency/config changes; or
B. WebView MVP recommended, with a clear list of limitations and an engine interface to allow later migration.

Do not add production dependencies or touch MainActivity/nav_graph yet. No network-observation feature may be marked supported without a working proof and API evidence.
```

## Prompt 3 — Freeze architecture and implementation plan

```text
PHASE 2 — ARCHITECTURE DECISION. Use REPO_AUDIT.md and the engine feasibility result.

Create BROWSER_ARCHITECTURE.md and BROWSER_PHASE_CHECKLIST.md. Define:
- BrowserEngine interface and the selected GeckoView or WebView adapter.
- BrowserRuntime/session lifecycle owner.
- Tab model, normal/private session isolation, navigation state, and tab restoration rules.
- Transient per-tab DetectedMedia state and deduplication strategy.
- Separate persistence for bookmarks/history/site rules without changing DBManager.
- Extension/content-script-to-Kotlin message schema (if GeckoView is selected).
- Detection pipeline and explicit optional/unsupported layers.
- URL resolver and safe header/cookie scope.
- Bridge from detected page/media to existing YTDLnis ResultItem/DownloadViewModel/queue flow.
- Error handling, cancellation, duplicate policy, memory limits, and privacy behavior.
- Test strategy and exact integration points in existing files.

Use Mermaid diagrams for browser navigation, media detection, and batch download. Include a file-by-file implementation order and a rollback point after every phase. Mark all unverified assumptions. Do not implement production code in this phase.
```

## Prompt 4 — Add isolated browser foundation and models

```text
PHASE 3 — BROWSER FOUNDATION ONLY.

Implement the isolated browser package skeleton from BROWSER_ARCHITECTURE.md. Start with plain Kotlin domain types and interfaces, not UI and not engine-specific code.

Expected concepts (adapt names to repository conventions):
- BrowserEngine, BrowserTab, BrowserNavigationState, BrowserProfile.
- DetectedMedia, MediaKind, DetectionSource, CanonicalMediaKey.
- SelectionState and SelectionFilters.
- BrowserRepository interfaces.

Requirements:
- Use immutable data classes and stable IDs.
- Keep detected media in memory per tab; do not persist ephemeral media URLs.
- Do not store cookies, Authorization headers, or raw request credentials in entities or logs.
- Mark protected/unsupported content explicitly.
- Add unit tests for canonical URL normalization, deduplication keys, and selection defaults.
- Do not edit navigation, MainActivity, DBManager, or worker code yet.

Return the exact new files and compile-ready Kotlin. Stop after this phase.
```

## Prompt 5 — Add separate browser persistence

```text
PHASE 4 — BROWSER STORAGE ONLY.

Inspect the existing persistence patterns and implement an isolated browser persistence layer for bookmarks, browser history, and per-site rules. Do not modify DBManager.kt, its entities, migrations, or the existing YTDLnisDatabase.

Choose either a separate Room database or the simplest existing supported storage mechanism. Explain the trade-off before coding. If using Room, use a distinct filename and separate entities/DAOs/database class with its own migration strategy.

Requirements:
- Normal browsing can store history and bookmarks.
- Private browsing never writes history or restore-tab records.
- Site rules are keyed by normalized origin, not arbitrary full URLs.
- No cookies, credentials, media URLs, or authorization headers are stored in this database.
- Add DAO/repository tests and migration tests where applicable.
- Use existing dependency versions; do not upgrade Room.

Do not edit DBManager.kt. Do not add UI in this phase.
```

## Prompt 6 — Integrate the selected browser engine

```text
PHASE 5 — ENGINE ADAPTER.

Implement the chosen BrowserEngine adapter from the approved feasibility decision. Before changing Gradle files, show the exact dependency and repository changes needed and verify they do not break FAIL_ON_PROJECT_REPOS or any github/foss/izzy flavor.

If GeckoView was selected:
- Add the verified Mozilla Maven repository in the correct settings.gradle repository block.
- Add the verified GeckoView dependency at the selected version.
- Build a shared runtime provider and session wrapper.
- Implement create/load/back/forward/reload/stop and lifecycle cleanup.
- Prove a built-in test extension can send a small typed message to Kotlin using the documented bridge.
- Keep all extension permissions minimal.

If WebView was selected:
- Reuse the existing AndroidX WebKit dependency where possible.
- Implement safe navigation, WebViewClient/WebChromeClient callbacks, download callbacks, and lifecycle cleanup.
- Explicitly document detection and ad-blocking limitations.

Do not implement the complete UI, media download bridge, or uBlock in this phase. Do not alter the existing cookie activities.
```

## Prompt 7 — Tabs and private browsing

```text
PHASE 6 — TAB MANAGEMENT AND PRIVATE MODE.

Implement tab state and session management on top of the selected BrowserEngine.

Requirements:
- Create, activate, close, reorder, and restore normal tabs.
- Show a tab switcher with page title, domain, and thumbnail/placeholder.
- Support a bounded maximum tab count and memory-safe cleanup.
- Create private tabs using a genuinely isolated browser context/session supported by the selected engine. Do not simulate private mode merely by hiding history.
- Private tabs must not share cookies/storage with normal tabs and must not persist history, bookmarks created in private mode, or last-session restoration.
- Closing the final tab should open the browser start page.
- Handle process recreation and engine session restoration safely.

Add tests for tab state, lifecycle, and private/normal separation. Do not add the media tray yet.
```

## Prompt 8 — Browser navigation UI and start page

```text
PHASE 7 — BROWSER UI SHELL.

Create the browser start page and browser screen using the repository's existing Fragment/ViewBinding/Navigation conventions. Do not generate a new Compose-only application.

Start page:
- Rounded address/search field with paste and clear actions.
- Editable shortcut grid with add/remove/reorder.
- Continue/recent tabs, bookmarks, and recent downloads.
- Empty, offline, clipboard-available, and first-run states.

Browser page:
- Address pill with HTTPS lock/site identity, progress indicator, and reload/stop.
- BrowserEngine view fills the content area.
- Bottom controls: Back, Forward, Home, Tabs, Menu.
- Overflow: New tab, New private tab, Desktop site, Find in page, Bookmark, Share, Scan page, Site settings, Browser settings, Downloads.
- Show permission/error/certificate states safely. Never ignore TLS certificate errors.

Use browser_-prefixed new resources and strings. Register the Browser destination in the actual navigation graph, bottom-nav menu, large-screen menu, and customizable nav system only after inspecting how each is wired. Preserve current destinations and hidden/optional items.

Add UI state tests where the project supports them. The browser must at least navigate common HTTPS pages before moving on.
```

## Prompt 9 — DOM media detection and extension bridge

```text
PHASE 8 — MEDIA DETECTION LAYER 1.

Implement the first reliable media-detection layer. Use a content script/WebExtension when GeckoView is selected, or the supported page-observation approach for WebView.

Detect only eligible candidates:
- video, audio, source elements and their currentSrc/src values;
- media links and known media MIME/extension hints;
- Open Graph video/audio metadata and JSON-LD VideoObject where accessible;
- SPA changes via a throttled MutationObserver;
- resource timing entries only as hints, not proof that a URL is downloadable;
- relevant video/audio metadata such as title, poster, duration, and page URL.

Requirements:
- Send typed, size-limited JSON messages to Kotlin; validate every field at the native boundary.
- Include source, tabId, page origin, and timestamps.
- Debounce events, deduplicate by canonical key, merge detection sources, and cap stored candidates per tab.
- Do not enumerate unrelated links or scrape user data.
- Do not put cookies or authorization headers into JavaScript messages.
- Make cross-origin/frame behavior explicit and permission-limited.
- A detection result is a candidate, not a guarantee that downloading will work.

Add unit tests for message parsing, validation, deduplication, and rate limiting. Do not implement webRequest capture unless the exact API was proven in Phase 1.
```

## Prompt 10 — HLS/DASH parsing and yt-dlp page resolving

```text
PHASE 9 — FORMAT DISCOVERY AND PAGE RESOLUTION.

Implement manifest and page-resolution handling using current codebase APIs.

HLS:
- Parse master playlists and produce selectable variants with resolution/bandwidth where available.
- Treat a media playlist as one stream candidate, not a collection of independent segment downloads.
- Do not expose raw .ts segments as separate videos.

DASH:
- Parse MPD representations and expose safe format metadata.
- Do not expose every .m4s segment as an independent item.

Protected content:
- Detect clear indicators of DRM/encryption/EME/Widevine or unsupported protected streams.
- Mark them PROTECTED/UNSUPPORTED and disable download. Do not attempt decryption, license extraction, or circumvention.

Page resolver:
- Inspect and call the existing YTDLnis query parsing/extraction flow (including ResultViewModel.parseQueries or the current equivalent) for page URLs yt-dlp supports.
- Avoid running extraction on the main thread; support cancellation, bounded concurrency, and per-item errors.
- Reuse existing cookies only through the app's approved cookie mechanism and only for the matching origin. Never copy credentials to another domain.

Add parser tests with small public/synthetic manifests, malformed-input tests, and cancellation/error tests. Do not integrate the download queue yet.
```

## Prompt 11 — Detected media tray and selection

```text
PHASE 10 — DETECTED MEDIA TRAY.

Build the main “Found N” tray as a BottomSheetDialogFragment using ViewBinding and the project's existing Material version. The tray is the main user-facing differentiator.

Header:
- “Found N · Selected M”
- Select all checkbox
- Scan page action with bounded progress and cancel
- Sort/clear/invert menu

Filters:
- All, Video, Audio, Images (only if supported), 720p+, duration, current site.

Rows:
- checkbox, thumbnail or placeholder, title, domain, duration, quality/format hint, size when known, media type icon;
- protected/unsupported rows visibly disabled;
- resolving/error/loading states.

Selection behavior:
- Select all selects only visible, eligible items after current filters.
- Clear, invert, filter, and sort must keep selected state predictable.
- Avoid duplicate items when a second detector reports the same URL.
- Add a clear limit (for example 200 eligible candidates) and an over-limit message.
- “Scan page” must be user-triggered, bounded by item/time/scroll limits, and cancellable. Never auto-scroll an infinite page forever.

Sticky actions:
- Download (N) and Audio only, enabled only when eligible items are selected.
- Do not enqueue downloads yet; call a typed callback into the next phase's BatchPlanner/bridge.

Add tests for select-all-under-filter, invert, clear, protected rows, duplicate IDs, and limit handling.
```

## Prompt 12 — Connect selected media to the real YTDLnis downloader

```text
PHASE 11 — EXISTING DOWNLOAD PIPELINE INTEGRATION. This phase must reuse the repository's real implementation.

Before coding, inspect the current implementations and signatures for:
- ResultViewModel parsing and insertion;
- DownloadViewModel.turnResultItemsToProcessingDownloads;
- DownloadViewModel.queueDownloads;
- DownloadQueueUtil.enqueue;
- DownloadMultipleBottomSheetDialog and SelectPlaylistItemsDialog;
- duplicate detection and the concurrent_downloads preference.

Implement one narrow BrowserBatchEnqueuer/adapter that converts eligible detected/resolved media into the existing ResultItem/download flow. Do not invent a parallel DownloadItem schema if the existing ResultItem-to-DownloadItem path can be reused. Do not create another WorkManager worker or queue.

Requirements:
- Resolve PAGE_RESOLVABLE entries through existing yt-dlp parsing, with bounded concurrency and cancellation.
- Map direct URLs only when the existing downloader can consume them safely and the required metadata/format fields are known.
- Reuse existing format/quality selection and the existing multi-download dialog where feasible. Do not duplicate its 1,400+ line behavior in a new dialog.
- Preserve duplicate-download behavior and per-item error reporting.
- Keep Referer/headers/cookies host-scoped. Never forward credentials to another host or expose them in logs.
- Batch enqueue must be atomic or recoverable: one failed item must not corrupt the rest of the batch.
- Concurrency UI reads and updates the existing concurrent_downloads preference. Initially show the saved value and preserve its current default of 1; do not force 3. Clamp to an explicitly tested safe range and warn on low-memory devices.
- Show batch progress by observing the existing queue/history state, not by maintaining an independent fake progress counter.

Add tests for URL mapping, duplicate handling, partial failures, user cancellation, and preference round-tripping. Verify existing Home/playlist downloads remain unchanged.
```

## Prompt 13 — Bookmarks, history, site rules, and browser settings

```text
PHASE 12 — BROWSER SETTINGS AND SITE DATA.

Implement the browser settings and persistence UI using the isolated browser repository.

Features:
- Add/remove/edit bookmarks and shortcut tiles.
- Search/clear browser history and delete one/all history entries.
- Per-origin controls: media detection on/off, desktop site preference, JavaScript/site permission toggles only where supported by the engine, and clear site data.
- Global browser controls: default search provider, homepage, external-link behavior, download confirmation, scan limits, and private-tab defaults.
- Normal and private profile behavior must remain separate.

Do not expose cookies or raw credentials in UI. Use clear confirmations before deleting data. Do not change YTDLnis' existing downloader settings unless the browser feature explicitly reuses the same preference.

Add repository/UI tests and migration coverage. Do not implement uBlock here.
```

## Prompt 14 — uBlock Origin / ad blocking (optional gated phase)

```text
PHASE 13 — AD BLOCKING PROOF AND INTEGRATION, ONLY IF THE ENGINE SPIKE PASSED.

First verify current official uBlock Origin distribution, license, GeckoView compatibility, manifest version, packaging requirements, and extension permissions for the exact GeckoView release used in this project.

Important:
- Do not assume a signed .xpi can be placed in assets and installed using installBuiltIn. Verify the actual supported install route.
- Do not use third-party repacks, modified builds, unknown APKs, or unverified downloads.
- Keep the upstream uBlock Origin license and notices, and record its exact upstream version and source.
- Do not request broad extension permissions without explaining why they are required.
- If supported installation cannot be demonstrated, do not ship a fake toggle. Defer this feature and document the blocker.

If proven, implement user-visible enable/disable, update/version status, per-site allowlisting, and safe failure behavior. Test that browser navigation and media detection still work with the blocker enabled. Keep all extension settings local and transparent.
```

## Prompt 15 — Security, privacy, accessibility, and performance audit

```text
PHASE 14 — HARDENING AUDIT.

Review the completed browser implementation for:
- URL scheme validation and safe external-intent handling;
- TLS/certificate errors (never bypass them silently);
- JavaScript/interface exposure and message validation;
- origin-scoped cookies, Referer and authorization headers;
- private-session isolation and deletion behavior;
- local data minimization, no secret/media URL logging, and clear-history behavior;
- tab/session lifecycle and memory leaks;
- extension permissions and supply-chain provenance;
- DRM/protected-media handling;
- scan limits, parser input size/time limits, and malformed manifests;
- safe handling of redirects and cross-origin media;
- TalkBack labels, touch target size, contrast, dark/light themes, RTL, and localization strings;
- large lists, thumbnail loading, scroll performance, and low-memory devices.

Fix only confirmed issues within the browser feature. Add regression tests for each fixed bug. Produce SECURITY_AND_PRIVACY_REVIEW.md with findings, severity, fixes, and remaining risks. Do not claim a security certification.
```

## Prompt 16 — Full regression, real-device QA, and release checklist

```text
PHASE 15 — RELEASE READINESS. Do not add new features.

Create BROWSER_QA_MATRIX.md and execute all tests that the current environment can actually run. The checklist must include:

BUILD:
- existing githubDebug, fossDebug, and izzyDebug build variants (where dependencies/environment permit);
- unit tests and instrumentation tests;
- lint/resource checks;
- ABI APK outputs and APK install/upgrade checks.

REGRESSION:
- Home search and existing yt-dlp extraction;
- single downloads, playlists, multi-select, duplicate detection;
- queue ordering, pause/resume, retry, background download, notifications;
- cookies/login and YouTube PO-token workflows;
- history, terminal, settings, and existing navigation customization;
- existing DB v29 user data remains readable and unchanged.

BROWSER:
- common HTTPS pages, redirects, back/forward/reload, download links;
- tabs, process recreation, tab closing, private/normal isolation;
- start page, bookmarks, history, site rules;
- DOM media detection, no-media state, duplicate detection, manifest parse, supported yt-dlp page resolve;
- selected batch, filtered select-all, partial resolve failure, queue progress;
- protected/DRM media stays disabled;
- no credentials leak across origins;
- ad blocker behavior, only if implemented.

REAL DEVICES:
- low-memory Android device and modern Android device;
- rotation, app background/foreground, process kill/reopen;
- Wi-Fi/mobile network switching and offline/error states;
- app size, startup time, scrolling, thermal/memory use.

Separate facts into PASS (actual command/device evidence), FAIL, BLOCKED, and NOT TESTED. Never invent emulator/device runs. Provide exact commands, outputs, known limitations, changed file list, GPL-3.0 distribution checklist, and rollback instructions. Stop after the release-readiness report.
```

## Prompt 17 — Fix one real build/test failure at a time

Use this prompt whenever Android Studio/Gradle reports an error. Attach the **complete relevant error output** and the files named in the stack trace.

```text
BUG-FIX REQUEST — FIX ONLY THE ERROR BELOW.

I will provide the real Gradle/compiler/test output from the local checkout. Treat that output as authoritative. Inspect the exact referenced files and dependency versions before proposing a fix.

Rules:
- Identify the first root-cause error, not only downstream errors.
- Do not upgrade unrelated dependencies or refactor unrelated files.
- Make the smallest compilable change.
- Explain why the error occurred and list the exact files changed.
- Add a regression test if this is logic-related.
- Do not claim the fix works until I run the command again and provide the result.

ERROR OUTPUT:
[PASTE THE FULL ERROR HERE]
```

---

## 7. Final functional acceptance criteria

The work is not complete merely because the new Browser screen opens. The following must work in the actual YTDLnis app:

- Browser can open normal HTTPS websites and navigate between pages.
- Tabs work, and private tabs are genuinely isolated from normal browsing state.
- The browser detects eligible media and shows a live `Found N` count.
- User can inspect detected entries and select all visible eligible items after filtering.
- HLS/DASH variants are presented as formats, not hundreds of segment files.
- Supported page URLs can be resolved through the existing yt-dlp implementation.
- Selected items flow into the existing YTDLnis download path and existing queue.
- Existing Home, playlist, queue, cookie, background download, and settings features continue to work.
- Protected/DRM media cannot be downloaded through this feature.
- No private cookies or authorization headers are leaked to another origin or into logs.
- The application has its own chosen identity if distributed as a fork, while retaining required GPL-3.0 notices and source availability.

## 8. Recommended implementation sequence and stop/go gates

| Gate | Must be true before proceeding |
|---|---|
| G0 — Baseline | Original repository builds; baseline errors recorded; feature branch exists. |
| G1 — Audit | `REPO_AUDIT.md` is based on the actual checked-out files, not old assumptions. |
| G2 — Engine | GeckoView or WebView decision is supported by a working proof-of-concept and documented limitations. |
| G3 — Foundation | Domain models compile and tests pass; no old download flow changed. |
| G4 — Storage | Browser persistence works and DBManager remains untouched. |
| G5 — Browser | Browser navigation, tabs, and private isolation work on a device. |
| G6 — Detection | Detection works on at least several legal/public test pages; no reliance on unsupported APIs. |
| G7 — Batch | Selected media enters the existing YTDLnis queue; existing download tests/regressions pass. |
| G8 — Hardening | Security/privacy/accessibility checks pass or remaining risks are documented. |
| G9 — Release | Flavor builds, regression checks, app identity/license checklist, and real-device results are documented. |

**If a gate fails, stop and fix that gate before starting the next phase.** Do not ask Gemini to “finish the whole app” in one prompt.

---

## 9. Useful source links

### Target repository
- Repository: https://github.com/VIGABANC/ytdlnis
- README: https://github.com/VIGABANC/ytdlnis/blob/main/README.md
- App Gradle configuration: https://github.com/VIGABANC/ytdlnis/blob/main/app/build.gradle
- Settings Gradle: https://github.com/VIGABANC/ytdlnis/blob/main/settings.gradle
- Navigation graph: https://github.com/VIGABANC/ytdlnis/blob/main/app/src/main/res/navigation/nav_graph.xml
- Browser/cookie WebView: https://github.com/VIGABANC/ytdlnis/tree/main/app/src/main/java/com/deniscerri/ytdl/ui/more/cookies
- Existing download ViewModel: https://github.com/VIGABANC/ytdlnis/blob/main/app/src/main/java/com/deniscerri/ytdl/database/viewmodel/DownloadViewModel.kt
- Existing result ViewModel: https://github.com/VIGABANC/ytdlnis/blob/main/app/src/main/java/com/deniscerri/ytdl/database/viewmodel/ResultViewModel.kt
- Existing queue utility: https://github.com/VIGABANC/ytdlnis/blob/main/app/src/main/java/com/deniscerri/ytdl/util/DownloadQueueUtil.kt
- Existing worker: https://github.com/VIGABANC/ytdlnis/blob/main/app/src/main/java/com/deniscerri/ytdl/work/DownloadWorker.kt
- Existing multi-download dialog: https://github.com/VIGABANC/ytdlnis/blob/main/app/src/main/java/com/deniscerri/ytdl/ui/downloadcard/DownloadMultipleBottomSheetDialog.kt
- License: https://github.com/VIGABANC/ytdlnis/blob/main/LICENSE

### Google AI Studio
- Build mode and GitHub import: https://ai.google.dev/gemini-api/docs/aistudio-build-mode
- Native Android builder and its limitations: https://ai.google.dev/gemini-api/docs/aistudio-android
- Android agentic development workflow: https://developer.android.com/ai-tools/guides/quickstart

### GeckoView
- GeckoView WebExtensions and native messaging: https://firefox-source-docs.mozilla.org/mobile/android/geckoview/consumer/web-extensions.html
- GeckoView API reference: https://mozilla.github.io/geckoview/javadoc/mozilla-central/org/mozilla/geckoview/WebExtensionController.html
- GeckoView overview: https://firefox-source-docs.mozilla.org/mobile/android/geckoview/index.html

---

## 10. Definition of done

The project is done only when the existing `VIGABANC/ytdlnis` app has a usable in-app browser, a tested media detection and selection flow, batch enqueue through the original YTDLnis downloader, private-mode isolation, and documented regression/security results. A generated mock-up, an independent sample app, or a browser screen that cannot send media into the existing queue does **not** meet the goal.
