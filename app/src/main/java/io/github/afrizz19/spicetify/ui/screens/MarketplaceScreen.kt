package io.github.afrizz19.spicetify.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import io.github.afrizz19.spicetify.AppContainer
import io.github.afrizz19.spicetify.data.AppPrefs
import io.github.afrizz19.spicetify.data.InstalledTheme
import io.github.afrizz19.spicetify.extensions.ExtensionService
import io.github.afrizz19.spicetify.extensions.Extensions
import io.github.afrizz19.spicetify.marketplace.MarketTheme
import io.github.afrizz19.spicetify.theme.ColorIni
import io.github.afrizz19.spicetify.theme.SpiceScheme
import io.github.afrizz19.spicetify.ui.components.EmptyState
import io.github.afrizz19.spicetify.ui.components.Loading
import io.github.afrizz19.spicetify.ui.components.SchemeSwatches
import io.github.afrizz19.spicetify.ui.components.appContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MarketUi(
    val loading: Boolean = true,
    val error: String? = null,
    val themes: List<MarketTheme> = emptyList(),
    val installing: Set<String> = emptySet(),
)

class MarketplaceViewModel(private val c: AppContainer) : ViewModel() {
    private val _ui = MutableStateFlow(MarketUi())
    val ui: StateFlow<MarketUi> = _ui
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages
    val prefs = c.settings.prefs

    init { load() }

    fun load() = viewModelScope.launch {
        _ui.value = _ui.value.copy(loading = true, error = null)
        _ui.value = try {
            _ui.value.copy(loading = false, themes = c.marketplace.themes())
        } catch (e: Exception) {
            _ui.value.copy(loading = false, error = e.message ?: e.toString())
        }
    }

    fun previewUrl(t: MarketTheme) = c.marketplace.previewUrl(t)

    fun install(t: MarketTheme) = viewModelScope.launch {
        _ui.value = _ui.value.copy(installing = _ui.value.installing + t.id)
        try {
            val theme = c.marketplace.download(t)
            c.settings.installTheme(theme)
            c.settings.setActiveTheme(theme.id, null)
            _messages.emit("Installed ${t.name}")
        } catch (e: Exception) {
            _messages.emit(e.message ?: e.toString())
        } finally {
            _ui.value = _ui.value.copy(installing = _ui.value.installing - t.id)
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

private enum class MarketTab(val label: String) { THEMES("Themes"), EXTENSIONS("Extensions"), INSTALLED("Installed") }

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun MarketplaceScreen(snackbar: SnackbarHostState) {
    val c = appContainer()
    val vm: MarketplaceViewModel = viewModel { MarketplaceViewModel(c) }
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableStateOf(MarketTab.THEMES) }
    LaunchedEffect(vm) { vm.messages.collect { snackbar.showSnackbar(it) } }

    Column(Modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex = tab.ordinal) {
            MarketTab.entries.forEach { t -> Tab(selected = tab == t, onClick = { tab = t }, text = { Text(t.label) }) }
        }
        when (tab) {
            MarketTab.THEMES -> ThemesTab(vm, prefs)
            MarketTab.EXTENSIONS -> ExtensionsTab(vm, prefs)
            MarketTab.INSTALLED -> InstalledTab(vm, prefs)
        }
    }
}

@Composable
private fun ThemesTab(vm: MarketplaceViewModel, prefs: AppPrefs) {
    val ui by vm.ui.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var showUnsupported by rememberSaveable { mutableStateOf(false) }
    when {
        ui.loading -> Loading()
        ui.error != null -> EmptyState(Icons.Filled.ErrorOutline, "Couldn't reach the marketplace", ui.error, "Retry", { vm.load() })
        else -> {
            val installedIds = prefs.installedThemes.map { it.id }.toSet()
            val shown = ui.themes.filter {
                (showUnsupported || it.hasSchemes) &&
                    (query.isBlank() || it.name.contains(query, true) || it.authors.any { a -> a.name.contains(query, true) })
            }
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it }, singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.Search, null) },
                        placeholder = { Text("Search themes") }, modifier = Modifier.fillMaxWidth(),
                    )
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(
                            selected = showUnsupported, onClick = { showUnsupported = !showUnsupported },
                            label = { Text("Show CSS-only themes") },
                        )
                    }
                    Text(
                        "From github.com/spicetify/spicetify-themes. Android uses each theme's colour schemes; CSS layout tweaks only apply on desktop.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                items(shown, key = { it.name }) { t ->
                    MarketThemeCard(
                        theme = t,
                        preview = vm.previewUrl(t),
                        installed = t.id in installedIds,
                        active = prefs.activeThemeId == t.id,
                        installing = t.id in ui.installing,
                        onInstall = { vm.install(t) },
                        onApply = { vm.apply(t.id, null) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MarketThemeCard(
    theme: MarketTheme, preview: String?, installed: Boolean, active: Boolean, installing: Boolean,
    onInstall: () -> Unit, onApply: () -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        if (preview != null) {
            AsyncImage(
                model = preview, contentDescription = "${theme.name} preview", contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(MaterialTheme.colorScheme.surfaceVariant),
            )
        }
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(theme.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (theme.authors.isNotEmpty()) {
                        Text(
                            "by " + theme.authors.joinToString(", ") { it.name },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                when {
                    !theme.hasSchemes -> OutlinedButton(onClick = {}, enabled = false) { Text("CSS only") }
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
            if (theme.tags.isNotEmpty()) {
                FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    theme.tags.forEach { tag ->
                        Badge(
                            containerColor = if (tag == "outdated") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = if (tag == "outdated") MaterialTheme.colorScheme.onError else MaterialTheme.colorScheme.onSecondaryContainer,
                        ) { Text(tag, Modifier.padding(horizontal = 4.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExtensionsTab(vm: MarketplaceViewModel, prefs: AppPrefs) {
    val context = LocalContext.current
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(Extensions.all, key = { it.id }) { e ->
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
        item {
            Text(
                "Extensions marked Background run while the app is open. Turn on \"Run extensions in background\" in Settings to keep them working while you use the Spotify app.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
