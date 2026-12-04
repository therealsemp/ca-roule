package app.caroule.ride.usecase

import app.caroule.ride.model.RideEvent
import app.caroule.ride.model.RideInProgress
import app.caroule.ride.model.RideStatus.Phase
import app.caroule.ride.model.RideType
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ResumeRideUseCaseTest {
    private val trackingTestWiring = TrackingTestWiring()

    @Test
    fun `resume without a ride in progress does nothing`() {
        assertNull(trackingTestWiring.resumeRideUseCase.resume())
        assertEquals(Phase.IDLE, trackingTestWiring.rideStatus.phase)
    }

    @Test
    fun `tracking continues after an app restart`() = runTest {
        trackingTestWiring.startRideUseCase.start(RideType.CYCLING)
        trackingTestWiring.recordTrackPointUseCase.record(point(1))
        trackingTestWiring.sendTrackPointsUseCase.send()

        val restarted = TrackingTestWiring(trackingTestWiring.rideApi, trackingTestWiring.rideInProgressStore)
        assertEquals(RideInProgress("r1", "https://x/s/r1", 42, RideType.CYCLING, accuratePointReceived = true), restarted.resumeRideUseCase.resume())
        assertEquals(Phase.TRACKING, restarted.rideStatus.phase)
        restarted.recordTrackPointUseCase.record(point(2))
        restarted.sendTrackPointsUseCase.send()
        assertEquals(listOf(1L, 2L), trackingTestWiring.rideApi.sent.map { it.t })
        assertEquals(setOf("r1"), trackingTestWiring.rideApi.sentTo)
    }

    @Test
    fun `resume publishes RideStarted, and nothing without a ride in progress`() = runTest {
        trackingTestWiring.resumeRideUseCase.resume()
        assertEquals(emptyList<RideEvent>(), trackingTestWiring.rideEvents)

        trackingTestWiring.startRideUseCase.start(RideType.CYCLING)
        val restarted = TrackingTestWiring(trackingTestWiring.rideApi, trackingTestWiring.rideInProgressStore)
        restarted.resumeRideUseCase.resume()
        assertEquals(listOf(RideEvent.RideStarted(RideType.CYCLING)), restarted.rideEvents)
    }
}
