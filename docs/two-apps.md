# One codebase, two apps

| | GoStupidOS (`os`) | GoStupid Launcher (`launcher`) |
|---|---|---|
| What it is | The whole phone | GoStupid's own screens on a Google Android phone that otherwise stays itself |
| App ID | `com.gostupid.launcher` | `com.gostupid.home` |
| Signed with | the OS platform key (`app/signing/gostupid-debug.keystore`) | its own key (`app/signing/gostupid-launcher.keystore` + `.properties`) |
| Build | `./gradlew assembleOsRelease` | `./gradlew assembleLauncherRelease` |
| APK | `app/build/outputs/apk/os/release/app-os-release.apk` | `app/build/outputs/apk/launcher/release/app-launcher-release.apk` |
| Tests | `./gradlew recordRoborazziOsDebug` | `./gradlew recordRoborazziLauncherDebug` |

Neither key is in the repo. Without its key file a build is signed with the machine's debug key and
a phone that already has the app will refuse it as an update.

## Where things live
```
app/src/main/                     shared by both: the look, home, say-it and the model, phone, messages,
                                  calendar, notes, camera, maps, music, clock, keyboard.
app/src/os/AndroidManifest.xml    what only the OS declares: device admin, the lock's fingerprint,
                                  system permissions and switches. Merged over main for the os build.
app/src/os/java/.../Product.kt    the OS's choices
app/src/launcher/java/.../Product.kt   the launcher's choices
app/src/testOs/                   the OS app's tests, which also cover all the shared code
app/src/testLauncher/             the launcher's tests
```

## The rule that keeps them apart
Shared code never asks "which app am I?" by name. It asks `Product`:

- `Product.words`: what's on the home screen.
- `Product.handoff(context, word)`: the phone's own app for a word, or null if it's GoStupid's own tool.
- `Product.WHOLE_PHONE`: whether GoStupid locks the phone, takes its roles and keyboard, and flips its switches.
- `Product.OWN_CALLS`, `Product.OWN_TEXTS`: whether calls and texts go through GoStupid's own Phone and
  Messages (true in both apps) or are handed to the phone's apps.
- `Product.permissions`: what it asks to be allowed.

To give one app something the other shouldn't have, change that app's `Product.kt` (and, for the OS,
`src/os/AndroidManifest.xml`). Nothing that administers the device, draws over other apps, watches the
screen or needs a system signature goes in `src/main/AndroidManifest.xml`; `LauncherProductTest` fails if it does.

One exception was made on purpose (2026-12-08, 0.42.0): both apps declare a notification listener
(`notify/GoListener`), because the notification filter and other chat apps in Messages can't work
without one. It does nothing until notification access is switched on in Android's settings, only
Android can connect to it, and the `notify` package has no network code; the same test checks all three.

## Adding to the launcher's home screen
A new word that opens one of the phone's apps is three lines: an entry in `Word` (`together/TogetherModel.kt`),
a way to open it in `system/Handoff.kt`, and its place in the launcher's `Product.words` and `handoff`.
