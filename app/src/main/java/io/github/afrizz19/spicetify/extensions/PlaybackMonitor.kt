package io.github.afrizz19.spicetify.extensions

import io.github.afrizz19.spicetify.api.PlaybackState
import io.github.afrizz19.spicetify.api.SpotifyApi
import io.github.afrizz19.spicetify.api.SpotifyApiException
import io.github.afrizz19.spicetify.data.SettingsStore
import io.github.afrizz19.spicetify.data.TrashItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.withTimeoutOrNull

data class PlayerSnapshot(
    val state: PlaybackState? = null,
    val fetchedAt: Long = 0,
    val loading: Boolean = true,
    val error: String? = null,
    val lastAction: String? = null,
) {
    /** Progress interpolated to [now], so the UI can animate between polls. */
    fun progressAt(now: Long): Long {
        val s = state ?: return 0
        val base = s.progressMs ?: 0
        val dur = s.item?.durationMs ?: 0
        val p = if (s.isPlaying) base + (now - fetchedAt) else base
        return if (dur > 0) p.coerceIn(0, dur) else p
    }
}

/** A/B points for Loopy Loop, tied to one track. */
data class LoopRange(val trackUri: String, val startMs: Long, val endMs: Long?)

/**
 * Polls the Spotify player and runs the background extensions (Trash Bin, Auto Skip
 * Explicit, Loopy Loop). It only polls while someone is observing [snapshot]: the UI,
 * or [ExtensionService] when background mode is on.
 */
class PlaybackMonitor(
    private val api: SpotifyApi,
    private val settings: SettingsStore,
    scope: CoroutineScope,
) {
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private var lastHandledUri: String? = null
    private var lastAction: String? = null

    private val _loop = MutableStateFlow<LoopRange?>(null)
    val loop: StateFlow<LoopRange?> = _loop.asStateFlow()

    val snapshot: StateFlow<PlayerSnapshot> = flow {
        var current = PlayerSnapshot()
        while (true) {
            val prefs = settings.current()
            if (!prefs.loggedIn) {
                current = PlayerSnapshot(loading = false)
                emit(current)
                withTimeoutOrNull(5_000) { wake.receive() }
                continue
            }
            current = try {
                val state = api.playbackState()
                PlayerSnapshot(state, System.currentTimeMillis(), loading = false, lastAction = lastAction)
            } catch (e: Exception) {
                current.copy(loading = false, error = e.message ?: e.toString())
            }
            emit(current)

            val acted = runHooks(current)
            if (acted) {
                delay(800)
                continue
            }
            withTimeoutOrNull(prefs.pollSeconds * 1000L) { wake.receive() }
        }
    }.stateIn(scope, SharingStarted.WhileSubscribed(3_000), PlayerSnapshot())

    fun refresh() {
        wake.trySend(Unit)
    }

    fun setLoopStart(uri: String, ms: Long) { _loop.value = LoopRange(uri, ms, null) }
    fun setLoopEnd(ms: Long) {
        _loop.value = _loop.value?.let { if (ms > it.startMs) it.copy(endMs = ms) else it }
    }
    fun clearLoop() { _loop.value = null }

    /** Returns true if it changed playback (so we should re-poll soon). */
    private suspend fun runHooks(snap: PlayerSnapshot): Boolean {
        val state = snap.state ?: return false
        val track = state.item ?: return false
        val prefs = settings.current()
        val enabled = prefs.enabledExtensions

        // Loopy Loop runs on every tick, not just on track change.
        val loop = _loop.value
        if (Extensions.LOOPY_LOOP in enabled && loop != null) {
            if (loop.trackUri != track.uri) {
                _loop.value = null
            } else if (loop.endMs != null && state.isPlaying && (state.progressMs ?: 0) >= loop.endMs) {
                return act("Loopy Loop: back to start") { api.seek(loop.startMs) }
            }
        }

        if (track.uri == lastHandledUri) return false
        lastHandledUri = track.uri

        if (Extensions.TRASH_BIN in enabled && prefs.trash.isNotEmpty()) {
            val trashed = prefs.trash.firstOrNull { item ->
                when (item.type) {
                    TrashItem.Type.TRACK -> item.uri == track.uri
                    TrashItem.Type.ARTIST -> track.artists.any { it.uri == item.uri }
                }
            }
            if (trashed != null) return act("Trash Bin skipped ${track.name}") { api.next() }
        }
        if (Extensions.AUTO_SKIP_EXPLICIT in enabled && track.explicit) {
            return act("Skipped explicit: ${track.name}") { api.next() }
        }
        return false
    }

    private suspend fun act(label: String, block: suspend () -> Unit): Boolean = try {
        block()
        lastAction = label
        lastHandledUri = null
        true
    } catch (e: SpotifyApiException) {
        lastAction = if (e.needsPremium) "$label failed: Spotify Premium is required" else "$label failed: ${e.message}"
        false
    }
}
