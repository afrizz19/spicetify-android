package io.github.afrizz19.spicetify.theme

/**
 * Parser for Spicetify's `color.ini` format.
 *
 * ```
 * [SchemeName]
 * ; comment
 * text    = 8bc34a
 * main    = ${xrdb:color0:#202020}   ; xrdb references fall back to their default
 * ```
 *
 * The output keeps the scheme order of the file and the raw hex strings, so a theme
 * downloaded from the Spicetify marketplace can be used on Android unchanged.
 */
object ColorIni {

    data class Scheme(val name: String, val colors: Map<String, String>)

    fun parse(text: String): List<Scheme> {
        val schemes = mutableListOf<Scheme>()
        var current: String? = null
        var colors = linkedMapOf<String, String>()

        fun flush() {
            val name = current ?: return
            if (colors.isNotEmpty()) schemes += Scheme(name, colors)
        }

        for (raw in text.lineSequence()) {
            val line = stripComment(raw).trim()
            if (line.isEmpty()) continue
            if (line.startsWith("[") && line.endsWith("]")) {
                flush()
                current = line.substring(1, line.length - 1).trim()
                colors = linkedMapOf()
                continue
            }
            val eq = line.indexOf('=')
            if (eq <= 0 || current == null) continue
            val key = line.substring(0, eq).trim().lowercase()
            val value = normalizeHex(line.substring(eq + 1).trim().split(' ', '\t').first()) ?: continue
            colors[key] = value
        }
        flush()
        return schemes
    }

    /** Serialises schemes back to color.ini text (used when exporting / storing). */
    fun write(schemes: List<Scheme>): String = buildString {
        schemes.forEachIndexed { i, s ->
            if (i > 0) append('\n')
            append('[').append(s.name).append("]\n")
            val width = s.colors.keys.maxOfOrNull { it.length } ?: 0
            s.colors.forEach { (k, v) -> append(k.padEnd(width)).append(" = ").append(v).append('\n') }
        }
    }

    private fun stripComment(line: String): String {
        // ';' and '#' start comments, but '#' may also prefix a hex colour ("text = #ffffff").
        var out = line
        val semi = out.indexOf(';')
        if (semi >= 0) out = out.substring(0, semi)
        val trimmed = out.trimStart()
        if (trimmed.startsWith("#")) return ""
        return out
    }

    /** Accepts `rrggbb`, `#rrggbb`, `rgb`, `aarrggbb`, and `${xrdb:name:#rrggbb}`. Returns lowercase `rrggbb`. */
    internal fun normalizeHex(value: String): String? {
        var v = value
        if (v.startsWith("\${") && v.endsWith("}")) {
            // ${xrdb:color0:#ffffff} -> use the fallback after the last ':'
            v = v.substring(2, v.length - 1).substringAfterLast(':', "")
        }
        v = v.trim().removePrefix("#").lowercase()
        if (!v.all { it in '0'..'9' || it in 'a'..'f' }) return null
        return when (v.length) {
            3 -> v.map { "$it$it" }.joinToString("")
            6 -> v
            8 -> v.substring(2) // drop alpha
            else -> null
        }
    }
}
