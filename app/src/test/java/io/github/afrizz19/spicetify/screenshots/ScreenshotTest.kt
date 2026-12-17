package io.github.afrizz19.spicetify.screenshots

import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.afrizz19.spicetify.MainActivity
import io.github.afrizz19.spicetify.SpicetifyApp
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders real screens with Robolectric and saves PNGs to app/build/outputs/roborazzi.
 * Run with: ./gradlew recordRoborazziDebug -PscreenshotTests
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String) = compose.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")

    private fun applyScheme(theme: String, scheme: String) = runBlocking {
        val app = compose.activity.application as SpicetifyApp
        app.container.settings.setActiveTheme(theme, scheme)
        compose.waitForIdle()
    }

    @Test
    fun screens() {
        assumeTrue(System.getProperty("screenshots") == "true")
        compose.waitForIdle()
        shot("01_player_logged_out")

        compose.onNodeWithContentDescription("Settings").performClick()
        compose.waitForIdle()
        shot("02_settings")
        compose.onNodeWithContentDescription("Back").performClick()

        compose.onNodeWithText("Marketplace").performClick()
        compose.onNodeWithText("Extensions").performClick()
        compose.waitForIdle()
        shot("03_marketplace_extensions")

        compose.onNodeWithText("Installed").performClick()
        compose.waitForIdle()
        shot("04_installed_spice_classic")

        applyScheme("builtin:spice", "Ember")
        shot("05_installed_ember")
        applyScheme("builtin:spice", "Paper")
        shot("06_installed_paper")
        applyScheme("builtin:spice", "Lagoon")

        compose.onNodeWithText("Themes").performClick()
        compose.waitUntil(60_000) { compose.onAllNodesWithText("Install").fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        shot("07_marketplace_themes")

        compose.onNodeWithText("Extensions").performClick()
        compose.onNode(hasScrollToKeyAction()).performScrollToKey("controls")
        compose.waitUntil(60_000) { compose.onAllNodesWithText("GitHub").fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        shot("08_marketplace_community_extensions")

        compose.onNodeWithText("Apps").performClick()
        compose.waitForIdle()
        shot("09_marketplace_apps")
    }
}
