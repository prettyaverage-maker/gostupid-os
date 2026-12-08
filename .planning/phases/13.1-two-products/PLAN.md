---
phase: 13.1
name: Two products, one codebase
branch: prototype/together
status: done
started: 2026-12-08
depends_on: [13]
---

# Phase 13.1: Two products, one codebase

## Why
The standalone launcher APK from 13-06 was the OS app with one flag changed, and Google Play Protect
blocked it on the user's other phone: it still declared reading texts, the call log, a device-admin
component and system-only permissions. The user also wants the launcher to reach Wallet, email "and things
like that", which the OS app deliberately doesn't.

## Decision (user, 2026-12-08)
One codebase building both the OS app and the launcher, not separate branches or repos.

## Shape
| | `os` flavor: GoStupidOS | `launcher` flavor: GoStupid Launcher |
|---|---|---|
| App ID | `com.gostupid.launcher` | `com.gostupid.home` |
| Signing | the OS platform key | its own key |
| Manifest | `main` + `src/os` (texts, calls, admin, trust agent, system permissions) | `main` only |
| Home words | phone messages camera notes maps music | phone messages mail wallet camera notes maps music |
| Phone, messages, mail, wallet | GoStupid's own phone and messages | the phone's own apps |
| Lock screen, lockdown, radios | GoStupid's | the phone's |

Shared (`src/main`): the look, home, say-it and the model, notes, camera, maps, music, clock, keyboard.
Each product's choices live in one file: `src/<flavor>/java/com/gostupid/launcher/Product.kt`.

## Tasks
### 13.1-01 Flavors and manifests
- `app/build.gradle.kts`: `os` and `launcher` flavors, per-flavor signing; drop `-Pstandalone`.
- Move everything only the OS needs out of the main manifest into `src/os/AndroidManifest.xml`.
- Existing tests move to `src/testOs` (they describe the OS product); launcher tests in `src/testLauncher`.

### 13.1-02 The product seam
- `Product.kt` per flavor: name, whether GoStupid is the whole phone, home words, permissions to ask for,
  and what a word hands off to.
- `system/Handoff.kt`: the phone's own dialer, messaging, mail and wallet apps; a number to dial, a text
  to draft.
- Home, say-it, calls and texts go through the seam. The launcher never shows GoStupid's lock.

### 13.1-03 Build, sign, document
- New launcher key (kept out of the repo, handed to the user to keep).
- Both release APKs; check the launcher's merged manifest has none of the blocked declarations.
- `docs/standalone-launcher.md`, OS kit paths, STATE.

## Success criteria
- `assembleOsRelease` produces the same app as before (same ID, key, permissions).
- The launcher APK declares no SMS, call-log, device-admin, trust-agent or system-only permissions.
- OS tests pass unchanged; launcher tests cover its words and handoffs.
- Not claimable here: that Play Protect accepts the launcher. Only the phone can say.
