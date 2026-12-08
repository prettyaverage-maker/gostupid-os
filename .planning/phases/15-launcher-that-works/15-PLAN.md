# Phase 15 — A launcher that works like a launcher

**Asked for (2026-12-08):** the launcher should work the way Before Launcher did for the user
(quick-launch home, one swipe to every app, hide/sort/uninstall, a notification filter, other
messaging apps in one place, launcher settings plus the phone's settings) while keeping GoStupid's
own look. Worked from the user's description only; nothing was taken from that app.

Also in this batch, asked for the same day: the launcher must never open over a locked phone,
messages swipe to archive or delete, and the inbox shows ten at a time.

## Slices

| # | What | Status |
|---|------|--------|
| 15-01 | Lock fix (0.40.1); Messages swipe + ten at a time; app list with find, sort, hide, info, uninstall; any app on the home screen; tools can be taken off home; phone settings one word away (0.41.0) | built, not yet tried on a phone |
| 15-02 | Notification filter: a listener that lets chosen apps through and holds the rest in a quiet list (0.42.0). Off until switched on; calls, alarms, navigation and anything running always get through | built, not yet tried on a phone |
| 15-03 | Other messaging apps as conversations in Messages, read from their message notifications, replying through the notification's own reply button while GoStupid still holds it (0.42.0) | built, not yet tried on a phone |
| 15-04 | Small things: weather and unlock count beside the date, folders in the app list, reordering home | planned |
| — | Google's map on the launcher (0.43.0) | built with the user's key (kept in the git-ignored `app/signing/google-maps.properties`). Places and Routes answered with that key and are read correctly: `GoogleRealAnswersTest` runs the parsers on answers recorded 2026-12-08. The map itself has not been seen on a phone |

## Decisions

- The app list is the existing push-up panel, not a new screen: one swipe, as asked.
- "Last used" is when the app was last opened from GoStupid. The phone-wide figure needs usage
  access, a special permission; not worth asking for.
- "Size" is the app's own files, not its stored data, for the same reason.
- Home holds 12 names at most so each stays big enough to press; tools can be taken off to make room.
- Archive never removes anything from the phone, and a newer message brings a conversation back.
- Delete needs GoStupid to be the messaging app; otherwise it archives and says so.

## Risks to check on the phone

- Notification access is a restricted setting for a sideloaded app (same switch as Phone/Messages).
- A held app's notification may still make its sound before GoStupid can put it away.

## 15-02 / 15-03 notes

- One `NotificationListenerService` (`notify/GoListener`) does both jobs. It does nothing until the
  user gives GoStupid notification access, and the filter itself starts off.
- Held notifications are cancelled in Android's shade and kept in `held.json`; chats in `chats.json`.
  Both are GoStupid's own files on the phone. Nothing is sent anywhere.
- A chat's history is only what its notifications carried since access was given. Older history,
  pictures and voice notes stay in the app; OPEN <APP> is one word away in the conversation.
- Replies use the notification's reply action. Once GoStupid has been restarted, or the app has
  withdrawn the notification, the reply has to be written in the app, and the screen says so.

## 0.42.1 (first report from the phone, 2026-12-08)

Notification access works on the Phone 4a: Telegram chats appear in Messages. Reported: no pictures,
links not tappable, no full history.

- Pictures: a message's attached image (MessagingStyle data, or the big picture) is copied into
  `files/chat-media` while the notification is live, and shown in the conversation in black and white;
  tap to see it whole. Depends on the app attaching the picture to its notification.
- Links: web addresses in every bubble are underlined and open in the browser.
- History: 500 messages a conversation instead of 60. Anything before access was given, or that never
  raised a notification, cannot come from notifications. A real Telegram client (TDLib, signing in to
  Telegram inside GoStupid) would give full history for Telegram only; offered to the user, not started.

## 0.44.0 (second report from the phone, 2026-12-08)

Screenshots from the Phone 4a: the home screen is right at rest; swiping brings Android's see-through
grey strips over GoStupid's own clock. Also asked: launcher settings should be about the launcher only,
and whether the Before Launcher file had been looked at.

- Bars: on the launcher with swipe navigation, hidden bars now come back as ordinary bars over black
  (`BEHAVIOR_DEFAULT`), GoStupid stops drawing its own clock while they are there, and they are hidden
  again after 2.5 s. A new setting keeps the phone's own status bar instead. Phones with buttons keep
  the old behaviour, because there Android would bring the bars back on every touch. Not yet seen on a phone.
- Settings: on the launcher only Home screen, Status bar, Notifications, Say it, Keyboard and a Launcher
  section (home app, default apps, permissions, app page, phone settings, version). The phone's own
  settings pages are OS-only.
- Before Launcher: its setting and feature labels were read from the file's resources to see what its
  settings cover (home screen, app list, filter, gestures, hide status bar, default launcher, one link to
  system settings). No code was decompiled and nothing was taken from it.
- "Blue dot": not found in GoStupid. Only Maps uses location and it stops when Maps closes. Likely
  Android's own location-in-use mark; asked the user where it shows.

Still open from the comparison: folders, gesture choices (e.g. swipe down for the phone's notifications),
text size and alignment for home, date/unlock-count widgets, backup and restore.
