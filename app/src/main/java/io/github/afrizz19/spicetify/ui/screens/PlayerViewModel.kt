package io.github.afrizz19.spicetify.ui.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.afrizz19.spicetify.AppContainer
import io.github.afrizz19.spicetify.api.Playlist
import io.github.afrizz19.spicetify.api.SpotifyApiException
import io.github.afrizz19.spicetify.data.Bookmark
import io.github.afrizz19.spicetify.data.TrashItem
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.security.SecureRandom

class PlayerViewModel(private val c: AppContainer) : ViewModel() {
    val snapshot = c.monitor.snapshot
    val prefs = c.settings.prefs
    val loop = c.monitor.loop

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    private val _playlists = MutableStateFlow<List<Playlist>?>(null)
    val playlists: StateFlow<List<Playlist>?> = _playlists

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy

    private fun run(block: suspend () -> Unit) = viewModelScope.launch {
        try {
            block()
        } catch (e: SpotifyApiException) {
            _messages.emit(
                when {
                    e.needsPremium -> "Spotify only allows remote playback control for Premium accounts."
                    e.noActiveDevice -> "No active device. Start playing something in Spotify first."
                    else -> e.message ?: "Spotify error"
                }
            )
        } catch (e: Exception) {
            _messages.emit(e.message ?: e.toString())
        } finally {
            c.monitor.refresh()
        }
    }

    private val current get() = snapshot.value.state

    fun togglePlay() = run { if (current?.isPlaying == true) c.api.pause() else c.api.play() }
    fun next() = run { c.api.next() }
    fun previous() = run { c.api.previous() }
    fun seek(ms: Long) = run { c.api.seek(ms) }
    fun toggleShuffle() = run { c.api.shuffle(!(current?.shuffle ?: false)) }
    fun cycleRepeat() = run {
        c.api.repeat(
            when (current?.repeat) { "off" -> "context"; "context" -> "track"; else -> "off" }
        )
    }

    // --- Trash Bin ---
    fun trashTrack() = run {
        val t = current?.item ?: return@run
        c.settings.addTrash(TrashItem(t.uri, t.name, t.artistLine, TrashItem.Type.TRACK))
        _messages.emit("Trashed “${t.name}”")
        c.api.next()
    }

    fun trashArtist() = run {
        val a = current?.item?.artists?.firstOrNull() ?: return@run
        c.settings.addTrash(TrashItem(a.uri, a.name, "Artist", TrashItem.Type.ARTIST))
        _messages.emit("Trashed artist ${a.name}")
        c.api.next()
    }

    fun untrash(uri: String) = run { c.settings.removeTrash(uri) }

    // --- Bookmark ---
    fun bookmark(positionMs: Long) = run {
        val s = current ?: return@run
        val t = s.item ?: return@run
        c.settings.addBookmark(
            Bookmark(
                uri = t.uri, name = t.name, artist = t.artistLine, imageUrl = t.imageUrl,
                positionMs = positionMs, contextUri = s.context?.uri, createdAt = System.currentTimeMillis(),
            )
        )
        _messages.emit("Bookmarked at ${io.github.afrizz19.spicetify.ui.components.formatMs(positionMs)}")
    }

    fun playBookmark(b: Bookmark) = run {
        val ctx = b.contextUri
        val canOffset = ctx != null && (ctx.contains(":playlist:") || ctx.contains(":album:"))
        try {
            if (canOffset) c.api.play(contextUri = ctx, offsetUri = b.uri, positionMs = b.positionMs)
            else c.api.play(uris = listOf(b.uri), positionMs = b.positionMs)
        } catch (e: SpotifyApiException) {
            if (!canOffset || e.needsPremium || e.noActiveDevice) throw e
            c.api.play(uris = listOf(b.uri), positionMs = b.positionMs)
        }
    }

    fun removeBookmark(b: Bookmark) = run { c.settings.removeBookmark(b.createdAt) }

    // --- Shuffle+ ---
    fun loadPlaylists() = run {
        if (_playlists.value == null) _playlists.value = c.api.myPlaylists()
    }

    /** [playlist] null = Liked Songs. */
    fun shufflePlus(playlist: Playlist?) = run {
        _busy.value = true
        try {
            val uris = if (playlist == null) c.api.likedTrackUris() else c.api.playlistTrackUris(playlist.id)
            if (uris.isEmpty()) {
                _messages.emit("That playlist has no playable tracks.")
                return@run
            }
            val shuffled = uris.distinct().toMutableList().also { fisherYates(it) }
            runCatching { c.api.shuffle(false) }
            // Spotify rejects very large uri lists, so send the first 100 of the shuffled order.
            c.api.play(uris = shuffled.take(100))
            _messages.emit("Shuffle+: ${minOf(100, shuffled.size)} of ${shuffled.size} tracks queued in random order")
        } finally {
            _busy.value = false
        }
    }

    private fun fisherYates(list: MutableList<String>) {
        val rnd = SecureRandom()
        for (i in list.lastIndex downTo 1) {
            val j = rnd.nextInt(i + 1)
            val tmp = list[i]; list[i] = list[j]; list[j] = tmp
        }
    }

    // --- Loopy Loop ---
    fun loopStart(ms: Long) { current?.item?.uri?.let { c.monitor.setLoopStart(it, ms) } }
    fun loopEnd(ms: Long) = c.monitor.setLoopEnd(ms)
    fun clearLoop() = c.monitor.clearLoop()
}
