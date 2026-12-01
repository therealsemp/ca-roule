package app.caroule.ui

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.caroule.R
import app.caroule.domain.model.RideStats
import app.caroule.domain.model.TrackPoint
import app.caroule.domain.model.TrackingProblem
import app.caroule.domain.model.TrackingStatus
import app.caroule.domain.model.TrackingStatus.Phase
import app.caroule.ui.theme.CaRouleTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.Shadows.shadowOf

// A phone-sized screen (Robolectric's default is tiny and would push the buttons off screen).
@Config(qualifiers = "w411dp-h891dp")
@RunWith(RobolectricTestRunner::class)
class TrackingScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val status = MutableStateFlow(TrackingStatus())
    private var settingsOpened = false

    private fun text(id: Int, vararg args: Any) = compose.activity.getString(id, *args)
    private fun plural(id: Int, n: Int) = compose.activity.resources.getQuantityString(id, n, n)

    @Before
    fun setUp() {
        compose.setContent {
            CaRouleTheme {
                TrackingScreen(status = status, firstName = "Julien", onPermissionDenied = {}, onEditSettings = { settingsOpened = true })
            }
        }
    }

    @Test
    fun `home asks the cyclist by name and shows the start button and the settings`() {
        compose.onNodeWithText(text(R.string.tracking_home_greeting)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tracking_home_name, "Julien")).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tracking_start)).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.tracking_settings_button)).performClick()
        assertTrue(settingsOpened)
    }

    @Test
    fun `while starting, the start button waits`() {
        status.value = TrackingStatus(Phase.STARTING)
        compose.onNodeWithText(text(R.string.tracking_starting)).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.tracking_settings_button)).assertIsNotEnabled()
    }

    @Test
    fun `a ride in progress shows the figures and the stop button, without settings`() {
        val stats = RideStats().add(TrackPoint(0, 45.00, 5.0, 5.0)).add(TrackPoint(720_000, 45.10, 5.0, 5.0))
        status.value = TrackingStatus(Phase.TRACKING, shareUrl = "https://x/s/r1", stats = stats)

        compose.onNodeWithText(text(R.string.tracking_active)).assertIsDisplayed()
        compose.onNodeWithText("11,1 km").assertIsDisplayed()
        compose.onNodeWithText("12 min").assertIsDisplayed()
        compose.onNodeWithText("55,6 km/h").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tracking_waiting_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tracking_stop)).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.tracking_settings_button)).assertDoesNotExist()
    }

    @Test
    fun `packets waiting for the network are shown in the status pill`() {
        status.value = TrackingStatus(Phase.TRACKING, pendingTrackPointPackets = 2, problem = TrackingProblem.SendFailed("offline"))
        compose.onNodeWithText(text(R.string.tracking_offline_title)).assertIsDisplayed()
        compose.onNodeWithText(plural(R.plurals.tracking_track_point_packets_waiting, 2)).assertIsDisplayed()
    }

    @Test
    fun `the last send is shown with its age`() {
        status.value = TrackingStatus(Phase.TRACKING, lastSentAt = System.currentTimeMillis())
        compose.onNodeWithText(text(R.string.tracking_sent_title)).assertIsDisplayed()
    }

    @Test
    fun `stopping shows that the last points are being sent`() {
        status.value = TrackingStatus(Phase.STOPPING, shareUrl = "https://x/s/r1")
        compose.onAllNodesWithText(text(R.string.tracking_stopping)).onFirst().assertIsDisplayed()
    }

    @Test
    fun `the share button sends the tracking link`() {
        status.value = TrackingStatus(Phase.TRACKING, shareUrl = "https://x/s/r1")
        compose.onNodeWithText(text(R.string.tracking_share_link)).performClick()

        val chooser = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        @Suppress("DEPRECATION")
        val send = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(text(R.string.tracking_share_message, "https://x/s/r1"), send.getStringExtra(Intent.EXTRA_TEXT))
    }

    @Test
    fun `a refused token at start leads to the settings`() {
        status.value = TrackingStatus(problem = TrackingProblem.TokenRejected)
        compose.onNodeWithText(text(R.string.tracking_problem_token_rejected)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tracking_token_rejected_open_settings)).performClick()
        assertTrue(settingsOpened)
    }

    @Test
    fun `a refused token during a ride is not shown as a network problem`() {
        status.value = TrackingStatus(Phase.TRACKING, pendingTrackPointPackets = 2, problem = TrackingProblem.TokenRejected)
        compose.onNodeWithText(text(R.string.tracking_token_rejected_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tracking_offline_title)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.tracking_token_rejected_open_settings)).performClick()
        assertTrue(settingsOpened)
    }

    @Test
    fun `problems are explained on the home screen`() {
        status.value = TrackingStatus(problem = TrackingProblem.LocationPermissionMissing)
        compose.onNodeWithText(text(R.string.tracking_problem_location_permission)).assertIsDisplayed()

        status.value = TrackingStatus(problem = TrackingProblem.StartFailed("HTTP 500"))
        compose.onNodeWithText(text(R.string.tracking_problem_start_failed, "HTTP 500")).assertIsDisplayed()
    }
}
