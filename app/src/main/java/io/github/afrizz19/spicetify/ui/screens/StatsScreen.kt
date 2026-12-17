package io.github.afrizz19.spicetify.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.afrizz19.spicetify.AppContainer
import io.github.afrizz19.spicetify.api.Artist
import io.github.afrizz19.spicetify.api.PlayHistory
import io.github.afrizz19.spicetify.api.TimeRange
import io.github.afrizz19.spicetify.api.Track
import io.github.afrizz19.spicetify.api.best
import io.github.afrizz19.spicetify.api.smallest
import io.github.afrizz19.spicetify.theme.LocalSpice
import io.github.afrizz19.spicetify.ui.components.Artwork
import io.github.afrizz19.spicetify.ui.components.EmptyState
import io.github.afrizz19.spicetify.ui.components.Loading
import io.github.afrizz19.spicetify.ui.components.appContainer
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

enum class StatsTab(val label: String) { TRACKS("Top tracks"), ARTISTS("Top artists"), GENRES("Top genres"), RECENT("Recently played") }

data class StatsData(
    val tracks: List<Track> = emptyList(),
    val artists: List<Artist> = emptyList(),
    val genres: List<Pair<String, Int>> = emptyList(),
    val recent: List<PlayHistory> = emptyList(),
)

data class StatsUi(
    val tab: StatsTab = StatsTab.TRACKS,
    val range: TimeRange = TimeRange.SHORT,
    val loading: Boolean = true,
    val error: String? = null,
    val data: StatsData = StatsData(),
)

class StatsViewModel(private val c: AppContainer) : ViewModel() {
    private val _ui = MutableStateFlow(StatsUi())
    val ui: StateFlow<StatsUi> = _ui
    private val cache = mutableMapOf<TimeRange, StatsData>()

    init { load() }

    fun select(tab: StatsTab) { _ui.value = _ui.value.copy(tab = tab) }
    fun range(r: TimeRange) { _ui.value = _ui.value.copy(range = r); load() }

    fun load() = viewModelScope.launch {
        val range = _ui.value.range
        cache[range]?.let { _ui.value = _ui.value.copy(loading = false, error = null, data = it); return@launch }
        _ui.value = _ui.value.copy(loading = true, error = null)
        try {
            val tracks = async { c.api.topTracks(range) }
            val artists = async { c.api.topArtists(range) }
            val recent = async { runCatching { c.api.recentlyPlayed() }.getOrDefault(emptyList()) }
            val a = artists.await()
            // Weight genres by rank so your #1 artist counts more than your #50.
            val genres = a.withIndex()
                .flatMap { (i, artist) -> artist.genres.map { it to (a.size - i) } }
                .groupBy({ it.first }, { it.second })
                .mapValues { it.value.sum() }
                .toList().sortedByDescending { it.second }.take(30)
            val data = StatsData(tracks.await(), a, genres, recent.await())
            cache[range] = data
            _ui.value = _ui.value.copy(loading = false, data = data)
        } catch (e: Exception) {
            _ui.value = _ui.value.copy(loading = false, error = e.message ?: e.toString())
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(onOpenSettings: () -> Unit) {
    val c = appContainer()
    val prefs by c.settings.prefs.collectAsStateWithLifecycle()
    if (!prefs.loggedIn) {
        EmptyState(Icons.Filled.Link, "Connect Spotify", "Log in to see your listening stats.", "Open settings", onOpenSettings)
        return
    }
    val vm: StatsViewModel = viewModel { StatsViewModel(c) }
    val ui by vm.ui.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize()) {
        PrimaryScrollableTabRow(selectedTabIndex = ui.tab.ordinal, edgePadding = 8.dp) {
            StatsTab.entries.forEach { t ->
                Tab(selected = ui.tab == t, onClick = { vm.select(t) }, text = { Text(t.label) })
            }
        }
        if (ui.tab != StatsTab.RECENT) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                TimeRange.entries.forEachIndexed { i, r ->
                    SegmentedButton(
                        selected = ui.range == r, onClick = { vm.range(r) },
                        shape = SegmentedButtonDefaults.itemShape(i, TimeRange.entries.size),
                    ) { Text(r.label) }
                }
            }
        }
        when {
            ui.loading -> Loading()
            ui.error != null -> EmptyState(Icons.Filled.ErrorOutline, "Couldn't load stats", ui.error, "Retry", { vm.load() })
            else -> when (ui.tab) {
                StatsTab.TRACKS -> TrackList(ui.data.tracks)
                StatsTab.ARTISTS -> ArtistList(ui.data.artists)
                StatsTab.GENRES -> GenreList(ui.data.genres)
                StatsTab.RECENT -> RecentList(ui.data.recent)
            }
        }
    }
}

private val transparent @Composable get() = ListItemDefaults.colors(containerColor = Color.Transparent)

@Composable
private fun Rank(i: Int) = Text(
    "${i + 1}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(28.dp),
)

@Composable
private fun TrackList(tracks: List<Track>) {
    if (tracks.isEmpty()) return EmptyState(Icons.Filled.BarChart, "Not enough data yet", "Listen to more music and check back.")
    LazyColumn(Modifier.fillMaxSize()) {
        itemsIndexed(tracks, key = { i, t -> "$i${t.uri}" }) { i, t ->
            ListItem(
                leadingContent = { Row(verticalAlignment = Alignment.CenterVertically) { Rank(i); Artwork(t.album?.images.smallest(), 48.dp) } },
                headlineContent = { Text(t.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = { Text(t.artistLine, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                colors = transparent,
            )
        }
    }
}

@Composable
private fun ArtistList(artists: List<Artist>) {
    if (artists.isEmpty()) return EmptyState(Icons.Filled.BarChart, "Not enough data yet", "Listen to more music and check back.")
    LazyColumn(Modifier.fillMaxSize()) {
        itemsIndexed(artists, key = { i, a -> "$i${a.uri}" }) { i, a ->
            ListItem(
                leadingContent = { Row(verticalAlignment = Alignment.CenterVertically) { Rank(i); Artwork(a.images.best(), 48.dp, circle = true) } },
                headlineContent = { Text(a.name) },
                supportingContent = { if (a.genres.isNotEmpty()) Text(a.genres.take(3).joinToString(", "), maxLines = 1) },
                colors = transparent,
            )
        }
    }
}

@Composable
private fun GenreList(genres: List<Pair<String, Int>>) {
    if (genres.isEmpty()) return EmptyState(Icons.Filled.BarChart, "No genre data", "Spotify didn't return genres for your top artists.")
    val max = genres.first().second.toFloat()
    val spice = LocalSpice.current
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        itemsIndexed(genres) { i, (genre, score) ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Rank(i)
                Box(Modifier.weight(1f).height(32.dp).clip(RoundedCornerShape(6.dp)).background(spice.card)) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(score / max).background(spice.button.copy(alpha = 0.55f)))
                    Text(
                        genre.replaceFirstChar { it.uppercase() }, maxLines = 1,
                        modifier = Modifier.align(Alignment.CenterStart).padding(horizontal = 10.dp),
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentList(recent: List<PlayHistory>) {
    if (recent.isEmpty()) return EmptyState(Icons.Filled.BarChart, "Nothing here", "Recently played tracks will show up here.")
    val now = Instant.now()
    LazyColumn(Modifier.fillMaxSize()) {
        itemsIndexed(recent, key = { i, h -> "$i${h.playedAt}" }) { _, h ->
            ListItem(
                leadingContent = { Artwork(h.track.album?.images.smallest(), 48.dp) },
                headlineContent = { Text(h.track.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                supportingContent = { Text(h.track.artistLine, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                trailingContent = { Text(ago(h.playedAt, now), style = MaterialTheme.typography.labelSmall) },
                colors = transparent,
            )
        }
    }
    Spacer(Modifier.height(0.dp))
}

private fun ago(iso: String, now: Instant): String {
    val t = runCatching { Instant.parse(iso) }.getOrNull() ?: return ""
    val d = Duration.between(t, now)
    return when {
        d.toMinutes() < 1 -> "now"
        d.toMinutes() < 60 -> "${d.toMinutes()}m"
        d.toHours() < 24 -> "${d.toHours()}h"
        else -> "${d.toDays()}d"
    }
}
