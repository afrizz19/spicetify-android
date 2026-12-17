package io.github.afrizz19.spicetify.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.afrizz19.spicetify.extensions.Extensions
import io.github.afrizz19.spicetify.lyrics.Lrc
import io.github.afrizz19.spicetify.lyrics.Lyrics
import io.github.afrizz19.spicetify.theme.LocalSpice
import io.github.afrizz19.spicetify.ui.components.Artwork
import io.github.afrizz19.spicetify.ui.components.EmptyState
import io.github.afrizz19.spicetify.ui.components.Loading
import io.github.afrizz19.spicetify.ui.components.appContainer
import kotlinx.coroutines.delay

@Composable
fun LyricsScreen(onOpenSettings: () -> Unit) {
    val c = appContainer()
    val vm: PlayerViewModel = viewModel { PlayerViewModel(c) }
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    KeepScreenOn(Extensions.KEEP_AWAKE in prefs.enabledExtensions)

    if (!prefs.loggedIn) {
        EmptyState(Icons.Filled.Link, "Connect Spotify", "Log in to see lyrics for what you're playing.", "Open settings", onOpenSettings)
        return
    }
    val track = snap.state?.item
    if (track == null) {
        if (snap.loading) Loading() else EmptyState(Icons.Filled.Speaker, "Nothing playing", "Lyrics appear here for the current song.")
        return
    }

    val lyrics by produceState<Lyrics?>(null, track.uri) {
        value = null
        value = c.lyrics.lyricsFor(track)
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Artwork(track.imageUrl, 48.dp)
            Spacer(Modifier.size(12.dp))
            Column {
                Text(track.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(track.artistLine, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        when (val l = lyrics) {
            null -> Loading()
            Lyrics.NotFound -> EmptyState(Icons.AutoMirrored.Filled.Notes, "No lyrics found", "LRCLIB doesn't have lyrics for this track yet.")
            Lyrics.Instrumental -> EmptyState(Icons.Filled.MusicOff, "Instrumental", "♪ No lyrics, just vibes ♪")
            is Lyrics.Plain -> Text(
                l.text,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            )
            is Lyrics.Synced -> SyncedLyrics(l, snapProgress = { snap.progressAt(it) }, onSeek = vm::seek)
        }
    }
}

@Composable
private fun SyncedLyrics(lyrics: Lyrics.Synced, snapProgress: (Long) -> Long, onSeek: (Long) -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(100) } }
    val active = Lrc.activeIndex(lyrics.lines, snapProgress(now) + 250)
    val listState = rememberLazyListState()
    var userScrolledAt by remember { mutableStateOf(0L) }

    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) userScrolledAt = System.currentTimeMillis()
    }
    LaunchedEffect(active) {
        // Don't fight the user: pause auto-scroll for 3s after a manual scroll.
        if (active >= 0 && System.currentTimeMillis() - userScrolledAt > 3_000 && !listState.isScrollInProgress) {
            listState.animateScrollToItem((active - 2).coerceAtLeast(0))
        }
    }
    val spice = LocalSpice.current
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 48.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        itemsIndexed(lyrics.lines) { i, line ->
            val color by animateColorAsState(
                when {
                    i == active -> spice.text
                    i < active -> spice.subtext.copy(alpha = 0.7f)
                    else -> spice.subtext.copy(alpha = 0.45f)
                },
                label = "lyric",
            )
            Text(
                line.text.ifBlank { "♪" },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = color,
                modifier = Modifier.fillMaxWidth().clickable { onSeek(line.timeMs) },
            )
        }
    }
}
