# GoStupid as a launcher on another phone

The same app runs as an ordinary home-screen app on any arm64 phone with Android 12 or newer. It finds
out at run time that it isn't part of the system and behaves accordingly.

## Build
```bash
./gradlew assembleRelease -Pstandalone
```
The only difference from the GoStupidOS build is that `testOnly` is off, so the APK installs by tapping it.

## Install
1. Copy `gostupid-<version>-launcher.apk` to the phone and tap it (allow "install unknown apps" for the
   app you open it from), or from a computer:
   ```bash
   adb install -r gostupid-<version>-launcher.apk
   ```
2. Open GoStupid. It asks once for contacts, calls, texts, camera, location and notifications.
3. Make it the home app: Settings → Android → Home app (or press home and choose GoStupid, Always).
4. Optional, each from GoStupid's Settings or the tool itself:
   - Phone and Messages offer to become the phone's calling and texting apps the first time you open them.
   - Keyboard: Settings → Keyboard opens Android's list; switch GoStupid on, then pick it.
   - Maps needs the HERE key once: `adb shell am broadcast -n com.gostupid.launcher/.maps.HereKeyReceiver --es key YOUR_KEY`
   - Say it → Get the model (1.1 GB over Wi-Fi).

## What is different from GoStupidOS
| | GoStupidOS | Launcher on another phone |
|---|---|---|
| Lock screen | GoStupid's rings | The phone's own |
| Wi-Fi, Bluetooth, data, airplane | Switched directly | Android's own switch opens |
| Other apps | Hidden unless typed | Still on the phone; reachable from the drawer and say-it |
| Notifications, status bar | GoStupid's | The phone's own stay |
| Wallpaper, system colours | Set to black and white | Left alone |
| Leaving | Not possible without adb | Choose another home app in Android's settings |

## To go back
Android Settings → Apps → Default apps → Home app → the phone's own launcher. Uninstall GoStupid like any app.
