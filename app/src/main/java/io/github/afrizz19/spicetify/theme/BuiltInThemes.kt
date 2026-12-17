package io.github.afrizz19.spicetify.theme

import io.github.afrizz19.spicetify.data.InstalledTheme

/** Themes that ship with the app, written in the same color.ini format as marketplace themes. */
object BuiltInThemes {

    const val DEFAULT_ID = "builtin:spice"

    private val SPICE = """
        [Classic]
        ; Dark grey with Spotify-ish green
        text               = ffffff
        subtext            = b3b3b3
        main               = 121212
        main-secondary     = 0a0a0a
        sidebar            = 000000
        player             = 181818
        card               = 242424
        shadow             = 000000
        selected-row       = ffffff
        button             = 1ed760
        button-active      = 1fdf64
        button-secondary   = b3b3b3
        button-disabled    = 535353
        tab-active         = 333333
        notification       = 3d91f4
        notification-error = e22134
        nav-active         = 1ed760
        nav-active-text    = 121212
        play-button        = 1ed760
        playback-bar       = 1ed760
        misc               = 7f7f7f

        [Ember]
        ; Warm orange on charcoal
        text               = f5e6dc
        subtext            = b9a89c
        main               = 1a1412
        main-secondary     = 120e0d
        sidebar            = 120e0d
        player             = 221a17
        card               = 2b211d
        shadow             = 000000
        selected-row       = f5e6dc
        button             = ff7a3d
        button-active      = ff9259
        button-secondary   = c58a6a
        button-disabled    = 4a3c36
        tab-active         = 3a2d28
        notification       = ff7a3d
        notification-error = e5484d
        nav-active         = ff7a3d
        nav-active-text    = 1a1412
        play-button        = ff7a3d
        playback-bar       = ff7a3d
        misc               = 8a7a70

        [Lagoon]
        ; Teal on deep navy
        text               = e0f4f5
        subtext            = 93b4ba
        main               = 0d1b24
        main-secondary     = 08131a
        sidebar            = 08131a
        player             = 12242f
        card               = 17303d
        shadow             = 02070a
        selected-row       = e0f4f5
        button             = 2ec4b6
        button-active      = 47d9cb
        button-secondary   = 6fa8ad
        button-disabled    = 2a4250
        tab-active         = 1e3b4a
        notification       = 2ec4b6
        notification-error = ef6461
        nav-active         = 2ec4b6
        nav-active-text    = 0d1b24
        play-button        = 2ec4b6
        playback-bar       = 2ec4b6
        misc               = 5d7f88

        [Midnight]
        ; Violet on near-black
        text               = ece8ff
        subtext            = a8a2c8
        main               = 0f0d17
        main-secondary     = 09080f
        sidebar            = 09080f
        player             = 16131f
        card               = 1e1a2b
        shadow             = 000000
        selected-row       = ece8ff
        button             = a78bfa
        button-active      = c4b5fd
        button-secondary   = 8d84b8
        button-disabled    = 37314d
        tab-active         = 2a2440
        notification       = a78bfa
        notification-error = f87171
        nav-active         = a78bfa
        nav-active-text    = 0f0d17
        play-button        = a78bfa
        playback-bar       = a78bfa
        misc               = 6b6490

        [Paper]
        ; Light theme, ink-blue accent
        text               = 1d1d1f
        subtext            = 5f6368
        main               = fafaf7
        main-secondary     = f0efe9
        sidebar            = f0efe9
        player             = ffffff
        card               = ecebe4
        shadow             = b8b8b0
        selected-row       = 1d1d1f
        button             = 2f5bea
        button-active      = 1f46c8
        button-secondary   = 5f6368
        button-disabled    = c9c9c2
        tab-active         = e2e1d9
        notification       = 2f5bea
        notification-error = c5221f
        nav-active         = 2f5bea
        nav-active-text    = ffffff
        play-button        = 2f5bea
        playback-bar       = 2f5bea
        misc               = 9a9a93
    """.trimIndent()

    val all: List<InstalledTheme> = listOf(
        InstalledTheme(
            id = DEFAULT_ID,
            name = "Spice",
            author = "Built-in",
            colorIni = SPICE,
            builtIn = true,
        )
    )
}
