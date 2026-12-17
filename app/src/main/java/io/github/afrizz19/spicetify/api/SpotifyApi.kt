package io.github.afrizz19.spicetify.api

import io.github.afrizz19.spicetify.auth.SpotifyAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody

class SpotifyApiException(val code: Int, message: String) : Exception(message) {
    val needsPremium: Boolean get() = code == 403 && message?.contains("PREMIUM", ignoreCase = true) == true
    val noActiveDevice: Boolean get() = code == 404 && message?.contains("NO_ACTIVE_DEVICE", ignoreCase = true) == true
}

/** Thin client for the parts of the Spotify Web API the app uses. */
class SpotifyApi(
    private val auth: SpotifyAuth,
    private val http: OkHttpClient,
) {
    private val base = "https://api.spotify.com/v1"
    val json = Json { ignoreUnknownKeys = true; coerceInputValues = true; explicitNulls = false }
    private val jsonType = "application/json".toMediaType()

    // --- Account / player -----------------------------------------------------------------

    suspend fun me(): User = get("/me", User.serializer())!!

    /** Null when nothing is playing on any device. */
    suspend fun playbackState(): PlaybackState? =
        get("/me/player", PlaybackState.serializer(), mapOf("additional_types" to "track,episode"))

    suspend fun play(
        contextUri: String? = null,
        uris: List<String>? = null,
        offsetUri: String? = null,
        positionMs: Long? = null,
    ) {
        val body = if (contextUri == null && uris == null && positionMs == null) null else buildJsonObject {
            contextUri?.let { put("context_uri", it) }
            uris?.let { put("uris", JsonArray(it.map(::JsonPrimitive))) }
            offsetUri?.let { put("offset", buildJsonObject { put("uri", it) }) }
            positionMs?.let { put("position_ms", it) }
        }
        send("PUT", "/me/player/play", body = body)
    }

    suspend fun pause() = send("PUT", "/me/player/pause")
    suspend fun next() = send("POST", "/me/player/next")
    suspend fun previous() = send("POST", "/me/player/previous")
    suspend fun seek(ms: Long) = send("PUT", "/me/player/seek", mapOf("position_ms" to ms.toString()))
    suspend fun shuffle(on: Boolean) = send("PUT", "/me/player/shuffle", mapOf("state" to on.toString()))
    suspend fun repeat(mode: String) = send("PUT", "/me/player/repeat", mapOf("state" to mode))
    suspend fun queue(uri: String) = send("POST", "/me/player/queue", mapOf("uri" to uri))

    // --- Stats ----------------------------------------------------------------------------

    suspend fun topTracks(range: TimeRange): List<Track> =
        get("/me/top/tracks", Paging.serializer(Track.serializer()), mapOf("time_range" to range.api, "limit" to "50"))?.items.orEmpty()

    suspend fun topArtists(range: TimeRange): List<Artist> =
        get("/me/top/artists", Paging.serializer(Artist.serializer()), mapOf("time_range" to range.api, "limit" to "50"))?.items.orEmpty()

    suspend fun recentlyPlayed(): List<PlayHistory> =
        get("/me/player/recently-played", CursorPaging.serializer(PlayHistory.serializer()), mapOf("limit" to "50"))?.items.orEmpty()

    // --- Library --------------------------------------------------------------------------

    suspend fun followedArtists(max: Int = 200): List<Artist> {
        val out = mutableListOf<Artist>()
        var after: String? = null
        do {
            val params = mutableMapOf("type" to "artist", "limit" to "50")
            after?.let { params["after"] = it }
            val page = get("/me/following", FollowedArtists.serializer(), params)?.artists ?: break
            out += page.items
            after = page.cursors?.after
        } while (page.next != null && after != null && out.size < max)
        return out
    }

    suspend fun artistReleases(artistId: String): List<Album> =
        get(
            "/artists/$artistId/albums",
            Paging.serializer(Album.serializer()),
            mapOf("include_groups" to "album,single", "limit" to "10"),
        )?.items.orEmpty()

    suspend fun myPlaylists(): List<Playlist> {
        val out = mutableListOf<Playlist>()
        var offset = 0
        while (true) {
            val page = get(
                "/me/playlists",
                Paging.serializer(Playlist.serializer()),
                mapOf("limit" to "50", "offset" to offset.toString()),
            ) ?: break
            out += page.items
            offset += page.items.size
            if (page.next == null || page.items.isEmpty() || out.size >= 500) break
        }
        return out
    }

    suspend fun playlistTrackUris(playlistId: String, max: Int = 1000): List<String> {
        val out = mutableListOf<String>()
        var offset = 0
        while (true) {
            val page = get(
                "/playlists/$playlistId/tracks",
                Paging.serializer(PlaylistItem.serializer()),
                mapOf("limit" to "100", "offset" to offset.toString(), "additional_types" to "track"),
            ) ?: break
            out += page.items.mapNotNull { it.track?.takeIf { t -> !t.isLocal && t.uri.isNotBlank() }?.uri }
            offset += page.items.size
            if (page.next == null || page.items.isEmpty() || out.size >= max) break
        }
        return out
    }

    suspend fun likedTrackUris(max: Int = 1000): List<String> {
        val out = mutableListOf<String>()
        var offset = 0
        while (true) {
            val page = get(
                "/me/tracks",
                Paging.serializer(SavedTrack.serializer()),
                mapOf("limit" to "50", "offset" to offset.toString()),
            ) ?: break
            out += page.items.map { it.track.uri }
            offset += page.items.size
            if (page.next == null || page.items.isEmpty() || out.size >= max) break
        }
        return out
    }

    // --- Plumbing -------------------------------------------------------------------------

    private suspend fun <T> get(path: String, serializer: KSerializer<T>, params: Map<String, String> = emptyMap()): T? {
        val text = request("GET", path, params, null) ?: return null
        return json.decodeFromString(serializer, text)
    }

    private suspend fun send(method: String, path: String, params: Map<String, String> = emptyMap(), body: JsonObject? = null) {
        request(method, path, params, body)
    }

    /** Returns the body text, or null for 204/empty responses. Retries once on 401 and on 429. */
    private suspend fun request(method: String, path: String, params: Map<String, String>, body: JsonObject?): String? =
        withContext(Dispatchers.IO) {
            val url = (base + path).toHttpUrl().newBuilder().apply {
                params.forEach { (k, v) -> addQueryParameter(k, v) }
            }.build()
            var attempt = 0
            var forceRefresh = false
            while (true) {
                val token = auth.accessToken(forceRefresh)
                    ?: throw SpotifyApiException(401, "Not logged in")
                val reqBody: RequestBody? = when {
                    body != null -> json.encodeToString(JsonObject.serializer(), body).toRequestBody(jsonType)
                    method == "GET" -> null
                    else -> ByteArray(0).toRequestBody(null)
                }
                val req = Request.Builder().url(url).header("Authorization", "Bearer $token").method(method, reqBody).build()
                val (code, text, retryAfter) = http.newCall(req).execute().use { res ->
                    Triple(res.code, res.body?.string().orEmpty(), res.header("Retry-After")?.toLongOrNull())
                }
                when {
                    code in 200..299 -> return@withContext text.ifBlank { null }
                    (code == 401 || code == 429) && attempt == 0 -> {
                        if (code == 429) delay((retryAfter ?: 1).coerceAtMost(5) * 1000)
                        forceRefresh = code == 401
                        attempt++
                    }
                    else -> throw SpotifyApiException(code, errorMessage(code, text))
                }
            }
            @Suppress("UNREACHABLE_CODE")
            null
        }

    private fun errorMessage(code: Int, text: String): String {
        val msg = runCatching {
            val obj = json.parseToJsonElement(text) as JsonObject
            val err = obj["error"]
            when (err) {
                is JsonObject -> listOfNotNull(
                    (err["reason"] as? JsonPrimitive)?.content,
                    (err["message"] as? JsonPrimitive)?.content,
                ).joinToString(": ")
                is JsonPrimitive -> err.content
                else -> null
            }
        }.getOrNull()
        return "Spotify error $code" + (msg?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "")
    }
}
