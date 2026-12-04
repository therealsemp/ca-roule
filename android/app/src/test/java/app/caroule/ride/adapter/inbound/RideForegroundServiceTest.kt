package app.caroule.ride.adapter.inbound

import android.content.Intent
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import app.caroule.CaRouleApp
import app.caroule.R
import app.caroule.ride.adapter.outbound.SharedPreferencesRideInProgressStore
import app.caroule.ride.model.RideInProgress
import app.caroule.ride.model.RideProblem
import app.caroule.ride.model.RideStatus
import app.caroule.ride.model.RideStatus.Phase
import app.caroule.ride.model.RideType
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** The service wiring on a simulated Android. GPS fixes themselves can only be checked on a real phone. */
@RunWith(RobolectricTestRunner::class)
class RideForegroundServiceTest {
    private val caRouleApp = ApplicationProvider.getApplicationContext<CaRouleApp>()

    private fun startService(action: String?) =
        Robolectric.buildService(RideForegroundService::class.java, Intent(caRouleApp, RideForegroundService::class.java).setAction(action))
            .create()
            .startCommand(0, 1)

    /** Runs the main looper until [condition] holds: the use cases call the server on a background thread. */
    private fun idleUntil(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000
        while (!condition()) {
            check(System.currentTimeMillis() < deadline) { "Timed out" }
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
    }

    @Test
    fun `start without being signed in reports the problem and stops the service`() {
        val service = startService(RideForegroundService.ACTION_START)
        idleUntil { caRouleApp.rideStatusFlow.value.problem != null }

        assertEquals(RideStatus(problem = RideProblem.StartFailed("Not signed in")), caRouleApp.rideStatusFlow.value)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
    }

    @Test
    fun `a system restart without a ride in progress stops the service at once`() {
        val service = startService(action = null)
        assertTrue(shadowOf(service.get()).isStoppedBySelf)
    }

    @Test
    fun `a system restart resumes the ride in progress, in the foreground`() {
        SharedPreferencesRideInProgressStore(caRouleApp).save(RideInProgress("r1", "https://x/s/r1", 42, RideType.CYCLING))

        val service = startService(action = null)

        assertEquals(Phase.TRACKING, caRouleApp.rideStatusFlow.value.phase)
        assertFalse(shadowOf(service.get()).isStoppedBySelf)
        val notification = shadowOf(service.get()).lastForegroundNotification
        assertEquals(caRouleApp.getString(R.string.notification_title), shadowOf(notification).contentTitle)
        service.destroy()
    }

    @Test
    fun `the notification shows the start time and how long ago the position was sent`() {
        val start = LocalDateTime.of(2026, 12, 1, 14, 5).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val now = start + 3_600_000

        assertEquals(
            "Départ à 14 h 05 · position envoyée il y a 12 s",
            notificationText(caRouleApp, RideStatus(Phase.TRACKING, rideInProgress = RideInProgress("r1", "https://x/s/r1", start, RideType.CYCLING), lastSentAt = now - 12_000), now),
        )
        assertEquals(
            "Départ à 14 h 05 · position envoyée il y a 3 min · 2 paquets en attente de réseau",
            notificationText(caRouleApp, RideStatus(Phase.TRACKING, rideInProgress = RideInProgress("r1", "https://x/s/r1", start, RideType.CYCLING), lastSentAt = now - 200_000, pendingTrackPointPackets = 2), now),
        )
        assertEquals(
            "Départ à 14 h 05 · en attente du premier envoi · jeton refusé",
            notificationText(caRouleApp, RideStatus(Phase.TRACKING, rideInProgress = RideInProgress("r1", "https://x/s/r1", start, RideType.CYCLING), problem = RideProblem.TokenRejected), now),
        )
    }

    @Test
    fun `stop while idle does nothing`() {
        val service = startService(RideForegroundService.ACTION_STOP)
        assertEquals(RideStatus(), caRouleApp.rideStatusFlow.value)
        assertFalse(shadowOf(service.get()).isStoppedBySelf)
    }
}
