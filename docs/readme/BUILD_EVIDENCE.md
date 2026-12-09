# Build and device evidence

This record uses repository-relative references and omits device identifiers.

| Check | Result |
|---|---|
| `node -v` | `v26.12.1` |
| `npx -v` | `11.20.0` |
| `./gradlew :app:tasks --no-daemon` | Passed; Gradle listed assemble, unit-test and lint variant tasks. The sanitized complete output is [gradle-tasks.txt](gradle-tasks.txt); repository-local paths replace workstation paths. |
| `adb devices -l` via the installed Android SDK | Initially no device. A configured Pixel 8 emulator was later started (API 34); no physical phone was attached. |
| `adb install -r` of the x86_64 `github` debug APK | `Success` after emulator boot. Launch with `adb shell monkey -p com.mediasaver.app 1` injected one event. This verifies install/launch on the emulator, not a download. |
| `./gradlew :app:assembleGithubDebug :app:testGithubDebugUnitTest :app:lintGithubDebug --no-daemon` | Passed: `BUILD SUCCESSFUL in 5m 20s`; 60 tasks, 9 executed and 51 up-to-date. Lint report generated under `app/build/reports/`. |
| `python docs/readme/generate_supported_sources.py` | Passed; regenerated `docs/readme/SUPPORTED_SOURCES.md` with 1,523 unique extractor keys from the checked-in corpus. |

Build definitions: [app/build.gradle](../../app/build.gradle), [wrapper](../../gradle/wrapper/gradle-wrapper.properties). CI definitions: [.github/workflows/android.yml](../../.github/workflows/android.yml) and [nightly.yml](../../.github/workflows/nightly.yml). Test tasks use the variant's JVM tests under [app/src/test](../../app/src/test); instrumentation tests require a device and are separate.

The `github` build task is an APK build, `testGithubDebugUnitTest` runs local JVM tests, and `lintGithubDebug` runs Android lint. The install/launch above used the generated x86_64 APK. No physical-phone scenario or API 36 behavior was verified.
