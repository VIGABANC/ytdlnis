# 07 — Test & Lint Execution Results

## 1. Unit Tests (`:app:testGithubDebugUnitTest`)

- **Command**: `.\gradlew.bat :app:testGithubDebugUnitTest --no-daemon`
- **Outcome**: **PASSED** (`BUILD SUCCESSFUL in 4m 23s`, 30 actionable tasks)
- **Totals**: **18 test files**, **245 tests**, **0 failures**, **0 errors**, **0 skipped**.

| Test Suite | Tests | Failures | Errors | Skipped |
|---|---:|---:|---:|---:|
| `ArgumentBuilderTest` | 15 | 0 | 0 | 0 |
| `BrowserIntegrationTest` | 2 | 0 | 0 | 0 |
| `BrowserSessionPersistenceTest` | 16 | 0 | 0 | 0 |
| `BrowserStartPageTest` | 17 | 0 | 0 | 0 |
| `BrowserViewModelBubblePositionTest` | 5 | 0 | 0 | 0 |
| `FloatingDownloadBubbleTest` | 6 | 0 | 0 | 0 |
| `ManifestParserTest` | 3 | 0 | 0 | 0 |
| `BrowserAddressBarStateTest` | 5 | 0 | 0 | 0 |
| `MultiSelectRoutingTest` | 6 | 0 | 0 | 0 |
| `PageMediaResolverTest` | 33 | 0 | 0 | 0 |
| `PornhubDetectionTest` | 82 | 0 | 0 | 0 |
| `PrivateSessionStateTest` | 17 | 0 | 0 | 0 |
| `ScanLifecycleCoordinatorTest` | 6 | 0 | 0 | 0 |
| `SearchCardPipelineTest` | 6 | 0 | 0 | 0 |
| `YouTubeFixtureTest` | 8 | 0 | 0 | 0 |
| `DownloadQueueUtilTest` | 3 | 0 | 0 | 0 |
| `ExampleUnitTest` | 1 | 0 | 0 | 0 |
| `MetadataTagTest` | 14 | 0 | 0 | 0 |
| **Total** | **245** | **0** | **0** | **0** |

### Tests Not Run by CI
- `.github/workflows/android.yml` runs **none** of the 18 unit test suites above (`android.yml:54-55` only runs `assemble*Release`).
- `app/src/androidTest/java/com/mediasaver/app/ExampleInstrumentedTest.kt` (1 template instrumented test) was **not** run (no emulator/device attached).

---

## 2. Android Lint (`:app:lintGithubRelease`)

- **Command**: `.\gradlew.bat :app:lintGithubRelease --no-daemon`
- **Outcome**: **PASSED** (`BUILD SUCCESSFUL in 8m 24s`, 31 actionable tasks)
- **Totals**: **0 Errors**, **616 Warnings**, **6 Hints** (note `app/build.gradle:163` disables `MissingTranslation` and `RestrictedApi`).
- **Report**: `app/build/reports/lint-results-githubRelease.html` / `lint-results-githubRelease.xml`

### Top Lint Issue IDs

| Count | Severity | Issue ID |
|---:|---|---|
| 102 | Warning | `UseKtx` |
| 83 | Warning | `UnusedResources` |
| 52 | Warning | `PrivateResource` |
| 45 | Warning | `SetTextI18n` |
| 33 | Warning | `AppLinkWarning` |
| 32 | Warning | `TypographyDashes` |
| 28 | Warning | `HardcodedText` |
| 23 | Warning | `GradleDependency` |
| 22 | Warning | `Untranslatable` |
| 16 | Warning | `InflateParams` |
| 16 | Warning | `DisableBaselineAlignment` |
| 14 | Warning | `NewerVersionAvailable` |
| 14 | Warning | `Overdraw` |
| 13 | Warning | `MissingOnRenderProcessGone` |
| 12 | Warning | `NotifyDataSetChanged` |
