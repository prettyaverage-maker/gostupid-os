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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.gostupid.launcher.Colors
import com.gostupid.launcher.music.AuthResult
import com.gostupid.launcher.music.Library
import com.gostupid.launcher.music.LibraryList
import com.gostupid.launcher.music.MusicDock
import com.gostupid.launcher.music.MusicSetup
import com.gostupid.launcher.music.MusicSignIn
import com.gostupid.launcher.music.NowPlaying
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
import com.gostupid.launcher.GoTheme
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun parsesPodcastsAndEpisodes() {
        val today = java.util.Calendar.getInstance().apply { set(2026, java.util.Calendar.NOVEMBER, 29) }
        val show = com.gostupid.launcher.music.parseShow(JSONObject("""{"id":"s1","uri":"spotify:show:s1","name":"Huberman Lab",
            "publisher":"Scicomm Media","total_episodes":312,"images":[{"url":"cover","width":300}]}"""))!!
        assertEquals("Scicomm Media · 312 episodes", show.subtitle)
        assertEquals("cover", show.imageUrl)
        val listening = com.gostupid.launcher.music.parseEpisode(JSONObject("""{"uri":"spotify:episode:e1","name":"Sleep","duration_ms":7200000,
            "release_date":"2026-11-20","resume_point":{"fully_played":false,"resume_position_ms":6480000}}"""), "Huberman Lab", today)!!
        assertEquals("20 Nov · 12 min left", listening.detail)
        assertTrue(listening.isEpisode)
        val done = com.gostupid.launcher.music.parseEpisode(JSONObject("""{"uri":"spotify:episode:e2","name":"Focus","duration_ms":3600000,
            "release_date":"2025-03-02","resume_point":{"fully_played":true,"resume_position_ms":0}}"""), "Huberman Lab", today)!!
        assertEquals("2 Mar 2025 · Played", done.detail)
        assertTrue(done.played)
        val fresh = com.gostupid.launcher.music.parseEpisode(JSONObject("""{"uri":"spotify:episode:e3","name":"New","duration_ms":2700000,
            "release_date":"2026-11-28"}"""), "Huberman Lab", today)!!
        assertEquals("28 Nov · 45 min", fresh.detail)
        // An episode plays on its own so Spotify resumes it.
        assertEquals(PlayRequest(null, listOf("spotify:episode:e2"), 0, SourceKind.Show), playRequest(show, listOf(listening, done), 1, null))
    }

    @Test
    fun searchFindsPodcastsAndThePlayerKnowsEpisodes() {
        val r = parseSearch(JSONObject("""{"shows":{"items":[null,{"id":"s1","uri":"spotify:show:s1","name":"Pod"}]},
            "episodes":{"items":[{"uri":"spotify:episode:e1","name":"Ep","duration_ms":60000,"release_date":"2026-01-01"}]}}"""))
        assertEquals(listOf("Pod"), r.shows.map { it.name })
        assertEquals("Ep", r.episodes.single().name)
        val p = parsePlayer(JSONObject("""{"is_playing":true,"progress_ms":1000,"item":{"type":"episode","uri":"spotify:episode:e1",
            "name":"Ep","duration_ms":60000,"show":{"name":"Pod"}}}"""))!!
        assertTrue(p.isEpisode)
        assertEquals("Pod", p.artist)
    }

    @Test
    fun savesTheLibraryForOffline() {
        val lib = Library(
            listOf(Source(SourceKind.Playlist, "p1", "spotify:playlist:p1", "Surf", "Jerry · 3 songs", "img")),
            emptyList(),
            listOf(Source(SourceKind.Show, "s1", "spotify:show:s1", "Pod")),
        )
        val tracks = mapOf("p1" to songs.take(2), "x" to null, "s1" to listOf(Track("spotify:episode:e", "Ep", "Pod", "Pod", 60_000, null, "1 Jan", true, true)))
        val (lib2, tracks2) = com.gostupid.launcher.music.decodeCache(com.gostupid.launcher.music.encodeCache(lib, tracks))
        assertEquals(lib, lib2)
        assertEquals(songs.take(2), tracks2["p1"])
        assertEquals(tracks["s1"], tracks2["s1"])
        assertTrue("x" !in tracks2)
    }

    @Test
    fun formatsDurations() {
        assertEquals("3:05", formatDuration(185_000))
        assertEquals("0:00", formatDuration(-5))
        assertEquals("1:02:03", formatDuration(3_723_000))
    }

    // ---------- Screens ----------

    private fun render(name: String, padded: Boolean = true, content: @Composable () -> Unit) {
        compose.setContent {
            GoTheme { Box(Modifier.fillMaxSize().background(Colors.background).then(if (padded) Modifier.padding(horizontal = 24.dp, vertical = 16.dp) else Modifier)) { content() } }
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

    private val library = Library(
        playlists = listOf(
            Source(SourceKind.Playlist, "p1", "spotify:playlist:p1", "Morning Surf", "Jerry · 48 songs"),
            Source(SourceKind.Playlist, "p2", "spotify:playlist:p2", "Deep Focus", "Spotify · 200 songs"),
            Source(SourceKind.Playlist, "p3", "spotify:playlist:p3", "Road Trip 2026", "Jerry · 112 songs"),
        ),
        albums = listOf(Source(SourceKind.Album, "a1", "spotify:album:a1", "The Slow Rush", "Tame Impala · 2020")),
    )

    /** Music's page as the screen has it: the library, and what is playing by the thumb, shut or [open]. */
    @Composable
    private fun Page(state: NowPlaying?, open: Boolean = false, art: Boolean = false, problem: String? = null, canRetry: Boolean = false,
                     actions: PlayerActions = PlayerActions(), onOpen: (Boolean) -> Unit = {}, onSource: (Source) -> Unit = {}) {
        MusicDock(state, if (art) art() else null, now = 0, where = "Playing on this phone", problem = problem, canRetry = canRetry,
            actions = actions, open = open, onOpen = onOpen) {
            Box(Modifier.padding(horizontal = 24.dp)) { LibraryList(library, null, onSource, {}, note = "Offline · saved list") }
        }
    }

    /** The library with the bar by the thumb: the sleeve, the words, the transport and the rail along its foot. */
    @Test
    fun libraryScreen() = render("52-music-library", padded = false) { Page(playing) }

    @Test
    fun playlistScreen() = render("53-music-playlist") {
        SourceView(Source(SourceKind.Album, "a1", "spotify:album:a1", "The Slow Rush", "Tame Impala · 2020"), art(), songs, false, "spotify:track:2", {}, {}, {})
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

    /** The bar opened in place into the player, over the library: the art in grey, the times, shuffle and repeat on. */
    @Test
    fun nowPlayingScreen() = render("55-music-now-playing", padded = false) { Page(playing, open = true, art = true) }

    private val show = Source(SourceKind.Show, "s1", "spotify:show:s1", "The Daily Surf Report", "Swell Media · 412 episodes")
    private val episodes = listOf(
        Track("spotify:episode:1", "Big swell Monday: where to paddle out on the Gold Coast", "", "", 1_800_000, detail = "28 Nov · 30 min", isEpisode = true),
        Track("spotify:episode:2", "Reading a forecast like a local", "", "", 2_700_000, detail = "21 Nov · 12 min left", isEpisode = true),
        Track("spotify:episode:3", "Board choice for winter", "", "", 2_400_000, detail = "14 Nov · Played", played = true, isEpisode = true),
    )

    @Test
    fun podcastsScreen() = render("57-music-podcasts") {
        com.gostupid.launcher.music.PodcastList(
            Library(emptyList(), emptyList(), listOf(show, Source(SourceKind.Show, "s2", "spotify:show:s2", "Huberman Lab", "Scicomm Media · 312 episodes"))),
            null, null, {},
        )
    }

    @Test
    fun podcastScreen() = render("58-music-podcast") { SourceView(show, null, episodes, false, "spotify:episode:2", {}, {}, {}) }

    private val episode = playing.copy(title = "Reading a forecast like a local", artist = "The Daily Surf Report", durationMs = 2_700_000,
        positionMs = 1_980_000, isEpisode = true, shuffle = false, repeat = Repeat.Off, paused = true)

    /** A podcast, paused, with no art: a record in dots, the play mark, and jumps back and ahead either side of it. */
    @Test
    fun episodePlayingScreen() = render("59-music-episode", padded = false) { Page(episode, open = true) }

    /** Nothing playing and the Spotify app would not let GoStupid in: no bar, and the problem said at the foot with RETRY. */
    @Test
    fun nothingPlayingScreen() = render("56-music-idle", padded = false) {
        Page(null, problem = "Spotify refused GoStupid. Check the redirect URI and Android fingerprint in your Spotify dashboard.", canRetry = true)
    }

    // ---------- The bar and the player ----------

    @Test
    fun theBarOpensInPlaceIntoThePlayerAndAPressElsewhereClosesIt() {
        var open by mutableStateOf(false)
        val sources = mutableListOf<Source>()
        compose.setContent { GoTheme { Page(playing, open = open, onOpen = { open = it }, onSource = { sources += it }) } }
        compose.onAllNodesWithText("1:24").assertCountEquals(0)
        compose.onNodeWithText("Borderline").performClick()
        assertTrue(open)
        compose.onNodeWithText("1:24").assertIsDisplayed()
        compose.onNodeWithText("−2:33").assertIsDisplayed()
        compose.onNodeWithText("PLAYING ON THIS PHONE").assertIsDisplayed()
        // A press on the page closes the player, and the page under it is not pressed.
        compose.onNodeWithText("Deep Focus").performClick()
        assertFalse(open)
        assertTrue(sources.isEmpty())
        compose.onAllNodesWithText("1:24").assertCountEquals(0)
        // Shut, the page is the page's own again.
        compose.onNodeWithText("Deep Focus").performClick()
        assertEquals(listOf("Deep Focus"), sources.map { it.name })
        // Pressing the open player's sleeve or words closes it too.
        open = true
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Collapse the player").performClick()
        assertFalse(open)
    }

    @Test
    fun everyControlStillDrivesThePlayer() {
        val did = mutableListOf<String>()
        val actions = PlayerActions(
            toggle = { did += "toggle" }, next = { did += "next" }, previous = { did += "previous" }, seek = { did += "seek ${it / 1000}" },
            shuffle = { did += "shuffle" }, repeat = { did += "repeat" }, jump = { did += "jump ${it / 1000}" },
        )
        var state by mutableStateOf(playing)
        var open by mutableStateOf(false)
        compose.setContent { GoTheme { Page(state, open = open, actions = actions, onOpen = { open = it }) } }
        // Shut: play and pause, and skip either way.
        compose.onNodeWithContentDescription("Pause").performClick()
        compose.onNodeWithContentDescription("Next").performClick()
        compose.onNodeWithContentDescription("Previous").performClick()
        assertEquals(listOf("toggle", "next", "previous"), did)
        // Open: the same, and the rest of what the player could do before.
        open = true
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Pause").performClick()
        compose.onNodeWithContentDescription("Shuffle").performClick()
        compose.onNodeWithContentDescription("Repeat").performClick()
        compose.onNodeWithTag("now-playing-rail").performTouchInput { click(centerLeft.copy(x = width / 2f)) }
        assertEquals(listOf("toggle", "next", "previous", "toggle", "shuffle", "repeat", "seek 118"), did)
        // A podcast jumps rather than skips.
        state = episode
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Play").performClick()
        compose.onNodeWithContentDescription("Back 10 seconds").performClick()
        compose.onNodeWithContentDescription("Ahead 30 seconds").performClick()
        assertEquals(listOf("toggle", "jump -10", "jump 30"), did.takeLast(3))
    }

    @Test
    fun withNothingPlayingThereIsNoBarAndAProblemCanBeTriedAgain() {
        var retried = 0
        compose.setContent { GoTheme { Page(null, problem = "Couldn't reach the Spotify app", canRetry = true, actions = PlayerActions(retry = { retried++ })) } }
        compose.onAllNodesWithTag("now-playing").assertCountEquals(0)
        compose.onNodeWithText("COULDN'T REACH THE SPOTIFY APP").assertIsDisplayed()
        compose.onNodeWithText("RETRY").performClick()
        assertEquals(1, retried)
    }
}
