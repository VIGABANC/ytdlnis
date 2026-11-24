# DECISIONS: Browser UI and download fixes

Only items marked APPROVED are implemented. Any item with an empty Status stops the run.

## 1. Unified download screen (replaces the 5-tab ViewPager)
Status: APPROVED
Note: The toolbar spec says "no modifications" to the download screen. Approving this amends that line.

## 2. Bottom nav: five items including Queue
Status: DEFER
Recommendation: merge Queue into Downloads.

## 3. Rename to MediaSaver
Status: APPROVED
Note: The README trademark notice may require this for a public fork.

## 4. Tab switcher sheet
Status: APPROVED

## 5. Bubble position persists across rotation (ViewModel StateFlow)
Status: APPROVED

## 6. Dropping a URL onto the bubble
Status: APPROVED

## 7. Forward navigation button
Status: DEFER

## 8. Speed changes (concurrent fragments default 8, aria2c args, DownloadWorker timing)
Status: APPROVED
Note: The toolbar spec says "zero changes to download pipeline." Approving this amends that line.

## 9. Multi-select routes to DownloadMultipleBottomSheetDialog; quality pills map to Home's Quick Download presets
Status: APPROVED
Recommendation: APPROVE. This removes the direct-download path and keeps multi-select.

## 10. Connection cap (concurrent downloads × fragments × aria2c connections)
Value: 256
Note: With the fragments slider at 25 and aria2c on, the maximum is 1600.

## 11. demo/ Kotlin Multiplatform app
Status: KEEP

## 12. applicationId
Status: CHANGE
Note: The README says the ID is com.mediasaver.app. Users on the old ID won't upgrade in place.

## 13. Cookie policy: exact host match vs registrable-domain matching
Status:
Note: Exact host matching prevents cross-host cookie leakage but strips cookies when a page (e.g. `example.com`) embeds authenticated media on a CDN subdomain or third-party CDN host.

## 13. Browser metadata accuracy
Status: BLOCKED
Reason: No item 13 entry or APPROVED status is present in DECISIONS.md; per task rules, do not implement.

## 14. Direct-file size probe
Status: BLOCKED
Reason: No item 14 entry or APPROVED status is present in DECISIONS.md; per task rules, do not implement.

## 15. Request-level ad blocking
Status: BLOCKED
Reason: No item 15 entry or APPROVED status is present in DECISIONS.md; per task rules, do not implement.
