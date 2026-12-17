package io.github.afrizz19.spicetify.marketplace

import io.github.afrizz19.spicetify.data.InstalledTheme
import io.github.afrizz19.spicetify.theme.ColorIni
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** The GitHub topics the Spicetify Marketplace is built from. */
enum class RepoTopic(val topic: String) {
    THEMES("spicetify-themes"),
    EXTENSIONS("spicetify-extensions"),
    APPS("spicetify-apps"),
}

enum class SortMode(val label: String) {
    STARS("Most stars"),
    UPDATED("Recently updated"),
}

/** One installable thing from a repo's manifest.json (a repo can list several). */
data class CommunityItem(
    val topic: RepoTopic,
    val title: String,
    val description: String,
    val authors: List<String>,
    val user: String,
    val repo: String,
    val branch: String,
    val stars: Int,
    val tags: List<String>,
    val imageUrl: String?,
    val readmeUrl: String?,
    /** Themes: the color.ini. Null means the theme is CSS-only. */
    val schemesUrl: String? = null,
    /** Extensions: the JavaScript entry point. */
    val mainUrl: String? = null,
) {
    val repoUrl: String get() = "https://github.com/$user/$repo"
    val id: String get() = "market:$user/$repo/$title"
    val androidCompatible: Boolean get() = topic == RepoTopic.THEMES && schemesUrl != null
}

data class CommunityPage(val items: List<CommunityItem>, val nextPage: Int?, val totalRepos: Int)

class RateLimitedException : Exception("GitHub's search limit was hit (10 searches a minute without login). Try again in a minute.")

/**
 * A port of the Spicetify Marketplace's data layer (github.com/spicetify/marketplace):
 * search GitHub for repos tagged with a Spicetify topic, drop blacklisted and archived ones,
 * then read each repo's manifest.json. On Android only colour schemes can be installed;
 * CSS, extensions (JavaScript) and custom apps are desktop-only.
 */
class MarketplaceRepository(private val http: OkHttpClient) {

    companion object {
        const val PER_PAGE = 100
        private const val BLACKLIST_URL = "https://raw.githubusercontent.com/spicetify/marketplace/main/resources/blacklist.json"

        /** Same matching rules as the desktop Marketplace: exact URL, or `*` for one path segment. */
        fun isBlacklisted(url: String, blacklist: List<String>): Boolean = blacklist.any { pattern ->
            val u = url.lowercase()
            val p = pattern.lowercase()
            if ('*' !in p) u == p
            else Regex("^" + p.split('*').joinToString("[^/]+") { Regex.escape(it) } + "$").matches(u)
        }

        /** Resolves a manifest path against the repo, keeping absolute URLs as they are. */
        fun resolve(path: String?, user: String, repo: String, branch: String): String? = when {
            path.isNullOrBlank() -> null
            path.startsWith("http") -> path
            else -> "https://raw.githubusercontent.com/$user/$repo/$branch/${path.removePrefix("./").trimStart('/')}"
        }

        /** Turns one repo's manifest.json (an object or an array) into items, using the desktop rules. */
        fun parseManifest(
            element: JsonElement, topic: RepoTopic, user: String, repo: String, defaultBranch: String, stars: Int,
        ): List<CommunityItem> {
            val entries = when (element) {
                is JsonArray -> element.mapNotNull { it as? JsonObject }
                is JsonObject -> listOf(element)
                else -> emptyList()
            }
            return entries.mapNotNull { m ->
                fun str(key: String) = (m[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                val name = str("name") ?: return@mapNotNull null
                val description = str("description") ?: return@mapNotNull null
                val usercss = str("usercss")
                val main = str("main")
                // Same rules the desktop Marketplace uses to decide what a manifest entry is.
                val matches = when (topic) {
                    RepoTopic.THEMES -> usercss != null
                    RepoTopic.EXTENSIONS -> main != null
                    RepoTopic.APPS -> main == null && usercss == null
                }
                if (!matches) return@mapNotNull null
                val branch = str("branch") ?: defaultBranch
                val authors = runCatching {
                    m["authors"]?.jsonArray?.mapNotNull { (it.jsonObject["name"] as? JsonPrimitive)?.contentOrNull }
                }.getOrNull().orEmpty().ifEmpty { listOf(user) }
                val tags = runCatching {
                    m["tags"]?.jsonArray?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                }.getOrNull().orEmpty()
                CommunityItem(
                    topic = topic, title = name, description = description, authors = authors,
                    user = user, repo = repo, branch = branch, stars = stars, tags = tags,
                    imageUrl = resolve(str("preview"), user, repo, branch),
                    readmeUrl = resolve(str("readme"), user, repo, branch),
                    schemesUrl = resolve(str("schemes"), user, repo, branch),
                    mainUrl = resolve(main, user, repo, branch),
                )
            }
        }
    }

    @Serializable
    private data class SearchResponse(
        @SerialName("total_count") val totalCount: Int = 0,
        val items: List<RepoItem> = emptyList(),
    )

    @Serializable
    private data class RepoItem(
        @SerialName("full_name") val fullName: String,
        @SerialName("html_url") val htmlUrl: String,
        @SerialName("default_branch") val defaultBranch: String = "main",
        @SerialName("stargazers_count") val stars: Int = 0,
        val archived: Boolean = false,
    )

    @Serializable
    private data class Blacklist(val repos: List<String> = emptyList())

    class NoSchemesException(name: String) :
        Exception("$name only has CSS (no colour schemes), so it can't be used on Android.")

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; isLenient = true }
    private val cacheLock = Mutex()
    private var blacklist: List<String>? = null
    private val pageCache = mutableMapOf<String, CommunityPage>()
    private val manifestCache = mutableMapOf<String, JsonElement?>()

    /** Loads one page of the marketplace for [topic]. Pages start at 1. Results are cached per session. */
    suspend fun page(topic: RepoTopic, page: Int, sort: SortMode): CommunityPage {
        val key = "${topic.topic}|$page|$sort"
        cacheLock.withLock { pageCache[key] }?.let { return it }

        val blocked = blacklist()
        val url = "https://api.github.com/search/repositories".toHttpUrl().newBuilder()
            .addQueryParameter("q", "topic:${topic.topic}")
            .addQueryParameter("per_page", PER_PAGE.toString())
            .addQueryParameter("page", page.toString())
            .addQueryParameter("sort", if (sort == SortMode.STARS) "stars" else "updated")
            .addQueryParameter("order", "desc")
            .build()
        val response = withContext(Dispatchers.IO) {
            http.newCall(
                Request.Builder().url(url).header("Accept", "application/vnd.github+json").build()
            ).execute().use { res ->
                if (res.code == 403 || res.code == 429) throw RateLimitedException()
                if (!res.isSuccessful) throw IllegalStateException("GitHub search failed (${res.code})")
                json.decodeFromString(SearchResponse.serializer(), res.body?.string().orEmpty())
            }
        }
        val repos = response.items.filter { !it.archived && !isBlacklisted(it.htmlUrl, blocked) }

        // Read the manifests in parallel, but keep GitHub's order (stars or last update).
        val gate = Semaphore(8)
        val items = coroutineScope {
            repos.map { r ->
                async {
                    gate.withPermit {
                        val (user, repo) = r.fullName.split('/', limit = 2).let { it[0] to it.getOrElse(1) { "" } }
                        val manifest = manifest(user, repo, r.defaultBranch) ?: return@withPermit emptyList()
                        runCatching { parseManifest(manifest, topic, user, repo, r.defaultBranch, r.stars) }
                            .getOrDefault(emptyList())
                    }
                }
            }.awaitAll().flatten()
        }
        // GitHub search stops at 1000 results.
        val seen = (page - 1) * PER_PAGE + response.items.size
        val next = if (seen < minOf(response.totalCount, 1000) && response.items.isNotEmpty()) page + 1 else null
        val result = CommunityPage(items.distinctBy { it.id }, next, response.totalCount)
        cacheLock.withLock { pageCache[key] = result }
        return result
    }

    /** Downloads a theme's color.ini and returns it ready to store. */
    suspend fun download(item: CommunityItem): InstalledTheme {
        val url = item.schemesUrl ?: throw NoSchemesException(item.title)
        val schemes = ColorIni.parse(fetch(url))
        if (schemes.isEmpty()) throw NoSchemesException(item.title)
        return InstalledTheme(
            id = item.id,
            name = item.title,
            author = item.authors.joinToString(", "),
            colorIni = ColorIni.write(schemes),
            previewUrl = item.imageUrl,
            source = item.repoUrl,
        )
    }

    /** Fetches any color.ini by URL (e.g. a theme hosted outside the marketplace). */
    suspend fun downloadFromUrl(url: String): InstalledTheme {
        val schemes = ColorIni.parse(fetch(url))
        if (schemes.isEmpty()) throw IllegalArgumentException("No [Scheme] sections with colours found at that URL.")
        val name = url.trimEnd('/').split('/').dropLast(1).lastOrNull()?.takeIf { it.isNotBlank() } ?: "Imported"
        return InstalledTheme(id = "url:$url", name = name, author = "", colorIni = ColorIni.write(schemes), source = url)
    }

    private suspend fun blacklist(): List<String> {
        cacheLock.withLock { blacklist }?.let { return it }
        val list = runCatching {
            json.decodeFromString(Blacklist.serializer(), fetch(BLACKLIST_URL)).repos.filter { it.startsWith("http") }
        }.getOrDefault(emptyList())
        cacheLock.withLock { blacklist = list }
        return list
    }

    private suspend fun manifest(user: String, repo: String, branch: String): JsonElement? {
        val url = "https://raw.githubusercontent.com/$user/$repo/$branch/manifest.json"
        cacheLock.withLock { if (manifestCache.containsKey(url)) return manifestCache[url] }
        val element = runCatching { json.parseToJsonElement(fetch(url)) }.getOrNull()
        cacheLock.withLock { manifestCache[url] = element }
        return element
    }

    private suspend fun fetch(url: String): String = withContext(Dispatchers.IO) {
        http.newCall(Request.Builder().url(url).build()).execute().use { res ->
            if (!res.isSuccessful) throw IllegalStateException("Download failed (${res.code}): $url")
            res.body?.string().orEmpty()
        }
    }
}
