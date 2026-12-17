package io.github.afrizz19.spicetify.data

import kotlinx.serialization.Serializable

/** A theme the user has installed (from the marketplace, a file, or built in). */
@Serializable
data class InstalledTheme(
    val id: String,
    val name: String,
    val author: String = "",
    val colorIni: String,
    val previewUrl: String? = null,
    val source: String? = null,
    val builtIn: Boolean = false,
)

/** An entry in the Trash Bin extension. */
@Serializable
data class TrashItem(
    val uri: String,
    val name: String,
    val subtitle: String = "",
    val type: Type,
) {
    @Serializable
    enum class Type { TRACK, ARTIST }
}

/** A saved position, created by the Bookmark extension. */
@Serializable
data class Bookmark(
    val uri: String,
    val name: String,
    val artist: String,
    val imageUrl: String? = null,
    val positionMs: Long,
    val contextUri: String? = null,
    val createdAt: Long,
)
