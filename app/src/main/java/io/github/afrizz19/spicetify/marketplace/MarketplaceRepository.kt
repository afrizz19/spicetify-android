package io.github.afrizz19.spicetify.marketplace

import io.github.afrizz19.spicetify.data.InstalledTheme
import io.github.afrizz19.spicetify.theme.ColorIni
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

/** A theme listed in a Spicetify theme repository's manifest.json. */
@Serializable
data class MarketTheme(
    val name: String,
    val description: String = "",
    val preview: String? = null,
    val readme: String? = null,
    val usercss: String? = null,
    val schemes: String? = null,
    val authors: List<Author> = emptyList(),
    val tags: List<String> = emptyList(),
) {
    @Serializable
    data class Author(val name: String, val url: String? = null)

    val id: String get() = "market:$name"
    val outdated: Boolean get() = "outdated" in tags
    val hasSchemes: Boolean get() = !schemes.isNullOrBlank()
}

/**
 * Reads the official community theme collection (github.com/spicetify/spicetify-themes).
 * Only the colour schemes are used: Android Spotify has no CSS layer, so user.css is ignored.
 */
class MarketplaceRepository(private val http: OkHttpClient) {

    companion object {
        const val DEFAULT_REPO = "spicetify/spicetify-themes"
        const val DEFAULT_BRANCH = "master"
    }

    class NoSchemesException(name: String) : Exception("$name has no colour schemes (it is CSS-only), so it can't be used on Android.")

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    private fun raw(path: String, repo: String = DEFAULT_REPO, branch: String = DEFAULT_BRANCH) =
        "https://raw.githubusercontent.com/$repo/$branch/${path.trimStart('/')}"

    fun previewUrl(theme: MarketTheme): String? = theme.preview?.let { raw(it) }

    suspend fun themes(): List<MarketTheme> {
        val text = fetch(raw("manifest.json"))
        return json.decodeFromString(ListSerializer(MarketTheme.serializer()), text)
            .sortedWith(compareBy<MarketTheme> { it.outdated }.thenBy { !it.hasSchemes }.thenBy { it.name.lowercase() })
    }

    /** Downloads a theme's color.ini and returns it ready to store. */
    suspend fun download(theme: MarketTheme): InstalledTheme {
        val path = theme.schemes ?: throw NoSchemesException(theme.name)
        val ini = fetch(raw(path))
        val schemes = ColorIni.parse(ini)
        if (schemes.isEmpty()) throw NoSchemesException(theme.name)
        return InstalledTheme(
            id = theme.id,
            name = theme.name,
            author = theme.authors.joinToString(", ") { it.name },
            colorIni = ColorIni.write(schemes),
            previewUrl = previewUrl(theme),
            source = "https://github.com/$DEFAULT_REPO/tree/$DEFAULT_BRANCH/${theme.name}",
        )
    }

    /** Fetches any color.ini by URL (e.g. a theme hosted outside the marketplace). */
    suspend fun downloadFromUrl(url: String): InstalledTheme {
        val ini = fetch(url)
        val schemes = ColorIni.parse(ini)
        if (schemes.isEmpty()) throw IllegalArgumentException("No [Scheme] sections with colours found at that URL.")
        val name = url.trimEnd('/').split('/').dropLast(1).lastOrNull()?.takeIf { it.isNotBlank() } ?: "Imported"
        return InstalledTheme(id = "url:$url", name = name, author = "", colorIni = ColorIni.write(schemes), source = url)
    }

    private suspend fun fetch(url: String): String = withContext(Dispatchers.IO) {
        http.newCall(Request.Builder().url(url).build()).execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("Download failed (${res.code}): $url")
            res.body?.string().orEmpty()
        }
    }
}
