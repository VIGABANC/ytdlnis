# Browser Toolbar Migration Note

## Overview
The original browser toolbar row was removed during migration and replaced with the floating download bubble. The current browser UI retains the URL field and Reload control, and restores browser Back/Forward controls when the address field meets its minimum width; otherwise Forward is available from the always-visible overflow button.

## Deleted Toolbar Actions → New Locations

| Action | Old Location | New Location |
|--------|-------------|--------------|
| **Back** | Toolbar left arrow | **Browser Back control** - Navigates the active tab's WebView history; system Back retains its existing Back/fallback behavior |
| **Forward** | Toolbar right arrow | **Browser Forward control** when the address field remains at least 128dp wide; otherwise the menu opened by the **always-visible overflow button**. System Back does not handle Forward. |
| **Home** | Toolbar home icon | **Overflow menu** - Accessible via the always-visible overflow button |
| **Media Download** | Toolbar download icon | **Floating bubble tap** - Opens DetectedMediaBottomSheetDialog |
| **Links badge** | Toolbar link counter badge | **Bubble badge** - Merged into floating bubble's MEDIA_DETECTED state; long-press bubble opens links list |
| **Tab counter** | Toolbar tab count badge | **URL bar trailing chip** - Small "1" chip beside reload icon, only visible when >1 tab |
| **Overflow menu** | Toolbar three-dot menu | **Always-visible overflow button** - Opens the menu with Forward and existing browser actions |

## New Component: FloatingDownloadBubble

### File: `FloatingDownloadBubble.kt`
- **Draggable**: Long-press and drag anywhere on the right edge; position persists per session (ViewModel StateFlow, not DB)
- **States**:
  - **IDLE**: Semi-transparent (60%), small pulse animation
  - **MEDIA_DETECTED**: Full opacity, badge with count from resolvedResultsFlow, gentle bounce
  - **DRAG_HOVER**: Scales to 72dp, tint changes, haptic feedback
- **Behaviors**:
  - **Tap**: Opens DetectedMediaBottomSheetDialog (same pipeline as Home)
  - **Long-press**: Opens DetectedLinksBottomSheetDialog
  - **Drop**: Routes dropped URL to unified pipeline (ResultRepository → DownloadBottomSheetDialog)
  - **Hide/Show**: Tied to WebView scroll - hides on scroll down, shows on scroll up

### File: `layout_floating_download_bubble.xml`
- 56dp circle FAB with download icon
- 8dp elevation
- 16dp margins from bottom and right edges
- Badge view for media count display

## Preserved Functionality

### Tab Switching
- **Still reachable**: URL bar trailing chip shows tab count when >1 tab
- Tap chip opens existing tab switcher bottom sheet

### Incognito Mode
- **Still reachable**: Overflow menu via URL bar trailing chip
- "New incognito tab" option available (requires WebView multi-profile support)

### Bookmarks
- **Still reachable**: Overflow menu via URL bar trailing chip
- Bookmark management unchanged

### History
- **Still reachable**: Overflow menu via URL bar trailing chip
- "Clear history" option available

### Downloads Tab
- **Unchanged**: App-level navigation bar downloads tab untouched

## Pipeline Verification

### Drop → Download Pipeline
Dropping a URL on the bubble follows the **exact same pipeline** as pasting a URL on Home:
1. `FloatingDownloadBubble.onDropListener` receives URL
2. Routes to `ResultRepository.getResultsFromSource()`
3. Creates `ResultItem` from extracted media
4. Opens `DownloadBottomSheetDialog` (same as Home)
5. Uses `DownloadViewModel` → `DownloadWorker` for execution

**No new download path created** - zero changes to the download pipeline.

## Space Reclamation

- **WebView height**: Grew by the removed toolbar height (~56dp)
- **No bottom-padding hacks**: WebView config cleaned of artificial padding
- **URL bar**: Remains sticky at top (lock icon, URL, navigation controls, reload)
- **Nav bar**: App navigation bar unchanged at bottom
- **Bubble positioning**: Respects WindowInsets/IME - hides above keyboard when visible

## Constraints Met

- ✅ Zero changes to download pipeline
- ✅ No new database tables - bubble position is session-only
- ✅ Min SDK drag-and-drop: Uses ViewCompat.startDragAndDrop with long-press fallback
- ✅ Dark/light theme: Uses existing app theme attributes only
- ✅ Single new view class: FloatingDownloadBubble.kt + layout XML
- ✅ All existing components reused (DetectedMediaBottomSheetDialog, DetectedLinksBottomSheetDialog, etc.)

## Files Changed

### Modified
1. `browser_fragment.xml` - Removed toolbar row, added floating bubble include
2. `BrowserFragment.kt` - Removed toolbar setup, added bubble setup and observers

### Added
3. `FloatingDownloadBubble.kt` - New custom view class
4. `layout_floating_download_bubble.xml` - New layout for bubble component

### Unchanged
- `DownloadBottomSheetDialog` - Reused as-is
- `DetectedMediaBottomSheetDialog` - Reused as-is
- `DetectedLinksBottomSheetDialog` - Reused as-is
- Download pipeline classes - No modifications
- App navigation bar - No modifications
- Downloads tab - No modifications
