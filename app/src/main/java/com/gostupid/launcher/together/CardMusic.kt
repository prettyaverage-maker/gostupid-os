package com.gostupid.launcher.together

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gostupid.launcher.Mono
import com.gostupid.launcher.Outfit
import com.gostupid.launcher.music.MusicCache
import com.gostupid.launcher.music.NowPlaying
import com.gostupid.launcher.music.Source
import com.gostupid.launcher.music.SourceKind
import com.gostupid.launcher.music.SpotifyApi
import com.gostupid.launcher.music.SpotifyPlayer
import com.gostupid.launcher.music.SpotifyState
import com.gostupid.launcher.music.formatDuration
import com.gostupid.launcher.music.likedSongs
import com.gostupid.launcher.music.playRequest
import com.gostupid.launcher.music.recentlyPlayed
import com.gostupid.launcher.ui.Notice
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Ink = Color(0xFFF4F4F4)
private val Muted = Color(0xFF8C8C8C)
private val Faint = Color(0xFF2B2B2B)
private val Label = TextStyle(fontFamily = Mono, fontSize = 11.sp, letterSpacing = 1.4.sp, color = Muted)
private val Action = TextStyle(fontFamily = Mono, fontSize = 13.sp, letterSpacing = 1.3.sp, color = Ink)

/** Where Music stands: it needs its Spotify key, then a sign-in, and then it just plays. */
enum class MusicReady { NeedsKey, NeedsSignIn, Ready }

fun musicReady(clientId: String?, signedIn: Boolean) = when {
    clientId == null -> MusicReady.NeedsKey
    !signedIn -> MusicReady.NeedsSignIn
    else -> MusicReady.Ready
}

/** What you can start with one tap: liked songs, recently played, then your playlists. */
fun quickSources(playlists: List<Source>): List<Source> = listOf(likedSongs, recentlyPlayed) + playlists.take(12)

/**
 * Music as it sits inside its tool: what's playing with previous, play and next, a progress bar,
 * then things to start with one tap. FULL → opens the whole library and search.
 */
@Composable
fun ColumnScope.CardMusic(onFull: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    remember { SpotifyState.load(context); MusicCache.load(context) }
    val ready = musicReady(SpotifyState.clientId, SpotifyState.signedIn)

    if (ready != MusicReady.Ready) {
        MusicCardBody(
            now = null, art = null, position = 0, sources = emptyList(), playing = null,
            setup = if (ready == MusicReady.NeedsKey) "Music plays through Spotify and needs its key first." else "Sign in to Spotify to play your music.",
            onFull = onFull,
        )
        return
    }

    // Stay connected and current while the card is open.
    LaunchedEffect(Unit) {
        SpotifyPlayer.connect(context)
        if (MusicCache.library == null) runCatching { MusicCache.library = SpotifyApi(context).library(); MusicCache.save(context) }
        while (true) { SpotifyPlayer.refresh(context); delay(4_000) }
    }
    val now = SpotifyPlayer.now
    var position by remember { mutableLongStateOf(0L) }
    LaunchedEffect(now) { while (true) { position = now?.position() ?: 0; delay(500) } }

    MusicCardBody(
        now = now, art = SpotifyPlayer.art, position = position,
        sources = quickSources(MusicCache.library?.playlists.orEmpty()), playing = now?.uri,
        onToggle = { SpotifyPlayer.togglePlay(context) },
        onNext = { SpotifyPlayer.next(context) },
        onPrevious = { SpotifyPlayer.previous(context) },
        onPlay = { source ->
            scope.launch {
                runCatching {
                    // Liked songs and recents play from their list; playlists play as themselves.
                    val tracks = if (source.kind == SourceKind.Liked || source.kind == SourceKind.Recent) MusicCache.tracks[source.id] ?: SpotifyApi(context).tracks(source).also { MusicCache.tracks[source.id] = it } else null
                    val user = if (source.kind == SourceKind.Liked) SpotifyPlayer.userId(context) else null
                    SpotifyPlayer.play(context, playRequest(source, tracks, 0, user))
                }.onFailure { Notice.show(it.message ?: "Couldn't start ${source.name}") }
            }
        },
        onFull = onFull,
    )
}

/** The card's layout on its own, so it can be drawn with example data. */
@Composable
fun ColumnScope.MusicCardBody(
    now: NowPlaying?, art: ImageBitmap?, position: Long, sources: List<Source>, playing: String?,
    setup: String? = null,
    onToggle: () -> Unit = {}, onNext: () -> Unit = {}, onPrevious: () -> Unit = {},
    onPlay: (Source) -> Unit = {}, onFull: () -> Unit = {},
) {
    val plain = remember { MutableInteractionSource() }
    if (setup != null) {
        Text(setup, style = TextStyle(fontFamily = Outfit, fontSize = 21.sp, color = Ink), modifier = Modifier.padding(top = 8.dp, bottom = 12.dp))
        Text("SET UP →", style = Action, modifier = Modifier.clickable(interactionSource = plain, indication = null, onClick = onFull).padding(vertical = 10.dp))
        return
    }

    // What's playing
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(72.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF111111))) {
            art?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(72.dp)) }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(now?.title ?: "Nothing playing", style = TextStyle(fontFamily = Outfit, fontSize = 24.sp, letterSpacing = (-.3).sp, color = Ink), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(now?.artist ?: "Pick something below", style = Label.copy(letterSpacing = 0.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
        }
    }
    // Progress
    val fraction = if (now != null && now.durationMs > 0) (position.toFloat() / now.durationMs).coerceIn(0f, 1f) else 0f
    Box(Modifier.fillMaxWidth().padding(top = 16.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(Faint)) {
        Box(Modifier.fillMaxWidth(fraction).height(3.dp).background(Ink))
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Text(if (now != null) formatDuration(position) else "", style = Label.copy(letterSpacing = 0.sp))
        Spacer(Modifier.weight(1f))
        Text(now?.device?.uppercase() ?: "", style = Label)
        Spacer(Modifier.weight(1f))
        Text(if (now != null) formatDuration(now.durationMs) else "", style = Label.copy(letterSpacing = 0.sp))
    }
    // Previous, play, next
    Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(28.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
        MusicButton(Icons.Filled.SkipPrevious, "Previous", 30, now != null, onPrevious)
        Box(Modifier.size(64.dp).clip(CircleShape).background(if (now != null) Ink else Faint).clickable(enabled = now != null, onClick = onToggle), contentAlignment = Alignment.Center) {
            Icon(if (now?.paused != false) Icons.Filled.PlayArrow else Icons.Filled.Pause, if (now?.paused != false) "Play" else "Pause", tint = Color.Black, modifier = Modifier.size(32.dp))
        }
        MusicButton(Icons.Filled.SkipNext, "Next", 30, now != null, onNext)
    }

    // One tap to start something
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("PLAY", style = Label, modifier = Modifier.padding(vertical = 8.dp))
        Spacer(Modifier.weight(1f))
        Text("FULL →", style = Action.copy(color = Muted), modifier = Modifier.clickable(interactionSource = plain, indication = null, onClick = onFull).padding(vertical = 8.dp))
    }
    LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
        items(sources, key = { it.id }) { s ->
            Column(Modifier.fillMaxWidth().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onPlay(s) }.padding(vertical = 9.dp)) {
                Text(s.name, style = TextStyle(fontFamily = Outfit, fontSize = 21.sp, color = Ink), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (s.subtitle.isNotEmpty()) Text(s.subtitle, style = Label.copy(letterSpacing = 0.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun MusicButton(icon: ImageVector, label: String, size: Int, enabled: Boolean, onClick: () -> Unit) {
    Box(Modifier.size(52.dp).clip(CircleShape).clickable(enabled = enabled, onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, label, tint = if (enabled) Ink else Color(0xFF5E5E5E), modifier = Modifier.size(size.dp))
    }
}
