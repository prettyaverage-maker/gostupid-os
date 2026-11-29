package com.gostupid.launcher.apps

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.gostupid.launcher.Colors
import com.gostupid.launcher.music.AuthResult
import com.gostupid.launcher.music.Library
import com.gostupid.launcher.music.LibraryList
import com.gostupid.launcher.music.MiniPlayer
import com.gostupid.launcher.music.MusicSetup
import com.gostupid.launcher.music.MusicSignIn
import com.gostupid.launcher.music.NowPlaying
import com.gostupid.launcher.music.NowPlayingView
import com.gostupid.launcher.music.Pkce
import com.gostupid.launcher.music.PlayRequest
import com.gostupid.launcher.music.PlayerActions
import com.gostupid.launcher.music.Repeat
import com.gostupid.launcher.music.SearchResultsView
import com.gostupid.launcher.music.Source
import com.gostupid.launcher.music.SourceKind
import com.gostupid.launcher.music.SourceView
import com.gostupid.launcher.music.SpotifyAppAuth
import com.gostupid.launcher.music.Track
import com.gostupid.launcher.music.authorizeUrl
import com.gostupid.launcher.music.formatDuration
import com.gostupid.launcher.music.likedSongs
import com.gostupid.launcher.music.parseCallback
import com.gostupid.launcher.music.parsePlayer
import com.gostupid.launcher.music.parsePlaylist
import com.gostupid.launcher.music.parsePlaylistItems
import com.gostupid.launcher.music.parseRecent
import com.gostupid.launcher.music.parseSearch
import com.gostupid.launcher.music.parseTokens
import com.gostupid.launcher.music.playRequest
import com.gostupid.launcher.ui.GoTheme
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class MusicTest {
    @get:Rule
    val compose = createComposeRule()

    // ---------- Sign in ----------

    @Test
    fun pkceMatchesTheRfcExample() {
        // RFC 7636, appendix B.
        assertEquals("E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM", Pkce.challenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"))
        val v = Pkce.verifier()
        assertTrue(v.length in 43..128)
        assertTrue(v.all { it.isLetterOrDigit() || it == '-' || it == '_' })
    }

    @Test
    fun buildsTheAuthorizeUrl() {
        val url = authorizeUrl("abc123", "CHAL", "xyz")
        assertTrue(url.startsWith("https://accounts.spotify.com/authorize?client_id=abc123&response_type=code"))
        assertTrue(url.contains("redirect_uri=gostupid%3A%2F%2Fspotify-callback"))
        assertTrue(url.contains("code_challenge_method=S256&code_challenge=CHAL&state=xyz"))
        assertTrue(url.contains("scope=user-read-playback-state%20user-modify-playback-state"))
        assertTrue(url.contains("app-remote-control"))
    }

    @Test
    fun readsTheRedirect() {
        assertEquals(AuthResult.Code("C0DE"), parseCallback("gostupid://spotify-callback?code=C0DE&state=s1", "s1"))
        assertEquals(AuthResult.Failed("Sign-in was cancelled"), parseCallback("gostupid://spotify-callback?error=access_denied&state=s1", "s1"))
        assertTrue(parseCallback("gostupid://spotify-callback?code=C0DE&state=other", "s1") is AuthResult.Failed)
        assertNull(parseCallback("https://accounts.spotify.com/login", "s1"))
    }

    @Test
    fun readsTheSpotifyAppReply() {
        val ok = android.content.Intent().putExtra("REPLY", android.os.Bundle().apply {
            putString("RESPONSE_TYPE", "code"); putString("STATE", "s1"); putString("AUTHORIZATION_CODE", "C0DE")
        })
        assertEquals(AuthResult.Code("C0DE"), SpotifyAppAuth.parseResult(android.app.Activity.RESULT_OK, ok, "s1"))
        assertTrue(SpotifyAppAuth.parseResult(android.app.Activity.RESULT_OK, ok, "other") is AuthResult.Failed)
        assertEquals(AuthResult.Failed("INVALID_CLIENT: Invalid redirect URI"),
            SpotifyAppAuth.parseResult(-2, android.content.Intent().putExtra("ERROR", "INVALID_CLIENT: Invalid redirect URI"), "s1"))
        assertEquals(AuthResult.Failed("Sign-in was cancelled"), SpotifyAppAuth.parseResult(android.app.Activity.RESULT_CANCELED, null, "s1"))
        // Spotify isn't installed in the test environment, so there's nothing to ask.
        assertNull(SpotifyAppAuth.intent(androidx.test.core.app.ApplicationProvider.getApplicationContext(), "id", "c", "s"))
    }

    @Test
    fun keepsTheRefreshTokenWhenSpotifyDoesNotRotateIt() {
        val first = parseTokens(JSONObject("""{"access_token":"a1","refresh_token":"r1","expires_in":3600}"""), null, now = 1_000)
        assertEquals("r1", first.refresh)
        assertEquals(3_601_000L, first.expiresAt)
        val refreshed = parseTokens(JSONObject("""{"access_token":"a2","expires_in":3600}"""), first.refresh, now = 2_000)
        assertEquals("a2", refreshed.access)
        assertEquals("r1", refreshed.refresh)
    }

    // ---------- Web API parsing ----------

    private fun track(name: String, uri: String = "spotify:track:$name", ms: Int = 200_000) =
        """{"name":"$name","uri":"$uri","duration_ms":$ms,"artists":[{"name":"Artist A"},{"name":"Artist B"}],
           "album":{"name":"Album X","images":[{"url":"big","width":640},{"url":"mid","width":300},{"url":"small","width":64}]}}"""

    @Test
    fun parsesPlaylistItemsInTheNewAndOldShapes() {
        val new = parsePlaylistItems(JSONObject("""{"items":[{"item":${track("One")}},{"item":null},{"item":{"name":"Local","uri":"spotify:local:x","is_local":true}}]}"""))
        assertEquals(listOf("One"), new.map { it.name })
        assertEquals("Artist A, Artist B", new[0].artists)
        assertEquals("mid", new[0].imageUrl)
        val old = parsePlaylistItems(JSONObject("""{"items":[{"track":${track("Two")}}]}"""))
        assertEquals("Album X", old.single().album)
    }

    @Test
    fun parsesPlaylistsWithEitherCountField() {
        val p = parsePlaylist(JSONObject("""{"id":"p1","uri":"spotify:playlist:p1","name":"Surf","owner":{"display_name":"Jerry"},"items":{"total":42}}"""))!!
        assertEquals("Jerry · 42 songs", p.subtitle)
        val old = parsePlaylist(JSONObject("""{"id":"p2","uri":"spotify:playlist:p2","name":"Old","tracks":{"total":3}}"""))!!
        assertEquals("3 songs", old.subtitle)
    }

    @Test
    fun parsesSearchSkippingNullPlaylists() {
        val r = parseSearch(JSONObject("""{
            "tracks":{"items":[${track("Song")}]},
            "artists":{"items":[{"id":"a1","uri":"spotify:artist:a1","name":"Band"}]},
            "albums":{"items":[{"id":"al1","uri":"spotify:album:al1","name":"Record","release_date":"2019-05-01","artists":[{"name":"Band"}]}]},
            "playlists":{"items":[null,{"id":"p1","uri":"spotify:playlist:p1","name":"Mix","owner":{"display_name":"Spotify"},"items":{"total":50}}]}}"""))
        assertEquals(1, r.tracks.size)
        assertEquals("Band · 2019", r.albums.single().subtitle)
        assertEquals(listOf("Mix"), r.playlists.map { it.name })
        assertEquals(SourceKind.Artist, r.artists.single().kind)
    }

    @Test
    fun recentlyPlayedListsEachSongOnce() {
        val r = parseRecent(JSONObject("""{"items":[{"track":${track("A")}},{"track":${track("B")}},{"track":${track("A")}}]}"""))
        assertEquals(listOf("A", "B"), r.map { it.name })
    }

    @Test
    fun parsesThePlayerAndCountsOnWhilePlaying() {
        val p = parsePlayer(JSONObject("""{"is_playing":true,"progress_ms":10000,"shuffle_state":true,"repeat_state":"track",
            "device":{"name":"Kitchen"},"item":${track("Now", ms = 180_000)}}"""), now = 50_000)!!
        assertEquals("Kitchen", p.device)
        assertEquals(Repeat.One, p.repeat)
        assertTrue(p.shuffle)
        assertEquals(15_000L, p.position(now = 55_000))
        assertEquals(180_000L, p.position(now = 10_000_000))
        assertEquals(10_000L, p.copy(paused = true).position(now = 99_000))
        assertNull(parsePlayer(JSONObject("""{"is_playing":false}""")))
    }

    @Test
    fun choosesWhatToPlay() {
        val album = Source(SourceKind.Album, "al1", "spotify:album:al1", "Record")
        assertEquals(PlayRequest("spotify:album:al1", emptyList(), 3, SourceKind.Album), playRequest(album, null, 3, null))
        assertEquals("spotify:user:jerry:collection", playRequest(likedSongs, null, 0, "jerry").contextUri)
        val songs = listOf(Track("u1", "a", ""), Track("u2", "b", ""))
        assertEquals(PlayRequest(null, listOf("u1", "u2"), 1, SourceKind.Liked), playRequest(likedSongs, songs, 1, null))
    }

    @Test
    fun formatsDurations() {
        assertEquals("3:05", formatDuration(185_000))
        assertEquals("0:00", formatDuration(-5))
        assertEquals("1:02:03", formatDuration(3_723_000))
    }

    // ---------- Screens ----------

    private fun render(name: String, content: @Composable () -> Unit) {
        compose.setContent {
            GoTheme { Box(Modifier.fillMaxSize().background(Colors.background).padding(horizontal = 24.dp, vertical = 16.dp)) { content() } }
        }
        compose.onRoot().captureRoboImage("screenshots/$name.png")
    }

    private val songs = listOf(
        Track("spotify:track:1", "Breathe Deeper", "Tame Impala", "The Slow Rush", 372_000),
        Track("spotify:track:2", "Borderline", "Tame Impala", "The Slow Rush", 237_000),
        Track("spotify:track:3", "Lost in Yesterday", "Tame Impala", "The Slow Rush", 249_000),
        Track("spotify:track:4", "Instant Destiny", "Tame Impala", "The Slow Rush", 193_000),
        Track("spotify:track:5", "Posthumous Forgiveness", "Tame Impala", "The Slow Rush", 366_000),
        Track("spotify:track:6", "On Track", "Tame Impala", "The Slow Rush", 301_000),
    )

    private val playing = NowPlaying("spotify:track:2", "Borderline", "Tame Impala", "The Slow Rush", 237_000, 84_000, paused = false,
        shuffle = true, repeat = Repeat.All, sampledAt = 0)

    /** A colourful stand-in for album art, to show it rendered in grey. */
    private fun art() = Bitmap.createBitmap(600, 600, Bitmap.Config.ARGB_8888).also {
        val c = Canvas(it)
        c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 600f, 600f, 0xFFFF5E3A.toInt(), 0xFF2A5CFF.toInt(), Shader.TileMode.CLAMP) })
        c.drawCircle(300f, 300f, 170f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFE14D.toInt() })
        c.drawCircle(300f, 300f, 60f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1A1A1A.toInt() })
    }.asImageBitmap()

    @Test
    fun setupScreen() = render("50-music-setup") { MusicSetup("EE:AD:38:96:F1:48:45:CB:B6:28:C7:7C:4E:60:03:68:CD:D5:05:D5") }

    @Test
    fun signInScreen() = render("51-music-sign-in") { MusicSignIn(spotifyInstalled = true, onConnect = {}) }

    @Test
    fun libraryScreen() = render("52-music-library") {
        Column {
            Box(Modifier.weight(1f)) {
                LibraryList(
                    Library(
                        playlists = listOf(
                            Source(SourceKind.Playlist, "p1", "spotify:playlist:p1", "Morning Surf", "Jerry · 48 songs"),
                            Source(SourceKind.Playlist, "p2", "spotify:playlist:p2", "Deep Focus", "Spotify · 200 songs"),
                            Source(SourceKind.Playlist, "p3", "spotify:playlist:p3", "Road Trip 2026", "Jerry · 112 songs"),
                        ),
                        albums = listOf(Source(SourceKind.Album, "a1", "spotify:album:a1", "The Slow Rush", "Tame Impala · 2020")),
                    ),
                    null, {}, {},
                )
            }
            MiniPlayer(playing, {}, {})
        }
    }

    @Test
    fun playlistScreen() = render("53-music-playlist") {
        SourceView(Source(SourceKind.Album, "a1", "spotify:album:a1", "The Slow Rush", "Tame Impala · 2020"), songs, false, "spotify:track:2", {}, {}, {})
    }

    @Test
    fun searchScreen() = render("54-music-search") {
        SearchResultsView(
            com.gostupid.launcher.music.SearchResults(
                tracks = songs.take(3),
                artists = listOf(Source(SourceKind.Artist, "ar1", "spotify:artist:ar1", "Tame Impala", "Artist")),
                albums = listOf(Source(SourceKind.Album, "a1", "spotify:album:a1", "Currents", "Tame Impala · 2015")),
            ),
            null, {}, {},
        )
    }

    @Test
    fun nowPlayingScreen() = render("55-music-now-playing") {
        NowPlayingView(playing, art(), now = 0, where = "Playing on this phone", canRetry = false, actions = PlayerActions())
    }

    @Test
    fun nothingPlayingScreen() = render("56-music-idle") {
        NowPlayingView(null, null, 0, "Spotify refused GoStupid. Check the redirect URI and Android fingerprint in your Spotify dashboard.", true, PlayerActions())
    }
}
