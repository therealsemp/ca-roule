package app.caroule.ui

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.caroule.R
import app.caroule.domain.model.TrackingProblem
import app.caroule.domain.model.TrackingStatus
import app.caroule.domain.model.TrackingStatus.Phase
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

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
            TrackingScreen(status = status, onPermissionDenied = {}, onEditSettings = { settingsOpened = true })
        }
    }

    @Test
    fun `idle shows the start button and the settings`() {
        compose.onNodeWithText(text(R.string.tracking_start)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tracking_settings_button)).performClick()
        assertTrue(settingsOpened)
    }

    @Test
    fun `starting and stopping show what is going on`() {
        status.value = TrackingStatus(Phase.STARTING)
        compose.onNodeWithText(text(R.string.tracking_starting)).assertIsDisplayed()

        status.value = TrackingStatus(Phase.STOPPING, shareUrl = "https://x/s/r1")
        compose.onNodeWithText(text(R.string.tracking_stopping)).assertIsDisplayed()
    }

    @Test
    fun `tracking shows the stop button, counters and problem, without settings`() {
        status.value = TrackingStatus(
            Phase.TRACKING,
            shareUrl = "https://x/s/r1",
            pointsSinceStart = 1,
            pendingTrackPointPackets = 2,
            problem = TrackingProblem.SendFailed("offline"),
        )
        compose.onNodeWithText(text(R.string.tracking_stop)).assertIsDisplayed()
        compose.onNodeWithText(plural(R.plurals.tracking_points_recorded, 1)).assertIsDisplayed()
        compose.onNodeWithText(plural(R.plurals.tracking_track_point_packets_waiting, 2)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tracking_problem_send_failed, "offline")).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tracking_settings_button)).assertDoesNotExist()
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
    fun `a missing location permission is explained`() {
        status.value = TrackingStatus(problem = TrackingProblem.LocationPermissionMissing)
        compose.onNodeWithText(text(R.string.tracking_problem_location_permission)).assertIsDisplayed()
    }
}
