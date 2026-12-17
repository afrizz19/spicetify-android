package io.github.afrizz19.spicetify

import io.github.afrizz19.spicetify.theme.BuiltInThemes
import io.github.afrizz19.spicetify.theme.ColorIni
import io.github.afrizz19.spicetify.theme.SpiceScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import androidx.compose.ui.graphics.luminance
import java.io.File

class ColorIniTest {

    @Test
    fun parsesSchemesCommentsAndHexForms() {
        val ini = """
            ; leading comment
            [Dark]
            ; Green on grey
            text     = 8BC34A
            subtext  = #b4b4b4   ; trailing comment
            main     = fff
            card     = ff242424
            button   = ${'$'}{xrdb:color2:#1ed760}
            bogus    = not-a-colour

            [Empty]

            # hash comment line
            [Light]
            main = ffffff
        """.trimIndent()

        val schemes = ColorIni.parse(ini)
        assertEquals(listOf("Dark", "Light"), schemes.map { it.name })
        val dark = schemes[0].colors
        assertEquals("8bc34a", dark["text"])
        assertEquals("b4b4b4", dark["subtext"])
        assertEquals("ffffff", dark["main"])
        assertEquals("242424", dark["card"])
        assertEquals("1ed760", dark["button"])
        assertNull(dark["bogus"])
    }

    @Test
    fun roundTripsThroughWrite() {
        val original = ColorIni.parse("[A]\ntext = 112233\nmain = 445566\n[B]\nmain = 000000\n")
        assertEquals(original, ColorIni.parse(ColorIni.write(original)))
    }

    @Test
    fun builtInThemesAreValid() {
        BuiltInThemes.all.forEach { theme ->
            val schemes = ColorIni.parse(theme.colorIni)
            assertEquals(5, schemes.size)
            schemes.forEach { assertTrue("${it.name} too few keys", it.colors.size >= 20) }
        }
    }

    private fun contrast(a: androidx.compose.ui.graphics.Color, b: androidx.compose.ui.graphics.Color): Double {
        val la = a.luminance() + 0.05
        val lb = b.luminance() + 0.05
        return maxOf(la, lb) / minOf(la, lb)
    }

    @Test
    fun missingTextIsDerivedFromBackground() {
        val light = SpiceScheme.fromMap("x", mapOf("main" to "fafafa"))
        assertTrue(contrast(light.text, light.main) > 7)
        val dark = SpiceScheme.fromMap("x", mapOf("main" to "101010"))
        assertTrue(contrast(dark.text, dark.main) > 7)
    }

    @Test
    fun understandsAccentVocabulary() {
        val s = SpiceScheme.fromMap("x", mapOf("main" to "1e1e2e", "accent" to "cba6f7", "highlight" to "313244"))
        assertEquals(SpiceScheme.hex("cba6f7"), s.button)
        assertEquals(SpiceScheme.hex("cba6f7"), s.playbackBar)
        assertEquals(SpiceScheme.hex("313244"), s.card)
    }

    @Test
    fun missingKeysFallBackLikeSpicetify() {
        val s = SpiceScheme.fromMap("x", mapOf("main" to "ffffff", "button" to "ff0000"))
        assertFalse(s.isDark)
        assertEquals(s.main, s.sidebar) // sidebar falls back to main
        assertEquals(s.button, s.playButton) // play-button falls back to button
        assertEquals(s.button, s.playbackBar)
        assertTrue(SpiceScheme.Fallback.isDark)
    }

    /**
     * Runs the parser over real marketplace themes. Download them and point THEMES_DIR at the folder:
     * every *.ini file must yield at least one scheme with core colours.
     */
    @Test
    fun parsesEveryMarketplaceTheme() {
        val dir = System.getenv("THEMES_DIR")?.let(::File)
        assumeTrue("THEMES_DIR not set", dir != null && dir.isDirectory)
        val files = dir!!.listFiles { f -> f.name.endsWith(".ini") }!!.sortedBy { it.name }
        assertTrue(files.isNotEmpty())
        var total = 0
        var cssOnly = 0
        files.forEach { f ->
            val schemes = ColorIni.parse(f.readText())
            if (schemes.isEmpty()) {
                // Placeholder color.ini (CSS-only theme): MarketplaceRepository refuses these.
                cssOnly++
                println("${f.name}: no schemes (CSS-only)")
                return@forEach
            }
            schemes.forEach { s ->
                assertTrue("${f.name}[${s.name}] has no colours", s.colors.isNotEmpty())
                val spice = SpiceScheme.fromMap(s.name, s.colors)
                spice.toMaterial()
                // Text must stay readable against the background even when the theme omits it.
                val contrast = contrast(spice.text, spice.main)
                assertTrue("${f.name}[${s.name}] text contrast $contrast", contrast >= 1.5)
            }
            total += schemes.size
            println("${f.name}: ${schemes.size} schemes (${schemes.joinToString { it.name }})")
        }
        println("TOTAL: ${files.size} themes, $total schemes, $cssOnly CSS-only")
        assertTrue("most themes should have schemes", cssOnly * 4 < files.size)
    }
}
