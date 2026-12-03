package app.caroule.domain.usecase

import app.caroule.domain.model.RideEvent
import app.caroule.domain.model.RideInProgress
import app.caroule.domain.model.RideStatus.Phase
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
        trackingTestWiring.startRideUseCase.start()
        trackingTestWiring.recordTrackPointUseCase.record(point(1))
        trackingTestWiring.sendTrackPointsUseCase.send()

        val restarted = TrackingTestWiring(trackingTestWiring.caRouleApi, trackingTestWiring.rideInProgressStore)
        assertEquals(RideInProgress("r1", "https://x/s/r1", 42, accuratePointReceived = true), restarted.resumeRideUseCase.resume())
        assertEquals(Phase.TRACKING, restarted.rideStatus.phase)
        restarted.recordTrackPointUseCase.record(point(2))
        restarted.sendTrackPointsUseCase.send()
        assertEquals(listOf(1L, 2L), trackingTestWiring.caRouleApi.sent.map { it.t })
        assertEquals(setOf("r1"), trackingTestWiring.caRouleApi.sentTo)
    }

    @Test
    fun `resume publishes RideStarted, and nothing without a ride in progress`() = runTest {
        trackingTestWiring.resumeRideUseCase.resume()
        assertEquals(emptyList<RideEvent>(), trackingTestWiring.rideEvents)

        trackingTestWiring.startRideUseCase.start()
        val restarted = TrackingTestWiring(trackingTestWiring.caRouleApi, trackingTestWiring.rideInProgressStore)
        restarted.resumeRideUseCase.resume()
        assertEquals(listOf(RideEvent.RideStarted), restarted.rideEvents)
    }
}
