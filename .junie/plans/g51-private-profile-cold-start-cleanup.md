---
sessionId: session-261116-173630-11sp
---

# Requirements

### Overview
The application has color system issues affecting readability and visual consistency. The `colors.xml` contains invalid XML comments (`//` instead of `<!-- -->`), the night `BaseTheme` has invalid theme items, and the Monochrome theme uses the same color for multiple roles making UI elements indistinguishable.

### Goals
- Fix invalid XML in `colors.xml` (`//` comments are not valid Android XML).
- Fix invalid items in `values-night/themes.xml` `BaseTheme`.
- Improve Monochrome theme so UI elements are distinguishable.
- Preserve all 7 existing theme families in both Light and Dark modes.

### In Scope
- `res/values/colors.xml` — fix XML comments and Monochrome colors.
- `res/values/themes.xml` — light mode themes (no changes expected).
- `res/values-night/themes.xml` — fix BaseTheme invalid items.

### Out of Scope
- Modifying `DBManager.kt` or database schemas.
- Redesigning layouts or UI components.
- Adding new theme variants.
- P0-4 performance optimization (separate task).

### Functional Requirements
1. **Valid XML**: All resource files must be valid XML — no `//` comments.
2. **Valid themes**: Night `BaseTheme` must not contain invalid `<item>` entries.
3. **Distinguishable elements**: Monochrome theme must have distinct values for each role.
4. **All themes preserved**: Blue, Red, Yellow, Green, Purple, Orange, Monochrome must all work.

# Technical Design

### Current Implementation

**Color System Architecture:**
- `values/colors.xml` (414 lines): All color definitions for 7 themes, light and dark.
- `values/themes.xml` (247 lines): Light mode themes, `BaseTheme` extends `Theme.Material3.Light.NoActionBar`.
- `values-night/themes.xml` (245 lines): Dark mode themes, `BaseTheme` extends `Theme.Material3.Dark.NoActionBar`.
- `values-night/colors.xml` (8 lines): Only 4 color overrides for dark mode.

### Identified Issues

| Issue | Severity | Location | Description |
|-------|----------|----------|-------------|
| Invalid XML comments | **Critical** | `colors.xml` lines 330-408 | `//` comments throughout Monochrome section. Android XML does not support `//` comments. |
| Invalid BaseTheme items | **High** | `values-night/themes.xml` lines 5-7 | `windowLightStatusBar` expects boolean, not color. `android:color` is not a valid theme attribute. |
| Monochrome light mode | **Medium** | `colors.xml` lines 331-369 | Uses `#DCDCDC` for 7 different roles. UI elements are indistinguishable. |
| Monochrome dark mode | **Medium** | `colors.xml` lines 370-408 | Uses `#4D4D4D` for 7 different roles. Same problem. |
| Monochrome onSecondary | **Low** | `colors.xml` | Pinkish tones (`#B39494`, `#886A6A`) in a monochrome theme. Should be neutral gray. |

### Key Decisions
1. **Fix XML comments first**: Convert all `//` to `<!-- -->`. Most critical — may cause resource parsing failures.
2. **Fix BaseTheme**: Remove/fix invalid items in night BaseTheme.
3. **Redesign Monochrome**: Use distinct grayscale values for each role while maintaining monochrome aesthetic.
4. **No new dependencies**: All changes in XML resource files only.
5. **Preserve color names**: Do not rename any color resources.

### Proposed Changes

#### `res/values/colors.xml`
- Convert all `//` comments to `<!-- -->` XML comments.
- Fix Monochrome light mode with distinct grayscale values:
  - PrimaryContainer: `#E0E0E0` (was `#DCDCDC`)
  - SecondaryContainer: `#EEEEEE` (was `#DCDCDC`)
  - Tertiary: `#9E9E9E` (was `#DCDCDC`)
  - Error: `#BDBDBD` (was `#DCDCDC`)
  - ErrorContainer: `#F5F5F5` (was `#DCDCDC`)
  - SurfaceVariant: `#E0E0E0` (was `#DCDCDC`)
  - InverseOnSurface: `#F5F5F5` (was `#DCDCDC`)
- Fix Monochrome dark mode similarly.
- Fix `onSecondary` to neutral gray.

#### `res/values-night/themes.xml`
- Fix `BaseTheme`:
  - `android:windowLightStatusBar`: change from `@android:color/transparent` to `false`.
  - Remove invalid `<item name="android:color">@android:color/transparent</item>`.

### Risks
- **Monochrome theme**: Changing colors may affect UI appearance. Test all screens.
- **BaseTheme fix**: May change status bar behavior in dark mode. Verify on device.

# Delivery Steps

### ✓ Step 1: Fix invalid XML comments and Monochrome colors in colors.xml
Convert `//` comments to `<!-- -->` and redesign Monochrome theme with distinct grayscale values.

- Convert all `//` comments in `colors.xml` (lines 330-408) to proper `<!-- -->` XML comments.
- Replace Monochrome light mode colors with distinct grayscale values so UI elements are distinguishable.
- Replace Monochrome dark mode colors similarly.
- Fix `onSecondary` pinkish tones to neutral gray.
- Run `assembleGithubDebug` to verify XML parses correctly.

### ✓ Step 2: Fix night BaseTheme and verify build
Remove invalid theme items from `values-night/themes.xml` BaseTheme and verify all themes build.

- Change `android:windowLightStatusBar` from `@android:color/transparent` to `false` in night BaseTheme.
- Remove invalid `<item name="android:color">@android:color/transparent</item>`.
- Run `assembleGithubDebug` to verify the build succeeds.
- Run `git diff --check` for formatting.
- Create `docs/browser/COLOR_SYSTEM_AUDIT_REPORT.md` with findings and changes.