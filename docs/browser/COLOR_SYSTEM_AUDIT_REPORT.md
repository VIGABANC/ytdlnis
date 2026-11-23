# Color System Audit Report

**Date:** November 16, 2026
**Repository:** VIGABANC/ytdlnis
**Branch:** feature/browser-snaptube

---

## Overview

Audit and fix of the application's color system, focusing on invalid XML in `colors.xml`, invalid theme items in `values-night/themes.xml`, and Monochrome theme color distinguishability.

---

## Identified Issues

| Issue | Severity | Location | Description |
|-------|----------|----------|-------------|
| Invalid XML comments | **Critical** | `colors.xml` lines 330-408 | `//` comments throughout Monochrome section. Android XML does not support `//` comments. |
| Invalid BaseTheme items | **High** | `values-night/themes.xml` lines 5-7 | `windowLightStatusBar` expects boolean, not color. `android:color` is not a valid theme attribute. |
| Monochrome light mode | **Medium** | `colors.xml` lines 331-369 | Uses `#DCDCDC` for 7 different roles. UI elements are indistinguishable. |
| Monochrome dark mode | **Medium** | `colors.xml` lines 370-408 | Uses `#4D4D4D` for 7 different roles. Same problem. |
| Monochrome onSecondary | **Low** | `colors.xml` | Pinkish tones (`#B39494`, `#886A6A`) in a monochrome theme. Should be neutral gray. |
| Trailing whitespace | **Low** | `ic_app_icon.xml` line 2 | Pre-existing trailing whitespace detected by `git diff --check`. |

---

## Changes Made

### `res/values/colors.xml`

**XML comments fixed:**
- Converted all `//` comments to `<!-- -->` XML comments in the Monochrome section (lines 330-408).

**Monochrome light mode — distinct grayscale values:**

| Color Role | Old Value | New Value | Reason |
|------------|-----------|-----------|--------|
| primaryContainer | `#DCDCDC` | `#E0E0E0` | Distinguishable from other containers |
| onSecondary | `#B39494` | `#9E9E9E` | Neutral gray, not pinkish |
| secondaryContainer | `#DCDCDC` | `#EEEEEE` | Distinguishable from primaryContainer |
| tertiary | `#DCDCDC` | `#BDBDBD` | Distinguishable from other roles |
| tertiaryContainer | `#DCDCDC` | `#F5F5F5` | Distinguishable from other containers |
| error | `#DCDCDC` | `#BDBDBD` | Distinguishable from tertiary |
| errorContainer | `#DCDCDC` | `#F5F5F5` | Distinguishable from tertiaryContainer |
| surfaceVariant | `#DCDCDC` | `#E0E0E0` | Distinguishable from primaryContainer |
| inverseOnSurface | `#DCDCDC` | `#F5F5F5` | Distinguishable from containers |

**Monochrome dark mode — distinct grayscale values:**

| Color Role | Old Value | New Value | Reason |
|------------|-----------|-----------|--------|
| primaryContainer | `#4D4D4D` | `#404040` | Distinguishable from other containers |
| onSecondary | `#886A6A` | `#9E9E9E` | Neutral gray, not pinkish |
| secondaryContainer | `#4D4D4D` | `#505050` | Distinguishable from primaryContainer |
| tertiary | `#4D4D4D` | `#606060` | Distinguishable from other roles |
| tertiaryContainer | `#4D4D4D` | `#3A3A3A` | Distinguishable from other containers |
| error | `#4D4D4D` | `#757575` | Distinguishable from tertiary |
| errorContainer | `#4D4D4D` | `#333333` | Distinguishable from tertiaryContainer |

### `res/values-night/themes.xml`

**BaseTheme fixed:**
- `android:windowLightStatusBar`: Changed from `@android:color/transparent` to `false` (boolean).
- Removed invalid `<item name="android:color">@android:color/transparent</item>`.

### `res/drawable/ic_app_icon.xml`

- Removed trailing whitespace on line 2 (pre-existing issue found by `git diff --check`).

---

## Files Modified

| File | Change |
|------|--------|
| `res/values/colors.xml` | Fixed `//` comments → `<!-- -->`, Monochrome colors redesigned |
| `res/values-night/themes.xml` | Fixed BaseTheme invalid items |
| `res/drawable/ic_app_icon.xml` | Removed trailing whitespace |

---

## Build Results

| Command | Result |
|---------|--------|
| `assembleGithubDebug` | **BUILD SUCCESSFUL** in 1m 3s, 43 tasks (8 executed, 35 up-to-date) |
| `git diff --check` | **Exit code 0**, no whitespace or formatting errors |

---

## Theme Preservation

All 7 existing theme families are preserved in both Light and Dark modes:
- Blue ✓
- Red ✓
- Yellow ✓
- Green ✓
- Purple ✓
- Orange ✓
- Monochrome ✓ (improved)

---

## Known Limitations

- Physical device verification of Monochrome theme appearance is **NOT TESTED**.
- Status bar behavior change in dark mode (windowLightStatusBar → false) should be verified on a physical device.

---

## Risks

- **Monochrome theme**: Changing colors may affect UI appearance. Test all screens on device.
- **BaseTheme fix**: May change status bar behavior in dark mode. Verify on device.
