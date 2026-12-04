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
Status: APPROVED
Note: Show Back/Forward toolbar controls when the address field remains at least 128dp wide; otherwise put Forward in the menu opened by an always-visible 48dp overflow button. Route every action through the active tab's engine. The revised design is in `docs/superpowers/specs/2026-11-24-browser-navigation-fix-design.md`.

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
Status: BLOCKED
Note: Exact host matching prevents cross-host cookie leakage but strips cookies when a page (e.g. `example.com`) embeds authenticated media on a CDN subdomain or third-party CDN host.
Reason: This task does not approve changing the existing exact-host cookie policy; keep it unchanged.

## 16. Browser metadata accuracy and display
Status: APPROVED
Scope: Reuse the existing `ResultRepository`/`YTDLPUtil` path for browser URL metadata, with a metadata-only mode that uses yt-dlp `-J --no-playlist` regardless of the NewPipe preference. Do not add a second extractor implementation or change Home's normal extractor preference. Show title, resolution, format, duration, thumbnail, and extractor-reported size; preserve exact/approximate/unknown size semantics (`~` for approximate, `-` for unknown), with merged size exact only when every part is exact. Do not add a direct-file HEAD probe.

## 14. Direct-file size probe
Status: BLOCKED
Reason: Direct-file HEAD probes are outside this approved scope; use extractor-provided size only.

## 15. Request-level ad blocking
Status: APPROVED
Implementation: GeckoView `org.mozilla.geckoview:geckoview:160.0.20261116130455` plus the bundled official uBlock Origin `1.77.0` WebExtension source and EasyList/EasyPrivacy. Ad blocking defaults on in balanced mode; strict mode is opt-in. Bundle the extension source rather than adding adblock-rust/JNI. The exact upstream tag commit and license must be recorded before packaging.
Approved direct dependencies from this GeckoView artifact's Gradle metadata:
- `org.jetbrains.kotlin:kotlin-stdlib:2.4.21`
- `androidx.annotation:annotation:1.11.0`, `androidx.annotation:annotation-experimental:1.6.0`, `androidx.collection:collection:1.7.0`, `androidx.core:core:1.19.1`, `androidx.lifecycle:lifecycle-common:2.11.0`, `androidx.lifecycle:lifecycle-process:2.11.0`
- `com.google.android.gms:play-services-fido:21.3.1`
- `org.yaml:snakeyaml:2.2`
- `androidx.media3:media3-common:1.11.1`, `androidx.media3:media3-datasource:1.11.1`, `androidx.media3:media3-decoder:1.11.1`, `androidx.media3:media3-exoplayer:1.11.1`, `androidx.media3:media3-exoplayer-hls:1.11.1`

Approved additional dependencies observed in the resolved GeckoView subtree:
- `com.google.android.gms:play-services-base:18.7.2`, `com.google.android.gms:play-services-basement:18.9.0`, `com.google.android.gms:play-services-tasks:18.3.2`
- `androidx.exifinterface:exifinterface:1.3.6`
- `androidx.media3:media3-container:1.11.1`, `androidx.media3:media3-database:1.11.1`, `androidx.media3:media3-extractor:1.11.1`, `androidx.media3:media3-exoplayer-dash:1.11.1`, `androidx.media3:media3-exoplayer-rtsp:1.11.1`, `androidx.media3:media3-ui:1.11.1`
- `org.jetbrains.kotlin:kotlin-stdlib-jdk7:2.0.20`, `org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2`, `org.jspecify:jspecify:1.0.0`
- `com.google.guava:guava:33.3.1-android`, `com.google.guava:failureaccess:1.0.2`, `com.google.guava:listenablefuture:9999.0-empty-to-avoid-conflict-with-guava`, `com.google.code.findbugs:jsr305:3.0.2`, `org.checkerframework:checker-qual:3.43.0`, `com.google.errorprone:error_prone_annotations:2.41.0`, `com.google.j2objc:j2objc-annotations:3.0.0`

The Media3 components upgrade existing app declarations from 1.9.0 and require playback regression verification. The complete graph is approved only at the versions captured by the `githubDebugRuntimeClasspath` report; any other artifact/version requires a new decision.
