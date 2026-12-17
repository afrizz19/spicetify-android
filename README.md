# Spicetify for Android

An Android take on [Spicetify](https://spicetify.app/): themes, a marketplace, extensions and custom apps for Spotify, rebuilt natively for Android with Kotlin and Jetpack Compose.

> Unofficial. Not affiliated with Spotify or the Spicetify project.

![Screenshots](docs/screenshots.png)

## Why it isn't a straight port

Desktop Spicetify works by patching Spotify's **desktop** client, which is a web app (CEF/Chromium). It injects CSS for themes and JavaScript for extensions into that web UI.

The Android Spotify app is **native**: it has no HTML, CSS or JavaScript layer to inject into. The only way to change it directly is to decompile, modify and re-sign the Spotify APK. That breaks Spotify's terms, breaks on every update, and can get accounts flagged.

So this project keeps Spicetify's *ideas* and rebuilds them as a **companion app**. It drives your normal, unmodified Spotify through the official [Spotify Web API](https://developer.spotify.com/documentation/web-api):

| Spicetify (desktop)                 | Spicetify for Android                                                                 |
|-------------------------------------|---------------------------------------------------------------------------------------|
| `color.ini` themes                  | Same `color.ini` format, parsed and mapped to Material 3. Import any theme's file.    |
| `user.css`                          | Not possible on Android. Colour schemes only.                                         |
| Marketplace                         | Same data source as the desktop Marketplace: every GitHub repo tagged `spicetify-themes`, `spicetify-extensions` or `spicetify-apps`, read through its `manifest.json`, filtered by the official blocklist. |
| Extensions (JS)                     | Native Kotlin re-implementations (see below), toggled in the Marketplace.             |
| Custom apps                         | **Stats**, **Lyrics** (synced, via LRCLIB) and **New Releases** tabs.                  |
| Full App Display                    | Immersive Now Playing screen with a blurred album-art backdrop.                       |
| `spicetify` CLI                     | Not needed: everything is in-app.                                                     |

### Marketplace

It works like the desktop [Spicetify Marketplace](https://github.com/spicetify/marketplace). It searches GitHub by topic, skips archived and [blocklisted](https://github.com/spicetify/marketplace/blob/main/resources/blacklist.json) repos, reads each repo's `manifest.json`, and sorts by stars or by most recently updated. Pages load as you scroll.

| Tab        | On Android                                                                                                   |
|------------|--------------------------------------------------------------------------------------------------------------|
| Themes     | **Installable.** Each theme's `color.ini` schemes are downloaded and applied (its `user.css` is desktop-only). |
| Extensions | The native extensions below, plus the community's JavaScript extensions listed with a link to their repo.        |
| Apps       | Built-in Stats, Lyrics and New Releases, plus community custom apps listed with a link to their repo.         |
| Installed  | Your themes and schemes; import a `color.ini` from a file, a URL or pasted text.                             |

Community extensions, apps and CSS snippets are JavaScript and CSS written for Spotify's desktop web UI, so they can't run in the Android app.

### Extensions

| Extension            | What it does                                                                     | Needs Premium |
|----------------------|----------------------------------------------------------------------------------|:-------------:|
| Full App Display     | Blurred album-art backdrop on Now Playing                                        |               |
| Trash Bin            | Trash a song or artist and it gets skipped automatically                         | ✓             |
| Auto Skip Explicit   | Skips explicit tracks                                                            | ✓             |
| Shuffle+             | True Fisher–Yates shuffle of a playlist or Liked Songs                           | ✓             |
| Bookmark             | Save a track and position, then jump back to it later                            |               |
| Loopy Loop           | Loop an A–B section of a song                                                    | ✓             |
| Keep Awake           | Keeps the screen on in Now Playing and Lyrics                                    |               |

Trash Bin, Auto Skip Explicit and Loopy Loop can keep running while you're in the Spotify app. Turn on **Settings → Run extensions in background**. This starts a foreground service that polls the player and shows a silent notification.

> Spotify only allows *remote playback control* (play, skip, seek, queue) for **Premium** accounts. On Free, the stats, lyrics, releases, themes and marketplace all still work.

## Setup

1. Go to the [Spotify Developer Dashboard](https://developer.spotify.com/dashboard) and **create an app**. Tick **Web API**.
2. Add this **Redirect URI**: `spicetify-android://auth`
3. Copy the app's **Client ID**.
4. Install the APK, open **Settings**, paste the Client ID and tap **Log in with Spotify**.

Login uses the Authorization Code flow with PKCE, so no client secret is ever stored in the app. Spotify developer apps start in *development mode*, which only lets accounts you add under **User Management** in the dashboard log in.

You can also bake a Client ID into a build: `./gradlew assembleDebug -PspotifyClientId=<id>`.

## Building

Requirements: JDK 17+ and the Android SDK (platform 35).

```bash
./gradlew assembleDebug          # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # unit tests
```

Extra test options:

```bash
# Check the color.ini parser against real marketplace themes downloaded into a folder
THEMES_DIR=/path/to/color-ini-files ./gradlew testDebugUnitTest

# Load the live marketplace from GitHub and install every theme that declares colour schemes
LIVE_MARKETPLACE=1 ./gradlew testDebugUnitTest --tests '*MarketplaceTest*'

# Render screenshots on the JVM (Robolectric + Roborazzi), saved to app/build/outputs/roborazzi
./gradlew recordRoborazziDebug -PscreenshotTests --tests '*ScreenshotTest*'
# If Maven Central rate-limits you: -ProbolectricRepo=https://maven-central.storage-download.googleapis.com/maven2/
```

## Theme format

Themes use Spicetify's `color.ini` unchanged:

```ini
[Ember]
; Warm orange on charcoal
text          = f5e6dc
subtext       = b9a89c
main          = 1a1412
card          = 2b211d
button        = ff7a3d
playback-bar  = ff7a3d
```

All the standard keys are understood (`text`, `subtext`, `main`, `main-secondary`, `sidebar`, `player`, `card`, `shadow`, `selected-row`, `button`, `button-active`, `button-secondary`, `button-disabled`, `tab-active`, `notification`, `notification-error`, `nav-active`, `nav-active-text`, `play-button`, `playback-bar`, `misc`). So is the alternative vocabulary some themes use (`accent`, `accent-active`, `highlight`, `main-elevated`, `border-inactive`). `${xrdb:...:#hex}` references use their fallback colour. Missing keys fall back the way Spicetify does, and missing text colours are derived from the background so they stay readable.

Import themes from **Marketplace → Installed → +**, from a file, a URL or pasted text.

## Project layout

```
app/src/main/java/io/github/afrizz19/spicetify/
├── api/            Spotify Web API client and models
├── auth/           PKCE login
├── data/           DataStore-backed settings, installed themes, trash, bookmarks
├── extensions/     Extension registry, playback monitor (runs hooks), background service
├── lyrics/         LRCLIB client and LRC parser
├── marketplace/    spicetify-themes manifest and color.ini downloads
├── theme/          color.ini parser, Spicetify→Material 3 mapping, built-in themes
└── ui/             Compose screens: Player, Lyrics, Stats, Releases, Marketplace, Settings
```

## Credits

- [Spicetify](https://github.com/spicetify) and the authors of the community themes.
- Lyrics from [LRCLIB](https://lrclib.net).
