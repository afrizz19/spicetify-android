package io.github.afrizz19.spicetify.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.afrizz19.spicetify.AppContainer
import io.github.afrizz19.spicetify.api.Album
import io.github.afrizz19.spicetify.api.best
import io.github.afrizz19.spicetify.ui.components.Artwork
import io.github.afrizz19.spicetify.ui.components.EmptyState
import io.github.afrizz19.spicetify.ui.components.Loading
import io.github.afrizz19.spicetify.ui.components.appContainer
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.time.LocalDate

data class ReleasesUi(
    val loading: Boolean = true,
    val progress: Float = 0f,
    val error: String? = null,
    val releases: List<Album> = emptyList(),
    val days: Int = 30,
)

/** Port of Spicetify's "New Releases" custom app: recent releases from artists you follow. */
class NewReleasesViewModel(private val c: AppContainer) : ViewModel() {
    private val _ui = MutableStateFlow(ReleasesUi())
    val ui: StateFlow<ReleasesUi> = _ui

    init { load() }

    fun load() = viewModelScope.launch {
        val days = c.settings.current().newReleaseDays
        _ui.value = ReleasesUi(loading = true, days = days)
        try {
            val artists = c.api.followedArtists()
            val cutoff = LocalDate.now().minusDays(days.toLong())
            val gate = Semaphore(4)
            var done = 0
            val all = coroutineScope {
                artists.mapNotNull { it.id }.map { id ->
                    async {
                        gate.withPermit {
                            runCatching { c.api.artistReleases(id) }.getOrDefault(emptyList()).also {
                                done++
                                _ui.value = _ui.value.copy(progress = done / artists.size.toFloat())
                            }
                        }
                    }
                }.awaitAll().flatten()
            }
            val recent = all
                .filter { a -> releaseDate(a)?.let { !it.isBefore(cutoff) } == true }
                .distinctBy { it.id ?: it.uri }
                .sortedByDescending { releaseDate(it) }
            _ui.value = ReleasesUi(loading = false, releases = recent, days = days)
        } catch (e: Exception) {
            _ui.value = ReleasesUi(loading = false, error = e.message ?: e.toString(), days = days)
        }
    }

    private fun releaseDate(a: Album): LocalDate? {
        val d = a.releaseDate ?: return null
        return runCatching {
            when (a.releaseDatePrecision) {
                "year" -> LocalDate.parse("$d-01-01")
                "month" -> LocalDate.parse("$d-01")
                else -> LocalDate.parse(d)
            }
        }.getOrNull()
    }
}

@Composable
fun NewReleasesScreen(onOpenSettings: () -> Unit) {
    val c = appContainer()
    val prefs by c.settings.prefs.collectAsStateWithLifecycle()
    if (!prefs.loggedIn) {
        EmptyState(Icons.Filled.Link, "Connect Spotify", "Log in to see new music from artists you follow.", "Open settings", onOpenSettings)
        return
    }
    val vm: NewReleasesViewModel = viewModel { NewReleasesViewModel(c) }
    val ui by vm.ui.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current

    when {
        ui.loading && ui.progress == 0f -> Loading()
        ui.loading -> Column(Modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center) {
            Text("Checking artists you follow…", style = MaterialTheme.typography.titleMedium)
            LinearProgressIndicator(progress = { ui.progress }, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
        }
        ui.error != null -> EmptyState(Icons.Filled.ErrorOutline, "Couldn't load releases", ui.error, "Retry", { vm.load() })
        ui.releases.isEmpty() -> EmptyState(
            Icons.Filled.NewReleases, "No new releases",
            "Nothing from the artists you follow in the last ${ui.days} days.", "Refresh", { vm.load() },
        )
        else -> LazyVerticalGrid(
            columns = GridCells.Adaptive(150.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Last ${ui.days} days · ${ui.releases.size} releases", style = MaterialTheme.typography.labelLarge)
            }
            items(ui.releases, key = { it.id ?: it.uri }) { album ->
                Column(Modifier.clickable {
                    openSpotify(context, io.github.afrizz19.spicetify.api.Track(name = album.name, uri = album.uri))
                }) {
                    Artwork(album.images.best(), 150.dp, Modifier.fillMaxWidth().aspectRatio(1f), corner = 8.dp)
                    Text(
                        album.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp),
                    )
                    Text(
                        album.artists.joinToString(", ") { it.name }, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        "${album.albumType?.replaceFirstChar { it.uppercase() } ?: ""} · ${album.releaseDate ?: ""}",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
