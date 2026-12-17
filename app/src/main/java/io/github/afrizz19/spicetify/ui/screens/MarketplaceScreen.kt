package io.github.afrizz19.spicetify.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.NewReleases
import coil.compose.AsyncImage
import io.github.afrizz19.spicetify.AppContainer
import io.github.afrizz19.spicetify.data.AppPrefs
import io.github.afrizz19.spicetify.data.InstalledTheme
import io.github.afrizz19.spicetify.extensions.ExtensionService
import io.github.afrizz19.spicetify.extensions.Extensions
import io.github.afrizz19.spicetify.marketplace.CommunityItem
import io.github.afrizz19.spicetify.marketplace.RepoTopic
import io.github.afrizz19.spicetify.marketplace.SortMode
import io.github.afrizz19.spicetify.theme.ColorIni
import io.github.afrizz19.spicetify.theme.SpiceScheme
import io.github.afrizz19.spicetify.ui.components.SchemeSwatches
import io.github.afrizz19.spicetify.ui.components.appContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One community feed (themes, extensions or apps), loaded page by page like the desktop Marketplace. */
data class FeedState(
    val items: List<CommunityItem> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    val nextPage: Int? = 1,
    val totalRepos: Int = 0,
) {
    val started: Boolean get() = items.isNotEmpty() || loading || error != null || nextPage == null
}

data class MarketUi(
    val sort: SortMode = SortMode.STARS,
    val feeds: Map<RepoTopic, FeedState> = RepoTopic.entries.associateWith { FeedState() },
    val installing: Set<String> = emptySet(),
)

class MarketplaceViewModel(private val c: AppContainer) : ViewModel() {
    private val _ui = MutableStateFlow(MarketUi())
    val ui: StateFlow<MarketUi> = _ui
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages
    val prefs = c.settings.prefs
    private val jobs = mutableMapOf<RepoTopic, Job>()

    private fun feed(t: RepoTopic) = _ui.value.feeds.getValue(t)
    private fun setFeed(t: RepoTopic, f: (FeedState) -> FeedState) =
        _ui.update { it.copy(feeds = it.feeds + (t to f(it.feeds.getValue(t)))) }

    fun ensureStarted(t: RepoTopic) { if (!feed(t).started) loadMore(t) }

    fun loadMore(t: RepoTopic) {
        val state = feed(t)
        val page = state.nextPage ?: return
        if (jobs[t]?.isActive == true) return
        val sort = _ui.value.sort
        jobs[t] = viewModelScope.launch {
            setFeed(t) { it.copy(loading = true, error = null) }
            try {
                val result = c.marketplace.page(t, page, sort)
                setFeed(t) {
                    it.copy(
                        items = (it.items + result.items).distinctBy { i -> i.id },
                        loading = false, nextPage = result.nextPage, totalRepos = result.totalRepos,
                    )
                }
            } catch (e: Exception) {
                setFeed(t) { it.copy(loading = false, error = e.message ?: e.toString()) }
            }
        }
    }

    fun setSort(sort: SortMode) {
        if (sort == _ui.value.sort) return
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        _ui.update { MarketUi(sort = sort, installing = it.installing) }
    }

    fun install(item: CommunityItem) = viewModelScope.launch {
        _ui.update { it.copy(installing = it.installing + item.id) }
        try {
            val theme = c.marketplace.download(item)
            c.settings.installTheme(theme)
            c.settings.setActiveTheme(theme.id, null)
            _messages.emit("Installed ${item.title}")
        } catch (e: Exception) {
            _messages.emit(e.message ?: e.toString())
        } finally {
            _ui.update { it.copy(installing = it.installing - item.id) }
        }
    }

    fun apply(themeId: String, scheme: String?) = viewModelScope.launch { c.settings.setActiveTheme(themeId, scheme) }
    fun uninstall(id: String) = viewModelScope.launch { c.settings.uninstallTheme(id) }

    fun importText(name: String, text: String, source: String? = null) = viewModelScope.launch {
        val schemes = ColorIni.parse(text)
        if (schemes.isEmpty()) {
            _messages.emit("No colour schemes found. A color.ini needs [SchemeName] sections with key = hex lines.")
            return@launch
        }
        val theme = InstalledTheme(
            id = "local:${name.lowercase()}:${System.currentTimeMillis()}",
            name = name.ifBlank { "Custom" },
            author = "Imported",
            colorIni = ColorIni.write(schemes),
            source = source,
        )
        c.settings.installTheme(theme)
        c.settings.setActiveTheme(theme.id, null)
        _messages.emit("Imported ${theme.name} (${schemes.size} scheme${if (schemes.size == 1) "" else "s"})")
    }

    fun importUrl(url: String) = viewModelScope.launch {
        try {
            val theme = c.marketplace.downloadFromUrl(url.trim())
            c.settings.installTheme(theme)
            c.settings.setActiveTheme(theme.id, null)
            _messages.emit("Imported ${theme.name}")
        } catch (e: Exception) {
            _messages.emit(e.message ?: e.toString())
        }
    }

    fun setExtension(id: String, on: Boolean) = viewModelScope.launch { c.settings.setExtensionEnabled(id, on) }
}

private enum class MarketTab(val label: String) {
    THEMES("Themes"), EXTENSIONS("Extensions"), APPS("Apps"), INSTALLED("Installed")
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun MarketplaceScreen(snackbar: SnackbarHostState) {
    val c = appContainer()
    val vm: MarketplaceViewModel = viewModel { MarketplaceViewModel(c) }
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(MarketTab.THEMES) }
    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(it) } }

    Column(Modifier.fillMaxSize()) {
        PrimaryScrollableTabRow(selectedTabIndex = tab.ordinal, edgePadding = 8.dp) {
            MarketTab.entries.forEach { t -> Tab(selected = tab == t, onClick = { tab = t }, text = { Text(t.label) }) }
        }
        when (tab) {
            MarketTab.THEMES -> CommunityFeed(vm, prefs, RepoTopic.THEMES)
            MarketTab.EXTENSIONS -> CommunityFeed(vm, prefs, RepoTopic.EXTENSIONS)
            MarketTab.APPS -> CommunityFeed(vm, prefs, RepoTopic.APPS)
            MarketTab.INSTALLED -> InstalledTab(vm, prefs)
        }
    }
}

/**
 * One marketplace tab. Themes are installable (their colour schemes); community extensions and apps
 * are JavaScript for desktop Spotify, so they're listed for discovery with a link to their repo, below
 * the native Android extensions/apps.
 */
@Composable
private fun CommunityFeed(vm: MarketplaceViewModel, prefs: AppPrefs, topic: RepoTopic) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    val feed = ui.feeds.getValue(topic)
    val context = LocalContext.current
    var query by rememberSaveable(topic) { mutableStateOf("") }
    var androidOnly by rememberSaveable { mutableStateOf(true) }
    LaunchedEffect(topic, ui.sort) { vm.ensureStarted(topic) }

    val installedIds = prefs.installedThemes.map { it.id }.toSet()
    val shown = feed.items.filter { item ->
        (topic != RepoTopic.THEMES || !androidOnly || item.androidCompatible) &&
            (query.isBlank() || item.title.contains(query, true) || item.description.contains(query, true) ||
                item.authors.any { it.contains(query, true) } || item.tags.any { it.contains(query, true) })
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        when (topic) {
            RepoTopic.EXTENSIONS -> nativeExtensions(vm, prefs, context)
            RepoTopic.APPS -> builtInApps()
            RepoTopic.THEMES -> Unit
        }
        item(key = "controls") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (topic != RepoTopic.THEMES) {
                    Text("From the Spicetify community", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        "These are JavaScript ${if (topic == RepoTopic.APPS) "custom apps" else "extensions"} for desktop Spotify " +
                            "and can't run inside the Android app. They're listed so you can browse them like on desktop.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    placeholder = { Text("Search ${if (topic == RepoTopic.THEMES) "themes" else "loaded items"}") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SortMode.entries.forEach { s ->
                        FilterChip(selected = ui.sort == s, onClick = { vm.setSort(s) }, label = { Text(s.label) })
                    }
                    if (topic == RepoTopic.THEMES) {
                        FilterChip(selected = androidOnly, onClick = { androidOnly = !androidOnly }, label = { Text("Works on Android") })
                    }
                }
                if (feed.totalRepos > 0) {
                    Text(
                        "${feed.items.size} loaded from ${feed.totalRepos} repos tagged “${topic.topic}” on GitHub" +
                            if (topic == RepoTopic.THEMES && androidOnly) " · ${shown.size} have colour schemes" else "",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        items(shown, key = { it.id }) { item ->
            CommunityCard(
                item = item,
                installed = item.id in installedIds,
                active = prefs.activeThemeId == item.id,
                installing = item.id in ui.installing,
                onInstall = { vm.install(item) },
                onApply = { vm.apply(item.id, null) },
                onOpen = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.repoUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                },
            )
        }
        item(key = "footer") {
            Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                when {
                    feed.loading -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Text(
                            "Reading manifests…", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                    feed.error != null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(feed.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { vm.loadMore(topic) }) { Text("Retry") }
                    }
                    feed.nextPage != null -> {
                        // Keep loading automatically when the end is reached, like desktop's infinite scroll.
                        LaunchedEffect(feed.items.size, feed.nextPage) { vm.loadMore(topic) }
                        OutlinedButton(onClick = { vm.loadMore(topic) }) { Text("Load more") }
                    }
                    else -> Text(
                        "That's everything.", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun LazyListScope.nativeExtensions(vm: MarketplaceViewModel, prefs: AppPrefs, context: android.content.Context) {
    item(key = "native-title") {
        Text("Built for Android", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
    items(Extensions.all, key = { "native-" + it.id }) { e ->
        val on = e.id in prefs.enabledExtensions
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(e.icon, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.size(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(e.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (e.needsPremium) Badge(containerColor = MaterialTheme.colorScheme.secondaryContainer) {
                            Text("Premium", Modifier.padding(horizontal = 4.dp))
                        }
                        if (e.runsInBackground) Badge(containerColor = MaterialTheme.colorScheme.secondaryContainer) {
                            Text("Background", Modifier.padding(horizontal = 4.dp))
                        }
                    }
                }
                Switch(checked = on, onCheckedChange = {
                    vm.setExtension(e.id, it)
                    if (!it && prefs.backgroundService) {
                        val stillNeeded = Extensions.all.any { x -> x.runsInBackground && x.id != e.id && x.id in prefs.enabledExtensions }
                        if (!stillNeeded) ExtensionService.stop(context)
                    }
                })
            }
        }
    }
}

private data class BuiltInApp(val name: String, val description: String, val icon: ImageVector)

private val builtInAppList = listOf(
    BuiltInApp("Stats", "Top tracks, artists and genres over 4 weeks, 6 months or all time, plus recently played.", Icons.Filled.BarChart),
    BuiltInApp("Lyrics", "Synced, auto-scrolling lyrics from LRCLIB. Tap a line to seek.", Icons.Filled.Lyrics),
    BuiltInApp("New Releases", "Recent albums and singles from artists you follow.", Icons.Filled.NewReleases),
)

private fun LazyListScope.builtInApps() {
    item(key = "apps-title") {
        Text("Built for Android", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
    items(builtInAppList, key = { "app-" + it.name }) { app ->
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(app.icon, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.size(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(app.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(app.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Badge(containerColor = MaterialTheme.colorScheme.secondaryContainer) {
                    Text("Built in", Modifier.padding(horizontal = 4.dp))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CommunityCard(
    item: CommunityItem, installed: Boolean, active: Boolean, installing: Boolean,
    onInstall: () -> Unit, onApply: () -> Unit, onOpen: () -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        if (item.imageUrl != null) {
            AsyncImage(
                model = item.imageUrl, contentDescription = "${item.title} preview", contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(MaterialTheme.colorScheme.surfaceVariant),
            )
        }
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "by " + item.authors.joinToString(", "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(Modifier.size(8.dp))
                        Icon(Icons.Filled.Star, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "${item.stars}", style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.size(8.dp))
                when {
                    item.topic != RepoTopic.THEMES -> OutlinedButton(onClick = onOpen) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, null, Modifier.size(16.dp)); Spacer(Modifier.size(4.dp)); Text("GitHub")
                    }
                    !item.androidCompatible -> OutlinedButton(onClick = onOpen) { Text("CSS only") }
                    installing -> OutlinedButton(onClick = {}, enabled = false) { Text("Installing…") }
                    active -> FilledTonalButton(onClick = {}, enabled = false) {
                        Icon(Icons.Filled.Check, null, Modifier.size(18.dp)); Spacer(Modifier.size(4.dp)); Text("Active")
                    }
                    installed -> FilledTonalButton(onClick = onApply) { Text("Apply") }
                    else -> FilledTonalButton(onClick = onInstall) {
                        Icon(Icons.Filled.Download, null, Modifier.size(18.dp)); Spacer(Modifier.size(4.dp)); Text("Install")
                    }
                }
            }
            Text(
                item.description, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 8.dp),
            )
            val badges = buildList {
                if (item.topic != RepoTopic.THEMES) add("desktop only")
                addAll(item.tags.take(4))
            }
            if (badges.isNotEmpty()) {
                FlowRow(
                    Modifier.padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    badges.forEach { tag ->
                        val warn = tag == "outdated" || tag == "desktop only"
                        Badge(
                            containerColor = if (warn) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = if (warn) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSecondaryContainer,
                        ) { Text(tag, Modifier.padding(horizontal = 4.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun InstalledTab(vm: MarketplaceViewModel, prefs: AppPrefs) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var pasteDialog by remember { mutableStateOf(false) }
    var urlDialog by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            val text = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
            }.orEmpty()
            val name = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')?.takeIf { it != "color" } ?: "Custom"
            vm.importText(name, text)
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(prefs.allThemes, key = { it.id }) { theme ->
                InstalledThemeCard(theme, prefs, onApply = { vm.apply(theme.id, it) }, onDelete = { vm.uninstall(theme.id) })
            }
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
            SmallFloatingActionButton(onClick = { menu = true }) { Icon(Icons.Filled.Add, "Import theme") }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Import color.ini file") }, leadingIcon = { Icon(Icons.Filled.FileOpen, null) },
                    onClick = { menu = false; picker.launch(arrayOf("*/*")) },
                )
                DropdownMenuItem(
                    text = { Text("Import from URL") }, leadingIcon = { Icon(Icons.Filled.Link, null) },
                    onClick = { menu = false; urlDialog = true },
                )
                DropdownMenuItem(
                    text = { Text("Paste color.ini") }, leadingIcon = { Icon(Icons.Filled.ContentPaste, null) },
                    onClick = { menu = false; pasteDialog = true },
                )
            }
        }
    }

    if (pasteDialog) {
        var name by remember { mutableStateOf("") }
        var text by remember { mutableStateOf("[MyScheme]\ntext = ffffff\nsubtext = b3b3b3\nmain = 121212\ncard = 242424\nbutton = 1ed760\n") }
        AlertDialog(
            onDismissRequest = { pasteDialog = false },
            title = { Text("Paste color.ini") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Theme name") }, singleLine = true)
                    OutlinedTextField(text, { text = it }, label = { Text("color.ini") }, modifier = Modifier.heightIn(min = 200.dp))
                }
            },
            confirmButton = { TextButton(onClick = { vm.importText(name, text); pasteDialog = false }) { Text("Import") } },
            dismissButton = { TextButton(onClick = { pasteDialog = false }) { Text("Cancel") } },
        )
    }
    if (urlDialog) {
        var url by remember { mutableStateOf("https://raw.githubusercontent.com/") }
        AlertDialog(
            onDismissRequest = { urlDialog = false },
            title = { Text("Import from URL") },
            text = {
                Column {
                    Text("Link to a raw color.ini file.", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(url, { url = it }, singleLine = true)
                }
            },
            confirmButton = { TextButton(onClick = { vm.importUrl(url); urlDialog = false }) { Text("Import") } },
            dismissButton = { TextButton(onClick = { urlDialog = false }) { Text("Cancel") } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InstalledThemeCard(theme: InstalledTheme, prefs: AppPrefs, onApply: (String) -> Unit, onDelete: () -> Unit) {
    val schemes = remember(theme.colorIni) { ColorIni.parse(theme.colorIni) }
    val isActive = prefs.activeThemeId == theme.id
    val activeScheme = if (isActive) prefs.activeScheme ?: schemes.firstOrNull()?.name else null
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        border = if (isActive) BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(theme.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(
                        listOf(theme.author, "${schemes.size} schemes").filter { it.isNotBlank() }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!theme.builtIn) IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Uninstall") }
            }
            FlowRow(
                Modifier.padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                schemes.forEach { s ->
                    val spice = remember(s) { SpiceScheme.fromMap(s.name, s.colors) }
                    val selected = s.name == activeScheme
                    Column(
                        Modifier.clip(RoundedCornerShape(10.dp))
                            .background(spice.main)
                            .clickable { onApply(s.name) }
                            .padding(10.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (selected) Icon(Icons.Filled.Check, null, Modifier.size(16.dp), tint = spice.button)
                            Text(s.name, color = spice.text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        }
                        SchemeSwatches(spice, Modifier.padding(top = 6.dp), dot = 14.dp)
                    }
                }
            }
        }
    }
}
