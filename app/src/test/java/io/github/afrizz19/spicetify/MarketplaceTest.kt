package io.github.afrizz19.spicetify

import io.github.afrizz19.spicetify.marketplace.MarketplaceRepository
import io.github.afrizz19.spicetify.marketplace.RepoTopic
import io.github.afrizz19.spicetify.marketplace.SortMode
import io.github.afrizz19.spicetify.theme.ColorIni
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class MarketplaceTest {

    private fun parse(text: String, topic: RepoTopic) =
        MarketplaceRepository.parseManifest(Json.parseToJsonElement(text), topic, "alice", "cool-theme", "main", 42)

    @Test
    fun blacklistMatchesLikeDesktop() {
        val list = listOf("https://github.com/Bad/Repo", "https://github.com/spammer/*", "https://github.com/*/stolen")
        val bl = { url: String -> MarketplaceRepository.isBlacklisted(url, list) }
        assertTrue(bl("https://github.com/bad/repo")) // case-insensitive
        assertTrue(bl("https://github.com/spammer/anything"))
        assertTrue(bl("https://github.com/someone/stolen"))
        assertFalse(bl("https://github.com/spammer/a/b")) // * is one path segment
        assertFalse(bl("https://github.com/good/repo"))
    }

    @Test
    fun parsesThemeManifestArrayWithRelativeAndAbsolutePaths() {
        val items = parse(
            """
            [
              {"name":"Dark","description":"d","usercss":"Dark/user.css","schemes":"Dark/color.ini",
               "preview":"./Dark/shot.png","authors":[{"name":"Bob","url":"x"}],"tags":["latest"]},
              {"name":"CssOnly","description":"d","usercss":"user.css","preview":"https://example.com/p.png"},
              {"name":"NoDescription","usercss":"user.css","schemes":"color.ini"},
              {"name":"Ext","description":"d","main":"ext.js"}
            ]
            """, RepoTopic.THEMES,
        )
        assertEquals(listOf("Dark", "CssOnly"), items.map { it.title })
        val dark = items[0]
        assertEquals("https://raw.githubusercontent.com/alice/cool-theme/main/Dark/color.ini", dark.schemesUrl)
        assertEquals("https://raw.githubusercontent.com/alice/cool-theme/main/Dark/shot.png", dark.imageUrl)
        assertEquals(listOf("Bob"), dark.authors)
        assertEquals(42, dark.stars)
        assertTrue(dark.androidCompatible)
        assertNull(items[1].schemesUrl)
        assertFalse(items[1].androidCompatible)
        assertEquals(listOf("alice"), items[1].authors) // falls back to the repo owner
    }

    @Test
    fun classifiesExtensionsAndAppsLikeDesktop() {
        val manifest = """
            [{"name":"Ext","description":"d","main":"ext.js","branch":"dist"},
             {"name":"App","description":"d"},
             {"name":"Theme","description":"d","usercss":"u.css"}]
        """
        val ext = parse(manifest, RepoTopic.EXTENSIONS)
        assertEquals(listOf("Ext"), ext.map { it.title })
        assertEquals("https://raw.githubusercontent.com/alice/cool-theme/dist/ext.js", ext[0].mainUrl)
        assertEquals(listOf("App"), parse(manifest, RepoTopic.APPS).map { it.title })
        // A single object (not an array) is also a valid manifest.
        assertEquals(1, parse("""{"name":"Solo","description":"d","main":"x.js"}""", RepoTopic.EXTENSIONS).size)
    }

    /** Hits GitHub for real. Run with LIVE_MARKETPLACE=1. */
    @Test
    fun liveMarketplace() = runBlocking {
        assumeTrue(System.getenv("LIVE_MARKETPLACE") == "1")
        val repo = MarketplaceRepository(OkHttpClient())
        for (topic in RepoTopic.entries) {
            val page = repo.page(topic, 1, SortMode.STARS)
            println("${topic.topic}: ${page.totalRepos} repos, page 1 -> ${page.items.size} items, next=${page.nextPage}")
            assertTrue(page.items.isNotEmpty())
        }
        // Walk every theme page, then install each Android-compatible theme's color.ini.
        val themes = mutableListOf<io.github.afrizz19.spicetify.marketplace.CommunityItem>()
        var p: Int? = 1
        while (p != null) {
            val page = repo.page(RepoTopic.THEMES, p, SortMode.STARS)
            themes += page.items
            p = page.nextPage
        }
        val compatible = themes.filter { it.androidCompatible }
        var ok = 0
        val failed = mutableListOf<String>()
        compatible.forEach { item ->
            runCatching { repo.download(item) }
                .onSuccess { ok++; assertTrue(ColorIni.parse(it.colorIni).isNotEmpty()) }
                .onFailure { failed += "${item.repoUrl} [${item.title}]: ${it.message?.take(80)}" }
        }
        println("THEMES: ${themes.size} listed, ${compatible.size} declare colour schemes, $ok installed OK, ${failed.size} failed")
        failed.forEach { println("  FAILED $it") }
        assertTrue("most compatible themes should install", ok >= compatible.size * 0.8)
    }
}
