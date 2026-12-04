package app.caroule.ui

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.caroule.R
import app.caroule.ui.theme.CaRouleTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@Config(qualifiers = "w411dp-h891dp")
@RunWith(RobolectricTestRunner::class)
class PreparePhoneScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private fun text(id: Int) = compose.activity.getString(id)

    private var states by mutableStateOf(PhonePermission.onThisPhone.associateWith { PermissionState.ToAsk })
    private val allowed = mutableListOf<PhonePermission>()
    private var settingsOpened = false
    private var continued = false

    private fun showContent() = compose.setContent {
        CaRouleTheme {
            PreparePhoneContent(
                states = states,
                onAllow = { allowed += it },
                onOpenSettings = { settingsOpened = true },
                onContinue = { continued = true },
            )
        }
    }

    @Test
    fun `each permission says what it is for, with a button that asks for it`() {
        showContent()
        for (permission in PhonePermission.onThisPhone) {
            compose.onNodeWithText(text(permission.title)).performScrollTo().assertIsDisplayed()
            compose.onNodeWithText(text(permission.reason)).assertIsDisplayed()
        }
        compose.onAllNodesWithText(text(R.string.prepare_allow))[2].performScrollTo().performClick()
        assertEquals(listOf(PhonePermission.onThisPhone[2]), allowed)
    }

    @Test
    fun `a granted permission shows a check mark instead of the button`() {
        states = states + (PhonePermission.Location to PermissionState.Granted)
        showContent()
        compose.onNodeWithContentDescription(text(R.string.prepare_granted)).assertIsDisplayed()
        assertEquals(PhonePermission.onThisPhone.size - 1, compose.onAllNodesWithText(text(R.string.prepare_allow)).fetchSemanticsNodes().size)
    }

    @Test
    fun `the SMS blocked by Android gives the steps and opens the settings`() {
        states = states + (PhonePermission.Sms to PermissionState.Refused)
        showContent()
        compose.onNodeWithText(text(R.string.prepare_sms_blocked)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.prepare_sms_blocked_step_1)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.prepare_sms_blocked_step_2)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.prepare_open_settings)).performScrollTo().performClick()
        assertTrue(settingsOpened)
    }

    @Test
    fun `another permission refused for good leads to the settings, without the SMS steps`() {
        states = states + (PhonePermission.Location to PermissionState.Refused)
        showContent()
        compose.onNodeWithText(text(R.string.prepare_refused)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(text(R.string.prepare_sms_blocked)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.prepare_open_settings)).performScrollTo().performClick()
        assertTrue(settingsOpened)
    }

    @Test
    fun `continue always leads home, even with nothing granted`() {
        showContent()
        compose.onNodeWithText(text(R.string.prepare_continue)).performScrollTo().performClick()
        assertTrue(continued)
    }

    @Test
    fun `the screen reads the permissions granted on the phone`() {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        compose.setContent { CaRouleTheme { PreparePhoneScreen(onContinue = {}) } }
        compose.onNodeWithContentDescription(text(R.string.prepare_granted)).assertIsDisplayed()
        assertFalse(PhonePermission.allGranted(compose.activity))

        shadowOf(compose.activity.application).grantPermissions(*PhonePermission.onThisPhone.flatMap { it.androidPermissions }.toTypedArray())
        assertTrue(PhonePermission.allGranted(compose.activity))
    }
}
