# GoStupid Launcher on another phone

A home screen over your phone's own apps. Calls, texts, mail and the wallet stay the phone's own and are
one word away; notes, camera, maps, music, the say-it line and the keyboard are GoStupid's. It is a
separate app from GoStupidOS (see `docs/two-apps.md`) and asks for nothing to do with texts or the call log.

## Install
1. Copy `gostupid-<version>-launcher.apk` to the phone and tap it, or from a computer:
   ```bash
   adb install -r gostupid-<version>-launcher.apk
   ```
2. Open GoStupid. It asks once for contacts, camera, location and notifications.
3. Make it the home app: Settings → Android → Home app (or press home and choose GoStupid, Always).
4. Optional:
   - Keyboard: Settings → Keyboard opens Android's list; switch GoStupid on, then pick it.
   - Maps needs the HERE key once:
     `adb shell am broadcast -n com.gostupid.home/com.gostupid.launcher.maps.HereKeyReceiver --es key YOUR_KEY`
   - Music: the launcher is a different app with a different key, so add package `com.gostupid.home`
     and its SHA-1 (shown on the Music setup screen) to your Spotify developer app.
   - Say it → Get the model (1.1 GB over Wi-Fi).

If Play Protect objects: the launcher no longer declares the things the first build was most likely
blocked for, but it is still an app from a developer Google hasn't seen. "More details → Install anyway",
where offered, is the intended way through for your own app. Leave Play Protect itself on.

## What is different from GoStupidOS
| | GoStupidOS | Launcher |
|---|---|---|
| Phone, messages | GoStupid's own | The phone's own apps open |
| Mail, wallet | Not there | On the home screen; the phone's own apps open |
| "ring maya", "tell maya…" | Rings; opens GoStupid's conversation with the words written | The dialler with her number; the messaging app with the words written |
| Missed calls and unread texts on the home card | Yes | No (it can't see them) |
| Lock screen, lockdown | GoStupid's | The phone's own |
| Wi-Fi, Bluetooth, data, airplane | Switched directly | Android's own switch opens |
| Wallpaper, system colours | Black and white | Left alone |

## To go back
Android Settings → Apps → Default apps → Home app → the phone's own launcher. Uninstall like any app.
