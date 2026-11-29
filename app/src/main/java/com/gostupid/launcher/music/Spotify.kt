package com.gostupid.launcher.music

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

// ---------- Models ----------

data class Track(
    val uri: String,
    val name: String,
    val artists: String,
    val album: String = "",
    val durationMs: Long = 0,
    val imageUrl: String? = null,
    /** Podcast episodes: release date and how far you've got, e.g. "20 Nov · 12 min left". */
    val detail: String? = null,
    val played: Boolean = false,
    val isEpisode: Boolean = false,
)

enum class SourceKind { Liked, Recent, Playlist, Album, Artist, Show }

/** Something you can open and play: a playlist, an album, an artist, a podcast, liked songs. */
data class Source(
    val kind: SourceKind,
    val id: String,
    val uri: String?,
    val name: String,
    val subtitle: String = "",
    val imageUrl: String? = null,
)

data class Library(val playlists: List<Source>, val albums: List<Source>, val shows: List<Source> = emptyList())

data class SearchResults(
    val tracks: List<Track> = emptyList(),
    val artists: List<Source> = emptyList(),
    val albums: List<Source> = emptyList(),
    val playlists: List<Source> = emptyList(),
    val shows: List<Source> = emptyList(),
    val episodes: List<Track> = emptyList(),
) {
    val isEmpty get() = tracks.isEmpty() && artists.isEmpty() && albums.isEmpty() && playlists.isEmpty() && shows.isEmpty() && episodes.isEmpty()
}

enum class Repeat { Off, All, One }

data class NowPlaying(
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val positionMs: Long,
    val paused: Boolean,
    val shuffle: Boolean = false,
    val repeat: Repeat = Repeat.Off,
    /** Where the sound is coming from when Spotify Connect is driving a speaker or computer. */
    val device: String? = null,
    val imageUrl: String? = null,
    val isEpisode: Boolean = false,
    val sampledAt: Long = System.currentTimeMillis(),
) {
    /** Position now, counting on from the last sample while playing. */
    fun position(now: Long = System.currentTimeMillis()): Long =
        if (paused) positionMs else (positionMs + (now - sampledAt)).coerceIn(0, durationMs.coerceAtLeast(positionMs))
}

class SpotifyException(message: String, val code: Int = 0) : Exception(message)

// ---------- Configuration ----------

/** Observable sign-in state, so the Music screen updates the moment a key or login arrives. */
object SpotifyState {
    var clientId by mutableStateOf<String?>(null)
    var signedIn by mutableStateOf(false)
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        clientId = SpotifyConfig.clientId(context)
        signedIn = SpotifyTokens.load(context) != null
    }
}

object SpotifyConfig {
    const val REDIRECT_URI = "gostupid://spotify-callback"
    const val SPOTIFY_PACKAGE = "com.spotify.music"

    /**
     * GoStupid's Spotify app. A client ID isn't a secret: with PKCE there is no client secret, and
     * Development Mode only lets accounts added under User Management sign in.
     * An ID sent over adb (SpotifyKeyReceiver) still takes priority.
     */
    const val DEFAULT_CLIENT_ID = "91b31a2d54964b30a40110d5a61d52a2"
    private const val PREFS = "spotify"

    val scopes = listOf(
        "user-read-playback-state",
        "user-modify-playback-state",
        "user-read-currently-playing",
        "user-read-recently-played",
        "user-library-read",
        "user-read-playback-position",
        "playlist-read-private",
        "playlist-read-collaborative",
        "app-remote-control",
        "streaming",
    )

    fun clientId(context: Context): String? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("client_id", null)?.takeIf { it.isNotBlank() }
            ?: DEFAULT_CLIENT_ID

    fun setClientId(context: Context, id: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("client_id", id.trim()).apply()
        SpotifyState.clientId = id.trim()
    }

    fun isSpotifyInstalled(context: Context) =
        runCatching { context.packageManager.getPackageInfo(SPOTIFY_PACKAGE, 0) }.isSuccess
}

/** DUMP is held by the adb shell, so only your PC can set the client ID. */
class SpotifyKeyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        intent.getStringExtra("id")?.let { SpotifyConfig.setClientId(context, it) }
    }
}

// ---------- Sign in (Authorization Code with PKCE: no client secret on the phone) ----------

object Pkce {
    private val url = Base64.getUrlEncoder().withoutPadding()

    fun verifier(random: SecureRandom = SecureRandom()): String = url.encodeToString(ByteArray(64).also(random::nextBytes))

    fun challenge(verifier: String): String =
        url.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
}

fun authorizeUrl(clientId: String, challenge: String, state: String): String =
    "https://accounts.spotify.com/authorize?" + listOf(
        "client_id" to clientId,
        "response_type" to "code",
        "redirect_uri" to SpotifyConfig.REDIRECT_URI,
        "code_challenge_method" to "S256",
        "code_challenge" to challenge,
        "state" to state,
        "scope" to SpotifyConfig.scopes.joinToString(" "),
    ).joinToString("&") { (k, v) -> "$k=${encode(v)}" }

sealed interface AuthResult {
    data class Code(val code: String) : AuthResult
    data class Failed(val reason: String) : AuthResult
}

/** Reads the redirect Spotify sends back after login; null if [url] isn't our redirect. */
fun parseCallback(url: String, expectedState: String): AuthResult? {
    if (!url.startsWith(SpotifyConfig.REDIRECT_URI)) return null
    val uri = Uri.parse(url)
    uri.getQueryParameter("error")?.let { return AuthResult.Failed(if (it == "access_denied") "Sign-in was cancelled" else it) }
    if (uri.getQueryParameter("state") != expectedState) return AuthResult.Failed("Sign-in expired, try again")
    return uri.getQueryParameter("code")?.let { AuthResult.Code(it) } ?: AuthResult.Failed("Spotify sent no code")
}

/**
 * Sign-in through the Spotify app you're already logged into: it shows one "Agree" screen and hands back a
 * code. This is the protocol Spotify's own auth library (github.com/spotify/android-auth, Apache 2.0) uses.
 */
object SpotifyAppAuth {
    private const val ACTION = "com.spotify.sso.action.START_AUTH_FLOW"
    private const val RESULT_ERROR = -2

    // SHA-1 of Spotify's signing certificates, from spotify/android-auth, so the request only goes to the real app.
    private val spotifySigners = setOf(
        "25a9b2d2745c098361edaa3b87936dc29a28e7f1",
        "80abdd17dcc4cb3a33815d354355bf87c9378624",
        "88df4d670ed5e01fc7b3eff13b63258628ff5a00",
        "d834ae340d1e854c5f4092722f9788216d9221e5",
        "1cbedd9e7345f64649bad2b493a20d9eea955352",
        "4b3d76a2de89033ea830f476a1f815692938e33b",
    )

    /** The request for the Spotify app, or null if it isn't installed (or isn't genuine). */
    fun intent(context: Context, clientId: String, challenge: String, state: String): Intent? {
        val intent = Intent(ACTION).setPackage(SpotifyConfig.SPOTIFY_PACKAGE)
        if (intent.resolveActivity(context.packageManager) == null || !isGenuine(context)) return null
        return intent
            .putExtra("VERSION", 1)
            .putExtra("CLIENT_ID", clientId)
            .putExtra("REDIRECT_URI", SpotifyConfig.REDIRECT_URI)
            .putExtra("RESPONSE_TYPE", "code")
            .putExtra("SCOPES", SpotifyConfig.scopes.toTypedArray())
            .putExtra("STATE", state)
            .putExtra("CODE_CHALLENGE", challenge)
            .putExtra("CODE_CHALLENGE_METHOD", "S256")
            .putExtra("UTM_SOURCE", "spotify-sdk")
            .putExtra("UTM_MEDIUM", "android-sdk")
            .putExtra("UTM_CAMPAIGN", "android-sdk")
    }

    private fun isGenuine(context: Context): Boolean = runCatching {
        val info = context.packageManager.getPackageInfo(SpotifyConfig.SPOTIFY_PACKAGE, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo
            ?: return false
        val signers = if (info.hasMultipleSigners()) info.apkContentsSigners else info.signingCertificateHistory
        signers.orEmpty().any { sig ->
            MessageDigest.getInstance("SHA-1").digest(sig.toCharsString().toByteArray()).joinToString("") { "%02x".format(it) } in spotifySigners
        }
    }.getOrDefault(false)

    fun parseResult(resultCode: Int, data: Intent?, expectedState: String): AuthResult = when (resultCode) {
        Activity.RESULT_OK -> {
            @Suppress("DEPRECATION")
            val reply = data?.getParcelableExtra<android.os.Bundle>("REPLY")
            when {
                reply == null -> AuthResult.Failed("Spotify sent no reply")
                reply.getString("STATE") != expectedState -> AuthResult.Failed("Sign-in expired, try again")
                else -> reply.getString("AUTHORIZATION_CODE")?.let { AuthResult.Code(it) } ?: AuthResult.Failed("Spotify sent no code")
            }
        }
        RESULT_ERROR -> AuthResult.Failed(data?.getStringExtra("ERROR")?.takeIf { it.isNotBlank() } ?: "Spotify couldn't sign you in")
        else -> AuthResult.Failed("Sign-in was cancelled")
    }
}

data class Tokens(val access: String, val refresh: String, val expiresAt: Long)

object SpotifyTokens {
    private const val PREFS = "spotify_tokens"
    private val lock = Mutex()

    fun load(context: Context): Tokens? {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val refresh = p.getString("refresh", null) ?: return null
        return Tokens(p.getString("access", "").orEmpty(), refresh, p.getLong("expires", 0))
    }

    fun save(context: Context, t: Tokens) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("access", t.access).putString("refresh", t.refresh).putLong("expires", t.expiresAt).apply()
        SpotifyState.signedIn = true
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
        SpotifyState.signedIn = false
    }

    suspend fun exchange(context: Context, clientId: String, code: String, verifier: String): Tokens {
        val json = postForm(
            "https://accounts.spotify.com/api/token",
            "grant_type" to "authorization_code", "code" to code, "redirect_uri" to SpotifyConfig.REDIRECT_URI,
            "client_id" to clientId, "code_verifier" to verifier,
        )
        return parseTokens(json, previousRefresh = null).also { save(context, it) }
    }

    /** A valid access token, refreshed when it's about to expire. */
    suspend fun access(context: Context, force: Boolean = false): String = lock.withLock {
        val current = load(context) ?: throw SpotifyException("Not signed in to Spotify", 401)
        if (!force && current.access.isNotEmpty() && current.expiresAt - System.currentTimeMillis() > 60_000) return current.access
        val clientId = SpotifyConfig.clientId(context) ?: throw SpotifyException("No Spotify client ID set")
        val json = try {
            postForm("https://accounts.spotify.com/api/token",
                "grant_type" to "refresh_token", "refresh_token" to current.refresh, "client_id" to clientId)
        } catch (e: SpotifyException) {
            if (e.code == 400 || e.code == 401) clear(context)
            throw e
        }
        parseTokens(json, current.refresh).also { save(context, it) }.access
    }
}

fun parseTokens(json: JSONObject, previousRefresh: String?, now: Long = System.currentTimeMillis()) = Tokens(
    access = json.getString("access_token"),
    // Spotify may or may not rotate the refresh token.
    refresh = json.optString("refresh_token").ifEmpty { previousRefresh ?: throw SpotifyException("Spotify sent no refresh token") },
    expiresAt = now + json.optLong("expires_in", 3600) * 1000,
)

private suspend fun postForm(url: String, vararg fields: Pair<String, String>): JSONObject = withContext(Dispatchers.IO) {
    val c = URL(url).openConnection() as HttpURLConnection
    c.requestMethod = "POST"
    c.doOutput = true
    c.connectTimeout = 10_000
    c.readTimeout = 15_000
    c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
    try {
        c.outputStream.use { it.write(fields.joinToString("&") { (k, v) -> "$k=${encode(v)}" }.toByteArray()) }
        val code = c.responseCode
        if (code !in 200..299) {
            val detail = runCatching { JSONObject(c.errorStream.bufferedReader().readText()).optString("error_description") }.getOrNull()
            throw SpotifyException(detail?.takeIf { it.isNotBlank() } ?: "Spotify sign-in failed ($code)", code)
        }
        JSONObject(c.inputStream.bufferedReader().readText())
    } catch (e: UnknownHostException) {
        throw SpotifyException("No internet connection")
    } finally {
        c.disconnect()
    }
}

private fun encode(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

// ---------- Web API ----------

class SpotifyApi(private val context: Context) {

    suspend fun userId(): String = request("GET", "/me")!!.getString("id")

    suspend fun library(): Library = Library(
        playlists = request("GET", "/me/playlists?limit=50")!!.items().mapNotNull(::parsePlaylist),
        albums = runCatching { request("GET", "/me/albums?limit=50")!!.items().mapNotNull { it.optJSONObject("album")?.let(::parseAlbum) } }
            .getOrDefault(emptyList()),
        shows = runCatching { request("GET", "/me/shows?limit=50")!!.items().mapNotNull { it.optJSONObject("show")?.let(::parseShow) } }
            .getOrDefault(emptyList()),
    )

    /** The songs in [source], or null when Spotify won't list them (other people's playlists since February 2026). */
    suspend fun tracks(source: Source): List<Track>? = when (source.kind) {
        SourceKind.Liked -> request("GET", "/me/tracks?limit=50")!!.items().mapNotNull { it.optJSONObject("track")?.let(::parseTrack) }
        SourceKind.Recent -> parseRecent(request("GET", "/me/player/recently-played?limit=50")!!)
        SourceKind.Album -> request("GET", "/albums/${source.id}/tracks?limit=50")!!.items().mapNotNull { parseTrack(it, source.name) }
        SourceKind.Playlist -> try {
            parsePlaylistItems(request("GET", "/playlists/${source.id}/items?limit=100&additional_types=track")!!)
        } catch (e: SpotifyException) {
            if (e.code == 403 || e.code == 404) null else throw e
        }
        SourceKind.Show -> request("GET", "/shows/${source.id}/episodes?limit=50")!!.items().mapNotNull { parseEpisode(it, source.name) }
        SourceKind.Artist -> null
    }

    suspend fun search(query: String): SearchResults =
        parseSearch(request("GET", "/search?type=track,artist,album,playlist,show,episode&limit=10&q=${encode(query)}")!!)

    // Spotify Connect control, used when the Spotify app on the phone can't be reached.
    suspend fun player(): NowPlaying? = request("GET", "/me/player?additional_types=track,episode")?.let(::parsePlayer)

    suspend fun play(what: PlayRequest) {
        val body = JSONObject()
        if (what.contextUri != null) {
            body.put("context_uri", what.contextUri)
            if (what.kind != SourceKind.Artist) body.put("offset", JSONObject().put("position", what.index))
        } else {
            body.put("uris", JSONArray(what.uris)).put("offset", JSONObject().put("position", what.index))
        }
        request("PUT", "/me/player/play", body)
    }

    suspend fun pause() = request("PUT", "/me/player/pause")
    suspend fun resume() = request("PUT", "/me/player/play")
    suspend fun next() = request("POST", "/me/player/next")
    suspend fun previous() = request("POST", "/me/player/previous")
    suspend fun seek(ms: Long) = request("PUT", "/me/player/seek?position_ms=$ms")
    suspend fun shuffle(on: Boolean) = request("PUT", "/me/player/shuffle?state=$on")
    suspend fun repeat(mode: Repeat) = request("PUT", "/me/player/repeat?state=${when (mode) { Repeat.Off -> "off"; Repeat.All -> "context"; Repeat.One -> "track" }}")

    private suspend fun request(method: String, path: String, body: JSONObject? = null, retried: Boolean = false): JSONObject? {
        val token = SpotifyTokens.access(context, force = retried)
        val (code, text) = withContext(Dispatchers.IO) {
            val c = URL("https://api.spotify.com/v1$path").openConnection() as HttpURLConnection
            c.requestMethod = method
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.setRequestProperty("Authorization", "Bearer $token")
            try {
                if (method == "PUT" || method == "POST") {
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json")
                    c.outputStream.use { it.write((body?.toString() ?: "").toByteArray()) }
                }
                val code = c.responseCode
                code to runCatching { (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.readText() }.getOrNull().orEmpty()
            } catch (e: UnknownHostException) {
                throw SpotifyException("No internet connection")
            } finally {
                c.disconnect()
            }
        }
        if (code == 401 && !retried) return request(method, path, body, retried = true)
        if (code in 200..299) return text.takeIf { it.isNotBlank() && it.trimStart().startsWith("{") }?.let(::JSONObject)
        val message = runCatching { JSONObject(text).getJSONObject("error").optString("message") }.getOrNull().orEmpty()
        throw SpotifyException(
            when {
                code == 404 && path.startsWith("/me/player") -> "Nothing is playing. Open Spotify on a device first."
                code == 403 && path.startsWith("/me/player") -> "Playback needs Spotify Premium"
                code == 429 -> "Spotify is busy, try again in a moment"
                message.isNotBlank() -> message
                else -> "Spotify error $code"
            },
            code,
        )
    }
}

/** What to play: a context (playlist, album, artist) from [index], or a plain list of songs. */
data class PlayRequest(val contextUri: String?, val uris: List<String>, val index: Int, val kind: SourceKind? = null)

fun playRequest(source: Source, tracks: List<Track>?, index: Int, userId: String?): PlayRequest = when (source.kind) {
    // Liked songs play as your collection so Spotify keeps going after the 50 we list.
    SourceKind.Liked -> if (userId != null) PlayRequest("spotify:user:$userId:collection", emptyList(), index, source.kind)
        else PlayRequest(null, tracks.orEmpty().map { it.uri }, index, source.kind)
    SourceKind.Recent -> PlayRequest(null, tracks.orEmpty().map { it.uri }, index, source.kind)
    // An episode on its own, so Spotify resumes where you left off.
    SourceKind.Show -> PlayRequest(null, listOfNotNull(tracks?.getOrNull(index)?.uri ?: source.uri), 0, source.kind)
    else -> PlayRequest(source.uri, emptyList(), index, source.kind)
}

// ---------- Parsing ----------

private fun JSONObject.items(): List<JSONObject> = optJSONArray("items").objects()

private fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

private fun JSONObject.str(name: String): String? = if (isNull(name)) null else optString(name).takeIf { it.isNotEmpty() }

private fun artistNames(o: JSONObject) = o.optJSONArray("artists").objects().mapNotNull { it.str("name") }.joinToString(", ")

private fun image(o: JSONObject?): String? {
    val images = o?.optJSONArray("images").objects()
    // Spotify lists the largest first; a mid-size one is plenty for a phone.
    return (images.firstOrNull { it.optInt("width") in 200..400 } ?: images.firstOrNull())?.str("url")
}

fun parseTrack(o: JSONObject, albumName: String? = null): Track? {
    val uri = o.str("uri") ?: return null
    if (o.optBoolean("is_local")) return null
    val album = o.optJSONObject("album")
    val show = o.optJSONObject("show")
    return Track(
        uri = uri,
        name = o.str("name") ?: return null,
        artists = artistNames(o).ifEmpty { show?.str("name").orEmpty() },
        album = albumName ?: album?.str("name") ?: show?.str("name").orEmpty(),
        durationMs = o.optLong("duration_ms"),
        imageUrl = image(album) ?: image(o),
    )
}

/** Playlist items: `items[].item` since February 2026, `items[].track` before. */
fun parsePlaylistItems(json: JSONObject): List<Track> =
    json.items().mapNotNull { (it.optJSONObject("item") ?: it.optJSONObject("track"))?.let { t -> parseTrack(t) } }

fun parsePlaylist(o: JSONObject): Source? {
    val count = (o.optJSONObject("items") ?: o.optJSONObject("tracks"))?.optInt("total", -1) ?: -1
    val owner = o.optJSONObject("owner")?.str("display_name")
    return Source(
        SourceKind.Playlist, o.str("id") ?: return null, o.str("uri"), o.str("name") ?: return null,
        listOfNotNull(owner, if (count >= 0) "$count songs" else null).joinToString(" · "),
        image(o),
    )
}

fun parseAlbum(o: JSONObject): Source? {
    val id = o.str("id") ?: return null
    val name = o.str("name") ?: return null
    val year = o.str("release_date")?.take(4).orEmpty()
    return Source(SourceKind.Album, id, o.str("uri"), name, listOf(artistNames(o), year).filter { it.isNotEmpty() }.joinToString(" · "), image(o))
}

fun parseArtist(o: JSONObject): Source? {
    val id = o.str("id") ?: return null
    return Source(SourceKind.Artist, id, o.str("uri"), o.str("name") ?: return null, "Artist", image(o))
}

fun parseShow(o: JSONObject): Source? {
    val id = o.str("id") ?: return null
    val count = o.optInt("total_episodes", -1)
    val subtitle = listOfNotNull(o.str("publisher"), if (count > 0) "$count episodes" else null).joinToString(" · ")
    return Source(SourceKind.Show, id, o.str("uri"), o.str("name") ?: return null, subtitle, image(o))
}

/** A podcast episode, with its date and how much is left to hear. */
fun parseEpisode(o: JSONObject, showName: String? = null, today: java.util.Calendar = java.util.Calendar.getInstance()): Track? {
    val uri = o.str("uri") ?: return null
    val duration = o.optLong("duration_ms")
    val resume = o.optJSONObject("resume_point")
    val played = resume?.optBoolean("fully_played") == true
    val position = resume?.optLong("resume_position_ms") ?: 0
    val progress = when {
        played -> "Played"
        position > 0 -> "${((duration - position) / 60_000).coerceAtLeast(1)} min left"
        duration > 0 -> "${(duration / 60_000).coerceAtLeast(1)} min"
        else -> null
    }
    return Track(
        uri = uri,
        name = o.str("name") ?: return null,
        artists = showName ?: o.optJSONObject("show")?.str("name").orEmpty(),
        album = showName ?: o.optJSONObject("show")?.str("name").orEmpty(),
        durationMs = duration,
        imageUrl = image(o),
        detail = listOfNotNull(o.str("release_date")?.let { releaseLabel(it, today) }, progress).joinToString(" · "),
        played = played,
        isEpisode = true,
    )
}

/** "20 Nov" this year, "20 Nov 2024" before. */
fun releaseLabel(date: String, today: java.util.Calendar = java.util.Calendar.getInstance()): String? {
    val parts = date.split("-").mapNotNull { it.toIntOrNull() }
    if (parts.size < 3) return parts.firstOrNull()?.toString()
    val month = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec").getOrNull(parts[1] - 1) ?: return null
    return if (parts[0] == today.get(java.util.Calendar.YEAR)) "${parts[2]} $month" else "${parts[2]} $month ${parts[0]}"
}

/** Recently played, newest first, each song once. */
fun parseRecent(json: JSONObject): List<Track> =
    json.items().mapNotNull { it.optJSONObject("track")?.let { t -> parseTrack(t) } }.distinctBy { it.uri }

fun parseSearch(json: JSONObject): SearchResults = SearchResults(
    tracks = json.optJSONObject("tracks")?.items().orEmpty().mapNotNull { parseTrack(it) },
    artists = json.optJSONObject("artists")?.items().orEmpty().mapNotNull(::parseArtist),
    albums = json.optJSONObject("albums")?.items().orEmpty().mapNotNull(::parseAlbum),
    // Playlist search results can contain nulls.
    playlists = json.optJSONObject("playlists")?.items().orEmpty().mapNotNull(::parsePlaylist),
    shows = json.optJSONObject("shows")?.items().orEmpty().mapNotNull(::parseShow),
    episodes = json.optJSONObject("episodes")?.items().orEmpty().mapNotNull { parseEpisode(it) },
)

fun parsePlayer(json: JSONObject, now: Long = System.currentTimeMillis()): NowPlaying? {
    val item = json.optJSONObject("item") ?: return null
    val episode = item.optString("type") == "episode"
    val track = (if (episode) parseEpisode(item) else parseTrack(item)) ?: return null
    return NowPlaying(
        uri = track.uri,
        title = track.name,
        artist = track.artists,
        album = track.album,
        durationMs = track.durationMs,
        positionMs = json.optLong("progress_ms"),
        paused = !json.optBoolean("is_playing"),
        shuffle = json.optBoolean("shuffle_state"),
        repeat = when (json.optString("repeat_state")) { "context" -> Repeat.All; "track" -> Repeat.One; else -> Repeat.Off },
        device = json.optJSONObject("device")?.str("name"),
        imageUrl = track.imageUrl,
        isEpisode = episode,
        sampledAt = now,
    )
}

fun formatDuration(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
}
