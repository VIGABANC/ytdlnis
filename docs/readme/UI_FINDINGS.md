# UI and UX findings

No current phone run was available. Screenshot path `—` means no fresh capture exists; local historical images are not validation.

| ID | Severity | Feature / screen | File:line and evidence | Impact | Suggested fix | Status | Screenshot |
|---|---|---|---|---|---|---|---|
| UI-01 | Medium | Home / extraction | `app/src/main/res/navigation/nav_graph.xml:31-49` routes Home to result/download dialogs | Three-tap first download is not measured | Time a clean-install task and simplify if over three taps | UNVERIFIED | — |
| UI-02 | Medium | Browser / bubble | `app/src/main/java/com/mediasaver/app/browser/ui/FloatingDownloadBubble.kt` defines floating control | Overlay, 48dp target, labels and contrast require rendered inspection | Capture and measure in four states; adjust only observed failures | UNVERIFIED | — |
| UI-03 | Medium | Queue / history | `app/src/main/res/navigation/nav_graph.xml:52-61,109-115` links History and queue | Empty/loading/error/success and cancel feedback need walking | Test each state and make feedback explicit | UNVERIFIED | — |
| UI-04 | Medium | More / preferences / backup | `app/src/main/res/navigation/nav_graph.xml:64-91,134-151` links settings and More | Destructive confirmation and long text behavior unmeasured | Verify dialogs, wrapping and focus order | UNVERIFIED | — |
| UI-05 | Medium | Terminal / packages | `app/src/main/res/navigation/terminal_graph.xml:6-21` defines terminal list and session | Keyboard, focus and font scaling may affect usability | Test interaction with TalkBack and 1.3 font scale | UNVERIFIED | — |
| UI-06 | Medium | All screens | `app/src/main/res/navigation/` defines destinations; no current device screenshots | Light/dark, Arabic/French RTL, touch targets, contrast and focus order cannot be asserted | Capture every destination in four states and audit 48dp/4.5:1 | UNVERIFIED | — |
| UI-07 | Low | Platform behavior | `app/build.gradle` targets API 36; `app/src/main/AndroidManifest.xml` declares notifications | Edge-to-edge, predictive back, dynamic color and notification behavior need current-device checks | Compare observed behavior with current platform guidance before proposing changes | UNVERIFIED | — |

## Capture matrix

For every destination in [nav_graph.xml](../../app/src/main/res/navigation/nav_graph.xml), [settings_nav.xml](../../app/src/main/res/navigation/settings_nav.xml), [share_nav_graph.xml](../../app/src/main/res/navigation/share_nav_graph.xml), [terminal_graph.xml](../../app/src/main/res/navigation/terminal_graph.xml), and the separate Welcome activity, capture light, dark, font scale 1.3, and Arabic or French. Save current-run screenshots under `docs/readme/ui/` and update rows with paths. The current `ui/` images predate this run and are not cited as evidence.
