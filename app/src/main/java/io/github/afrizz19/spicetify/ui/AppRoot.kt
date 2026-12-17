package io.github.afrizz19.spicetify.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.afrizz19.spicetify.theme.LocalSpice
import io.github.afrizz19.spicetify.ui.screens.LyricsScreen
import io.github.afrizz19.spicetify.ui.screens.MarketplaceScreen
import io.github.afrizz19.spicetify.ui.screens.NewReleasesScreen
import io.github.afrizz19.spicetify.ui.screens.PlayerScreen
import io.github.afrizz19.spicetify.ui.screens.SettingsScreen
import io.github.afrizz19.spicetify.ui.screens.StatsScreen
import kotlinx.coroutines.flow.SharedFlow

private enum class Dest(val route: String, val label: String, val icon: ImageVector) {
    PLAYER("player", "Player", Icons.Filled.PlayCircle),
    LYRICS("lyrics", "Lyrics", Icons.Filled.Lyrics),
    STATS("stats", "Stats", Icons.Filled.BarChart),
    RELEASES("releases", "Releases", Icons.Filled.NewReleases),
    MARKETPLACE("marketplace", "Marketplace", Icons.Filled.Storefront),
}

private const val SETTINGS = "settings"

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(messages: SharedFlow<String>) {
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val spice = LocalSpice.current

    LaunchedEffect(messages) { messages.collect { snackbar.showSnackbar(it) } }

    val openSettings = { nav.navigate(SETTINGS) { launchSingleTop = true } }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (route == SETTINGS) "Settings" else Dest.entries.firstOrNull { it.route == route }?.label ?: "Spicetify",
                        fontWeight = FontWeight.Bold,
                    )
                },
                navigationIcon = {
                    if (route == SETTINGS) IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                    }
                },
                actions = {
                    if (route != SETTINGS) IconButton(onClick = openSettings) { Icon(Icons.Filled.Settings, "Settings") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        bottomBar = {
            if (route != SETTINGS) NavigationBar(containerColor = spice.player) {
                Dest.entries.forEach { d ->
                    NavigationBarItem(
                        selected = route == d.route,
                        onClick = {
                            nav.navigate(d.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(d.icon, d.label) },
                        label = { Text(d.label, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = spice.navActiveText,
                            indicatorColor = spice.navActive,
                            selectedTextColor = spice.text,
                            unselectedIconColor = spice.subtext,
                            unselectedTextColor = spice.subtext,
                        ),
                    )
                }
            }
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        NavHost(nav, startDestination = Dest.PLAYER.route, modifier = Modifier.padding(padding)) {
            composable(Dest.PLAYER.route) { PlayerScreen(snackbar, openSettings) }
            composable(Dest.LYRICS.route) { LyricsScreen(openSettings) }
            composable(Dest.STATS.route) { StatsScreen(openSettings) }
            composable(Dest.RELEASES.route) { NewReleasesScreen(openSettings) }
            composable(Dest.MARKETPLACE.route) { MarketplaceScreen(snackbar) }
            composable(SETTINGS) { SettingsScreen(snackbar) }
        }
    }
}
