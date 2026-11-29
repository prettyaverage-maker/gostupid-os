package com.gostupid.launcher.music

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.gostupid.launcher.ui.Notice
import com.spotify.android.appremote.api.ConnectionParams
import com.spotify.android.appremote.api.Connector
import com.spotify.android.appremote.api.SpotifyAppRemote
import com.spotify.android.appremote.api.error.AuthenticationFailedException
import com.spotify.android.appremote.api.error.CouldNotFindSpotifyApp
import com.spotify.android.appremote.api.error.NotLoggedInException
import com.spotify.android.appremote.api.error.OfflineModeException
import com.spotify.android.appremote.api.error.UnsupportedFeatureVersionException
import com.spotify.android.appremote.api.error.UserNotAuthorizedException
import com.spotify.protocol.client.PendingResult
import com.spotify.protocol.types.Image
import com.spotify.protocol.types.PlayerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class PhoneLink { Idle, Connecting, Connected, NotInstalled, Failed }

/**
 * Plays through the Spotify app on this phone (App Remote), which does the streaming and DRM.
 * When that isn't reachable it falls back to Spotify Connect over the Web API, which drives whatever
 * device is playing: a speaker, a computer, the Spotify app itself.
 */
object SpotifyPlayer {
    var now by mutableStateOf<NowPlaying?>(null)
        private set
    var art by mutableStateOf<ImageBitmap?>(null)
        private set
    var link by mutableStateOf(PhoneLink.Idle)
        private set
    var linkProblem by mutableStateOf<String?>(null)
        private set

    private var remote: SpotifyAppRemote? = null
    private var artKey: String? = null
    private var userId: String? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    val onPhone get() = remote?.isConnected == true

    fun connect(context: Context) {
        val id = SpotifyConfig.clientId(context) ?: return
        if (link == PhoneLink.Connecting || onPhone) return
        if (!SpotifyAppRemote.isSpotifyInstalled(context)) {
            link = PhoneLink.NotInstalled
            return
        }
        link = PhoneLink.Connecting
        linkProblem = null
        val params = ConnectionParams.Builder(id)
            .setRedirectUri(SpotifyConfig.REDIRECT_URI)
            .showAuthView(true)
            .build()
        SpotifyAppRemote.connect(context, params, object : Connector.ConnectionListener {
            override fun onConnected(r: SpotifyAppRemote) {
                remote = r
                link = PhoneLink.Connected
                r.playerApi.subscribeToPlayerState()
                    .setEventCallback { update(it, r) }
                    .setErrorCallback { dropped(it) }
            }

            override fun onFailure(t: Throwable) = dropped(t)
        })
    }

    private fun dropped(t: Throwable) {
        remote = null
        link = PhoneLink.Failed
        linkProblem = describe(t)
    }

    fun signOut(context: Context) {
        remote?.let { SpotifyAppRemote.disconnect(it) }
        remote = null
        link = PhoneLink.Idle
        now = null
        art = null
        artKey = null
        userId = null
        MusicCache.clear(context)
        SpotifyTokens.clear(context)
    }

    private fun update(s: PlayerState, r: SpotifyAppRemote) {
        val t = s.track ?: return
        now = NowPlaying(
            uri = t.uri,
            title = t.name,
            artist = t.artists?.mapNotNull { it.name }?.joinToString(", ")?.ifEmpty { null } ?: t.artist?.name.orEmpty(),
            album = t.album?.name.orEmpty(),
            durationMs = t.duration,
            positionMs = s.playbackPosition,
            paused = s.isPaused,
            shuffle = s.playbackOptions?.isShuffling == true,
            // App Remote: 0 off, 1 one, 2 all.
            repeat = when (s.playbackOptions?.repeatMode) { 1 -> Repeat.One; 2 -> Repeat.All; else -> Repeat.Off },
            isEpisode = t.isEpisode || t.isPodcast,
        )
        val key = t.imageUri?.raw
        if (key != null && key != artKey) {
            artKey = key
            r.imagesApi.getImage(t.imageUri, Image.Dimension.LARGE).setResultCallback { if (artKey == key) art = it.asImageBitmap() }
        }
    }

    /** Polls Spotify Connect while the phone link is down; called by the Music screen. */
    suspend fun refresh(context: Context) {
        if (onPhone || !SpotifyState.signedIn) return
        val state = runCatching { SpotifyApi(context).player() }.getOrNull()
        now = state
        val url = state?.imageUrl
        if (url != null && url != artKey) {
            artKey = url
            art = Covers.load(url)
        } else if (url == null) {
            art = null
            artKey = null
        }
    }

    suspend fun userId(context: Context): String? =
        userId ?: runCatching { SpotifyApi(context).userId() }.getOrNull()?.also { userId = it }

    // ---------- Controls ----------

    fun play(context: Context, what: PlayRequest, shuffle: Boolean? = null) = command(
        context,
        phone = { r ->
            shuffle?.let { r.playerApi.setShuffle(it) }
            when {
                what.contextUri == null -> r.playerApi.play(what.uris[what.index])
                what.kind == SourceKind.Artist -> r.playerApi.play(what.contextUri)
                else -> r.playerApi.skipToIndex(what.contextUri, what.index)
            }
        },
        web = { api ->
            api.play(what)
            // Shuffle needs an active device, so it goes after play.
            shuffle?.let { runCatching { api.shuffle(it) } }
        },
    ).also { if (shuffle != null) now = now?.copy(shuffle = shuffle) }

    fun togglePlay(context: Context) {
        val paused = now?.paused ?: return
        now = now?.copy(paused = !paused, positionMs = now!!.position(), sampledAt = System.currentTimeMillis())
        command(context, { r -> if (paused) r.playerApi.resume() else r.playerApi.pause() }, { if (paused) it.resume() else it.pause() })
    }

    /** Podcasts: skip back or ahead by [deltaMs]. */
    fun jump(context: Context, deltaMs: Long) {
        val state = now ?: return
        val target = (state.position() + deltaMs).coerceIn(0, state.durationMs.coerceAtLeast(0))
        now = state.copy(positionMs = target, sampledAt = System.currentTimeMillis())
        command(context, { it.playerApi.seekToRelativePosition(deltaMs) }, { it.seek(target) })
    }

    fun next(context: Context) = command(context, { it.playerApi.skipNext() }, { it.next() })

    fun previous(context: Context) = command(context, { it.playerApi.skipPrevious() }, { it.previous() })

    fun seek(context: Context, ms: Long) {
        now = now?.copy(positionMs = ms, sampledAt = System.currentTimeMillis())
        command(context, { it.playerApi.seekTo(ms) }, { it.seek(ms) })
    }

    fun toggleShuffle(context: Context) {
        val on = !(now?.shuffle ?: false)
        now = now?.copy(shuffle = on)
        command(context, { it.playerApi.setShuffle(on) }, { it.shuffle(on) })
    }

    fun cycleRepeat(context: Context) {
        val next = when (now?.repeat ?: Repeat.Off) { Repeat.Off -> Repeat.All; Repeat.All -> Repeat.One; Repeat.One -> Repeat.Off }
        now = now?.copy(repeat = next)
        command(context, { it.playerApi.setRepeat(when (next) { Repeat.Off -> 0; Repeat.One -> 1; Repeat.All -> 2 }) }, { it.repeat(next) })
    }

    private fun command(context: Context, phone: (SpotifyAppRemote) -> PendingResult<*>, web: suspend (SpotifyApi) -> Unit) {
        val r = remote
        if (r != null && r.isConnected) {
            phone(r).setErrorCallback { Notice.show(describe(it)) }
            return
        }
        scope.launch {
            try {
                web(SpotifyApi(context))
                delay(500)
                refresh(context)
            } catch (e: Exception) {
                Notice.show(e.message ?: "Spotify didn't respond")
            }
        }
    }

    private fun describe(t: Throwable): String = when (t) {
        is CouldNotFindSpotifyApp -> "Install the Spotify app to play on this phone"
        is NotLoggedInException -> "Log in to the Spotify app first"
        is UserNotAuthorizedException, is AuthenticationFailedException ->
            "Spotify refused GoStupid. Check the redirect URI and Android fingerprint in your Spotify dashboard."
        is OfflineModeException -> "Spotify is in offline mode"
        is UnsupportedFeatureVersionException -> "Update the Spotify app"
        else -> t.message?.takeIf { it.isNotBlank() } ?: "Couldn't reach the Spotify app"
    }
}
