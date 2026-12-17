package io.github.afrizz19.spicetify.lyrics

import io.github.afrizz19.spicetify.api.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlin.math.abs

sealed interface Lyrics {
    data class Synced(val lines: List<LyricLine>) : Lyrics
    data class Plain(val text: String) : Lyrics
    data object Instrumental : Lyrics
    data object NotFound : Lyrics
}

/** Fetches lyrics from LRCLIB (https://lrclib.net), a free, open lyrics database. */
class LyricsRepository(private val http: OkHttpClient) {

    @Serializable
    private data class LrcLibEntry(
        val trackName: String? = null,
        val artistName: String? = null,
        val duration: Double? = null,
        val instrumental: Boolean = false,
        val plainLyrics: String? = null,
        val syncedLyrics: String? = null,
    )

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private val cache = object : LinkedHashMap<String, Lyrics>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Lyrics>?) = size > 30
    }

    suspend fun lyricsFor(track: Track): Lyrics {
        synchronized(cache) { cache[track.uri] }?.let { return it }
        val artist = track.artists.firstOrNull()?.name.orEmpty()
        val durationSec = track.durationMs / 1000.0
        val entry = exact(track.name, artist, track.album?.name, durationSec) ?: search(track.name, artist, durationSec)
        val result = when {
            entry == null -> Lyrics.NotFound
            entry.instrumental -> Lyrics.Instrumental
            !entry.syncedLyrics.isNullOrBlank() -> Lyrics.Synced(Lrc.parse(entry.syncedLyrics))
            !entry.plainLyrics.isNullOrBlank() -> Lyrics.Plain(entry.plainLyrics)
            else -> Lyrics.NotFound
        }
        synchronized(cache) { cache[track.uri] = result }
        return result
    }

    private suspend fun exact(name: String, artist: String, album: String?, duration: Double): LrcLibEntry? {
        val url = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", name)
            .addQueryParameter("artist_name", artist)
            .apply { if (!album.isNullOrBlank()) addQueryParameter("album_name", album) }
            .addQueryParameter("duration", duration.toLong().toString())
            .build()
        return fetch(url.toString())?.let { json.decodeFromString(LrcLibEntry.serializer(), it) }
    }

    private suspend fun search(name: String, artist: String, duration: Double): LrcLibEntry? {
        val url = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
            .addQueryParameter("track_name", name)
            .addQueryParameter("artist_name", artist)
            .build()
        val list = fetch(url.toString())?.let { json.decodeFromString(ListSerializer(LrcLibEntry.serializer()), it) }.orEmpty()
        return list
            .filter { it.duration == null || abs(it.duration - duration) < 5 }
            .sortedByDescending { !it.syncedLyrics.isNullOrBlank() }
            .firstOrNull()
    }

    private suspend fun fetch(url: String): String? = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url)
            .header("User-Agent", "spicetify-android (https://github.com/afrizz19/spicetify-android)")
            .build()
        runCatching {
            http.newCall(req).execute().use { res -> if (res.isSuccessful) res.body?.string() else null }
        }.getOrNull()
    }
}
