package app.caroule.ride.usecase

import app.caroule.ride.model.RideEvent
import app.caroule.ride.model.RideInProgress
import app.caroule.ride.model.RideProblem
import app.caroule.ride.model.RideStats
import app.caroule.ride.model.RideStatus
import app.caroule.ride.model.RideStatus.Phase
import app.caroule.ride.model.RideType
import app.caroule.ride.service.FlushResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SendTrackPointsUseCaseTest {
    private var now = 1_000L
    private val trackingTestWiring = TrackingTestWiring(clock = { now })
    private val rideApi = trackingTestWiring.rideApi
    private val recordTrackPointUseCase = trackingTestWiring.recordTrackPointUseCase
    private val sendTrackPointsUseCase = trackingTestWiring.sendTrackPointsUseCase

    @Test
    fun `status while tracking`() = runTest {
        trackingTestWiring.startRideUseCase.start(RideType.CYCLING)
        recordTrackPointUseCase.record(point(1))
        recordTrackPointUseCase.record(point(2))
        now = 5_000
        sendTrackPointsUseCase.send()
        assertEquals(
            RideStatus(
                Phase.TRACKING,
                RideInProgress("r1", "https://x/s/r1", 42, RideType.CYCLING, accuratePointReceived = true),
                pointsSinceStart = 2,
                lastPointAt = 2,
                stats = RideStats().add(point(1)).add(point(2)),
                lastSentAt = 5_000,
            ),
            trackingTestWiring.rideStatus,
        )
    }

    @Test
    fun `the new points are sent as packets`() = runTest {
        trackingTestWiring.startRideUseCase.start(RideType.CYCLING)
        recordTrackPointUseCase.record(point(1))
        recordTrackPointUseCase.record(point(2))
        assertEquals(FlushResult.Done, sendTrackPointsUseCase.send())
        recordTrackPointUseCase.record(point(3))
        sendTrackPointsUseCase.send()

        assertEquals(listOf(listOf(1L, 2L), listOf(3L)), rideApi.sentTimes())
        assertEquals(0, trackingTestWiring.rideStatus.pendingTrackPointPackets)
    }

    @Test
    fun `without new points nothing is sent`() = runTest {
        trackingTestWiring.startRideUseCase.start(RideType.CYCLING)
        sendTrackPointsUseCase.send()
        assertTrue(rideApi.sent.isEmpty())
    }

    @Test
    fun `status counts the packets waiting for the network, then clears the problem`() = runTest {
        trackingTestWiring.startRideUseCase.start(RideType.CYCLING)
        rideApi.online = false
        recordTrackPointUseCase.record(point(1))
        sendTrackPointsUseCase.send()
        recordTrackPointUseCase.record(point(2))
        sendTrackPointsUseCase.send()
        trackingTestWiring.rideStatus.let {
            assertEquals(2, it.pendingTrackPointPackets)
            assertEquals(RideProblem.SendFailed("offline"), it.problem)
            assertNull(it.lastSentAt)
        }

        rideApi.online = true
        sendTrackPointsUseCase.send()
        trackingTestWiring.rideStatus.let {
            assertEquals(0, it.pendingTrackPointPackets)
            assertNull(it.problem)
        }
    }

    @Test
    fun `packets are kept offline and resent in order`() = runTest {
        trackingTestWiring.startRideUseCase.start(RideType.CYCLING)
        rideApi.online = false
        recordTrackPointUseCase.record(point(1))
        assertTrue(sendTrackPointsUseCase.send() is FlushResult.Failed)
        recordTrackPointUseCase.record(point(2))
        sendTrackPointsUseCase.send()
        assertEquals(2, trackingTestWiring.rideStatus.pendingTrackPointPackets)

        rideApi.online = true
        recordTrackPointUseCase.record(point(3))
        assertEquals(FlushResult.Done, sendTrackPointsUseCase.send())
        assertEquals(listOf(1L, 2L, 3L), rideApi.sent.map { it.t })
        assertEquals(0, trackingTestWiring.rideStatus.pendingTrackPointPackets)
    }

    @Test
    fun `with a refused token, packets stay queued and are retried at each send, like without network`() = runTest {
        trackingTestWiring.startRideUseCase.start(RideType.CYCLING)
        rideApi.tokenValid = false
        recordTrackPointUseCase.record(point(1))
        assertTrue(sendTrackPointsUseCase.send() is FlushResult.Failed)
        recordTrackPointUseCase.record(point(2))
        sendTrackPointsUseCase.send()
        assertEquals(2, rideApi.sendAttempts)
        assertEquals(RideProblem.TokenRejected, trackingTestWiring.rideStatus.problem)
        assertEquals(2, trackingTestWiring.rideStatus.pendingTrackPointPackets)

        rideApi.tokenValid = true
        assertEquals(FlushResult.Done, sendTrackPointsUseCase.send())
        assertNull(trackingTestWiring.rideStatus.problem)
        assertEquals(listOf(1L, 2L), rideApi.sent.map { it.t })
    }

    @Test
    fun `a rejected packet is dropped so it does not block the queue`() = runTest {
        trackingTestWiring.startRideUseCase.start(RideType.CYCLING)
        rideApi.reject = true
        recordTrackPointUseCase.record(point(1))
        assertEquals(FlushResult.Done, sendTrackPointsUseCase.send())
        assertEquals(0, trackingTestWiring.rideStatus.pendingTrackPointPackets)
    }

    @Test
    fun `a ride ended by the server ends on the phone too, as after a stop`() = runTest {
        trackingTestWiring.startRideUseCase.start(RideType.CYCLING)
        rideApi.rideEnded = true
        recordTrackPointUseCase.record(point(1))

        assertEquals(FlushResult.RideEnded, sendTrackPointsUseCase.send())
        assertEquals(RideStatus(), trackingTestWiring.rideStatus)
        assertNull(trackingTestWiring.rideInProgressStore.load())
        recordTrackPointUseCase.record(point(2))
        rideApi.rideEnded = false
        sendTrackPointsUseCase.send()
        assertEquals(emptyList<List<Long>>(), rideApi.sentTimes())
    }

    @Test
    fun `nothing is sent while the ride is stopping, the stop sends the last points`() = runTest {
        trackingTestWiring.startRideUseCase.start(RideType.CYCLING)
        recordTrackPointUseCase.record(point(1))
        trackingTestWiring.rideStatusFlow.value = trackingTestWiring.rideStatus.copy(phase = Phase.STOPPING)

        assertEquals(FlushResult.Done, sendTrackPointsUseCase.send())
        assertEquals(0, rideApi.sendAttempts)
    }

    @Test
    fun `a ride ended by the server publishes RideEnded`() = runTest {
        trackingTestWiring.startRideUseCase.start(RideType.CYCLING)
        recordTrackPointUseCase.record(point(1))
        rideApi.rideEnded = true
        sendTrackPointsUseCase.send()
        assertEquals(listOf(RideEvent.RideStarted(RideType.CYCLING), RideEvent.RideEnded), trackingTestWiring.rideEvents)
    }
}
