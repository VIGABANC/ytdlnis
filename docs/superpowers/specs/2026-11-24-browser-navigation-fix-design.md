# Browser Navigation Fix Design

Status: Approved for implementation; `DECISIONS.md` Item 7 is APPROVED.

## Intent

Fix the W-01 browser navigation failure: Back changes the page but leaves a stale URL in the address field, and there is no user-accessible Forward action. Keep the change limited to browser navigation and address-field state. Do not change Home behavior, the floating bubble, download behavior, or the database schema.

## Verified current behavior

- `BrowserEngine` already declares `goBack()` and `goForward()`, and its `navigationState` already exposes `canGoBack` and `canGoForward`. `WebViewEngineImpl` implements both methods and publishes those flags, so no interface additions are needed.
- `BrowserTabManager.getActiveEngine()` resolves the engine using the current active tab ID. Every toolbar and system-Back action must call this method at the time of the action; do not retain an engine from a previously selected tab.
- `WebViewEngineImpl` publishes URL state on page start and finish, but does not currently override `doUpdateVisitedHistory`; add that callback so same-document and history URL changes also update `navigationState` and history flags.
- Current system Back behavior in `BrowserFragment.setupBackNavigation()` is: if the active engine reports `canGoBack`, call that engine's `goBack()`; otherwise disable this callback and redispatch to the Activity's normal Back/navigation behavior. Keep this behavior unchanged. System Back never means Forward.
- The pre-fix reproduction is recorded at `evidence/STATE.md`, `W-01 | WEBSITE_1`: `FAIL`, with `evidence/ytdlnis/WEBSITE_1/W-01-loaded.png`, `W-01-back.png`, `W-01-reload.png`, and `W-01-loaded.xml`. The captured failure states that Back/Reload responded, the URL remained the MP4 URL after Back, and there was no user-accessible Forward action.

## Approaches considered

- **Forward only in overflow:** preserves toolbar width, but makes the two directions inconsistent and hides the common Back action.
- **Always-visible Back/Forward pair:** most discoverable, but can reduce the address field below its minimum on narrower layouts.
- **Back/Forward pair when it meets the width floor; Forward in overflow otherwise (selected):** keeps both controls visible when the measured address field is wide enough and protects usability on constrained layouts.

## Toolbar width and accessibility

- `etUrlOrSearch` must have a laid-out width of at least **128dp**, measured from its view bounds while EDITING, at both required font scales.
- At 360dp, the current toolbar has 16dp horizontal container padding, 36dp for the security icon and its margins, and 48dp for Reload. The existing captured address-field bounds are 520px on the 720px/320dpi device, i.e. 260dp. Add a 48dp overflow button and 48dp Back/Forward buttons: showing all three leaves 116dp for the field, below the 128dp floor. Therefore hide the Forward toolbar button and place Forward in the overflow menu at this width, leaving 164dp for the field. `btnClearUrl` exists in the XML but has no code references and remains GONE; do not count it as visible or introduce clear-button behavior as part of this fix. Measure the laid-out field at system font scales 1.0 and 2.0; use the Forward overflow fallback whenever the actual field width would be below 128dp. Text scaling must not cause overlap or clip the input vertically.
- Keep each toolbar button's touch target at 48dp × 48dp; its icon may be smaller. Add an always-visible overflow button so Forward remains reachable even with a single tab.
- Set Back and Forward enabled state from the active engine's `navigationState`. Disabled controls must remain visibly distinct beyond color alone (for example, retain the arrow with a visible outline and reduced opacity) and expose a localized unavailable state to accessibility services.
- Add localized content descriptions in `app/src/main/res/values/strings.xml` and `app/src/main/res/values-fr/strings.xml` for Back, Forward, and their disabled/unavailable states.

## Address-field state machine

Add a pure Kotlin `BrowserAddressBarState` in `app/src/main/java/com/mediasaver/app/browser/model/BrowserAddressBarState.kt`; it must have no Android or view dependencies. Keep all `EditText`, focus, keyboard, and rendering work in `BrowserFragment`.

The model has exactly these modes:

- **VIEWING:** display the current page URL. Update it on page start, page finish, and history URL changes. Preserve the existing blank presentation for the built-in start page while retaining its actual URL in navigation state.
- **EDITING:** enter on address-field tap or focus. User-entered text is authoritative and is never overwritten by page events. Store the latest URL from page start, finish, or history updates as pending; when editing ends without submission, switch to VIEWING and display that latest URL (or the current URL if no update arrived).
- **SUBMITTING:** on a nonblank submit, retain the submitted text and request navigation. Ignore page-finish/history updates until the submitted navigation emits its first page-start URL; then replace the text with that current URL, clear pending state, and return to VIEWING. Subsequent page-start, finish, and history updates follow VIEWING behavior.

`BrowserFragment` wires focus/tap, text changes, submit, and engine URL events to this model, and renders the model's displayed text. It must not use `EditText.hasFocus()` as the source of address synchronization state. Add JVM tests for every transition, including multiple pending updates during EDITING, preserving typed text through page start/finish/history events, restoring the latest URL on edit exit, and SUBMITTING returning to VIEWING after navigation.

## Engine routing and system Back

- Back/Forward toolbar actions query `BrowserTabManager.getActiveEngine()` when clicked, no-op if there is no active engine, and call `goBack()`/`goForward()` only when that engine's corresponding state flag is true.
- The always-available overflow button opens the existing menu; its Forward item uses the same active-engine routing and enabled-state rule.
- Preserve system Back exactly as currently implemented: active-tab WebView Back when `canGoBack`; otherwise hand Back to the existing Activity/navigation handling. Do not add a system-Back Forward behavior.

## Observable W-01 acceptance test

Run the following on a normal tab and repeat in a private tab:

1. Open page A (`https://example.org/`) and wait for it to finish. Then open page B (WEBSITE_1, the MDN CC0 MP4 URL) and wait for it to finish.
2. Press the Back toolbar control (or the system Back gesture if validating that route). Verify page A is shown, the address field shows A's URL, and Forward is enabled/available.
3. Press Forward (toolbar control when shown, otherwise overflow). Verify page B is shown and the address field shows B's URL.
4. Start a page load, focus the address field before it finishes, and type a distinctive draft string. After the page finishes, verify the draft remains unchanged while the state is EDITING.
5. Submit a URL from the address field. Verify navigation occurs and the field returns to VIEWING with the resulting current URL.
6. Repeat steps 1–5 in a private tab; the same navigation and field behavior must hold.

For the 360dp layout check, repeat the address-field steps at system font scales 1.0 and 2.0. Capture screenshots and a UI hierarchy dump; verify the field bounds are at least 128dp, the typed text remains visible/editable without overlap or vertical clipping, and both navigation touch targets are 48dp where displayed. Forward must be in overflow when the visible pair would reduce the field below 128dp.

ADB `input tap`, `input swipe`, `input text`, and Back-key/gesture input are permitted as user-equivalent UI actions for these tests. Direct intents, debug menus, database edits, and automation that changes app state outside the UI are not permitted. Record the result and evidence path in `evidence/STATE.md`; do not mark PASS without evidence.

## Files and non-goals

Files to change:

- `app/src/main/res/layout/fragment_browser.xml`
- `app/src/main/java/com/mediasaver/app/browser/ui/BrowserFragment.kt`
- `app/src/main/java/com/mediasaver/app/browser/engine/WebViewEngineImpl.kt`
- `app/src/main/res/drawable/browser_navigation_button_background.xml` (new disabled outline/ripple state)
- `app/src/main/res/drawable/outline_arrow_back_24.xml` (new Back icon)
- `app/src/main/java/com/mediasaver/app/browser/model/BrowserAddressBarState.kt` (new pure Kotlin model)
- `app/src/test/java/com/mediasaver/app/browser/model/BrowserAddressBarStateTest.kt` (new JVM tests)
- `app/src/main/res/values/strings.xml`
- `app/src/main/res/values-fr/strings.xml`
- `BROWSER_TOOLBAR_MIGRATION.md`
- `DECISIONS.md`
- `evidence/STATE.md` (record the rerun result and evidence paths)
- `docs/superpowers/specs/2026-11-24-browser-navigation-fix-design.md`

`BrowserEngine.kt` is explicitly reviewed but does not need modification because the navigation methods and state flags already exist. `BrowserTabManager.kt` is also unchanged; use its existing `getActiveEngine()` so the selected tab receives each call. The floating bubble, download pipeline, Home behavior, and database schema are untouched.

## Verification

- Run the new targeted JVM tests and `:app:assembleGithubDebug`.
- Reinstall on the same device, rerun only W-01 and the focused 360dp/font-scale checks, and capture fresh screenshots/UI hierarchy evidence after the fix.
- Update the matching `evidence/STATE.md` row with the observed result and paths. Keep unrelated matrix tests NOT RUN.