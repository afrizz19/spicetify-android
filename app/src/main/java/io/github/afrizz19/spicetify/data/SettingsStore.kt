package io.github.afrizz19.spicetify.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.afrizz19.spicetify.BuildConfig
import io.github.afrizz19.spicetify.theme.BuiltInThemes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "spicetify")

/** Snapshot of everything the app persists. */
data class AppPrefs(
    val clientId: String = BuildConfig.SPOTIFY_CLIENT_ID,
    val accessToken: String? = null,
    val refreshToken: String? = null,
    val expiresAt: Long = 0,
    val activeThemeId: String = BuiltInThemes.DEFAULT_ID,
    val activeScheme: String? = null,
    val installedThemes: List<InstalledTheme> = emptyList(),
    val enabledExtensions: Set<String> = setOf("fullAppDisplay"),
    val trash: List<TrashItem> = emptyList(),
    val bookmarks: List<Bookmark> = emptyList(),
    val pollSeconds: Int = 3,
    val backgroundService: Boolean = false,
    val newReleaseDays: Int = 30,
    val loaded: Boolean = false,
) {
    val loggedIn: Boolean get() = refreshToken != null
    val allThemes: List<InstalledTheme> get() = BuiltInThemes.all + installedThemes
}

class SettingsStore(private val context: Context, scope: CoroutineScope) {

    private val json = Json { ignoreUnknownKeys = true }

    private object K {
        val clientId = stringPreferencesKey("client_id")
        val access = stringPreferencesKey("access_token")
        val refresh = stringPreferencesKey("refresh_token")
        val expires = longPreferencesKey("expires_at")
        val verifier = stringPreferencesKey("pkce_verifier")
        val state = stringPreferencesKey("pkce_state")
        val theme = stringPreferencesKey("active_theme")
        val scheme = stringPreferencesKey("active_scheme")
        val themes = stringPreferencesKey("installed_themes")
        val extensions = stringSetPreferencesKey("enabled_extensions")
        val trash = stringPreferencesKey("trash")
        val bookmarks = stringPreferencesKey("bookmarks")
        val poll = intPreferencesKey("poll_seconds")
        val service = booleanPreferencesKey("background_service")
        val releaseDays = intPreferencesKey("new_release_days")
    }

    private val themeList = ListSerializer(InstalledTheme.serializer())
    private val trashList = ListSerializer(TrashItem.serializer())
    private val bookmarkList = ListSerializer(Bookmark.serializer())

    private fun Preferences.toPrefs() = AppPrefs(
        clientId = this[K.clientId]?.takeIf { it.isNotBlank() } ?: BuildConfig.SPOTIFY_CLIENT_ID,
        accessToken = this[K.access],
        refreshToken = this[K.refresh],
        expiresAt = this[K.expires] ?: 0,
        activeThemeId = this[K.theme] ?: BuiltInThemes.DEFAULT_ID,
        activeScheme = this[K.scheme],
        installedThemes = decode(this[K.themes], themeList),
        enabledExtensions = this[K.extensions] ?: setOf("fullAppDisplay"),
        trash = decode(this[K.trash], trashList),
        bookmarks = decode(this[K.bookmarks], bookmarkList),
        pollSeconds = this[K.poll] ?: 3,
        backgroundService = this[K.service] ?: false,
        newReleaseDays = this[K.releaseDays] ?: 30,
        loaded = true,
    )

    private fun <T> decode(raw: String?, serializer: kotlinx.serialization.KSerializer<List<T>>): List<T> =
        raw?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() } ?: emptyList()

    val prefs: StateFlow<AppPrefs> =
        context.dataStore.data.map { it.toPrefs() }.stateIn(scope, SharingStarted.Eagerly, AppPrefs())

    suspend fun current(): AppPrefs = context.dataStore.data.first().toPrefs()

    // --- Auth -----------------------------------------------------------------------------

    suspend fun setClientId(id: String) = context.dataStore.edit { it[K.clientId] = id.trim() }

    suspend fun savePkce(verifier: String, state: String) = context.dataStore.edit {
        it[K.verifier] = verifier
        it[K.state] = state
    }

    suspend fun pkce(): Pair<String, String>? {
        val p = context.dataStore.data.first()
        val v = p[K.verifier] ?: return null
        val s = p[K.state] ?: return null
        return v to s
    }

    suspend fun saveTokens(access: String, refresh: String?, expiresAt: Long) = context.dataStore.edit {
        it[K.access] = access
        if (refresh != null) it[K.refresh] = refresh
        it[K.expires] = expiresAt
        it.remove(K.verifier)
        it.remove(K.state)
    }

    suspend fun clearTokens() = context.dataStore.edit {
        it.remove(K.access); it.remove(K.refresh); it.remove(K.expires)
    }

    // --- Themes ---------------------------------------------------------------------------

    suspend fun setActiveTheme(themeId: String, scheme: String?) = context.dataStore.edit {
        it[K.theme] = themeId
        if (scheme == null) it.remove(K.scheme) else it[K.scheme] = scheme
    }

    suspend fun installTheme(theme: InstalledTheme) = context.dataStore.edit {
        val list = decode(it[K.themes], themeList).filterNot { t -> t.id == theme.id } + theme
        it[K.themes] = json.encodeToString(themeList, list)
    }

    suspend fun uninstallTheme(id: String) = context.dataStore.edit {
        val list = decode(it[K.themes], themeList).filterNot { t -> t.id == id }
        it[K.themes] = json.encodeToString(themeList, list)
        if (it[K.theme] == id) {
            it[K.theme] = BuiltInThemes.DEFAULT_ID
            it.remove(K.scheme)
        }
    }

    // --- Extensions -----------------------------------------------------------------------

    suspend fun setExtensionEnabled(id: String, enabled: Boolean) = context.dataStore.edit {
        val set = (it[K.extensions] ?: setOf("fullAppDisplay")).toMutableSet()
        if (enabled) set += id else set -= id
        it[K.extensions] = set
    }

    suspend fun addTrash(item: TrashItem) = context.dataStore.edit {
        val list = decode(it[K.trash], trashList).filterNot { t -> t.uri == item.uri } + item
        it[K.trash] = json.encodeToString(trashList, list)
    }

    suspend fun removeTrash(uri: String) = context.dataStore.edit {
        it[K.trash] = json.encodeToString(trashList, decode(it[K.trash], trashList).filterNot { t -> t.uri == uri })
    }

    suspend fun addBookmark(b: Bookmark) = context.dataStore.edit {
        it[K.bookmarks] = json.encodeToString(bookmarkList, listOf(b) + decode(it[K.bookmarks], bookmarkList))
    }

    suspend fun removeBookmark(createdAt: Long) = context.dataStore.edit {
        it[K.bookmarks] = json.encodeToString(
            bookmarkList, decode(it[K.bookmarks], bookmarkList).filterNot { b -> b.createdAt == createdAt }
        )
    }

    // --- General --------------------------------------------------------------------------

    suspend fun setPollSeconds(s: Int) = context.dataStore.edit { it[K.poll] = s.coerceIn(1, 30) }
    suspend fun setBackgroundService(on: Boolean) = context.dataStore.edit { it[K.service] = on }
    suspend fun setNewReleaseDays(d: Int) = context.dataStore.edit { it[K.releaseDays] = d.coerceIn(1, 365) }
}
