package io.github.afrizz19.spicetify

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import io.github.afrizz19.spicetify.auth.SpotifyAuth
import io.github.afrizz19.spicetify.extensions.ExtensionService
import io.github.afrizz19.spicetify.extensions.Extensions
import io.github.afrizz19.spicetify.theme.SpicetifyTheme
import io.github.afrizz19.spicetify.theme.resolveTheme
import io.github.afrizz19.spicetify.theme.schemeOf
import io.github.afrizz19.spicetify.ui.AppRoot
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val container get() = (application as SpicetifyApp).container
    private val messages = MutableSharedFlow<String>(extraBufferCapacity = 4)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIntent(intent)
        setContent {
            val prefs by container.settings.prefs.collectAsStateWithLifecycle()
            val spice = schemeOf(resolveTheme(prefs).scheme)
            LaunchedEffect(spice.isDark, spice.main) {
                val bar = if (spice.isDark) SystemBarStyle.dark(spice.main.toArgb())
                else SystemBarStyle.light(spice.main.toArgb(), spice.text.toArgb())
                enableEdgeToEdge(statusBarStyle = bar, navigationBarStyle = bar)
            }
            // Start/stop the background extension runner as settings change.
            val wantService = prefs.loaded && prefs.loggedIn && prefs.backgroundService &&
                Extensions.all.any { it.runsInBackground && it.id in prefs.enabledExtensions }
            LaunchedEffect(wantService) {
                if (wantService) runCatching { ExtensionService.start(this@MainActivity) }
                else if (prefs.loaded) ExtensionService.stop(this@MainActivity)
            }
            SpicetifyTheme(prefs) {
                AppRoot(messages)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (!data.toString().startsWith(SpotifyAuth.REDIRECT_URI)) return
        setIntent(Intent(this, MainActivity::class.java))
        lifecycleScope.launch {
            try {
                container.auth.handleRedirect(data)
                val name = runCatching { container.api.me().displayName }.getOrNull()
                messages.emit(if (name != null) "Logged in as $name" else "Logged in")
                container.monitor.refresh()
            } catch (e: Exception) {
                messages.emit(e.message ?: "Login failed")
            }
        }
    }
}
