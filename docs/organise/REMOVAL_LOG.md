# Removal Log

**Branch**: `chore/organise-repo`

| Path(s) | Reference Search Output | Commit SHA | Notes |
|---|---|---|---|
| `docs/README-ar.md`, `docs/README-az.md`, `docs/README-es.md`, `docs/README-id.md`, `docs/README-ja.md`, `docs/README-pt.md`, `docs/README-ro.md`, `docs/README-ru.md`, `docs/README-sq.md`, `docs/README-tr.md`, `docs/README-zh_CN.md` | `Select-String -Path "app\**\*",".github\**\*","build.gradle","settings.gradle","gradle.properties","DECISIONS.md" -Pattern "README-"` → `0 hits` | `742f6c5c` | Translated READMEs removed per Phase 5 & Phase 7 (English-only `README.md`). |
| `.junie/plans/*.md` (6 files) | `Select-String ... -Pattern ".junie"` → `0 hits` | `742f6c5c` | Stale external agent plan files removed. |
| `iframe-video.html`, `test-page.html` | `Select-String ... -Pattern "iframe-video.html\|test-page.html"` → `0 hits` | `742f6c5c` | Ad-hoc local HTML test files removed from root. |
| `screens_combined.png`, `screen_bottomnav_review.png`, `screen_fab_review.png`, `screen_homefeed_review.png` | `Select-String ... -Pattern "screens_combined.png\|screen_.*_review.png"` → `0 hits` | *(untracked, deleted from disk)* | Ad-hoc review screenshots removed from root. |
| `app/src/androidTest/java/com/mediasaver/app/browser/engine`, `app/src/test/java/com/deniscerri/ytdl/browser` | Empty directories (`0 files`) | *(empty dirs, deleted from disk)* | Empty directories removed. |
| `docs/organise/02-md5-duplicates.txt` | MD5 scan across `docs/` and `app/src/main/res/` found 6 adaptive icon pairs (`ic_launcher.xml` == `ic_launcher_round.xml`, etc.) — all kept as required by `AndroidManifest.xml` (`android:roundIcon`). | N/A | Zero byte-identical unused duplicates found. |
