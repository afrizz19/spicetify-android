package io.github.afrizz19.spicetify.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.afrizz19.spicetify.api.User
import io.github.afrizz19.spicetify.api.best
import io.github.afrizz19.spicetify.auth.SpotifyAuth
import io.github.afrizz19.spicetify.extensions.ExtensionService
import io.github.afrizz19.spicetify.ui.components.Artwork
import io.github.afrizz19.spicetify.ui.components.appContainer
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(snackbar: SnackbarHostState) {
    val c = appContainer()
    val prefs by c.settings.prefs.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val user by produceState<Result<User>?>(null, prefs.loggedIn) {
        value = if (prefs.loggedIn) runCatching { c.api.me() } else null
    }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // --- Account ---
        SettingsCard("Spotify account") {
            if (prefs.loggedIn) {
                val u = user?.getOrNull()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Artwork(u?.images.best(), 48.dp, circle = true)
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(u?.displayName ?: u?.id ?: "Logged in", style = MaterialTheme.typography.titleMedium)
                        val product = u?.product
                        if (product != null) {
                            Text(
                                if (product == "premium") "Premium: all features available"
                                else "${product.replaceFirstChar { it.uppercase() }}: playback control and skipping extensions need Premium",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        user?.exceptionOrNull()?.let {
                            Text(it.message ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }
                    }
                    OutlinedButton(onClick = {
                        scope.launch { c.auth.logout(); ExtensionService.stop(context) }
                    }) { Text("Log out") }
                }
            } else {
                var clientId by remember(prefs.clientId) { mutableStateOf(prefs.clientId) }
                Text(
                    "This app talks to Spotify through the official Web API, which needs a free developer app:",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Step("1", "Open the Spotify Developer Dashboard and create an app. Tick \"Web API\".")
                TextButton(onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://developer.spotify.com/dashboard")))
                }) { Text("Open developer.spotify.com/dashboard") }
                Step("2", "Add this Redirect URI to the app:")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        SpotifyAuth.REDIRECT_URI, fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(start = 28.dp),
                    )
                    IconButton(onClick = { clipboard.setText(AnnotatedString(SpotifyAuth.REDIRECT_URI)) }) {
                        Icon(Icons.Filled.ContentCopy, "Copy")
                    }
                }
                Step("3", "Copy the app's Client ID here and log in.")
                OutlinedTextField(
                    value = clientId, onValueChange = { clientId = it.trim() }, singleLine = true,
                    label = { Text("Client ID") }, modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    enabled = clientId.length >= 16,
                    onClick = {
                        scope.launch {
                            try {
                                c.settings.setClientId(clientId)
                                c.auth.beginLogin(context)
                            } catch (e: Exception) {
                                snackbar.showSnackbar(e.message ?: e.toString())
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Log in with Spotify") }
            }
        }

        // --- Extensions ---
        SettingsCard("Extensions") {
            ToggleRow(
                "Run extensions in background",
                "Keeps Trash Bin, Auto Skip Explicit and Loopy Loop working while you're in the Spotify app. Shows a silent notification.",
                prefs.backgroundService,
            ) { on ->
                if (on && Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                scope.launch { c.settings.setBackgroundService(on) }
                if (!on) ExtensionService.stop(context)
            }
            HorizontalDivider()
            var poll by remember(prefs.pollSeconds) { mutableStateOf(prefs.pollSeconds.toFloat()) }
            Text("Refresh every ${poll.roundToInt()}s", style = MaterialTheme.typography.bodyLarge)
            Text(
                "How often the player state is checked. Lower is snappier but uses more battery and data.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Slider(
                value = poll, onValueChange = { poll = it }, valueRange = 1f..10f, steps = 8,
                onValueChangeFinished = { scope.launch { c.settings.setPollSeconds(poll.roundToInt()) } },
            )
        }

        // --- New Releases ---
        SettingsCard("New Releases") {
            var days by remember(prefs.newReleaseDays) { mutableStateOf(prefs.newReleaseDays.toFloat()) }
            Text("Show releases from the last ${days.roundToInt()} days", style = MaterialTheme.typography.bodyLarge)
            Slider(
                value = days, onValueChange = { days = it }, valueRange = 7f..90f,
                onValueChangeFinished = { scope.launch { c.settings.setNewReleaseDays(days.roundToInt()) } },
            )
        }

        // --- About ---
        SettingsCard("About") {
            Text(
                "An unofficial Android take on Spicetify. It's not affiliated with Spotify or the Spicetify project. " +
                    "Desktop Spicetify injects CSS and JavaScript into Spotify's web-based client. The Android Spotify app is native, " +
                    "so this app brings the same ideas (themes in color.ini format, the theme marketplace, extensions and " +
                    "custom apps) to a companion app built on Spotify's official API, with no modified Spotify APK.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text("Lyrics from LRCLIB (lrclib.net). Themes from github.com/spicetify/spicetify-themes.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun Step(n: String, text: String) {
    Row {
        Text("$n.", fontWeight = FontWeight.Bold, modifier = Modifier.size(width = 28.dp, height = 20.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ToggleRow(title: String, body: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.size(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
