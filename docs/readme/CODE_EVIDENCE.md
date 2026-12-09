# Code evidence inventory

This is a source inventory, not a runtime verification. Paths are repository-relative; line numbers refer to this checkout.

## Build

`app/build.gradle:28-29,62-65,84-112,142-147` defines namespace `com.mediasaver.app`, API 36 compile/target, API 24 minimum, version variables producing `1.0.0` and default version code `1000000`, Java/Kotlin 17, debug/release build types and `github`/`foss`/`izzy` flavors. Output code is overridden in `app/build.gradle:116-129` by ABI. `gradle/wrapper/gradle-wrapper.properties:3` selects Gradle 8.13. `./gradlew :app:tasks --no-daemon` passed; the complete sanitized output is [gradle-tasks.txt](gradle-tasks.txt).

## Manifest

The [manifest](../../app/src/main/AndroidManifest.xml) declares 15 permissions (`:5-27`), 10 activities, seven activity aliases, five services, seven receivers and two providers. This count was obtained by parsing the current XML. Explicit exported flags are present for most activities and for the boot receiver, source receiver, app services and providers. The incognito WebView activity, WorkManager foreground service and five internal action receivers have no explicit exported attribute in the source manifest; inspect the merged manifest before making an exposure claim. The share activity has 35 intent filters in source; the main launcher is represented through activity aliases. Source declarations alone do not prove Android runtime permission grants.

## Navigation

The [main graph](../../app/src/main/res/navigation/nav_graph.xml) covers Home, Browser, History, More, cookies, command templates, queue, logs, observed sources, settings and download dialogs. The separate [settings graph](../../app/src/main/res/navigation/settings_nav.xml) adds temporary files, package management, yt-dlp/app updates, advanced options and YouTube client/token settings. The [share graph](../../app/src/main/res/navigation/share_nav_graph.xml) defines download/playlist dialogs. The [terminal graph](../../app/src/main/res/navigation/terminal_graph.xml) defines session list and session view. [WelcomeActivity](../../app/src/main/java/com/mediasaver/app/ui/welcome/WelcomeActivity.kt) is outside those graphs.

## Runtime and data

`app/build.gradle` declares yt-dlp/FFmpeg/aria2c package dependencies per flavor and NewPipeExtractor; [RuntimeManager](../../app/src/main/java/com/mediasaver/app/core/RuntimeManager.kt) coordinates execution. [DownloadWorker](../../app/src/main/java/com/mediasaver/app/work/DownloadWorker.kt) consumes queue data and invokes the runtime. [DBManager](../../app/src/main/java/com/mediasaver/app/database/DBManager.kt) names `MediaSaverDatabase` and declares Room schema version 30. [BackupSettingsUtil](../../app/src/main/java/com/mediasaver/app/util/BackupSettingsUtil.kt) reads/writes JSON sections, including cookies. [FileUtil](../../app/src/main/java/com/mediasaver/app/util/FileUtil.kt) uses `DocumentFile` for SAF destinations and default preferences for paths.

## Tests and CI

Local JVM tests reside under [app/src/test](../../app/src/test/); [corpus fixtures](../../app/src/test/resources/ytdlp_test_corpus.json) provide extractor cases. `testGithubDebugUnitTest` passed in the combined verification command; an up-to-date task is a Gradle success, not proof that every feature has test coverage. [.github/workflows/android.yml](../../.github/workflows/android.yml) contains release assembly, unit-test and lint jobs. Instrumented tests require a device and were not run.

## Privacy and metadata mismatches

`SECURITY.md:13-21,27` names YTDLnis and says only media access is required; the [manifest](../../app/src/main/AndroidManifest.xml) declares network, notifications, alarms, foreground-service and battery permissions as well. [Store metadata](../../fastlane/metadata/android/en-US/full_description.txt) mentions cookies and backup. [BackupSettingsUtil:74,210-221](../../app/src/main/java/com/mediasaver/app/util/BackupSettingsUtil.kt) confirms cookies can appear in backup JSON. Actual user grants and data transfer remain unverified on device.

## Permission use audit

`rg -n 'READ_MEDIA_VIDEO|READ_MEDIA_AUDIO|READ_MEDIA_VISUAL_USER_SELECTED' app/src/main` found these names only in the source manifest. No explicit request or check for those permissions was found in app source; the README omits them from its table of permissions with code uses. This search does not establish whether the `MediaStore` queries in `FileUtil.kt:54-80` depend on a platform grant at runtime. `ACCESS_NETWORK_STATE` is used by `DownloadRepository.kt:306` and `AdaptiveConcurrencyManager.kt:158-170`; `POST_PROMOTED_NOTIFICATIONS` is checked by `NotificationUtil.kt:48,529-565`; battery exemption intents appear in `WelcomePermissionsFragment.kt:278` and `GeneralSettingsModule.kt:310`.
