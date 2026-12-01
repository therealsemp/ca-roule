package app.caroule.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import app.caroule.R
import app.caroule.domain.model.ServerSettings
import app.caroule.domain.model.User
import app.caroule.domain.port.TokenRejectedException
import app.caroule.ui.theme.CaRouleTheme
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// A phone-sized screen (Robolectric's default is tiny and would push the buttons off screen).
@Config(qualifiers = "w411dp-h891dp")
@RunWith(RobolectricTestRunner::class)
class SettingsScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var saved: ServerSettings? = null
    private var savedName: String? = null
    private var tested: ServerSettings? = null
    private var wentBack = false

    private fun text(id: Int, vararg args: Any) = compose.activity.getString(id, *args)

    private fun show(initial: ServerSettings? = null, testConnection: suspend (ServerSettings) -> User) {
        compose.setContent {
            CaRouleTheme {
                SettingsScreen(
                    initial = initial,
                    testConnection = { tested = it; testConnection(it) },
                    onSave = { settings, firstName -> saved = settings; savedName = firstName },
                    onBack = if (initial != null) ({ wentBack = true }) else null,
                )
            }
        }
    }

    private fun fill(url: String, token: String) {
        compose.onNodeWithText(text(R.string.settings_server_url)).performTextReplacement(url)
        compose.onNodeWithText(text(R.string.settings_token)).performTextReplacement(token)
    }

    @Test
    fun `save is disabled until the URL and the token are filled, then checks and saves them trimmed`() {
        show { User(1, "julien@example.com", "Julien") }
        compose.onNodeWithText(text(R.string.settings_save)).assertIsNotEnabled()

        fill(" http://10.0.2.2:8787 ", " secret ")
        compose.onNodeWithText(text(R.string.settings_save)).assertIsEnabled().performClick()
        compose.waitForIdle()
        assertEquals(ServerSettings("http://10.0.2.2:8787", "secret"), tested)
        assertEquals(ServerSettings("http://10.0.2.2:8787", "secret"), saved)
        assertEquals("Julien", savedName)
    }

    @Test
    fun `a refused token is said plainly`() {
        show { throw TokenRejectedException("HTTP 401: unauthorized") }
        fill("https://caroule.test", "wrong")
        compose.onNodeWithText(text(R.string.settings_test)).performClick()

        compose.onNodeWithText(text(R.string.settings_token_rejected)).assertExists()
    }

    @Test
    fun `settings are not saved if the connection fails`() {
        show { throw IOException("HTTP 401: unauthorized") }
        fill("https://caroule.test", "wrong")
        compose.onNodeWithText(text(R.string.settings_save)).performClick()

        compose.onNodeWithText(text(R.string.settings_connection_failed, "HTTP 401: unauthorized")).assertExists()
        assertNull(saved)
    }

    @Test
    fun `while checking, the buttons are locked and the check is shown`() {
        val answer = CompletableDeferred<User>()
        show { answer.await() }
        fill("https://caroule.test", "secret")
        compose.onNodeWithText(text(R.string.settings_test)).performClick()

        compose.onNodeWithText(text(R.string.settings_checking)).assertExists()
        compose.onNodeWithText(text(R.string.settings_test)).assertIsNotEnabled()
        compose.onNodeWithText(text(R.string.settings_save)).assertIsNotEnabled()

        answer.complete(User(1, "julien@example.com", "Julien"))
        compose.onNodeWithText(text(R.string.settings_connected_as, "Julien")).assertExists()
        compose.onNodeWithText(text(R.string.settings_save)).assertIsEnabled()
    }

    @Test
    fun `test connection greets the user`() {
        show { User(1, "julien@example.com", "Julien") }
        fill("https://caroule.test", "secret")
        compose.onNodeWithText(text(R.string.settings_test)).performClick()

        compose.onNodeWithText(text(R.string.settings_connected_as, "Julien")).assertExists()
        assertEquals(ServerSettings("https://caroule.test", "secret"), tested)
    }

    @Test
    fun `test connection shows why it failed`() {
        show { throw IOException("HTTP 401: unauthorized") }
        fill("https://caroule.test", "wrong")
        compose.onNodeWithText(text(R.string.settings_test)).performClick()

        compose.onNodeWithText(text(R.string.settings_connection_failed, "HTTP 401: unauthorized")).assertExists()
    }

    @Test
    fun `existing settings are shown for editing`() {
        show(initial = ServerSettings("https://caroule.test", "secret")) { error("not called") }
        compose.onNodeWithText("https://caroule.test").assertExists()
        compose.onNodeWithText(text(R.string.settings_save)).assertIsEnabled()
        compose.onNodeWithContentDescription(text(R.string.settings_back)).performClick()
        assertTrue(wentBack)
    }

    @Test
    fun `no way back before the app is configured`() {
        show { error("not called") }
        compose.onNodeWithContentDescription(text(R.string.settings_back)).assertDoesNotExist()
    }
}
