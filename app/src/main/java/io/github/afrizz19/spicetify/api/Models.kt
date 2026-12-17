package io.github.afrizz19.spicetify.api

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SpotifyImage(val url: String, val width: Int? = null, val height: Int? = null)

fun List<SpotifyImage>?.best(): String? = this?.maxByOrNull { it.width ?: 0 }?.url
fun List<SpotifyImage>?.smallest(): String? = this?.filter { (it.width ?: 0) >= 64 }?.minByOrNull { it.width ?: 0 }?.url ?: this?.firstOrNull()?.url

@Serializable
data class User(
    val id: String,
    @SerialName("display_name") val displayName: String? = null,
    val images: List<SpotifyImage> = emptyList(),
    val product: String? = null,
)

@Serializable
data class Artist(
    val id: String? = null,
    val name: String,
    val uri: String = "",
    val images: List<SpotifyImage> = emptyList(),
    val genres: List<String> = emptyList(),
    val popularity: Int? = null,
)

@Serializable
data class Album(
    val id: String? = null,
    val name: String,
    val uri: String = "",
    val images: List<SpotifyImage> = emptyList(),
    val artists: List<Artist> = emptyList(),
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("release_date_precision") val releaseDatePrecision: String? = null,
    @SerialName("album_type") val albumType: String? = null,
    @SerialName("total_tracks") val totalTracks: Int? = null,
)

/** Also used for podcast episodes: they parse with empty artists/album. */
@Serializable
data class Track(
    val id: String? = null,
    val name: String,
    val uri: String = "",
    @SerialName("duration_ms") val durationMs: Long = 0,
    val explicit: Boolean = false,
    val artists: List<Artist> = emptyList(),
    val album: Album? = null,
    val images: List<SpotifyImage> = emptyList(),
    @SerialName("is_local") val isLocal: Boolean = false,
) {
    val artistLine: String get() = artists.joinToString(", ") { it.name }
    val imageUrl: String? get() = album?.images.best() ?: images.best()
}

@Serializable
data class Device(
    val id: String? = null,
    val name: String,
    val type: String = "",
    @SerialName("is_active") val isActive: Boolean = false,
    @SerialName("volume_percent") val volumePercent: Int? = null,
)

@Serializable
data class PlaybackContext(val uri: String? = null, val type: String? = null)

@Serializable
data class PlaybackState(
    val device: Device? = null,
    @SerialName("is_playing") val isPlaying: Boolean = false,
    @SerialName("progress_ms") val progressMs: Long? = null,
    @SerialName("shuffle_state") val shuffle: Boolean = false,
    @SerialName("repeat_state") val repeat: String = "off",
    val item: Track? = null,
    val context: PlaybackContext? = null,
    @SerialName("currently_playing_type") val type: String? = null,
)

@Serializable
data class Paging<T>(
    val items: List<T> = emptyList(),
    val next: String? = null,
    val total: Int? = null,
)

@Serializable
data class Cursors(val after: String? = null)

@Serializable
data class CursorPaging<T>(
    val items: List<T> = emptyList(),
    val next: String? = null,
    val cursors: Cursors? = null,
)

@Serializable
data class FollowedArtists(val artists: CursorPaging<Artist>)

@Serializable
data class PlayHistory(val track: Track, @SerialName("played_at") val playedAt: String)

@Serializable
data class PlaylistTracksRef(val total: Int = 0)

@Serializable
data class Playlist(
    val id: String,
    val name: String,
    val uri: String = "",
    val images: List<SpotifyImage>? = null,
    val tracks: PlaylistTracksRef? = null,
    val owner: Owner? = null,
) {
    @Serializable
    data class Owner(@SerialName("display_name") val displayName: String? = null)
}

@Serializable
data class PlaylistItem(val track: Track? = null)

@Serializable
data class SavedTrack(val track: Track)

enum class TimeRange(val api: String, val label: String) {
    SHORT("short_term", "4 weeks"),
    MEDIUM("medium_term", "6 months"),
    LONG("long_term", "All time"),
}
