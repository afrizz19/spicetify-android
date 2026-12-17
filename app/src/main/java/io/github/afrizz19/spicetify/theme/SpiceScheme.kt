package io.github.afrizz19.spicetify.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * A resolved Spicetify colour scheme. Field names follow the keys used in color.ini so
 * marketplace themes map one-to-one. Missing keys fall back the same way Spicetify does.
 */
data class SpiceScheme(
    val text: Color,
    val subtext: Color,
    val main: Color,
    val mainSecondary: Color,
    val sidebar: Color,
    val player: Color,
    val card: Color,
    val shadow: Color,
    val selectedRow: Color,
    val button: Color,
    val buttonActive: Color,
    val buttonSecondary: Color,
    val buttonDisabled: Color,
    val tabActive: Color,
    val notification: Color,
    val notificationError: Color,
    val navActive: Color,
    val navActiveText: Color,
    val playButton: Color,
    val playbackBar: Color,
    val misc: Color,
) {
    val isDark: Boolean get() = main.luminance() < 0.5f

    fun toMaterial(): ColorScheme {
        val onButton = contrastOn(button)
        val base = if (isDark) darkColorScheme() else lightColorScheme()
        return base.copy(
            primary = button,
            onPrimary = onButton,
            primaryContainer = buttonActive.copy(alpha = 1f),
            onPrimaryContainer = contrastOn(buttonActive),
            secondary = buttonActive,
            onSecondary = contrastOn(buttonActive),
            secondaryContainer = navActive,
            onSecondaryContainer = navActiveText,
            tertiary = playbackBar,
            onTertiary = contrastOn(playbackBar),
            background = main,
            onBackground = text,
            surface = main,
            onSurface = text,
            surfaceVariant = card,
            onSurfaceVariant = subtext,
            surfaceTint = button,
            surfaceContainerLowest = mainSecondary,
            surfaceContainerLow = sidebar,
            surfaceContainer = player,
            surfaceContainerHigh = card,
            surfaceContainerHighest = tabActive,
            inverseSurface = text,
            inverseOnSurface = main,
            inversePrimary = buttonActive,
            outline = subtext.copy(alpha = 0.6f),
            outlineVariant = buttonDisabled,
            error = if (notificationError.luminance() in 0.05f..0.95f) notificationError else Color(0xFFE22134),
            onError = Color.White,
            scrim = shadow,
        )
    }

    companion object {
        /** Spicetify's own fallback palette (dark, green accent). */
        val Fallback: SpiceScheme by lazy { fromMap("Fallback", emptyMap()) }

        fun fromMap(@Suppress("UNUSED_PARAMETER") name: String, colors: Map<String, String>): SpiceScheme {
            fun c(vararg keys: String, default: String): Color {
                for (k in keys) colors[k]?.let { return hex(it) }
                return hex(default)
            }
            val main = c("main", default = "121212")
            // Some themes omit text colours: derive them from the background so light themes stay readable.
            val mainIsDark = main.luminance() < 0.5f
            val text = c("text", default = if (mainIsDark) "ffffff" else "111111")
            val subtext = c("subtext", default = if (mainIsDark) "b3b3b3" else "555555")
            val button = c("button", "accent", "button-active", "accent-active", default = "1ed760")
            return SpiceScheme(
                text = text,
                subtext = subtext,
                main = main,
                mainSecondary = c("main-secondary", "sidebar", "main", default = "000000"),
                sidebar = c("sidebar", "main", default = "000000"),
                player = c("player", "main-elevated", "main", default = "181818"),
                card = c("card", "main-elevated", "highlight", "player", default = "282828"),
                shadow = c("shadow", default = "000000"),
                selectedRow = c("selected-row", "text", default = "ffffff"),
                button = button,
                buttonActive = c("button-active", "accent-active", "button", "accent", default = "1ed760"),
                buttonSecondary = c("button-secondary", "subtext", default = "b3b3b3"),
                buttonDisabled = c("button-disabled", "border-inactive", default = "535353"),
                tabActive = c("tab-active", "highlight-elevated", "highlight", "card", default = "333333"),
                notification = c("notification", default = "3d91f4"),
                notificationError = c("notification-error", default = "e22134"),
                navActive = c("nav-active", "button", "accent", default = "1ed760"),
                navActiveText = c("nav-active-text", "main", default = "121212"),
                playButton = c("play-button", "button", "accent", default = "1ed760"),
                playbackBar = c("playback-bar", "button", "accent", default = "1ed760"),
                misc = c("misc", default = "7f7f7f"),
            )
        }

        fun hex(value: String): Color {
            val v = ColorIni.normalizeHex(value) ?: return Color.Magenta
            return Color(0xFF000000 or v.toLong(16))
        }

        fun contrastOn(bg: Color): Color =
            if (bg.luminance() > 0.45f) Color(0xFF111111) else Color.White
    }
}
