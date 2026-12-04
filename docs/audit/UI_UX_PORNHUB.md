# Pornhub-Specific UI/UX Improvements (Phase 5)

**Date**: 2026-12-04

| ID | Area | Implementation | Status |
|---|---|---|---|
| **UI-PH-01** | `DetectedMediaAdapter.kt`, `item_browser_detected_media.xml` | Added `groupCandidatesByVideo` to collapse multi-quality `master.m3u8` variants into one row with a `ChipGroup` quality selector, plus `tvAuthor`, `tvSourceBadge` (`HLS`/`MP4`/`DASH`), and `tvSize`. | **APPLIED** |
| **UI-PH-02** | `DetectedMediaBottomSheetDialog.kt`, `dialog_browser_detected_media.xml` | Added `cardSinglePreview` (120dp 16:9 thumbnail) via `shouldShowSinglePreview` when exactly 1 candidate with a thumbnail is detected; tapping launches `Intent.ACTION_VIEW` video preview. | **APPLIED** |
| **UI-PH-03** | `DetectedMediaBottomSheetDialog.kt`, `dialog_browser_detected_media.xml` | Added non-blocking `bannerAgeVerification` with "Open" and "Rescan" buttons when `isVerificationWallError` detects age/login/403 walls. | **APPLIED** |
| **UI-PH-04** | `DownloadBottomSheetDialog.kt`, `download_bottom_sheet.xml` | Added `tvRefererChip` showing `Referer: <host>` via `extractRefererHost(currentDownloadItem?.referer)`. | **APPLIED** |
| **UI-PH-05** | `BrowserEngine.kt`, `WebViewEngineImpl.kt`, `BrowserFragment.kt`, `fragment_browser.xml` | Added `blockedAdHostsFlow` + `chipAdBlocked` ("Ad blocked: N"); tapping opens a dialog listing blocked hosts. | **APPLIED** |
| **UI-PH-06** | `DetectedLinksAdapter.kt`, `DetectedLinksBottomSheetDialog.kt`, `BrowserFragment.kt`, `dialog_browser_detected_links.xml` | Added "Select all visible", "Select by quality" (`filterLinksByQuality`), and "Download (N)" routing to `DownloadMultipleBottomSheetDialog` (or `DownloadBottomSheetDialog` for 1 item). | **APPLIED** |
| **UI-PH-07** | `FileUtil.kt`, `NotificationUtil.kt`, `strings.xml` | Added `FileUtil.ensureNoMediaInDirectory` (`.nomedia` marker) and `NotificationUtil.applyLockScreenPrivacy` (`VISIBILITY_PRIVATE` + generic `"Video download"` public notification). | **APPLIED** |
| **UI-PH-08** | `DetectedMediaAdapter.kt` | Added `formatHumanError` / `resolveFailureLabel` mapping 403, SSRF, DRM, and network errors to human-readable messages. | **APPLIED** |
