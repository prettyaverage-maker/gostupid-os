# LightOS Feature Requirements

> Source: User requirements pasted during GoStupidOS build session. Captured for GSD onboarding.

---

## Widgets & Customisation (NothingOS-style)

- **Step counter widget** — like NothingOS step counter widget
- **iPhone-style Finance app + widget** — markets, watchlist, portfolio, headlines (partially exists in `finance/` and `LockScreen.kt`)

---

## Gestures & Navigation

- **Swipe down anywhere on home screen** → notification shade / quick settings panel (currently only from top edge)
- **Swipe up** → home (launcher)
- **Swipe up and hold** → recents (app cards / overview)
- **Swipe from left/right edge** → back (system gesture navigation)

> Note: Gesture navigation is handled by **SystemUI** (LineageOS `frameworks/base/packages/SystemUI`), not the launcher app. May require overlay patches or forked SystemUI.

---

## Lock Screen

- **Fingerprint login** — biometric prompt on lock screen (currently swipe-up only in `LockScreen.kt`)
- **Pure black background** (`#000000`) for OLED displays (currently dark but not pure black)
- **Existing lock screen content** (keep): time, weather, market indices, watchlist, portfolio, headlines, unread messages, next alarm, torch/camera controls, now playing

---

## Quick Settings / Notification Shade

- **Remove LineageOS colour scheme** → custom LightOS theme (currently `QuickPanel.kt` uses `0xFF121414` background)
- **Airplane mode toggle** — already implemented in `QuickPanel.kt`
- **Full settings suite** — LineageOS Settings already included; verify not hidden
- **Custom tile styling** — match LightOS design language (mono fonts, orange accent, halftone motifs)

---

## System Features

- **Airplane mode** — already in `QuickPanel.kt` (requires device owner / system privileges)
- **Full Settings app** — LineageOS Settings included in build
- **GoStupid as system/privileged app** — already done via `build.sh` (platform key signing, `privapp-permissions-gostupid.xml`)

---

## Design Language (from DST / LightOS)

- **Colours**: Warm grey paper (`#E8E8E6` / `#121212`), near-black ink, single orange signal (`#FF7A1A` / `#FF8A33`), halftone dots
- **Type**: Geist (display), Geist Mono (numbers), Libre Barcode 128 (accent)
- **Shape**: 20–28px radius, pills fully rounded, no borders, minimal shadows
- **Motion**: 200–300ms, respects reduced-motion
- **Halftone motif**: Dot grids, body figures, shimmer on active elements

---

## Existing Codebase References

| Feature | Location |
|---------|----------|
| Launcher main | `app/src/main/java/com/gostupid/launcher/MainActivity.kt` |
| Quick settings panel | `app/src/main/java/com/gostupid/launcher/QuickPanel.kt` |
| Lock screen | `app/src/main/java/com/gostupid/launcher/lock/LockScreen.kt` |
| Finance data/screens | `app/src/main/java/com/gostupid/launcher/finance/` |
| Home screens / router | `app/src/main/java/com/gostupid/launcher/ui/Router.kt` |
| Style / colours | `app/src/main/java/com/gostupid/launcher/Style.kt` |
| Build script | `os/scripts/build.sh` |
| Overlays (framework) | `os/vendor_extra/overlay/framework/` |
| Product config | `os/vendor_extra/product.mk` |
| Permissions | `os/vendor_extra/permissions/` |

---

## Priority Order (Suggested)

1. **Gesture navigation** (SystemUI) — core UX, affects everything
2. **Lock screen** (black OLED + fingerprint) — visible immediately
3. **Quick Settings theming** (custom colours, tiles)
4. **Widgets** (step counter, finance) — launcher app widget providers
5. **Finance app** (expand existing `finance/` to full app + widget)

---

## Notes

- **SystemUI changes** (gestures, status bar, notification shade) live in **LineageOS source** (100 GB downloaded at build time), not this repo. Options:
  - Overlay via `vendor/extra` (limited)
  - Fork specific SystemUI modules in `local_manifests`
  - Patch at build time via `sed`/`awk` in `build.sh`
- **Launcher-only features** (widgets, finance, lockscreen, quickpanel) are in this repo — fastest to iterate
- **Build cycle**: ~30–60 min incremental on server after changes pushed