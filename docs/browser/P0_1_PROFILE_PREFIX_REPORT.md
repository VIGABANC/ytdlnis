# P0-1 — Profile Prefix Unification Report

**Date:** November 16, 2026
**Repository:** VIGABANC/ytdlnis
**Branch:** feature/browser-snaptube

---

## Problem

Two different private profile prefixes existed in the codebase:

- `WebViewEngineImpl.kt` used `"MediaSaver_private_"` (production)
- `IncognitoProfileUtil.kt` used `"ytdlnis_private_"` (tests only)

Production code was internally consistent — `WebViewEngineImpl` created and cleaned up profiles using `"MediaSaver_private_"`. However, `IncognitoProfileUtil` existed only for unit tests, meaning tests validated a different prefix than what production used. If someone switched production code to use `IncognitoProfileUtil`, stale profile cleanup would silently fail.

## Solution

Made `IncognitoProfileUtil` the **single source of truth** for all private profile naming:

1. **Canonical prefix:** `"ytdlnis_private_"` — used for all new private profiles
2. **Legacy prefix:** `"MediaSaver_private_"` — recognized during cleanup for backward compatibility
3. **`isIncognitoProfile()`** matches both prefixes, requiring at least one character after the prefix
4. **`WebViewEngineImpl` companion object** delegates to `IncognitoProfileUtil` with `@Deprecated` annotations
5. **`App.kt`** and **`BrowserTabManager.kt`** now call `IncognitoProfileUtil` directly

## Files Changed

| File | Change |
|------|--------|
| `IncognitoProfileUtil.kt` | Added `LEGACY_INCOGNITO_PROFILE_PREFIX`, updated `isIncognitoProfile()` to match both prefixes with length guard |
| `WebViewEngineImpl.kt` | Companion object delegates to `IncognitoProfileUtil` with `@Deprecated`; init block calls `IncognitoProfileUtil.generateIncognitoProfileName()` directly |
| `App.kt` | Import changed from `WebViewEngineImpl` to `IncognitoProfileUtil`; cleanup uses `IncognitoProfileUtil.isIncognitoProfile()` |
| `BrowserTabManager.kt` | Profile generation uses `IncognitoProfileUtil.generateIncognitoProfileName()` directly |
| `PrivateSessionStateTest.kt` | Rewritten with 19 tests covering: profile generation, prefix recognition, legacy profile recognition, startup cleanup filtering, default profile protection, active session protection, invalid profile names, and cleanup failure handling |

## Test Results

| Metric | Result |
|--------|--------|
| Test class | `PrivateSessionStateTest` |
| Total tests | 19 |
| Tests passed | 19 |
| Tests failed | 0 |
| Build command | `testGithubDebugUnitTest` |
| Build result | BUILD SUCCESSFUL in 1m 50s |

### Test Coverage

| Category | Tests |
|----------|-------|
| Profile generation | 2 (canonical prefix, uniqueness) |
| Prefix recognition | 2 (generated name recognized, constant value) |
| Legacy profile recognition | 2 (MediaSaver prefix recognized, constant value) |
| Startup cleanup filtering | 3 (both prefixes filtered, no private profile, empty list) |
| Default profile protection | 2 (default never targeted, normal profiles never targeted) |
| Active session protection | 2 (unique isolation, canonical-only generation) |
| Invalid profile names | 1 (6 invalid names rejected) |
| Cleanup failure handling | 2 (safe exception handling, private browsing disabled) |
| Model-level (pre-existing) | 2 (tab model, ephemeral media) |
| **Total** | **19** |

## Assembly Results

| Command | Result |
|---------|--------|
| `assembleGithubDebug` | BUILD SUCCESSFUL in 3m 25s |
| `git diff --check` | Exit code 0 (no whitespace errors) |

## Backward Compatibility

The `isIncognitoProfile()` method recognizes profiles from both prefixes:
- `ytdlnis_private_<UUID>` — canonical, used for new sessions
- `MediaSaver_private_<UUID>` — legacy, cleaned up at startup

New profiles are always created with the canonical prefix. The legacy prefix is only used for detection during cold-start cleanup.

## Remaining Risks

1. **Physical device verification NOT TESTED** — Cold-start cleanup with both canonical and legacy profiles has not been verified on a real Android device.
2. **Deprecation migration** — `WebViewEngineImpl` companion object methods are marked `@Deprecated` but still functional. External code calling these methods will see compiler warnings.
3. **Prefix length guard** — `isIncognitoProfile()` requires at least one character after the prefix. A profile named exactly `"ytdlnis_private_"` (prefix alone) would not be recognized, which is correct since no real profile has an empty UUID.

## Not Modified

- `DBManager.kt` — untouched
- `DownloadWorker` — untouched
- Gradle/Kotlin versions — unchanged
- `applicationId` and namespace — unchanged
