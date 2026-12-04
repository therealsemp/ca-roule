package app.caroule.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.caroule.R
import app.caroule.account.port.UnknownEmailException
import app.caroule.ui.theme.CaRouleTheme
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Google's account picker itself can only be checked on a phone; here it is replaced by [picked]. */
@Config(qualifiers = "w411dp-h891dp")
@RunWith(RobolectricTestRunner::class)
class SignInScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private var picked: GoogleSignInResult = GoogleSignInResult.SignedIn("google-jwt", "julien@example.com")
    private var serverError: IOException? = null
    private val sentToServer = mutableListOf<String>()
    private var signedIn = false

    private fun text(id: Int, vararg args: Any) = compose.activity.getString(id, *args)

    private fun tapSignIn() {
        compose.setContent {
            CaRouleTheme {
                SignInScreen(
                    pickGoogleAccount = { picked },
                    signIn = { googleIdToken -> sentToServer += googleIdToken; serverError?.let { throw it } },
                    onSignedIn = { signedIn = true },
                )
            }
        }
        compose.onNodeWithText(text(R.string.signin_button)).performClick()
        compose.waitForIdle()
    }

    @Test
    fun `the Google ID token is sent to the server, then the app goes on`() {
        tapSignIn()
        assertEquals(listOf("google-jwt"), sentToServer)
        assertTrue(signedIn)
    }

    @Test
    fun `an address unknown to the server is named in a clear error`() {
        serverError = UnknownEmailException("HTTP 403")
        tapSignIn()
        compose.onNodeWithText(text(R.string.signin_unknown_email, "julien@example.com")).assertIsDisplayed()
        assertFalse(signedIn)
    }

    @Test
    fun `a server that cannot be reached is explained`() {
        serverError = IOException("timeout")
        tapSignIn()
        compose.onNodeWithText(text(R.string.signin_failed, "timeout")).assertIsDisplayed()
        assertFalse(signedIn)
    }

    @Test
    fun `no Google account on the phone is explained`() {
        picked = GoogleSignInResult.NoGoogleAccount
        tapSignIn()
        compose.onNodeWithText(text(R.string.signin_no_google_account)).assertIsDisplayed()
        assertTrue(sentToServer.isEmpty())
    }

    @Test
    fun `closing Google's account picker is not an error`() {
        picked = GoogleSignInResult.Cancelled
        tapSignIn()
        compose.onNodeWithText(text(R.string.signin_button)).assertIsDisplayed()
        assertTrue(sentToServer.isEmpty())
        assertFalse(signedIn)
    }
}
