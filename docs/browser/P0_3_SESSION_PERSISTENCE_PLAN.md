# P0-3 — Persistent Browser Session & State Across Navigation

**Date:** November 16, 2026
**Repository:** VIGABANC/ytdlnis
**Branch:** feature/browser-snaptube

---

## Phase 1 — Audit Summary

### Current Architecture

| Component | Scope | Lifecycle |
|-----------|-------|-----------|
| `BrowserFragment` | Fragment (view lifecycle) | Created/destroyed by NavHostFragment during bottom nav switching |
| `BrowserViewModel` | Activity-scoped | Lives until MainActivity is destroyed |
| `BrowserTabManager` | Held by BrowserViewModel | Lives until ViewModel.onCleared() |
| `WebViewEngineImpl` | Held by BrowserTabManager | Lives until tab is closed or manager is destroyed |
| `WebView` | Held by WebViewEngineImpl | Created with `applicationContext` |

### Navigation Flow

1. MainActivity uses `NavHostFragment` with `BottomNavigationView` via `setupWithNavController`.
2. BrowserFragment is one of the bottom nav destinations.
3. When user switches from Browser to Home, the Navigation Component **destroys the Fragment's view** (onDestroyView is called).
4. The Fragment itself may be retained or destroyed depending on Navigation Component settings.

### Current Behavior Analysis

**What the code already does right:**
- `BrowserViewModel` is activity-scoped via `ViewModelProvider(requireActivity())`.
- `BrowserFragment.onDestroyView()` does **NOT** call `tabManager.destroy()`.
- `BrowserFragment.onViewCreated()` has reattach logic: checks for existing tabs and reattaches the active WebView.
- `BrowserTabManager` is created with `context.applicationContext`, so WebViews don't hold Activity references.

**Potential issues identified:**

1. **WebView detachment**: When `onDestroyView()` is called, the WebView is removed from its parent container. On `onViewCreated()`, `attachEngineView()` removes the WebView from its parent and adds it to the new container. This should work, but there's no explicit detach step in `onDestroyView()`.

2. **Observer duplication**: `observeEngine()` is called in `attachEngineView()`, which launches coroutines scoped to `viewLifecycleOwner`. On each reattach, new observers are created. The old ones are cancelled when the old viewLifecycleOwner is destroyed, so this should be safe.

3. **Tab counter badge**: The tab count badge is updated in `onViewCreated()` but not observed via a flow. If tabs are created while the fragment is not visible, the badge may not update.

4. **Fragment destruction**: The Navigation Component's default behavior with `setupWithNavController` is to **pop fragments from the back stack** when navigating to a different bottom nav destination. This means `onDestroy()` is called, not just `onDestroyView()`. However, since the ViewModel is activity-scoped, the data survives.

5. **WebView state after detachment**: A WebView that has been removed from its parent but not destroyed should retain its state (URL, scroll position, etc.) when reattached. This is the expected Android behavior.

### Root Cause Hypothesis

The most likely cause of state loss is one of:
1. The Navigation Component is configured to destroy fragments entirely, not just their views.
2. WebView behavior after being detached and reattached may lose state in certain conditions.
3. The `observeEngine()` flow collection may not resume correctly after reattachment.

### Files to Inspect Further

- `nav_graph.xml` — Check for `popUpTo` and `launchSingleTop` settings.
- `MainActivity.kt` — Check for any fragment transaction management.
- `BrowserFragment.kt` — Verify the reattach logic handles all edge cases.

---

## Phase 2 — Design

### Problem Statement

When navigating from Browser to Home and back, the browser session may be lost: tabs, detected media, and navigation state disappear.

### Proposed Solution

The current architecture is **mostly correct** — activity-scoped ViewModel, no destroy in onDestroyView, reattach logic in onViewCreated. The fix focuses on:

1. **Ensure WebView detachment is explicit** in `onDestroyView()`.
2. **Ensure no duplicate observers** on reattach.
3. **Add `navGraph` configuration** to prevent fragment destruction during bottom nav switching.
4. **Add unit tests** for BrowserTabManager behavior (detach/reattach without destroy).

### Key Changes

| File | Change |
|------|--------|
| `BrowserFragment.kt` | Add explicit WebView detachment in `onDestroyView()`. Ensure reattach logic is robust. |
| `BrowserTabManager.kt` | Add `detachWebView(tabId)` and `attachWebView(tabId, container)` methods for explicit lifecycle management. |
| `nav_graph.xml` | Add `app:popUpTo="@startDestination"` and `app:popUpToInclusive="false"` to bottom nav actions to prevent fragment destruction. |
| `BrowserSessionPersistenceTest.kt` | New test file for session persistence scenarios. |

### Architecture Decision

**Keep the existing activity-scoped BrowserViewModel.** The current design is correct; the fix is about ensuring the WebView lifecycle is properly managed during fragment view destruction and recreation.

### WebView Context

WebViewEngineImpl uses `applicationContext` for WebView creation. This is correct for activity-scoped WebViews because:
- The WebView doesn't hold a reference to the Activity.
- The WebView survives configuration changes.
- Theming may be slightly different, but this is acceptable.

---

## Phase 3 — Test Plan

### Unit Tests (BrowserSessionPersistenceTest.kt)

1. **TabManager survives fragment view destruction** — Verify tabs are not cleared when fragment view is destroyed.
2. **Active tab is preserved** — Verify the active tab ID survives navigation.
3. **WebView detach does not destroy** — Verify detaching a WebView from its parent doesn't destroy it.
4. **Reattach reuses existing WebView** — Verify reattaching uses the same WebView instance.
5. **Close tab destroys only that tab** — Verify closing one tab doesn't affect others.
6. **Destroy clears all tabs** — Verify destroy() clears everything.
7. **Private session survives navigation** — Verify private tabs are not destroyed during navigation.
8. **Last private tab cleanup** — Verify closing the last private tab cleans up the profile.
9. **Detected media survives navigation** — Verify detected media in StateFlow survives view recreation.
10. **Default profile protection** — Verify cleanup never touches the default profile.

---

## Phase 4 — Implementation Plan

### Step 1: Add detach/attach methods to BrowserTabManager

Add explicit lifecycle management methods:
- `detachWebView(tabId: String)` — removes WebView from parent without destroying
- `attachWebView(tabId: String, container: ViewGroup)` — attaches WebView to container

### Step 2: Update BrowserFragment lifecycle

- `onDestroyView()`: Call `detachWebView()` for the active tab.
- `onViewCreated()`: Call `attachWebView()` for the active tab.
- Ensure no duplicate observers.

### Step 3: Configure Navigation Component

Add `popUpTo` and `launchSingleTop` to nav_graph.xml actions to prevent fragment destruction.

### Step 4: Write tests

Create `BrowserSessionPersistenceTest.kt` with all test cases.

### Step 5: Verify

Run tests, assemble, and check git diff.

---

## Files Expected to Change

| File | Change |
|------|--------|
| `BrowserTabManager.kt` | Add `detachWebView()` and `attachWebView()` methods |
| `BrowserFragment.kt` | Update `onDestroyView()` and `onViewCreated()` for explicit detach/attach |
| `nav_graph.xml` | Add navigation configuration to prevent fragment destruction |
| `BrowserSessionPersistenceTest.kt` | New test file |
| `G5_PRIVATE_SESSION_REPORT.md` | Append P0-3 section |

## Not Modified

- `DBManager.kt` — untouched
- `DownloadWorker` — untouched
- `DownloadViewModel` — untouched
- Package names — unchanged
- Gradle/Kotlin versions — unchanged
