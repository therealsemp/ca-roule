package app.caroule.domain.usecase

import app.caroule.domain.model.RideEvent
import app.caroule.domain.model.RideProblem
import app.caroule.domain.model.RideStatus
import app.caroule.domain.model.RideStatus.Phase
import app.caroule.domain.service.FlushResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StopRideUseCaseTest {
    private val trackingTestWiring = TrackingTestWiring()
    private val caRouleApi = trackingTestWiring.caRouleApi
    private val stopRideUseCase = trackingTestWiring.stopRideUseCase

    private suspend fun rideWithOnePoint() {
        trackingTestWiring.startRideUseCase.start()
        trackingTestWiring.recordTrackPointUseCase.record(point(1))
    }

    @Test
    fun `stop sends the last points then ends the ride`() = runTest {
        rideWithOnePoint()
        assertEquals(FlushResult.Done, stopRideUseCase.stop())
        assertEquals(listOf(1L), caRouleApi.sent.map { it.t })
        assertEquals(listOf("r1"), caRouleApi.stopped)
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
        assertTrue(caRouleApi.stopped.isEmpty())
    }

    @Test
    fun `stop clears the local state even without network`() = runTest {
        rideWithOnePoint()
        caRouleApi.online = false
        assertTrue(stopRideUseCase.stop() is FlushResult.Failed)
        assertNull(trackingTestWiring.rideInProgressStore.load())
        assertEquals(RideProblem.StopFailed("offline"), trackingTestWiring.rideStatus.problem)
        assertEquals(Phase.IDLE, trackingTestWiring.rideStatus.phase)
        assertEquals(0, trackingTestWiring.rideStatus.pendingTrackPointPackets)
    }

    @Test
    fun `stopping a ride already ended by the server does not stop it again`() = runTest {
        rideWithOnePoint()
        caRouleApi.rideEnded = true

        assertEquals(FlushResult.Done, stopRideUseCase.stop())
        assertEquals(emptyList<String>(), caRouleApi.stopped)
        assertNull(trackingTestWiring.rideStatus.problem)
    }

    @Test
    fun `stop publishes RideEnded, even without the server, and nothing when idle`() = runTest {
        stopRideUseCase.stop()
        assertEquals(emptyList<RideEvent>(), trackingTestWiring.rideEvents)

        rideWithOnePoint()
        caRouleApi.online = false
        stopRideUseCase.stop()
        assertEquals(listOf(RideEvent.RideStarted, RideEvent.RideEnded), trackingTestWiring.rideEvents)
    }
}
