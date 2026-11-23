# G5.2 — Private Profile Lifecycle Hardening

### Overview
G5.1 used a static profile name `ytdlnis_private_session`, meaning only one private session could exist and stale profiles from crashed sessions could not be distinguished from active ones. G5.2 introduces unique per-session profile names (`ytdlnis_private_<UUID>`) so that each private browsing session gets its own isolated profile that can be cleanly deleted.

### Goals
- Each private session gets a unique profile name `ytdlnis_private_<UUID>`
- All tabs in one private session share the same profile
- Startup cleanup deletes all stale profiles matching `ytdlnis_private_` prefix
- Never delete the default profile or normal browsing data
- If startup cleanup fails, disable private browsing for this launch
- When last private tab closes, delete that session's specific profile
- Handle all exceptions safely

### In Scope
- `App.kt` — startup cleanup with prefix-based filtering
- `WebViewEngineImpl.kt` — unique profile name generation, session profile tracking
- `BrowserTabManager.kt` — session profile management, cleanup on last tab close
- `PrivateSessionStateTest.kt` — unit tests for new behavior
- `G5_PRIVATE_SESSION_REPORT.md` — documentation update

### Out of Scope
- Modifying `DBManager.kt` or download functionality
- Physical device verification

---

## Delivery Steps

### ✓ Step 1: Implement unique profile names in WebViewEngineImpl.kt
- Replace static `INCOGNITO_PROFILE_NAME` with a prefix constant `INCOGNITO_PROFILE_PREFIX = "ytdlnis_private_"`
- Add a method to generate unique profile names: `generateIncognitoProfileName()` returning `"ytdlnis_private_<UUID>"`
- Store the current session's profile name as a companion object property
- Modify `setupWebView()` to use the session profile name

### ✓ Step 2: Update BrowserTabManager.kt for session profile management
- Track the current session's profile name
- When creating the first private tab, generate and store the session profile name
- Pass the profile name to `WebViewEngineImpl` for profile assignment
- When last private tab closes, delete the session's specific profile
- If cleanup fails, disable private browsing (set flag)

### ✓ Step 3: Update App.kt startup cleanup
- Enumerate all profiles using `ProfileStore.getAllProfileNames()`
- Filter profiles starting with `ytdlnis_private_` prefix
- Delete each stale profile found
- Never delete the default profile
- If cleanup fails, log and set a flag to disable private browsing

### ✓ Step 4: Add unit tests in PrivateSessionStateTest.kt
- Test unique profile name generation
- Test stale profile filtering by prefix
- Test cleanup failure disables private browsing
- Test active session profile protection
- Test default profile is never targeted

### ✓ Step 5: Run tests, assemble, and update documentation
- Run `testGithubDebugUnitTest` and `assembleGithubDebug`
- Run `git diff --check`
- Update `G5_PRIVATE_SESSION_REPORT.md` with G5.2 results
