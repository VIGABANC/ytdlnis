# Package & File Move Log

**Branch**: `chore/organise-repo`

| Step | Old Path | New Path | Commit SHA | Verification |
|---|---|---|---|---|
| **M1** | `app/src/main/java/com/mediasaver/app/browser/PageContextClassifier.kt` | `app/src/main/java/com/mediasaver/app/browser/detection/PageContextClassifier.kt` | `b9b72349` | `Select-String` old FQN = 0; `:app:compileGithubDebugKotlin` & `:app:testGithubDebugUnitTest` PASSED |
| **M2** | `app/src/main/java/com/mediasaver/app/util/extractors/**` | `app/src/main/java/com/mediasaver/app/engine/extractors/**` | `93d6c165` | `Select-String` old FQN = 0; `:app:compileGithubDebugKotlin` & `:app:testGithubDebugUnitTest` PASSED |
