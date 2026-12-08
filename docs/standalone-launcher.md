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

## Notifications and other chat apps (0.42.0)
Optional, and off until you turn it on. Push up on home, open **notifications**, and allow notification
access when it asks. On a sideloaded install Android may call the setting restricted: open GoStupid's
app page, tap the three dots, choose *Allow restricted settings*, then allow access.

With access on:
- Message notifications from other chat apps (WhatsApp, Telegram, Signal, Messenger and the like)
  appear as conversations in Messages, marked with the app's name. You can reply from there while that
  app's notification is still live; otherwise OPEN <APP> takes you to it. Only what the notifications
  carried is shown, from the day access was switched on: up to 500 messages a conversation, with a
  picture where the app attached one to its notification (0.42.1). Earlier history, messages you sent
  from the app itself, muted chats, videos and voice notes stay in the app. Web addresses in any
  message, texts included, are underlined and open in the browser.
- FILTER ON holds back notifications from every app you haven't let through and keeps them in a quiet
  list. Calls, alarms, directions and anything running (music, timers) always get through.

Notification access lets GoStupid see every notification on the phone, including one-time codes.
It keeps what it needs in its own files on the phone and sends nothing anywhere. Switching access off
in Android's settings stops all of it at once.

## The status bar and settings (0.44.0)
By default GoStupid hides the phone's status bar and shows its own clock and battery. Swiping down from
the top edge brings the phone's bar back for a moment, without a second clock under it. To keep the
phone's bar all the time, as under any other launcher: settings, Status bar.

The launcher's settings are only about the launcher: what's on the home screen, the status bar, the
notification filter, say-it, GoStupid's keyboard, and which app is the home, calling and messaging app.
Everything about the phone itself is one row, Phone settings, which opens the phone's own.
