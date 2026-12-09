# Build and device evidence

This record uses repository-relative references and omits device identifiers.

| Check | Result |
|---|---|
| `node -v` | `v26.12.1` |
| `npx -v` | `11.20.0` |
| `./gradlew :app:tasks --no-daemon` | Passed; Gradle listed assemble, unit-test and lint variant tasks. Complete output was captured in a temporary log. |
| `adb devices -l` via the installed Android SDK | No attached device or emulator. Installation and phone scenarios were not run. |
| `./gradlew :app:assembleGithubDebug :app:testGithubDebugUnitTest :app:lintGithubDebug --no-daemon` | Passed: `BUILD SUCCESSFUL in 5m 20s`; 60 tasks, 9 executed and 51 up-to-date. Lint report generated under `app/build/reports/`. |

Build definitions: [app/build.gradle](../../app/build.gradle), [wrapper](../../gradle/wrapper/gradle-wrapper.properties). CI definitions: [.github/workflows/android.yml](../../.github/workflows/android.yml) and [nightly.yml](../../.github/workflows/nightly.yml). Test tasks use the variant's JVM tests under [app/src/test](../../app/src/test); instrumentation tests require a device and are separate.

The `github` build task is an APK build, `testGithubDebugUnitTest` runs local JVM tests, and `lintGithubDebug` runs Android lint. No install command is documented as successful because no device was available.
