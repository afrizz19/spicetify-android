package io.github.afrizz19.spicetify

import android.app.Application
import io.github.afrizz19.spicetify.api.SpotifyApi
import io.github.afrizz19.spicetify.auth.SpotifyAuth
import io.github.afrizz19.spicetify.data.SettingsStore
import io.github.afrizz19.spicetify.extensions.PlaybackMonitor
import io.github.afrizz19.spicetify.lyrics.LyricsRepository
import io.github.afrizz19.spicetify.marketplace.MarketplaceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Hand-rolled dependency container: the app is small enough not to need a DI framework. */
class AppContainer(app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val http: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
    val settings = SettingsStore(app, scope)
    val auth = SpotifyAuth(settings, http)
    val api = SpotifyApi(auth, http)
    val monitor = PlaybackMonitor(api, settings, scope)
    val lyrics = LyricsRepository(http)
    val marketplace = MarketplaceRepository(http)
}

class SpicetifyApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
