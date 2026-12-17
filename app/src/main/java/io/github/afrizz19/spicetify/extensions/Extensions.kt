package io.github.afrizz19.spicetify.extensions

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Explicit
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Android counterparts of popular Spicetify extensions. Desktop extensions are JavaScript
 * that patches Spotify's web UI; that UI doesn't exist on Android, so each one is
 * reimplemented natively on top of the Web API.
 */
data class ExtensionInfo(
    val id: String,
    val name: String,
    val description: String,
    val icon: ImageVector,
    /** Needs the background poller to do anything (as opposed to UI-only extensions). */
    val runsInBackground: Boolean = false,
    val needsPremium: Boolean = false,
)

object Extensions {
    const val FULL_APP_DISPLAY = "fullAppDisplay"
    const val TRASH_BIN = "trashbin"
    const val AUTO_SKIP_EXPLICIT = "autoSkipExplicit"
    const val SHUFFLE_PLUS = "shufflePlus"
    const val BOOKMARK = "bookmark"
    const val LOOPY_LOOP = "loopyLoop"
    const val KEEP_AWAKE = "keepAwake"

    val all = listOf(
        ExtensionInfo(
            FULL_APP_DISPLAY, "Full App Display",
            "Immersive Now Playing screen with a blurred album-art backdrop.",
            Icons.Filled.Fullscreen,
        ),
        ExtensionInfo(
            TRASH_BIN, "Trash Bin",
            "Throw songs or artists in the trash and they'll be skipped automatically whenever they come up.",
            Icons.Filled.Delete, runsInBackground = true, needsPremium = true,
        ),
        ExtensionInfo(
            AUTO_SKIP_EXPLICIT, "Auto Skip Explicit",
            "Skips any track marked explicit.",
            Icons.Filled.Explicit, runsInBackground = true, needsPremium = true,
        ),
        ExtensionInfo(
            SHUFFLE_PLUS, "Shuffle+",
            "True random shuffle (Fisher–Yates) of a playlist or your Liked Songs, instead of Spotify's weighted shuffle.",
            Icons.Filled.Shuffle, needsPremium = true,
        ),
        ExtensionInfo(
            BOOKMARK, "Bookmark",
            "Save the current track and position, then jump back to it later.",
            Icons.Filled.Bookmark,
        ),
        ExtensionInfo(
            LOOPY_LOOP, "Loopy Loop",
            "Mark a start and end point and loop that section of the song. Accuracy depends on the refresh interval.",
            Icons.Filled.Repeat, runsInBackground = true, needsPremium = true,
        ),
        ExtensionInfo(
            KEEP_AWAKE, "Keep Awake",
            "Keeps the screen on while Now Playing or Lyrics is open.",
            Icons.Filled.LightMode,
        ),
    )

    fun byId(id: String) = all.firstOrNull { it.id == id }
}
