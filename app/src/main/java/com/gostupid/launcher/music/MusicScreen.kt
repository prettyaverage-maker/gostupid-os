package com.gostupid.launcher.music

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.gostupid.launcher.Chip
import com.gostupid.launcher.ProgressRing
import com.gostupid.launcher.Scrubber
import com.gostupid.launcher.Toggle
import com.gostupid.launcher.ToggleStyle
import com.gostupid.launcher.MobileBlankShell
import com.gostupid.launcher.MobileStackShell
import com.gostupid.launcher.Section
import com.gostupid.launcher.ui.InnerBack
import com.gostupid.launcher.ui.Notice
import com.gostupid.launcher.ui.PillButton
import com.gostupid.launcher.ui.ScreenTitle
import com.gostupid.launcher.ui.SearchField
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.security.MessageDigest

enum class MusicTab(val label: String) { Playlists("Playlists"), Podcasts("Podcasts"), Search("Search"), Playing("Playing") }

val likedSongs = Source(SourceKind.Liked, "liked", null, "Liked Songs", "Your library")
val recentlyPlayed = Source(SourceKind.Recent, "recent", null, "Recently played", "Last 50 songs")

/** A sign-in in progress; kept outside composition so it survives the trip to the Spotify app. */
private object PendingSignIn {
    var verifier: String? = null
    var state: String? = null
}

@Composable
fun MusicScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    remember { SpotifyState.load(context) }
    val clientId = SpotifyState.clientId
    var webLogin by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    fun finish(result: AuthResult, verifier: String?) {
        webLogin = false
        when (result) {
            is AuthResult.Failed -> Notice.show(result.reason)
            is AuthResult.Code -> {
                val id = clientId ?: return
                busy = true
                scope.launch {
                    try {
                        SpotifyTokens.exchange(context, id, result.code, verifier ?: error("Sign-in expired, try again"))
                        SpotifyPlayer.connect(context)
                    } catch (e: Exception) {
                        Notice.show(e.message ?: "Sign-in failed")
                    }
                    busy = false
                }
            }
        }
    }

    val appLogin = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val state = PendingSignIn.state ?: return@rememberLauncherForActivityResult
        finish(SpotifyAppAuth.parseResult(r.resultCode, r.data, state), PendingSignIn.verifier)
    }

    when {
        clientId == null -> MusicSetup(remember { signingFingerprint(context) })
        SpotifyState.signedIn -> MusicHome()
        busy -> MobileBlankShell { Text("SIGNING IN…", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 24.dp)) }
        webLogin -> SpotifyWebLogin(clientId, onResult = ::finish, onClose = { webLogin = false })
        else -> MusicSignIn(
            spotifyInstalled = SpotifyConfig.isSpotifyInstalled(context),
            onConnect = {
                val verifier = Pkce.verifier()
                val state = Pkce.verifier().take(24)
                PendingSignIn.verifier = verifier
                PendingSignIn.state = state
                val intent = SpotifyAppAuth.intent(context, clientId, Pkce.challenge(verifier), state)
                if (intent == null || runCatching { appLogin.launch(intent) }.isFailure) webLogin = true
            },
            onWeb = {
                PendingSignIn.verifier = Pkce.verifier()
                PendingSignIn.state = Pkce.verifier().take(24)
                webLogin = true
            },
        )
    }
}

// ---------- Setup and sign in ----------

@Composable
fun MusicSetup(fingerprint: String?) {
    MobileBlankShell {
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Section("Spotify")
                Text("Music needs the client ID of your Spotify developer app. Send it from your PC:", style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                Code("adb shell am broadcast -n ${androidx.compose.ui.platform.LocalContext.current.packageName}/com.gostupid.launcher.music.SpotifyKeyReceiver --es id YOUR_CLIENT_ID")
                Section("In your Spotify dashboard")
                Fact("Redirect URI", SpotifyConfig.REDIRECT_URI)
                Fact("Android package", "com.gostupid.launcher")
                fingerprint?.let { Fact("SHA-1 fingerprint", it) }
                Fact("APIs", "Web API, Android")
            }
        }
    }
}

@Composable
fun MusicSignIn(spotifyInstalled: Boolean, onConnect: () -> Unit, onWeb: () -> Unit = {}) {
    MobileBlankShell {
        Column(
            modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Text("Spotify", style = MaterialTheme.typography.titleLarge)
            Text(
                if (spotifyInstalled) "Sign in to browse your playlists, liked songs and search. The Spotify app asks you to agree once."
                else "Sign in to browse your playlists, liked songs and search. Use your email and password; Google sign-in doesn't work here.",
                style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
                textAlign = TextAlign.Center,
            )
            Fact("Spotify app", if (spotifyInstalled) "Installed. Music plays through it." else "Not installed. Needed to play on this phone.")
            Fact("Account", "Spotify Premium")
            PillButton("Connect Spotify", null, onConnect, filled = true, modifier = Modifier.fillMaxWidth())
            if (spotifyInstalled) {
                Text("SIGN IN WITH A WEB PAGE INSTEAD", style = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)), textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onWeb).padding(vertical = 20.dp))
            }
        }
    }
}

/** Fallback when the Spotify app isn't installed: Spotify's login page in a web view. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SpotifyWebLogin(clientId: String, onResult: (AuthResult, String?) -> Unit, onClose: () -> Unit) {
    val verifier = remember { PendingSignIn.verifier ?: Pkce.verifier() }
    val nonce = remember { PendingSignIn.state ?: Pkce.verifier().take(24) }
    var loading by remember { mutableStateOf(true) }
    var problem by remember { mutableStateOf<String?>(null) }
    var done by remember { mutableStateOf(false) }
    ScreenTitle("Sign in")
    InnerBack(true, onClose)

    fun finish(result: AuthResult) {
        if (done) return
        done = true
        onResult(result, verifier)
    }

    Box(Modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize().imePadding(),
            factory = { ctx ->
                WebView(ctx).apply {
                    setBackgroundColor(android.graphics.Color.BLACK)
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.userAgentString = settings.userAgentString.replace("; wv", "")
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                            val result = parseCallback(request.url.toString(), nonce) ?: return false
                            finish(result)
                            return true
                        }

                        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                            parseCallback(url, nonce)?.let { view.stopLoading(); finish(it) }
                        }

                        override fun onPageFinished(view: WebView, url: String) {
                            loading = false
                        }

                        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                            if (request.isForMainFrame && !request.url.toString().startsWith(SpotifyConfig.REDIRECT_URI)) {
                                problem = "Couldn't load Spotify: ${error.description}"
                            }
                        }

                        override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
                            if (request.isForMainFrame) problem = "Spotify returned error ${response.statusCode}"
                        }
                    }
                    loadUrl(authorizeUrl(clientId, Pkce.challenge(verifier), nonce))
                }
            },
        )
        if (loading || problem != null) {
            Text(
                (problem ?: "Loading Spotify…").uppercase(),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.align(Alignment.TopStart).fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(vertical = 24.dp),
            )
        }
    }
}

// ---------- Signed in ----------

@Composable
private fun MusicHome() {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableStateOf(if (SpotifyPlayer.now != null) MusicTab.Playing else MusicTab.Playlists) }
    var opened by remember { mutableStateOf<Source?>(null) }
    remember { MusicCache.load(context) }
    LaunchedEffect(Unit) { SpotifyPlayer.connect(context) }
    LaunchedEffect(Unit) {
        while (true) {
            SpotifyPlayer.refresh(context)
            delay(if (SpotifyPlayer.now?.paused == false) 4_000 else 8_000)
        }
    }
    InnerBack(opened != null) { opened = null }

    MobileBlankShell(
        header = {
            if (opened == null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    MusicTab.entries.forEach { t ->
                        Chip(
                            label = t.label,
                            selected = t == tab,
                            onClick = { tab = t },
                        )
                    }
                }
            }
        },
        immersive = true,
        content = {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f)) {
                    val source = opened
                    when {
                        source != null -> SourcePage(source)
                        tab == MusicTab.Playlists -> LibraryTab(podcasts = false) { opened = it }
                        tab == MusicTab.Podcasts -> LibraryTab(podcasts = true) { opened = it }
                        tab == MusicTab.Search -> SearchTab { opened = it }
                        else -> PlayingTab()
                    }
                }
                val playing = SpotifyPlayer.now
                if (playing != null && (tab != MusicTab.Playing || opened != null)) {
                    MiniPlayer(
                        state = playing,
                        onOpen = { opened = null; tab = MusicTab.Playing },
                        onToggle = { SpotifyPlayer.togglePlay(context) },
                    )
                }
            }
        },
    )
}

/** Reloads the library each visit; falls back to the saved copy when offline. */
@Composable
private fun LibraryTab(podcasts: Boolean, onOpen: (Source) -> Unit) {
    val context = LocalContext.current
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        try {
            MusicCache.library = SpotifyApi(context).library()
            error = null
            MusicCache.save(context)
        } catch (e: Exception) {
            error = e.message
        }
    }
    val library = MusicCache.library
    val note = if (library != null && error != null) "Offline · saved list" else null

    MobileStackShell(
        title = "Music",
        onBack = { },
        content = {
            // Both lists scroll themselves and show the offline note.
            if (podcasts) {
                PodcastList(library, error, note, onOpen)
            } else {
                LibraryList(library, error, onOpen, onSignOut = { SpotifyPlayer.signOut(context) }, note = note)
            }
        },
    )
}

@Composable
fun LibraryList(library: Library?, error: String?, onOpen: (Source) -> Unit, onSignOut: () -> Unit, note: String? = null) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        note?.let { item { StatusNote(it) } }
        item {
            SourceRow(likedSongs, onOpen)
            SourceRow(recentlyPlayed, onOpen)
        }
        if (library == null) {
            item { Text((error ?: "Loading…").uppercase(), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 24.dp)) }
        } else {
            sourceSection("Playlists", library.playlists, onOpen)
            sourceSection("Albums", library.albums, onOpen)
        }
        item {
            Text("SIGN OUT OF SPOTIFY", style = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)),
                modifier = Modifier.clickable(onClick = onSignOut).padding(top = 32.dp, bottom = 24.dp))
        }
    }
}

@Composable
fun PodcastList(library: Library?, error: String?, note: String?, onOpen: (Source) -> Unit) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        note?.let { item { StatusNote(it) } }
        when {
            library == null -> item { Text((error ?: "Loading…").uppercase(), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp)) }
            library.shows.isEmpty() -> item { Note("No podcasts yet. Find one in Search, then follow it in Spotify.") }
            else -> items(library.shows, key = { "show-${it.id}" }) { SourceRow(it, onOpen) }
        }
    }
}

@Composable
private fun StatusNote(text: String) =
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)), modifier = Modifier.padding(bottom = 8.dp))

@Composable
private fun SourcePage(source: Source) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    ScreenTitle(source.name)
    val canList = source.kind != SourceKind.Artist
    var loading by remember(source) { mutableStateOf(canList && !MusicCache.tracks.containsKey(source.id)) }
    LaunchedEffect(source) {
        if (!canList) return@LaunchedEffect
        try {
            MusicCache.tracks[source.id] = SpotifyApi(context).tracks(source)
            MusicCache.save(context)
        } catch (e: Exception) {
            if (!MusicCache.tracks.containsKey(source.id)) Notice.show(e.message ?: "Couldn't load this")
        }
        loading = false
    }
    val tracks = MusicCache.tracks[source.id]
    var cover by remember(source) { mutableStateOf(Covers.cached(source.imageUrl)) }
    LaunchedEffect(source) { if (cover == null) source.imageUrl?.let { cover = Covers.load(it) } }
    val play: (Int, Boolean?) -> Unit = { index, shuffle ->
        scope.launch {
            val user = if (source.kind == SourceKind.Liked) SpotifyPlayer.userId(context) else null
            SpotifyPlayer.play(context, playRequest(source, tracks, index, user), shuffle)
        }
    }
    MobileStackShell(
        title = source.name,
        onBack = { },
        content = {
            SourceView(
                source, cover, tracks, loading, SpotifyPlayer.now?.uri,
                onPlay = { play(it, null) },
                onPlayAll = {
                    val first = if (source.kind == SourceKind.Show) tracks?.indexOfFirst { !it.played }?.takeIf { it >= 0 } ?: 0 else 0
                    play(first, if (source.kind == SourceKind.Show) null else false)
                },
                onShuffle = { play(tracks?.indices?.randomOrNull() ?: 0, true) },
                onDownload = {
                    if (openInSpotify(context, source)) Notice.show("Turn on Download in Spotify, then press home")
                    else Notice.show("Couldn't open Spotify")
                },
            )
        },
    )
}

@Composable
fun SourceView(
    source: Source,
    cover: ImageBitmap?,
    tracks: List<Track>?,
    loading: Boolean,
    playingUri: String?,
    onPlay: (Int) -> Unit,
    onPlayAll: () -> Unit,
    onShuffle: () -> Unit,
    onDownload: () -> Unit = {},
) {
    val podcast = source.kind == SourceKind.Show
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (source.kind != SourceKind.Liked && source.kind != SourceKind.Recent) {
                    Cover(cover, modifier = Modifier.size(112.dp))
                    Spacer(modifier = Modifier.width(18.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(source.name, style = MaterialTheme.typography.headlineLarge.copy(fontSize = 24.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
                    if (source.subtitle.isNotEmpty()) {
                        Text(source.subtitle.uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), maxLines = 2, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
            Row(
                modifier = Modifier.padding(top = 20.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PillButton(if (podcast) "Latest" else "Play", Icons.Filled.PlayArrow, onPlayAll, filled = true)
                if (!podcast && source.kind != SourceKind.Artist) PillButton("Shuffle", Icons.Filled.Shuffle, onShuffle, filled = false)
                if (source.kind != SourceKind.Artist && source.kind != SourceKind.Recent) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                            .clickable(onClick = onDownload),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.Download, "Download in Spotify", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp)) }
                }
            }
            when {
                loading && tracks == null -> Text("LOADING…", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 12.dp))
                tracks == null && source.kind == SourceKind.Artist ->
                    Note("Plays this artist on Spotify, starting with their popular songs.")
                tracks == null -> Note("Spotify only lists the songs in playlists you own or collaborate on. You can still play this one.")
                tracks.isEmpty() -> Note(if (podcast) "No episodes yet." else "No songs here yet.")
            }
        }
        itemsIndexed(tracks.orEmpty()) { i, t -> TrackRow(t, if (podcast) null else i + 1, t.uri == playingUri) { onPlay(i) } }
    }
}

@Composable
private fun Cover(art: ImageBitmap?, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.clip(RoundedCornerShape(4.dp)).background(colors.surfaceVariant), contentAlignment = Alignment.Center) {
        if (art != null) Image(art, null, contentScale = ContentScale.Crop, colorFilter = grayscale, modifier = Modifier.fillMaxSize())
        else Icon(Icons.Filled.MusicNote, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(32.dp))
    }
}

@Composable
fun SearchTab(onOpen: (Source) -> Unit) {
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf(MusicCache.query) }
    LaunchedEffect(query) {
        MusicCache.query = query
        if (query.isBlank()) {
            MusicCache.results = null
            return@LaunchedEffect
        }
        delay(350)
        try {
            MusicCache.results = SpotifyApi(context).search(query.trim())
        } catch (e: Exception) {
            Notice.show(e.message ?: "Search failed")
        }
    }
    MobileStackShell(
        title = "Music",
        onBack = { },
        content = {
            Column(modifier = Modifier.fillMaxSize().imePadding()) {
                SearchField(query, { query = it }, "Songs, artists, podcasts")
                Spacer(modifier = Modifier.height(8.dp))
                SearchResultsView(
                    MusicCache.results.takeIf { query.isNotBlank() }, SpotifyPlayer.now?.uri,
                    onTrack = { SpotifyPlayer.play(context, PlayRequest(null, listOf(it.uri), 0)) },
                    onOpen = onOpen,
                )
            }
        },
    )
}

@Composable
fun SearchResultsView(results: SearchResults?, playingUri: String?, onTrack: (Track) -> Unit, onOpen: (Source) -> Unit) {
    val colors = MaterialTheme.colorScheme
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        if (results == null) return@LazyColumn
        if (results.isEmpty) item { Note("Nothing found.") }
        if (results.tracks.isNotEmpty()) {
            item { Section("Songs") }
            items(results.tracks) { t -> TrackRow(t, null, t.uri == playingUri) { onTrack(t) } }
        }
        sourceSection("Artists", results.artists, onOpen)
        sourceSection("Albums", results.albums, onOpen)
        sourceSection("Playlists", results.playlists, onOpen)
        sourceSection("Podcasts", results.shows, onOpen)
        if (results.episodes.isNotEmpty()) {
            item { Section("Episodes") }
            items(results.episodes) { t -> TrackRow(t, null, t.uri == playingUri) { onTrack(t) } }
        }
    }
}

@Composable
private fun PlayingTab() {
    val context = LocalContext.current
    val state = SpotifyPlayer.now
    var clock by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state?.paused, state?.sampledAt) {
        while (state != null && !state.paused) {
            clock = System.currentTimeMillis()
            delay(500)
        }
    }
    val where = when {
        SpotifyPlayer.link == PhoneLink.Connected -> "Playing on this phone"
        state?.device != null -> "Playing on ${state.device}"
        SpotifyPlayer.link == PhoneLink.Connecting -> "Connecting to the Spotify app…"
        SpotifyPlayer.link == PhoneLink.NotInstalled -> "Install the Spotify app to play on this phone"
        else -> SpotifyPlayer.linkProblem
    }
    MobileBlankShell(
        immersive = true,
        content = {
            Box(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
            NowPlayingView(
                state = state,
                art = SpotifyPlayer.art,
                now = clock,
                where = where,
                canRetry = SpotifyPlayer.link == PhoneLink.Failed,
                actions = PlayerActions(
                    toggle = { SpotifyPlayer.togglePlay(context) },
                    next = { SpotifyPlayer.next(context) },
                    previous = { SpotifyPlayer.previous(context) },
                    seek = { SpotifyPlayer.seek(context, it) },
                    shuffle = { SpotifyPlayer.toggleShuffle(context) },
                    repeat = { SpotifyPlayer.cycleRepeat(context) },
                    retry = { SpotifyPlayer.connect(context) },
                    jump = { SpotifyPlayer.jump(context, it) },
                ),
            )
            }
        },
    )
}

class PlayerActions(
    val toggle: () -> Unit = {},
    val next: () -> Unit = {},
    val previous: () -> Unit = {},
    val seek: (Long) -> Unit = {},
    val shuffle: () -> Unit = {},
    val repeat: () -> Unit = {},
    val retry: () -> Unit = {},
    val jump: (Long) -> Unit = {},
)

private val grayscale = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })

@Composable
fun NowPlayingView(state: NowPlaying?, art: ImageBitmap?, now: Long, where: String?, canRetry: Boolean, actions: PlayerActions) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        if (state == null) {
            androidx.compose.foundation.layout.Spacer(modifier = Modifier.weight(1f))
            Icon(Icons.Filled.MusicNote, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(40.dp))
            androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(16.dp))
            Text("NOTHING PLAYING", style = MaterialTheme.typography.labelLarge.copy(color = colors.onSurfaceVariant))
            androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(8.dp))
            Text("Pick something from your library or search.", style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, color = colors.onSurface.copy(alpha = 0.5f)), textAlign = TextAlign.Center)
            androidx.compose.foundation.layout.Spacer(modifier = Modifier.weight(1f))
            Where(where, canRetry, actions.retry)
            return@Column
        }

        androidx.compose.foundation.layout.Spacer(modifier = Modifier.weight(0.4f))
        Box(
            modifier = Modifier
                .fillMaxWidth(0.86f)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(6.dp))
                .background(colors.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            if (art != null) Image(art, state.album, contentScale = ContentScale.Crop, colorFilter = grayscale, modifier = Modifier.fillMaxSize())
            else Icon(Icons.Filled.MusicNote, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(56.dp))
        }
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                state.title,
                style = MaterialTheme.typography.headlineLarge.copy(fontSize = 24.sp),
                maxLines = 1,
                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2_000),
            )
            Text(state.artist, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, color = colors.onSurfaceVariant.copy(alpha = 0.7f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(Modifier.fillMaxWidth()) {
            Scrubber(
                progress = if (state.durationMs > 0) (state.position(now).toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f,
                onProgressChange = { actions.seek((it * state.durationMs).toLong()) },
            )
            Row(Modifier.fillMaxWidth()) {
                Text(formatDuration(state.position(now)), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), modifier = Modifier.weight(1f))
                Text("-" + formatDuration(state.durationMs - state.position(now)), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ModeButton(Icons.Filled.Shuffle, "Shuffle", state.shuffle, actions.shuffle)
            if (state.isEpisode) {
                Control(Icons.Filled.Replay10, "Back 10 seconds", 32.dp) { actions.jump(-10_000) }
            } else {
                Control(Icons.Filled.SkipPrevious, "Previous", 36.dp, actions.previous)
            }
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(colors.primary)
                    .clickable(onClick = actions.toggle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (state.paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    if (state.paused) "Play" else "Pause",
                    tint = colors.onPrimary,
                    modifier = Modifier.size(36.dp),
                )
            }
            if (state.isEpisode) {
                Control(Icons.Filled.Forward30, "Ahead 30 seconds", 32.dp) { actions.jump(30_000) }
            } else {
                Control(Icons.Filled.SkipNext, "Next", 36.dp, actions.next)
            }
            ModeButton(if (state.repeat == Repeat.One) Icons.Filled.RepeatOne else Icons.Filled.Repeat, "Repeat", state.repeat != Repeat.Off, actions.repeat)
        }
        androidx.compose.foundation.layout.Spacer(modifier = Modifier.weight(0.6f))
        Where(where, canRetry, actions.retry)
    }
}

/** Shuffle and repeat: a small icon with a dot underneath while on. */
@Composable
private fun ModeButton(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, label, tint = if (on) colors.onSurface else colors.onSurface.copy(alpha = 0.4f), modifier = Modifier.size(22.dp))
        androidx.compose.foundation.layout.Spacer(Modifier.height(4.dp))
        Box(Modifier.size(4.dp).clip(CircleShape).background(if (on) colors.onSurface else Color.Transparent))
    }
}

@Composable
private fun Where(where: String?, canRetry: Boolean, retry: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        where?.let { Text(it.uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), textAlign = TextAlign.Center, modifier = Modifier.weight(1f, fill = false)) }
        if (canRetry) Text("   RETRY", style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, color = colors.primary), modifier = Modifier.clickable(onClick = retry))
    }
}

@Composable
private fun Control(icon: ImageVector, label: String, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(colors.surfaceContainer)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, label, tint = colors.onSurface, modifier = Modifier.size(size))
    }
}

@Composable
fun MiniPlayer(state: NowPlaying, onOpen: () -> Unit, onToggle: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = Modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(colors.outlineVariant))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(state.title, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(state.artist.uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceContainer)
                    .clickable(onClick = onToggle),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (state.paused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    if (state.paused) "Play" else "Pause",
                    tint = colors.onSurface,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}

// ---------- Rows ----------

private fun LazyListScope.sourceSection(title: String, sources: List<Source>, onOpen: (Source) -> Unit) {
    if (sources.isEmpty()) return
    item { Section(title) }
    items(sources, key = { "${title}-${it.id}" }) { SourceRow(it, onOpen) }
}

@Composable
private fun SourceRow(source: Source, onOpen: (Source) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpen(source) }
            .padding(vertical = 11.dp),
    ) {
        Text(source.name, style = MaterialTheme.typography.bodyLarge.copy(fontSize = 19.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (source.subtitle.isNotEmpty()) {
            Text(source.subtitle.uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 3.dp))
        }
    }
}

@Composable
private fun TrackRow(track: Track, number: Int?, current: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (number != null || current) {
            Box(modifier = Modifier.width(32.dp)) {
                if (current) Icon(Icons.Filled.PlayArrow, "Playing", tint = colors.primary, modifier = Modifier.size(14.dp))
                else Text("$number", style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, color = colors.onSurfaceVariant))
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                track.name,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (current) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (track.played && !current) colors.onSurfaceVariant.copy(alpha = 0.5f) else colors.onSurface,
                ),
                maxLines = if (track.isEpisode) 2 else 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (track.isEpisode) {
                Text((track.detail ?: track.album).uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
            } else {
                Text(track.artists, style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (track.durationMs > 0 && !track.isEpisode) Text(formatDuration(track.durationMs), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, color = colors.onSurfaceVariant),
            modifier = Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun Section(text: String) =
    Text(text.uppercase(), style = MaterialTheme.typography.labelMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant), modifier = Modifier.padding(top = 24.dp, bottom = 6.dp))

@Composable
private fun Note(text: String) =
    Text(text, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp, lineHeight = 22.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)), modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))

@Composable
private fun Fact(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(label.uppercase(), style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp))
        Text(value, style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp), modifier = Modifier.padding(top = 3.dp))
    }
}

@Composable
private fun Code(text: String) {
    val colors = MaterialTheme.colorScheme
    Text(
        text,
        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 18.sp),
        modifier = Modifier.padding(vertical = 16.dp).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(colors.surfaceVariant).padding(14.dp),
    )
}

/** The SHA-1 Spotify asks for, read from this app's own signature so it's always right. */
fun signingFingerprint(context: Context): String? = runCatching {
    val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
    val cert = info.signingInfo?.apkContentsSigners?.firstOrNull() ?: return null
    MessageDigest.getInstance("SHA-1").digest(cert.toByteArray()).joinToString(":") { "%02X".format(it) }
}.getOrNull()