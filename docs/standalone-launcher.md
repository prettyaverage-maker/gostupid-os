# GoStupid Launcher on another phone

GoStupid's own screens on a Google Android phone that otherwise stays itself. Phone, messages, calendar,
notes, camera, maps, music, the say-it line and the keyboard are GoStupid's. Mail and the wallet are the
phone's own apps, one word away. It is a separate app from GoStupidOS (see `docs/two-apps.md`).

## Install
1. Copy `gostupid-<version>-launcher.apk` to the phone and tap it, or from a computer:
   ```bash
   adb install -r gostupid-<version>-launcher.apk
   ```
2. Open GoStupid. It asks once for contacts, calls, texts, calendar, camera, location and notifications.
3. Make it the home app: Settings → Android → Home app (or press home and choose GoStupid, Always).
4. Open **phone** and **messages** once each and tap MAKE IT THE PHONE APP → / MAKE IT THE MESSAGING APP →.
   Until then calls still ring in the phone's own app and new texts arrive there.
5. Optional:
   - Keyboard: Settings → Keyboard opens Android's list; switch GoStupid on, then pick it.
   - Maps needs the HERE key once:
     `adb shell am broadcast -n com.gostupid.home/com.gostupid.launcher.maps.HereKeyReceiver --es key YOUR_KEY`
   - Music: the launcher is a different app with a different key, so add package `com.gostupid.home`
     and its SHA-1 (shown on the Music setup screen) to your Spotify developer app.
   - Say it → Get the model (1.1 GB over Wi-Fi).

If Play Protect objects: this build reads texts and the call log, which phones are wary of in an app
from a developer Google hasn't seen. "More details → Install anyway", where offered, is the intended way
through for your own app; installing over USB with `adb install` is another. Leave Play Protect itself on.
If an update is refused, the version already installed keeps working.

## What is different from GoStupidOS
| | GoStupidOS | Launcher |
|---|---|---|
| Phone, messages | GoStupid's own | GoStupid's own, once made the phone's calling and messaging app |
| RCS chats | Not on the OS either | Lost while GoStupid is the messaging app: texts only |
| Calendar | Not there | GoStupid's own, reading what the phone syncs; changes open the phone's calendar |
| Mail, wallet | Not there | On the home screen; the phone's own apps open |
| Lock screen, lockdown | GoStupid's | The phone's own |
| Wi-Fi, Bluetooth, data, airplane | Switched directly | Android's own switch opens |
| Wallpaper, system colours | Black and white | Left alone |
| Camera hole | Top-left corner: the say-it line sits beside it | Wherever it is: in the middle, the clock and battery sit either side and the line is centred under it |

## To go back
Give calls and texts back first (Android Settings → Apps → Default apps → Phone app, SMS app), then
Android Settings → Apps → Default apps → Home app → the phone's own launcher. Uninstall like any app.
