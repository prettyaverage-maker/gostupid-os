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
| 15-02 | Notification filter: a listener that lets chosen apps through and holds the rest in a quiet list | planned |
| 15-03 | Other messaging apps (WhatsApp, Telegram, Messenger) as conversations in Messages, from their notifications, replying while the notification is live | planned, needs 15-02's listener |
| 15-04 | Small things: weather and unlock count beside the date, folders in the app list, reordering home | planned |
| — | Google's map on the launcher | code in place behind `MapsProvider`; waits for the user's key |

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
