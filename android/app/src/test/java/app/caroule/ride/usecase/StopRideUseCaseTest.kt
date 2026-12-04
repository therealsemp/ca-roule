package app.caroule.ride.usecase

import app.caroule.ride.model.RideEvent
import app.caroule.ride.model.RideProblem
import app.caroule.ride.model.RideStatus
import app.caroule.ride.model.RideStatus.Phase
import app.caroule.ride.model.RideType
import app.caroule.ride.service.FlushResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StopRideUseCaseTest {
    private val trackingTestWiring = TrackingTestWiring()
    private val rideApi = trackingTestWiring.rideApi
    private val stopRideUseCase = trackingTestWiring.stopRideUseCase

    private suspend fun rideWithOnePoint() {
        trackingTestWiring.startRideUseCase.start(RideType.CYCLING)
        trackingTestWiring.recordTrackPointUseCase.record(point(1))
    }

    @Test
    fun `stop sends the last points then ends the ride`() = runTest {
        rideWithOnePoint()
        assertEquals(FlushResult.Done, stopRideUseCase.stop())
        assertEquals(listOf(1L), rideApi.sent.map { it.t })
        assertEquals(listOf("r1"), rideApi.stopped)
        assertNull(trackingTestWiring.rideInProgressStore.load())
    }

    @Test
    fun `stop brings the status back to idle`() = runTest {
        rideWithOnePoint()
        stopRideUseCase.stop()
        assertEquals(RideStatus(), trackingTestWiring.rideStatus)
    }

    @Test
    fun `stop when idle does nothing`() = runTest {
        assertEquals(FlushResult.Done, stopRideUseCase.stop())
        assertTrue(rideApi.stopped.isEmpty())
    }

    @Test
    fun `stop clears the local state even without network`() = runTest {
        rideWithOnePoint()
        rideApi.online = false
        assertTrue(stopRideUseCase.stop() is FlushResult.Failed)
        assertNull(trackingTestWiring.rideInProgressStore.load())
        assertEquals(RideProblem.StopFailed("offline"), trackingTestWiring.rideStatus.problem)
        assertEquals(Phase.IDLE, trackingTestWiring.rideStatus.phase)
        assertEquals(0, trackingTestWiring.rideStatus.pendingTrackPointPackets)
    }

    @Test
    fun `stopping a ride already ended by the server does not stop it again`() = runTest {
        rideWithOnePoint()
        rideApi.rideEnded = true

        assertEquals(FlushResult.Done, stopRideUseCase.stop())
        assertEquals(emptyList<String>(), rideApi.stopped)
        assertNull(trackingTestWiring.rideStatus.problem)
    }

    @Test
    fun `stop publishes RideEnded, even without the server, and nothing when idle`() = runTest {
        stopRideUseCase.stop()
        assertEquals(emptyList<RideEvent>(), trackingTestWiring.rideEvents)

        rideWithOnePoint()
        rideApi.online = false
        stopRideUseCase.stop()
        assertEquals(listOf(RideEvent.RideStarted(RideType.CYCLING), RideEvent.RideEnded), trackingTestWiring.rideEvents)
    }
}
