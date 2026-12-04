package app.caroule.ui

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import app.caroule.R
import app.caroule.contact.model.Contact
import app.caroule.contact.model.SmsDelivery
import app.caroule.contact.model.SmsFailure
import app.caroule.ride.model.RideInProgress
import app.caroule.ride.model.RideProblem
import app.caroule.ride.model.RideStats
import app.caroule.ride.model.RideStatus
import app.caroule.ride.model.RideStatus.Phase
import app.caroule.ride.model.RideType
import app.caroule.ride.model.TrackPoint
import app.caroule.ui.theme.CaRouleTheme
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

// A phone-sized screen (Robolectric's default is tiny and would push the buttons off screen).
@Config(qualifiers = "w411dp-h891dp")
@RunWith(RobolectricTestRunner::class)
class TrackingScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val status = MutableStateFlow(RideStatus())
    private val deliveries = MutableStateFlow(emptyList<SmsDelivery>())
    private val marie = Contact("1", "Marie Dupont", "+33600000001", null)
    private val paul = Contact("2", "Paul", "+33600000002", null)
    private var contacts by mutableStateOf(listOf(marie, paul))
    private var removed: Contact? = null
    private var signInAgainAsked = false
    private var checkingSignIn by mutableStateOf(false)
    private var serverUnreachable by mutableStateOf(false)
    private var retryAsked = false
    private var permissionsGranted by mutableStateOf(true)
    private var preparePhoneAsked = false
    private val lastRideType = RideType.RUNNING

    private fun text(id: Int, vararg args: Any) = compose.activity.getString(id, *args)
    private fun plural(id: Int, n: Int) = compose.activity.resources.getQuantityString(id, n, n)

    @Before
    fun setUp() {
        compose.setContent {
            CaRouleTheme {
                TrackingScreen(
                    status = status,
                    firstName = "Julien",
                    contacts = contacts,
                    smsDeliveries = deliveries,
                    onSmsDeliveriesSeen = { deliveries.value = emptyList() },
                    onAddContact = { null },
                    onRemoveContact = { removed = it },
                    onPermissionDenied = {},
                    onSignInAgain = { signInAgainAsked = true },
                    checkingSignIn = checkingSignIn,
                    serverUnreachable = serverUnreachable,
                    onRetry = { retryAsked = true },
                    onPreparePhone = if (permissionsGranted) null else ({ preparePhoneAsked = true }),
                    lastRideType = lastRideType,
                )
            }
        }
    }

    @Test
    fun `home asks the cyclist by name and shows the start button`() {
        compose.onNodeWithText(text(R.string.tracking_home_greeting)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tracking_home_name, "Julien")).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tracking_start)).assertIsDisplayed()
    }

    @Test
    fun `the ride types are offered above the start button, the last one used preselected, a tap picks another`() {
        val cycling = compose.onNodeWithText(text(R.string.tracking_ride_type_cycling))
        val running = compose.onNodeWithText(text(R.string.tracking_ride_type_running))
        val walking = compose.onNodeWithText(text(R.string.tracking_ride_type_walking))
        running.assertIsSelected()
        cycling.assertIsNotSelected()
        walking.assertIsNotSelected()

        walking.performClick()
        walking.assertIsSelected()
        running.assertIsNotSelected()
    }

    @Test
    fun `a missing permission shows a discreet line on the home screen, that opens the phone preparation`() {
        compose.onNodeWithText(text(R.string.tracking_permissions_incomplete)).assertDoesNotExist()

        permissionsGranted = false
        compose.onNodeWithText(text(R.string.tracking_permissions_incomplete)).performClick()
        assertTrue(preparePhoneAsked)
        compose.onNodeWithText(text(R.string.tracking_start)).assertIsEnabled()
    }

    @Test
    fun `while the server checks the token at launch, home shows a spinner instead of the contacts and the start button`() {
        checkingSignIn = true
        compose.onNodeWithText(text(R.string.tracking_home_name, "Julien")).assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.tracking_checking_sign_in)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tracking_start)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.tracking_contacts_title)).assertDoesNotExist()

        checkingSignIn = false
        compose.onNodeWithText(text(R.string.tracking_start)).assertIsDisplayed()
    }

    @Test
    fun `the contacts are shown with nobody selected, a tap selects one and a second tap unselects it`() {
        val marieFace = compose.onNodeWithContentDescription("Marie Dupont")
        compose.onNodeWithText(text(R.string.tracking_contacts_title)).assertIsDisplayed()
        marieFace.assert(hasStateDescription(text(R.string.tracking_contact_not_selected)))
        compose.onNodeWithContentDescription("Paul").assert(hasStateDescription(text(R.string.tracking_contact_not_selected)))
        compose.onNodeWithContentDescription(text(R.string.tracking_contacts_add)).assertIsDisplayed()

        marieFace.performClick()
        marieFace.assert(hasStateDescription(text(R.string.tracking_contact_selected)))
        marieFace.performClick()
        marieFace.assert(hasStateDescription(text(R.string.tracking_contact_not_selected)))
    }

    @Test
    fun `without any contact, a text next to plus explains what the contacts are for`() {
        compose.onNodeWithText(text(R.string.tracking_contacts_explanation)).assertDoesNotExist()

        contacts = emptyList()

        compose.onNodeWithText(text(R.string.tracking_contacts_explanation)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tracking_start)).assertIsDisplayed()
    }

    @Test
    fun `with many contacts, plus stays on screen and the faces scroll`() {
        contacts = (1..8).map { Contact("$it", "Contact $it", "+3360000000$it", null) }

        compose.onNodeWithContentDescription(text(R.string.tracking_contacts_add)).assertIsDisplayed()
        compose.onNodeWithContentDescription("Contact 8").assertIsNotDisplayed()
        compose.onNodeWithContentDescription("Contact 8").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription(text(R.string.tracking_contacts_add)).assertIsDisplayed()
    }

    @Test
    fun `the start button names who will be notified`() {
        compose.onNodeWithText(text(R.string.tracking_start)).assertIsDisplayed()

        compose.onNodeWithContentDescription("Marie Dupont").performClick()
        compose.onNodeWithText(text(R.string.tracking_start_and_notify_one, "Marie")).assertIsDisplayed()

        compose.onNodeWithContentDescription("Paul").performClick()
        compose.onNodeWithText(text(R.string.tracking_start_and_notify_many, 2)).assertIsDisplayed()
    }

    @Test
    fun `a long press on a face offers to remove the contact`() {
        compose.onNodeWithContentDescription("Paul").performTouchInput { longClick() }
        compose.onNodeWithText(text(R.string.tracking_contact_remove_title, "Paul")).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tracking_contact_remove_confirm)).performClick()
        assertEquals(paul, removed)
    }

    /** The ride screen with [smsDeliveries], the clock stopped so that the bubble's timers can be checked. */
    private fun rideWithSms(vararg smsDeliveries: SmsDelivery) {
        compose.mainClock.autoAdvance = false
        status.value = RideStatus(Phase.TRACKING, rideInProgress = RideInProgress("r1", "https://x/s/r1", 42, RideType.CYCLING))
        deliveries.value = smsDeliveries.toList()
        compose.mainClock.advanceTimeBy(1_000)
    }

    @Test
    fun `while the SMS are being sent, a bubble says so`() {
        rideWithSms(SmsDelivery(marie, SmsDelivery.State.Sending), SmsDelivery(paul, SmsDelivery.State.Sent))
        compose.onNodeWithText(text(R.string.tracking_sms_sending_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tracking_sms_to, text(R.string.tracking_sms_names_and, "Marie", "Paul"))).assertIsDisplayed()
    }

    @Test
    fun `once every SMS is sent, the bubble says to whom, then fades out for good`() {
        rideWithSms(SmsDelivery(marie, SmsDelivery.State.Sent), SmsDelivery(paul, SmsDelivery.State.Sent))
        compose.onNodeWithText(text(R.string.tracking_sms_sent_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tracking_sms_to, text(R.string.tracking_sms_names_and, "Marie", "Paul"))).assertIsDisplayed()

        compose.mainClock.advanceTimeBy(SMS_SENT_SHOWN_MS + SMS_FADE_MS + 1_000)
        compose.onNodeWithText(text(R.string.tracking_sms_sent_title)).assertDoesNotExist()
        assertEquals(emptyList<SmsDelivery>(), deliveries.value)
    }

    @Test
    fun `a failed SMS says who and why, points to the manual share, and stays longer`() {
        rideWithSms(
            SmsDelivery(marie, SmsDelivery.State.Sent),
            SmsDelivery(paul, SmsDelivery.State.Failed(SmsFailure.NoService)),
        )
        val title = text(R.string.tracking_sms_failed_title, "Paul")
        compose.onNodeWithText(title).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tracking_sms_failed_text, text(R.string.tracking_sms_failure_no_service))).assertIsDisplayed()

        compose.mainClock.advanceTimeBy(SMS_SENT_SHOWN_MS + SMS_FADE_MS + 1_000)
        compose.onNodeWithText(title).assertIsDisplayed()
        compose.mainClock.advanceTimeBy(SMS_FAILED_SHOWN_MS)
        compose.onNodeWithText(title).assertDoesNotExist()
    }

    @Test
    fun `a tap on the SMS bubble dismisses it`() {
        rideWithSms(SmsDelivery(marie, SmsDelivery.State.Sent))
        compose.onNodeWithText(text(R.string.tracking_sms_to, "Marie")).performClick()
        compose.mainClock.advanceTimeBy(SMS_FADE_MS + 1_000L)
        compose.onNodeWithText(text(R.string.tracking_sms_sent_title)).assertDoesNotExist()
    }

    @Test
    fun `while starting, the start button waits`() {
        status.value = RideStatus(Phase.STARTING)
        compose.onNodeWithText(text(R.string.tracking_starting)).assertIsDisplayed()
        compose.onNodeWithContentDescription("Marie Dupont").assertIsNotEnabled()
    }

    @Test
    fun `a ride in progress shows the figures and the stop button`() {
        val stats = RideStats().add(TrackPoint(0, 45.00, 5.0, 5.0)).add(TrackPoint(720_000, 45.10, 5.0, 5.0))
        status.value = RideStatus(Phase.TRACKING, rideInProgress = RideInProgress("r1", "https://x/s/r1", 42, RideType.CYCLING), stats = stats)

        compose.onNodeWithText(text(R.string.tracking_active)).assertIsDisplayed()
        compose.onNodeWithText("11,1 km").assertIsDisplayed()
        compose.onNodeWithText("12 min").assertIsDisplayed()
        compose.onNodeWithText("55,6 km/h").assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tracking_waiting_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tracking_stop)).assertIsDisplayed()
    }

    @Test
    fun `packets waiting for the network are shown in the status pill`() {
        status.value = RideStatus(Phase.TRACKING, pendingTrackPointPackets = 2, problem = RideProblem.SendFailed("offline"))
        compose.onNodeWithText(text(R.string.tracking_offline_title)).assertIsDisplayed()
        compose.onNodeWithText(plural(R.plurals.tracking_track_point_packets_waiting, 2)).assertIsDisplayed()
    }

    @Test
    fun `the last send is shown with its age`() {
        status.value = RideStatus(Phase.TRACKING, lastSentAt = System.currentTimeMillis())
        compose.onNodeWithText(text(R.string.tracking_sent_title)).assertIsDisplayed()
    }

    @Test
    fun `stopping shows that the last points are being sent`() {
        status.value = RideStatus(Phase.STOPPING, rideInProgress = RideInProgress("r1", "https://x/s/r1", 42, RideType.CYCLING))
        compose.onAllNodesWithText(text(R.string.tracking_stopping)).onFirst().assertIsDisplayed()
    }

    @Test
    fun `the share button sends the tracking link, with a text that names the ride type`() {
        status.value = RideStatus(Phase.TRACKING, rideInProgress = RideInProgress("r1", "https://x/s/r1", 42, RideType.RUNNING))
        compose.onNodeWithText(text(R.string.tracking_share_link)).performClick()

        val chooser = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        @Suppress("DEPRECATION")
        val send = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals("Suis ma course en direct : https://x/s/r1", send.getStringExtra(Intent.EXTRA_TEXT))
    }

    @Test
    fun `a refused token at start leads to signing in again`() {
        status.value = RideStatus(problem = RideProblem.TokenRejected)
        compose.onNodeWithText(text(R.string.tracking_problem_token_rejected)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tracking_token_rejected_sign_in)).performClick()
        assertTrue(signInAgainAsked)
    }

    @Test
    fun `a refused token during a ride is not shown as a network problem`() {
        status.value = RideStatus(Phase.TRACKING, pendingTrackPointPackets = 2, problem = RideProblem.TokenRejected)
        compose.onNodeWithText(text(R.string.tracking_token_rejected_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tracking_offline_title)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.tracking_token_rejected_sign_in)).assertDoesNotExist()
    }

    @Test
    fun `problems are explained on the home screen`() {
        status.value = RideStatus(problem = RideProblem.LocationPermissionMissing)
        compose.onNodeWithText(text(R.string.tracking_problem_location_permission)).assertIsDisplayed()

        status.value = RideStatus(problem = RideProblem.StartFailed("HTTP 500"))
        compose.onNodeWithText(text(R.string.tracking_problem_start_failed, "HTTP 500")).assertIsDisplayed()
    }

    @Test
    fun `when the server could not be reached at launch, only the card shows, and the check can be retried`() {
        serverUnreachable = true
        compose.onNodeWithText(text(R.string.tracking_server_unreachable)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tracking_start)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.tracking_contacts_title)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.tracking_ride_type_cycling)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.tracking_server_unreachable_retry)).performClick()
        assertTrue(retryAsked)

        serverUnreachable = false
        compose.onNodeWithText(text(R.string.tracking_server_unreachable)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.tracking_contacts_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tracking_ride_type_cycling)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.tracking_start)).assertIsEnabled()
    }

    private fun hasStateDescription(value: String) = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, value)
}
