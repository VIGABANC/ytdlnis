# Browser Start Page Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Replace DuckDuckGo with Google as the default search engine and create a modern Browser Start Page for new tabs.

**Architecture:** HTML-based Start Page loaded via `loadDataWithBaseURL()` into the WebView. A custom URL scheme `mediastart://newtab` distinguishes the Start Page from real web URLs. JavaScript communicates with Android via `addWebMessageListener` for search and shortcut navigation.

**Tech Stack:** Kotlin, Android WebView, HTML/CSS/JavaScript, Material Design 3 theming.

**Spec:** `docs/browser/BROWSER_START_PAGE_DESIGN.md`

## Global Constraints

- Do not use DuckDuckGo anywhere — Google is the default and only search engine.
- Do not modify `DBManager.kt`.
- Do not break `BrowserTabManager`, media detection, downloads, or private browsing.
- Do not break P0-3 session persistence.
- Preserve existing package names and project architecture.
- Support light and dark themes.
- Search URL format: `https://www.google.com/search?q={URL_ENCODED_QUERY}`
- Start Page URL scheme: `mediastart://newtab`

## Review Focus

1. **Input: empty search field** — User presses Enter on empty input → nothing happens, no navigation.
2. **Input: URL with port number** — `example.com:8080/path` → treated as URL, navigates directly.
3. **Input: IP address** — `192.168.1.1` → treated as URL, navigates directly.
4. **Input: search with special characters** — `hello world & more <test>` → properly URL-encoded in Google query.
5. **Private browsing: frequently visited section** — Shows empty state, never queries normal history.

---

### Task 1: URL Resolution Utility and Tests

**Files:**
- Create: `app/src/main/java/com/mediasaver/app/browser/util/BrowserStartPage.kt`
- Create: `app/src/test/java/com/mediasaver/app/browser/BrowserStartPageTest.kt`

**Interfaces:**
- Produces: `BrowserStartPage.START_PAGE_URL` — constant string `"mediastart://newtab"`
- Produces: `BrowserStartPage.isStartPageUrl(url: String): Boolean` — checks if URL is the start page
- Produces: `BrowserStartPage.resolveSearchOrUrl(input: String): String` — returns target URL for navigation
- Produces: `BrowserStartPage.GOOGLE_SEARCH_URL` — constant string `"https://www.google.com/search?q="`

- [ ] **Step 1: Write tests for URL resolution logic**

Create `BrowserStartPageTest.kt` with tests:
- `text query uses Google search` — `"best Android browsers"` → starts with Google search URL
- `DuckDuckGo is never used` — result does not contain "duckduckgo"
- `URL with https scheme navigates directly` — `"https://github.com"` → `"https://github.com"`
- `URL with http scheme navigates directly` — `"http://example.com"` → `"http://example.com"`
- `domain without scheme gets https` — `"youtube.com"` → `"https://youtube.com"`
- `www prefix gets https` — `"www.example.com"` → `"https://www.example.com"`
- `domain with path navigates directly` — `"github.com/repo/issues"` → `"https://github.com/repo/issues"`
- `IP address treated as URL` — `"192.168.1.1"` → `"https://192.168.1.1"`
- `URL with port treated as URL` — `"localhost:8080"` → `"https://localhost:8080"`
- `special characters are URL encoded` — `"hello world & more"` → query params properly encoded
- `start page URL is recognized` — `isStartPageUrl("mediastart://newtab")` → true
- `regular URL is not start page` — `isStartPageUrl("https://example.com")` → false

- [ ] **Step 2: Run tests to verify they fail**

Run: `.\gradlew.bat :app:testGithubDebugUnitTest --tests "com.mediasaver.app.browser.BrowserStartPageTest" --no-daemon`
Expected: FAIL — class not found

- [ ] **Step 3: Implement `BrowserStartPage.kt`**

Pure-Kotlin object with:
- `const val START_PAGE_URL = "mediastart://newtab"`
- `const val GOOGLE_SEARCH_URL = "https://www.google.com/search?q="`
- `fun isStartPageUrl(url: String): Boolean` — exact match on `START_PAGE_URL`
- `fun resolveSearchOrUrl(input: String): String` — URL detection: if input has `http://` or `https://` → return as-is; if input starts with `www.` or contains `.` and no spaces → prepend `https://`; otherwise → Google search with URL-encoded query

- [ ] **Step 4: Run tests to verify they pass**

Run: `.\gradlew.bat :app:testGithubDebugUnitTest --tests "com.mediasaver.app.browser.BrowserStartPageTest" --no-daemon`
Expected: PASS all tests

- [ ] **Step 5: Verify all unit tests pass**

Run: `.\gradlew.bat :app:testGithubDebugUnitTest --no-daemon`
Expected: PASS

---

### Task 2: HTML Start Page Resource

**Files:**
- Create: `app/src/main/res/raw/start_page.html`

**Interfaces:**
- Consumes: `BrowserStartPage.START_PAGE_URL`
- Produces: HTML file with search field, shortcuts grid, and frequently visited section
- Produces: JavaScript `navigate(url)` function that sends message to Android via `WebViewCompat.addWebMessageListener`

- [ ] **Step 1: Create the HTML Start Page**

Create `start_page.html` with:
- CSS variables for light/dark theme switching via `data-theme` attribute
- Centered Google search field with placeholder "Search Google or enter address"
- Search icon and clear button
- 8 shortcut tiles in a responsive grid (YouTube, Google, GitHub, Facebook, Instagram, Reddit, Wikipedia, X)
- Frequently visited section (populated dynamically via JavaScript)
- JavaScript `navigate(url)` function using `android.webview.postMessage()` to send navigation requests
- Keyboard Enter key submits search
- Clean, minimalist Material Design styling
- Responsive layout for phones and tablets

- [ ] **Step 2: Verify file is valid**

Check HTML syntax and CSS validity manually.

---

### Task 3: BrowserTabManager Start Page Integration

**Files:**
- Modify: `app/src/main/java/com/mediasaver/app/browser/engine/BrowserTabManager.kt`

**Interfaces:**
- Consumes: `BrowserStartPage.START_PAGE_URL`
- Produces: `loadStartPage(engine: BrowserEngine)` — loads the HTML start page into a WebView engine
- Changes: Default URL from DuckDuckGo to `START_PAGE_URL`

- [ ] **Step 1: Change default tab URL and add loadStartPage method**

In `BrowserTabManager.kt`:
- Change `createTab()` default URL from `"https://duckduckgo.com"` to `BrowserStartPage.START_PAGE_URL`
- Add `loadStartPage(engine: BrowserEngine, isIncognito: Boolean, history: List<BrowserHistoryEntity>? = null)` method that reads the HTML from `R.raw.start_page`, determines the current theme, and loads it via `engine.loadDataWithBaseURL(...)`
- The method injects frequently visited sites as JSON into the HTML

- [ ] **Step 2: Verify compilation**

Run: `.\gradlew.bat :app:compileGithubDebugKotlin --no-daemon`
Expected: BUILD SUCCESSFUL

---

### Task 4: BrowserFragment Search and Start Page Integration

**Files:**
- Modify: `app/src/main/java/com/mediasaver/app/browser/ui/BrowserFragment.kt`

**Interfaces:**
- Consumes: `BrowserStartPage.resolveSearchOrUrl()`, `BrowserStartPage.isStartPageUrl()`, `BrowserTabManager.loadStartPage()`
- Changes: All DuckDuckGo references replaced with Google search via `resolveSearchOrUrl()`
- Changes: New tabs load the Start Page instead of DuckDuckGo
- Changes: Home button loads the Start Page
- Changes: `addWebMessageListener` handles navigation from Start Page

- [ ] **Step 1: Replace all DuckDuckGo references**

In `BrowserFragment.kt`:
- `setupInitialTab()`: Change from DuckDuckGo to `BrowserStartPage.START_PAGE_URL`
- Search handler: Replace DuckDuckGo search with `BrowserStartPage.resolveSearchOrUrl(input)`
- `btnHome` click: Load Start Page instead of DuckDuckGo
- New tab (tabs container): Use `BrowserStartPage.START_PAGE_URL`
- Menu new tab: Use `BrowserStartPage.START_PAGE_URL`
- Menu new incognito tab: Use `BrowserStartPage.START_PAGE_URL`

- [ ] **Step 2: Add Start Page loading and message listener**

In `BrowserFragment.kt`:
- After `attachEngineView()`, check if the active tab's URL is `START_PAGE_URL`. If so, call `tabManager.loadStartPage(engine, isIncognito, history)` to load the HTML.
- Add `WebViewCompat.addWebMessageListener()` to handle `navigate` messages from the Start Page JavaScript. The listener calls `resolveSearchOrUrl()` and navigates the engine.
- Remove the listener when the fragment's view is destroyed to prevent leaks.

- [ ] **Step 3: Prevent Start Page from being recorded in history**

In `observeEngine()`, skip `recordVisit()` when the URL is `mediastart://newtab`.

- [ ] **Step 4: Verify compilation**

Run: `.\gradlew.bat :app:compileGithubDebugKotlin --no-daemon`
Expected: BUILD SUCCESSFUL

---

### Task 5: Assembly and Regression Verification

**Files:**
- Modify: `docs/browser/G5_PRIVATE_SESSION_REPORT.md` (append Start Page section)

- [ ] **Step 1: Run all unit tests**

Run: `.\gradlew.bat :app:testGithubDebugUnitTest --no-daemon`
Expected: All tests pass

- [ ] **Step 2: Assemble debug build**

Run: `.\gradlew.bat :app:assembleGithubDebug --no-daemon`
Expected: BUILD SUCCESSFUL

- [ ] **Step 3: Check git diff**

Run: `git diff --check`
Expected: Exit code 0, no whitespace errors

- [ ] **Step 4: Verify DBManager.kt unchanged**

Run: `git diff --name-only | Select-String "DBManager"`
Expected: No matches

- [ ] **Step 5: Verify no DuckDuckGo references remain**

Run: `git grep -i "duckduckgo" -- "*.kt"`
Expected: No matches in production code

- [ ] **Step 6: Update G5_PRIVATE_SESSION_REPORT.md**

Append a section documenting:
- Problem: DuckDuckGo was the default search engine, no Start Page existed.
- Solution: HTML-based Start Page with Google search, shortcuts, and frequently visited sites.
- Files changed: list of modified/created files.
- Test results: actual test counts and pass/fail.
- Assembly result: actual build output.
- Device verification: NOT TESTED.

---

### Task 6: Final Review

- [ ] **Step 1: Review for regressions**

Check:
- P0-3 session persistence: tabs survive navigation → verify `BrowserTabManager` lifecycle unchanged.
- Media detection: still works on real websites → verify `observeEngine()` still collects `detectedMediaFlow`.
- Private browsing: profile isolation intact → verify no changes to `IncognitoProfileUtil` or private tab creation.
- Back navigation: works correctly → verify `setupBackNavigation()` unchanged.
- Download functionality: untouched → verify no changes to `DownloadViewModel` or `BrowserBatchEnqueuer`.

- [ ] **Step 2: Final git status check**

Run: `git status --short`
Expected: Only expected files modified.
