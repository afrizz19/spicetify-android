package io.github.afrizz19.spicetify

import io.github.afrizz19.spicetify.lyrics.Lrc
import org.junit.Assert.assertEquals
import org.junit.Test

class LrcTest {
    private val lrc = """
        [ar:Someone]
        [00:01.50] First
        [00:05.2]Second
        [01:02.345] Third
        [00:10.00][00:20.00] Chorus
        [00:30.00]
    """.trimIndent()

    @Test
    fun parsesTimestampsAndSorts() {
        val lines = Lrc.parse(lrc)
        assertEquals(listOf(1500L, 5200L, 10_000L, 20_000L, 30_000L, 62_345L), lines.map { it.timeMs })
        assertEquals("Chorus", lines[2].text)
        assertEquals("Chorus", lines[3].text)
        assertEquals("", lines[4].text)
    }

    @Test
    fun findsActiveLine() {
        val lines = Lrc.parse(lrc)
        assertEquals(-1, Lrc.activeIndex(lines, 0))
        assertEquals(0, Lrc.activeIndex(lines, 1500))
        assertEquals(1, Lrc.activeIndex(lines, 9_999))
        assertEquals(3, Lrc.activeIndex(lines, 25_000))
        assertEquals(5, Lrc.activeIndex(lines, 999_999))
    }
}
