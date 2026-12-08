---
phase: 13.1
name: Two products, one codebase
status: done (Play Protect result pending on the phone)
updated: 2026-12-08
version: 0.36.0 (two release builds)
tests: 167 (os) + 4 (launcher) passing
---

# Phase 13.1 Summary

One codebase now builds two separate apps. See `docs/two-apps.md` for the layout and the rule that
keeps them apart.

## What was built
- **Flavors** (`app/build.gradle.kts`): `os` → `com.gostupid.launcher`, the OS platform key;
  `launcher` → `com.gostupid.home`, its own new key. `-Pstandalone` is gone.
- **Manifests**: `src/main` declares only what both apps need (19 permissions: alarms, network state,
  location, contacts, camera, notifications). Everything else moved to `src/os/AndroidManifest.xml`:
  texts, call log, calling, device admin, trust agent, in-call service, the SMS/MMS receivers, the dial and
  SMS intent filters, system-only permissions, `testOnly`.
- **The seam**: `Product.kt` in each flavor's folder (name, `WHOLE_PHONE`, home words, permissions, what
  each word hands off to). `system/Handoff.kt` opens the phone's own dialler, messaging, mail and wallet
  apps, and builds "this number in the dialler" and "this text written, not sent".
- **Shared code through the seam**: the home screen's words; `openWord` (a handed-off word opens its app
  instead of opening in place); `placeCall`; say-it's call and text actions; the lock, role claiming and
  keyboard takeover (whole-phone only); Settings hides its own Connectivity and Unlock sections on the
  launcher; on-screen adb commands name whichever app is running.
- **Launcher home**: phone, messages, mail, wallet, camera, notes, maps, music.
- **OS kit**: `os/scripts/build.sh` builds `assembleOsDebug`, so the launcher can never be baked into the OS.
- **Tests**: the existing suite moved to `src/testOs` and passes unchanged (167). `src/testLauncher`
  (4): the shared manifest contains none of the blocked declarations, the words and handoffs, "ring maya"
  and "tell maya…" open the dialler and a text draft, and a home screenshot.

## Verified here
- OS APK: same app ID, same signer (`eead3896…`), identical permission list to 0.35.0. One added
  `<queries>` entry (SENDTO), harmless.
- Launcher APK: `com.gostupid.home`, signer `cda6e6c3…`, 19 permissions, no `testOnly`, no SMS, call-log,
  device-admin, trust-agent, in-call or system-only declarations.

## Not verified
- **Whether Play Protect now accepts the launcher.** The likeliest triggers are gone; an unknown developer
  key and a keyboard service remain. Only installing it on the phone will tell.
- Which wallet and mail apps the Phone (4a) resolves; the wallet is looked up by a short list of package
  names (Google Wallet, Samsung Wallet, Google Pay).
- Everything else about 0.36.0 on either phone.

## Consequences to know
- The launcher is a different app from the 0.35.0 "launcher" build (different ID and key). If that build
  ever got onto the other phone, uninstall it; the new one installs alongside, not over it.
- Spotify needs `com.gostupid.home` and the launcher key's SHA-1 added to the developer app.
- On the launcher, GoStupid's Phone and Messages screens, the missed-call and unread dots, and the lock
  screen don't exist. Putting unread counts back would need notification access, which is one of the
  things sideloaded apps get blocked for.
- The launcher's key exists only in `app/signing/` on the build machine and in the archive handed to the
  user. Lose both and the launcher can only be updated by uninstalling it first (its notes go with it).

## Next
- Launcher: choose the home words on the phone (any installed app), instead of a fixed list.
- `main` is still far behind `prototype/together`; merging would make one trunk.
- Phases 14 (MMS, other apps' messages) and 15 (talk to it) are OS-first; the seam decides what the
  launcher gets.
