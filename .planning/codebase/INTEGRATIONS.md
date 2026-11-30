---
last_mapped_commit: 4869218ef6dec8638bc42a8cd767ad688908b53b
last_mapped_at: 2026-11-30
---
<!-- refreshed: 2026-11-30 -->
# External Integrations

**Analysis Date:** 2026-11-30

## APIs & External Services

### Maps & Location (HERE Technologies)
- **Services used:**
  - **Autosuggest API** (`https://autosuggest.search.hereapi.com/v1/autosuggest`) — search-as-you-type
  - **Discover API** (`https://discover.search.hereapi.com/v1/discover`) — place search & category browsing
  - **Lookup API** (`https://lookup.search.hereapi.com/v1/lookup`) — place details (phone, website, hours)
  - **Reverse Geocode API** (`https://revgeocode.search.hereapi.com/v1/revgeocode`) — coordinates → address
  - **Routing API v8** (`https://router.hereapi.com/v8/routes`) — turn-by-turn routes for drive/walk/bike/transit
- **SDK/Client:** Custom `HereClient` in `app/src/main/java/com/gostupid/launcher/maps/Here.kt:97-152`
  - Raw `HttpURLConnection` (no SDK dependency)
  - Flexible Polyline encoding/decoding for route corridors (`FlexiblePolyline` object, `Here.kt:302-371`)
- **Auth:** API key via `HereKey` object (`Here.kt:81-95`)
  - Stored in `SharedPreferences` ("here" prefs, key "api_key")
  - Injected via `adb` broadcast: `adb shell am broadcast -n com.gostupid.launcher/.maps.HereKeyReceiver --es key YOUR_HERE_KEY`
  - Receiver: `HereKeyReceiver` (`Here.kt:91-95`, declared in `AndroidManifest.xml:78-80`)
- **Map Tiles:** OpenFreeMap vector tiles (`https://tiles.openfreemap.org/planet`)
  - Style: `app/src/main/assets/map/gostupid-dark.json` (custom MapLibre style)
  - Glyphs: `https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf`
- **Transit:** Custom transit routing via HERE (see `Transit.kt`, `Here.kt:122-135`)

### Music (Spotify)
- **Services used:**
  - **Spotify Web API** (`https://api.spotify.com/v1`) — library, search, playback control, user profile
  - **Spotify Accounts API** (`https://accounts.spotify.com`) — OAuth 2.0 PKCE flow
  - **Spotify App Remote SDK** — local playback control via installed Spotify app
- **SDK/Client:**
  - `SpotifyApi` class (`app/src/main/java/com/gostupid/launcher/music/Spotify.kt:329-416`) — Web API wrapper
  - `SpotifyAppAuth` object (`Spotify.kt:192-246`) — Spotify app-based auth (SSO)
  - Local AAR: `app/libs/spotify-app-remote-release-0.8.0.aar` (from `github.com/spotify/android-sdk`)
- **Auth:** **Authorization Code with PKCE** (no client secret on device)
  - **Client ID:** Default `91b31a2d54964b30a40110d5a61d52a2` (`Spotify.kt:116`), overridable via `adb`
    - Stored in `SharedPreferences` ("spotify" prefs, key "client_id")
    - Injected via `adb`: `adb shell am broadcast -n com.gostupid.launcher/.music.SpotifyKeyReceiver --es id YOUR_CLIENT_ID`
    - Receiver: `SpotifyKeyReceiver` (`Spotify.kt:146-150`, declared in `AndroidManifest.xml:83-85`)
  - **Redirect URI:** `gostupid://spotify-callback` (`Spotify.kt:108`)
  - **Scopes** (`Spotify.kt:119-130`):
    - `user-read-playback-state`, `user-modify-playback-state`, `user-read-currently-playing`
    - `user-read-recently-played`, `user-library-read`, `user-read-playback-position`
    - `playlist-read-private`, `playlist-read-collaborative`
    - `app-remote-control`, `streaming`
  - **Token storage:** `SpotifyTokens` object (`Spotify.kt:250-294`) — access + refresh tokens in `SharedPreferences` ("spotify_tokens")
  - **Auto-refresh:** Mutex-guarded refresh on 401, 60s buffer before expiry
- **Playback control:** Dual path
  1. **Spotify App Remote** (preferred) — controls Spotify app on phone
  2. **Web API** (`/me/player/*` endpoints) — Spotify Connect control when app unreachable
- **Package verification:** SHA-1 fingerprint allowlist for genuine Spotify app (`Spotify.kt:197-204`)

### Finance (Markets)
- **Service:** Yahoo Finance (unofficial, via `yfapi.net` or similar)
- **Client:** `Markets.kt` — fetches quotes/charts (not fully explored in this analysis)

## Data Storage

**Databases:**
- **None** — No SQLite/Room database used
- **All persistence via `SharedPreferences`:**
  - HERE API key (`HereKey`, `Here.kt:84-88`)
  - Spotify client ID (`SpotifyConfig`, `Spotify.kt:132-139`)
  - Spotify tokens (`SpotifyTokens`, `Spotify.kt:254-269`)
  - Music cache (`MusicCache`, `MusicStore.kt:32-56`) — JSON file at `filesDir/music-cache.json`
  - App settings (lock, theme, etc.)

**File Storage:**
- **Local filesystem only** (`context.filesDir`, `context.cacheDir`)
  - Music cache: `music-cache.json` (`MusicStore.kt:32`)
  - Map style asset: `assets/map/gostupid-dark.json` (bundled)
  - No cloud storage, no external file sync

**Caching:**
- **In-memory:** `LruCache<String, ImageBitmap>` for album art (`Covers`, `MusicStore.kt:107-118`)
- **Disk:** Music library/track lists cached as JSON (`MusicCache`, `MusicStore.kt:34-47`)
- **Map tiles:** Cached by MapLibre internally (no app-level control)

## Authentication & Identity

**Auth Provider:** **Custom / Federated**
- **HERE:** API key (simple key auth, no user identity)
- **Spotify:** OAuth 2.0 PKCE + App Remote SSO
  - User signs in via Spotify app or web view
  - App receives tokens, no user password handling
  - Development Mode: only accounts added in Spotify Dashboard can sign in
- **Device Owner / Device Admin:** Android `DevicePolicyManager`
  - `AdminReceiver` (`AndroidManifest.xml:64-74`) — enables lockdown/kiosk features
  - Set via: `adb shell dpm set-device-owner com.gostupid.launcher/.AdminReceiver`
  - Grants `WRITE_SECURE_SETTINGS`, `NETWORK_AIRPLANE_MODE`, `MODIFY_PHONE_STATE`

## Monitoring & Observability

**Error Tracking:** None detected
- No Sentry, Crashlytics, or similar SDK in dependencies
- Errors logged via Android `Log` (standard)

**Logs:**
- **Android Logcat** — standard system logging
- **Robolectric test logs** — during test runs
- No structured logging framework (Timber, etc.)

## CI/CD & Deployment

**Hosting:** **Not applicable** — Android app, distributed via:
- **ADB sideload** for OS builds (`fastboot`, `adb sideload`)
- **ADB install** for app updates: `adb install -r -t gostupid-x.y.z.apk`

**CI Pipeline:** None detected in repo
- No `.github/workflows`, `.gitlab-ci.yml`, `Jenkinsfile`, etc.
- Builds run manually on rented GCP server (see `os/README.md`)

**OS Build (GoStupidOS):**
- **Platform:** Google Cloud Compute Engine (n2-highmem-8, Ubuntu 24.04)
- **Base:** LineageOS 24.0 for Nothing Phone (1) ("Spacewar")
- **Process:** `repo sync` → `vendor_extra` overlay → `brunch` build
- **Keys:** Custom `gostupid-debug.keystore` as system signing key
- **Output:** `gostupidos-YYYYMMDD-Spacewar.zip` + `boot.img`/`dtbo.img`/`vendor_boot.img`

## Environment Configuration

**Required env vars / ADB-injected secrets:**
| Secret | Purpose | Injection Method |
|--------|---------|------------------|
| `HERE_API_KEY` | Maps search/routing/geocoding | `adb broadcast` to `HereKeyReceiver` |
| `SPOTIFY_CLIENT_ID` | Spotify OAuth & App Remote | `adb broadcast` to `SpotifyKeyReceiver` |
| `gostupid-debug.keystore` | App/OS signing key | Uploaded to build server, stored on device |

**Secrets location:**
- **Device:** `SharedPreferences` (app-private, not backed up)
- **Build server:** Uploaded via SSH, not committed to git
- **Developer machine:** Keystore + `KEEP-PRIVATE-gostupidos-keys.tar.gz` (never on GitHub)

## Webhooks & Callbacks

**Incoming (Android Intents / Broadcasts):**
| Intent/Action | Handler | Purpose |
|---------------|---------|---------|
| `android.intent.action.MAIN` + `CATEGORY_HOME` | `MainActivity` | Home/launcher entry |
| `android.intent.action.DIAL` / `VIEW tel:` | `MainActivity.handle()` → `Router.go(Route.Dial)` | Phone dialer |
| `android.intent.action.SENDTO` / `SEND` `sms:`/`smsto:`/`mms:`/`mmsto:` | `MainActivity.handle()` → `Router.go(Route.Conversation)` | SMS composer |
| `android.provider.Telephony.SMS_DELIVER` | `SmsDeliverReceiver` (`AndroidManifest.xml:150-157`) | Incoming SMS |
| `android.provider.Telephony.WAP_PUSH_DELIVER` | `MmsDeliverReceiver` (`AndroidManifest.xml:159-167`) | Incoming MMS |
| `android.intent.action.BOOT_COMPLETED` | `AlarmBootReceiver` (`AndroidManifest.xml:173-179`) | Restore alarms |
| `android.intent.action.TIME_SET` / `TIMEZONE_CHANGED` | `AlarmBootReceiver` | Alarm reschedule |
| `com.gostupid.launcher.maps.HereKeyReceiver` (custom) | `HereKeyReceiver` | HERE API key injection |
| `com.gostupid.launcher.music.SpotifyKeyReceiver` (custom) | `SpotifyKeyReceiver` | Spotify client ID injection |
| `gostupid://spotify-callback` | `MainActivity` (via intent filter) | OAuth redirect |
| `android.app.action.DEVICE_ADMIN_ENABLED` | `AdminReceiver` | Device admin activation |

**Outgoing (HTTP Requests):**
| Endpoint | Purpose | Auth |
|----------|---------|------|
| `https://autosuggest.search.hereapi.com/v1/autosuggest` | Search suggestions | API key (query param) |
| `https://discover.search.hereapi.com/v1/discover` | Place search | API key |
| `https://lookup.search.hereapi.com/v1/lookup` | Place details | API key |
| `https://revgeocode.search.hereapi.com/v1/revgeocode` | Reverse geocode | API key |
| `https://router.hereapi.com/v8/routes` | Routing (drive/walk/bike/transit) | API key |
| `https://tiles.openfreemap.org/planet` | Map vector tiles | None |
| `https://tiles.openfreemap.org/fonts/...` | Map glyphs | None |
| `https://accounts.spotify.com/authorize` | OAuth authorize | Client ID, PKCE |
| `https://accounts.spotify.com/api/token` | Token exchange/refresh | Client ID, PKCE verifier / refresh token |
| `https://api.spotify.com/v1/me/*` | User profile, library, playback | Bearer token |
| `https://api.spotify.com/v1/playlists/*` | Playlist tracks | Bearer token |
| `https://api.spotify.com/v1/albums/*` | Album tracks | Bearer token |
| `https://api.spotify.com/v1/shows/*` | Podcast episodes | Bearer token |
| `https://api.spotify.com/v1/search` | Search | Bearer token |
| `https://api.spotify.com/v1/me/player/*` | Playback control (Connect) | Bearer token |

---

*Integration audit: 2026-11-30*
