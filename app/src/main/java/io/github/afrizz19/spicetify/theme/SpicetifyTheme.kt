package io.github.afrizz19.spicetify.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import io.github.afrizz19.spicetify.data.AppPrefs
import io.github.afrizz19.spicetify.data.InstalledTheme

/** Spicetify-specific colours that have no Material slot (sidebar, player bar, play button...). */
val LocalSpice = staticCompositionLocalOf { SpiceScheme.Fallback }

data class ResolvedTheme(val theme: InstalledTheme, val schemes: List<ColorIni.Scheme>, val scheme: ColorIni.Scheme?)

fun resolveTheme(prefs: AppPrefs): ResolvedTheme {
    val theme = prefs.allThemes.firstOrNull { it.id == prefs.activeThemeId } ?: BuiltInThemes.all.first()
    val schemes = ColorIni.parse(theme.colorIni)
    val scheme = schemes.firstOrNull { it.name == prefs.activeScheme } ?: schemes.firstOrNull()
    return ResolvedTheme(theme, schemes, scheme)
}

fun schemeOf(s: ColorIni.Scheme?): SpiceScheme = s?.let { SpiceScheme.fromMap(it.name, it.colors) } ?: SpiceScheme.Fallback

@Composable
fun SpicetifyTheme(prefs: AppPrefs, content: @Composable () -> Unit) {
    val resolved = remember(prefs.activeThemeId, prefs.activeScheme, prefs.installedThemes) { resolveTheme(prefs) }
    val spice = remember(resolved) { schemeOf(resolved.scheme) }
    val target = remember(spice) { spice.toMaterial() }
    val colors = animated(target)
    CompositionLocalProvider(LocalSpice provides spice) {
        MaterialTheme(colorScheme = colors, content = content)
    }
}

/** Cross-fades the main slots so switching schemes feels smooth. */
@Composable
private fun animated(target: ColorScheme): ColorScheme {
    @Composable
    fun a(c: Color) = animateColorAsState(c, tween(350), label = "scheme").value
    return target.copy(
        primary = a(target.primary),
        onPrimary = a(target.onPrimary),
        secondary = a(target.secondary),
        tertiary = a(target.tertiary),
        background = a(target.background),
        onBackground = a(target.onBackground),
        surface = a(target.surface),
        onSurface = a(target.onSurface),
        surfaceVariant = a(target.surfaceVariant),
        onSurfaceVariant = a(target.onSurfaceVariant),
        surfaceContainer = a(target.surfaceContainer),
        surfaceContainerHigh = a(target.surfaceContainerHigh),
        surfaceContainerLow = a(target.surfaceContainerLow),
        secondaryContainer = a(target.secondaryContainer),
        onSecondaryContainer = a(target.onSecondaryContainer),
    )
}
