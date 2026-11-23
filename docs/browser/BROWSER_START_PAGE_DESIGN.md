# Browser Start Page — Design Document

**Date:** November 16, 2026
**Repository:** VIGABANC/ytdlnis
**Branch:** feature/browser-snaptube

---

## Intent

Replace the current DuckDuckGo-based new tab behavior with a modern Browser Start Page that uses Google as the default search engine. The Start Page appears when the user opens a new tab, providing search, quick-access shortcuts, and frequently visited sites.

## Goals

1. Google is the default and only search engine — no DuckDuckGo anywhere.
2. New tabs show a polished Start Page with search field, shortcuts, and frequently visited sites.
3. URL vs search detection works correctly — `youtube.com` navigates directly, `best Android browsers` searches Google.
4. Private browsing shows the same Start Page without leaking data into normal history.
5. P0-3 session persistence, media detection, and existing browser functionality remain intact.
6. DBManager.kt is not modified.

## Non-Goals

- Voice search (no existing implementation).
- Customizable shortcuts (beyond what fits the existing architecture cleanly).
- Bookmark management UI on the Start Page (bookmarks exist but have no UI yet).
- Rewriting the browser architecture.

## Constraints

- Do not use DuckDuckGo.
- Do not modify DBManager.kt.
- Do not break BrowserTabManager, media detection, downloads, or private browsing.
- Do not break P0-3 session persistence.
- Preserve existing package names and project architecture.
- Use existing Android XML layouts and Kotlin patterns.
- Support light and dark themes.

## Approaches Considered

### Approach 1: HTML Start Page via WebView loadDataWithBaseURL
Load an HTML page directly into the WebView using `loadDataWithBaseURL()`. The HTML contains the search field, shortcuts, and frequently visited sites. JavaScript handles search submission and shortcut clicks, communicating back to Android via `addWebMessageListener`.

**Pros:** Full design control, responsive layout, dark/light theme support via CSS variables, no additional dependencies.
**Cons:** Requires JavaScript communication for search/shortcut actions.

### Approach 2: Android XML Layout as Start Page
Create a Fragment or View that sits alongside the WebView and shows/hides based on navigation state.

**Pros:** Native Android controls, no JavaScript needed.
**Cons:** Complex lifecycle management with WebView, doesn't integrate cleanly with existing WebView-based navigation, breaks back/forward history.

### Approach 3: External URL as Start Page
Point new tabs to an external URL (e.g., a hosted start page).

**Pros:** Simplest implementation.
**Cons:** Requires network, privacy concerns, no control over content.

**Decision:** Approach 1 — HTML Start Page via WebView. This fits the existing architecture best: the WebView already handles pages, and `loadDataWithBaseURL` is the standard way to load internal pages. The Start Page URL will be a custom scheme (`mediastart://newtab`) so it's distinguishable from real URLs for history and detection purposes.

## Design

### Start Page URL Scheme

Use `mediastart://newtab` as the Start Page URL. This:
- Is distinguishable from real web URLs.
- Won't be recorded in browser history.
- Won't trigger media detection.
- Allows back/forward navigation to work correctly.

### Search Flow

1. User types in the Start Page search field.
2. JavaScript validates input and sends message to Android via `addWebMessageListener`.
3. Android receives the message, determines if input is a URL or search query.
4. If URL: navigate to `https://{input}` (adding scheme if missing).
5. If search: navigate to `https://www.google.com/search?q={URL_ENCODED_QUERY}`.

### URL Detection Logic

The existing `isURL()` in Extensions.kt only matches URLs with `http|ftp|https` schemes. For the Start Page, we need broader detection:
- If input contains `.` and no spaces → treat as URL (e.g., `youtube.com`, `github.com/repo`).
- If input starts with `http://` or `https://` → treat as URL.
- If input starts with `www.` → treat as URL.
- Otherwise → treat as search query.

This logic will be in a new utility method `resolveSearchOrUrl(input: String)` in `BrowserFragment` or a dedicated utility class.

### Shortcuts

Default shortcuts (hardcoded, displayed as a grid):

| Name | URL | Icon |
|------|-----|------|
| YouTube | https://www.youtube.com | Material icon |
| Google | https://www.google.com | Material icon |
| GitHub | https://github.com | Material icon |
| Facebook | https://www.facebook.com | Material icon |
| Instagram | https://www.instagram.com | Material icon |
| Reddit | https://www.reddit.com | Material icon |
| Wikipedia | https://www.wikipedia.org | Material icon |
| X (Twitter) | https://x.com | Material icon |

Each shortcut opens its URL in the current tab.

### Frequently Visited

Query the existing `BrowserRepository.historyFlow` to get the top visited sites (ordered by `visitCount DESC`). Display up to 8 frequently visited sites with title and favicon. Show empty state when no history exists.

In private browsing, this section shows "No frequently visited sites in private mode."

### Theme Support

CSS variables switch between light and dark themes based on a data attribute set when loading the page. The Android side detects the current theme and passes it to the HTML.

### Private Browsing

- Private new tabs show the same Start Page design.
- Private searches use Google over HTTPS.
- Start Page visits are not recorded in history (custom scheme).
- Frequently visited section shows empty state in private mode.

## Files Expected to Change

| File | Change |
|------|--------|
| `BrowserFragment.kt` | Replace DuckDuckGo with Google search, add `resolveSearchOrUrl()`, add `loadStartPage()` for new tabs, add `addWebMessageListener` for Start Page communication |
| `BrowserTabManager.kt` | Change default URL from DuckDuckGo to `mediastart://newtab`, add `loadStartPage()` method |
| `res/raw/start_page.html` | New HTML file for the Start Page |
| `res/values/strings.xml` | Add new string resources for Start Page |
| `BrowserStartPageTest.kt` | New test file for URL resolution and search logic |
| `G5_PRIVATE_SESSION_REPORT.md` | Append Start Page section |

## Not Modified

- `DBManager.kt` — untouched
- `DownloadWorker` — untouched
- `DownloadViewModel` — untouched
- Package names — unchanged
- Gradle/Kotlin versions — unchanged
- Private profile architecture — unchanged

## Testing Strategy

1. **Google search used for text queries** — verify search URL format.
2. **DuckDuckGo never used** — verify no DDG references remain.
3. **URL encoding** — verify special characters are encoded correctly.
4. **URL detection** — verify `youtube.com` navigates directly, not searched.
5. **Scheme-less URLs** — verify `www.example.com` gets HTTPS prefix.
6. **New tab shows Start Page** — verify `mediastart://newtab` is the default.
7. **Shortcuts open correct URLs** — verify each shortcut destination.
8. **Private search exclusion** — verify private searches don't enter normal history.
9. **P0-3 persistence** — verify tab restoration still works.
10. **Media detection** — verify detection still works on real websites.
