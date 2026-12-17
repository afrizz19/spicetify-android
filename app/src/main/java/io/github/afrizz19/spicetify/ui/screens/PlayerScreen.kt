package io.github.afrizz19.spicetify.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import io.github.afrizz19.spicetify.api.Track
import io.github.afrizz19.spicetify.api.best
import io.github.afrizz19.spicetify.data.TrashItem
import io.github.afrizz19.spicetify.extensions.Extensions
import io.github.afrizz19.spicetify.theme.LocalSpice
import io.github.afrizz19.spicetify.ui.components.Artwork
import io.github.afrizz19.spicetify.ui.components.EmptyState
import io.github.afrizz19.spicetify.ui.components.Loading
import io.github.afrizz19.spicetify.ui.components.appContainer
import io.github.afrizz19.spicetify.ui.components.formatMs
import kotlinx.coroutines.delay

private enum class Sheet { NONE, SHUFFLE, BOOKMARKS, TRASH }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(snackbar: SnackbarHostState, onOpenSettings: () -> Unit) {
    val c = appContainer()
    val vm: PlayerViewModel = viewModel { PlayerViewModel(c) }
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val loop by vm.loop.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val ext = prefs.enabledExtensions
    var sheet by remember { mutableStateOf(Sheet.NONE) }

    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(snap.lastAction) { snap.lastAction?.let { snackbar.showSnackbar(it) } }
    KeepScreenOn(Extensions.KEEP_AWAKE in ext)

    if (!prefs.loggedIn) {
        EmptyState(
            Icons.Filled.Link, "Connect Spotify",
            "Spicetify for Android drives Spotify through its official Web API. Add your Client ID and log in to get started.",
            "Open settings", onOpenSettings,
        )
        return
    }
    val state = snap.state
    val track = state?.item
    if (track == null) {
        if (snap.loading) Loading() else EmptyState(
            Icons.Filled.Speaker, "Nothing playing",
            snap.error ?: "Start playing something in the Spotify app and it will show up here.",
            "Open Spotify", { openSpotify(context, null) },
        )
        return
    }

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(250) } }
    val progress = snap.progressAt(now)
    val fullApp = Extensions.FULL_APP_DISPLAY in ext

    Box(Modifier.fillMaxSize()) {
        if (fullApp && track.imageUrl != null) {
            AsyncImage(
                model = track.imageUrl, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(60.dp),
            )
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(
                            MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
                            MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
                        )
                    )
                )
            )
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Artwork(
                track.imageUrl, size = 320.dp, corner = 12.dp,
                modifier = Modifier.widthIn(max = 420.dp).fillMaxWidth().aspectRatio(1f),
            )
            Spacer(Modifier.height(24.dp))
            Text(
                track.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(),
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (track.explicit) {
                    Text(
                        "E", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.background,
                        modifier = Modifier.clip(RoundedCornerShape(2.dp))
                            .background(MaterialTheme.colorScheme.onSurfaceVariant).padding(horizontal = 4.dp),
                    )
                    Spacer(Modifier.size(6.dp))
                }
                Text(
                    track.artistLine.ifBlank { track.album?.name.orEmpty() },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(12.dp))
            Seekbar(progress, track.durationMs, loop?.takeIf { it.trackUri == track.uri }?.let { it.startMs to it.endMs }, vm::seek)
            Controls(
                isPlaying = state.isPlaying, shuffle = state.shuffle, repeat = state.repeat,
                onPrev = vm::previous, onToggle = vm::togglePlay, onNext = vm::next,
                onShuffle = vm::toggleShuffle, onRepeat = vm::cycleRepeat,
            )
            Spacer(Modifier.height(12.dp))
            ExtensionChips(
                enabled = ext,
                looping = loop?.trackUri == track.uri,
                loopHasEnd = loop?.endMs != null,
                onTrashTrack = vm::trashTrack,
                onTrashArtist = vm::trashArtist,
                onTrashList = { sheet = Sheet.TRASH },
                onBookmark = { vm.bookmark(progress) },
                onBookmarks = { sheet = Sheet.BOOKMARKS },
                onShufflePlus = { vm.loadPlaylists(); sheet = Sheet.SHUFFLE },
                onLoop = {
                    when {
                        loop?.trackUri != track.uri -> vm.loopStart(progress)
                        loop?.endMs == null -> vm.loopEnd(progress)
                        else -> vm.clearLoop()
                    }
                },
                onOpen = { openSpotify(context, track) },
            )
            Spacer(Modifier.height(16.dp))
            state.device?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Speaker, null, Modifier.size(16.dp), tint = LocalSpice.current.navActive)
                    Spacer(Modifier.size(6.dp))
                    Text(
                        "Playing on ${it.name}", style = MaterialTheme.typography.labelMedium,
                        color = LocalSpice.current.navActive,
                    )
                }
            }
        }
    }

    if (sheet != Sheet.NONE) {
        ModalBottomSheet(onDismissRequest = { sheet = Sheet.NONE }) {
            when (sheet) {
                Sheet.SHUFFLE -> ShufflePlusSheet(vm) { sheet = Sheet.NONE }
                Sheet.BOOKMARKS -> BookmarksSheet(vm, prefs.bookmarks) { sheet = Sheet.NONE }
                Sheet.TRASH -> TrashSheet(prefs.trash, vm::untrash)
                Sheet.NONE -> Unit
            }
        }
    }
}

@Composable
private fun Seekbar(progress: Long, duration: Long, loop: Pair<Long, Long?>?, onSeek: (Long) -> Unit) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val spice = LocalSpice.current
    val value = if (dragging) dragValue else if (duration > 0) progress.toFloat() / duration else 0f
    Slider(
        value = value.coerceIn(0f, 1f),
        onValueChange = { dragging = true; dragValue = it },
        onValueChangeFinished = { dragging = false; onSeek((dragValue * duration).toLong()) },
        colors = SliderDefaults.colors(
            thumbColor = spice.playbackBar, activeTrackColor = spice.playbackBar,
            inactiveTrackColor = spice.buttonDisabled,
        ),
    )
    Row(Modifier.fillMaxWidth()) {
        val shown = if (dragging) (dragValue * duration).toLong() else progress
        Text(formatMs(shown), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.weight(1f))
        if (loop != null) {
            Text(
                "Loop ${formatMs(loop.first)} → ${loop.second?.let(::formatMs) ?: "…"}",
                style = MaterialTheme.typography.labelSmall, color = spice.playbackBar,
            )
            Spacer(Modifier.weight(1f))
        }
        Text(formatMs(duration), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Controls(
    isPlaying: Boolean, shuffle: Boolean, repeat: String,
    onPrev: () -> Unit, onToggle: () -> Unit, onNext: () -> Unit, onShuffle: () -> Unit, onRepeat: () -> Unit,
) {
    val spice = LocalSpice.current
    Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onShuffle) {
            Icon(Icons.Filled.Shuffle, "Shuffle", tint = if (shuffle) spice.buttonActive else spice.subtext)
        }
        IconButton(onClick = onPrev, Modifier.size(56.dp)) { Icon(Icons.Filled.SkipPrevious, "Previous", Modifier.size(36.dp)) }
        FilledIconButton(
            onClick = onToggle, modifier = Modifier.size(72.dp), shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(containerColor = spice.playButton),
        ) {
            Icon(if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Play/pause", Modifier.size(40.dp))
        }
        IconButton(onClick = onNext, Modifier.size(56.dp)) { Icon(Icons.Filled.SkipNext, "Next", Modifier.size(36.dp)) }
        IconButton(onClick = onRepeat) {
            Icon(
                if (repeat == "track") Icons.Filled.RepeatOne else Icons.Filled.Repeat, "Repeat",
                tint = if (repeat != "off") spice.buttonActive else spice.subtext,
            )
        }
    }
}

@Composable
private fun ExtensionChips(
    enabled: Set<String>, looping: Boolean, loopHasEnd: Boolean,
    onTrashTrack: () -> Unit, onTrashArtist: () -> Unit, onTrashList: () -> Unit,
    onBookmark: () -> Unit, onBookmarks: () -> Unit, onShufflePlus: () -> Unit, onLoop: () -> Unit, onOpen: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (Extensions.TRASH_BIN in enabled) {
            AssistChip(onClick = onTrashTrack, label = { Text("Trash song") }, leadingIcon = { Icon(Icons.Filled.Delete, null) })
            AssistChip(onClick = onTrashArtist, label = { Text("Trash artist") }, leadingIcon = { Icon(Icons.Filled.PersonOff, null) })
            AssistChip(onClick = onTrashList, label = { Text("Trash bin") }, leadingIcon = { Icon(Icons.Filled.DeleteSweep, null) })
        }
        if (Extensions.BOOKMARK in enabled) {
            AssistChip(onClick = onBookmark, label = { Text("Bookmark") }, leadingIcon = { Icon(Icons.Filled.BookmarkAdd, null) })
            AssistChip(onClick = onBookmarks, label = { Text("Bookmarks") }, leadingIcon = { Icon(Icons.Filled.Bookmark, null) })
        }
        if (Extensions.SHUFFLE_PLUS in enabled) {
            AssistChip(onClick = onShufflePlus, label = { Text("Shuffle+") }, leadingIcon = { Icon(Icons.Filled.Shuffle, null) })
        }
        if (Extensions.LOOPY_LOOP in enabled) {
            val label = when { !looping -> "Set loop start"; !loopHasEnd -> "Set loop end"; else -> "Clear loop" }
            AssistChip(onClick = onLoop, label = { Text(label) }, leadingIcon = { Icon(Icons.Filled.Repeat, null) })
        }
        AssistChip(onClick = onOpen, label = { Text("Open in Spotify") }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, null) })
    }
}

@Composable
private fun ShufflePlusSheet(vm: PlayerViewModel, close: () -> Unit) {
    val playlists by vm.playlists.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    Column(Modifier.padding(bottom = 24.dp)) {
        Text("Shuffle+", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp))
        Text(
            "Pick something to truly shuffle.", style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp))
        LazyColumn(Modifier.fillMaxWidth().height(420.dp)) {
            item {
                ListItem(
                    headlineContent = { Text("Liked Songs") },
                    leadingContent = { Icon(Icons.Filled.Favorite, null, tint = MaterialTheme.colorScheme.primary) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable(enabled = !busy) { vm.shufflePlus(null); close() },
                )
            }
            val list = playlists
            if (list == null) item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(16.dp)) }
            else items(list, key = { it.id }) { p ->
                ListItem(
                    headlineContent = { Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text(listOfNotNull(p.owner?.displayName, p.tracks?.total?.let { "$it tracks" }).joinToString(" · ")) },
                    leadingContent = { Artwork(p.images.best(), 48.dp) },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable(enabled = !busy) { vm.shufflePlus(p); close() },
                )
            }
        }
    }
}

@Composable
private fun BookmarksSheet(vm: PlayerViewModel, bookmarks: List<io.github.afrizz19.spicetify.data.Bookmark>, close: () -> Unit) {
    Column(Modifier.padding(bottom = 24.dp)) {
        Text("Bookmarks", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp))
        if (bookmarks.isEmpty()) {
            Text("No bookmarks yet.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(Modifier.fillMaxWidth().height(420.dp)) {
            items(bookmarks, key = { it.createdAt }) { b ->
                ListItem(
                    headlineContent = { Text(b.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    supportingContent = { Text("${b.artist} · ${formatMs(b.positionMs)}", maxLines = 1) },
                    leadingContent = { Artwork(b.imageUrl, 48.dp) },
                    trailingContent = { IconButton(onClick = { vm.removeBookmark(b) }) { Icon(Icons.Filled.Close, "Remove") } },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    modifier = Modifier.clickable { vm.playBookmark(b); close() },
                )
            }
        }
    }
}

@Composable
private fun TrashSheet(trash: List<TrashItem>, onRemove: (String) -> Unit) {
    Column(Modifier.padding(bottom = 24.dp)) {
        Text("Trash bin", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 16.dp))
        if (trash.isEmpty()) {
            Text("Nothing in the trash.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(Modifier.fillMaxWidth().height(420.dp)) {
            items(trash, key = { it.uri }) { t ->
                ListItem(
                    headlineContent = { Text(t.name) },
                    supportingContent = { Text(t.subtitle) },
                    leadingContent = {
                        Icon(if (t.type == TrashItem.Type.ARTIST) Icons.Filled.PersonOff else Icons.AutoMirrored.Filled.QueueMusic, null)
                    },
                    trailingContent = { IconButton(onClick = { onRemove(t.uri) }) { Icon(Icons.Filled.Close, "Restore") } },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
        }
    }
}

@Composable
fun KeepScreenOn(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(on) {
        view.keepScreenOn = on
        onDispose { view.keepScreenOn = false }
    }
}

fun openSpotify(context: Context, track: Track?) {
    val pm = context.packageManager
    val intent = when {
        track != null && track.uri.isNotBlank() ->
            Intent(Intent.ACTION_VIEW, Uri.parse(track.uri)).putExtra(
                Intent.EXTRA_REFERRER, Uri.parse("android-app://${context.packageName}")
            )
        else -> pm.getLaunchIntentForPackage("com.spotify.music")
    } ?: Intent(Intent.ACTION_VIEW, Uri.parse("https://open.spotify.com"))
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }.onFailure {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://open.spotify.com")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
