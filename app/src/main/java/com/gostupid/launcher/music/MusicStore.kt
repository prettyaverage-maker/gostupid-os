package com.gostupid.launcher.music

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URL

/**
 * Your library and song lists, kept in memory and on disk so Music opens instantly
 * and still lists what you've downloaded when there's no signal.
 */
object MusicCache {
    var library by mutableStateOf<Library?>(null)
    val tracks = mutableStateMapOf<String, List<Track>?>()
    var query = ""
    var results by mutableStateOf<SearchResults?>(null)
    private var loaded = false

    private fun file(context: Context) = File(context.filesDir, "music-cache.json")

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        runCatching {
            val (lib, lists) = decodeCache(file(context).readText())
            if (library == null) library = lib
            lists.forEach { (id, t) -> if (!tracks.containsKey(id)) tracks[id] = t }
        }
    }

    suspend fun save(context: Context) {
        val text = encodeCache(library, tracks.toMap())
        withContext(Dispatchers.IO) { runCatching { file(context).writeText(text) } }
    }

    fun clear(context: Context) {
        library = null
        tracks.clear()
        results = null
        query = ""
        runCatching { file(context).delete() }
    }
}

fun encodeCache(library: Library?, tracks: Map<String, List<Track>?>): String {
    val json = JSONObject()
    library?.let {
        json.put("library", JSONObject()
            .put("playlists", JSONArray(it.playlists.map(::encodeSource)))
            .put("albums", JSONArray(it.albums.map(::encodeSource)))
            .put("shows", JSONArray(it.shows.map(::encodeSource))))
    }
    val lists = JSONObject()
    tracks.forEach { (id, list) -> if (list != null) lists.put(id, JSONArray(list.map(::encodeTrack))) }
    return json.put("tracks", lists).toString()
}

fun decodeCache(text: String): Pair<Library?, Map<String, List<Track>>> {
    val json = JSONObject(text)
    val library = json.optJSONObject("library")?.let { l ->
        fun sources(name: String) = l.optJSONArray(name)?.let { a -> (0 until a.length()).mapNotNull { decodeSource(a.optJSONObject(it)) } }.orEmpty()
        Library(sources("playlists"), sources("albums"), sources("shows"))
    }
    val lists = json.optJSONObject("tracks")?.let { t ->
        t.keys().asSequence().associateWith { id ->
            t.getJSONArray(id).let { a -> (0 until a.length()).mapNotNull { decodeTrack(a.optJSONObject(it)) } }
        }
    }.orEmpty()
    return library to lists
}

private fun encodeSource(s: Source) = JSONObject()
    .put("k", s.kind.name).put("id", s.id).put("u", s.uri).put("n", s.name).put("s", s.subtitle).put("i", s.imageUrl)

private fun decodeSource(o: JSONObject?): Source? = o?.let {
    Source(
        runCatching { SourceKind.valueOf(it.getString("k")) }.getOrNull() ?: return null,
        it.getString("id"), it.optString("u").ifEmpty { null }, it.getString("n"), it.optString("s"), it.optString("i").ifEmpty { null },
    )
}

private fun encodeTrack(t: Track) = JSONObject()
    .put("u", t.uri).put("n", t.name).put("a", t.artists).put("al", t.album).put("d", t.durationMs)
    .put("i", t.imageUrl).put("dt", t.detail).put("p", t.played).put("e", t.isEpisode)

private fun decodeTrack(o: JSONObject?): Track? = o?.let {
    Track(
        it.getString("u"), it.getString("n"), it.optString("a"), it.optString("al"), it.optLong("d"),
        it.optString("i").ifEmpty { null }, it.optString("dt").ifEmpty { null }, it.optBoolean("p"), it.optBoolean("e"),
    )
}

/** Album and podcast covers, shared by every screen. */
object Covers {
    private val cache = LruCache<String, ImageBitmap>(40)

    fun cached(url: String?): ImageBitmap? = url?.let { cache.get(it) }

    suspend fun load(url: String): ImageBitmap? {
        cache.get(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching { URL(url).openStream().use { BitmapFactory.decodeStream(it) }?.asImageBitmap() }.getOrNull()
        }?.also { cache.put(url, it) }
    }
}

/**
 * Downloads only happen inside the Spotify app (it holds the encrypted files), so this opens the
 * playlist, album or show there, where the download switch is.
 */
fun openInSpotify(context: Context, source: Source): Boolean {
    val uri = when (source.kind) {
        SourceKind.Liked -> "spotify:collection:tracks"
        else -> source.uri ?: return false
    }
    return runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage(SpotifyConfig.SPOTIFY_PACKAGE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }.isSuccess
}
