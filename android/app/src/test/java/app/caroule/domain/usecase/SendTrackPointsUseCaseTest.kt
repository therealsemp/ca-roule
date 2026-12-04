package app.caroule.domain.usecase

import app.caroule.domain.model.RideEvent
import app.caroule.domain.model.RideInProgress
import app.caroule.domain.model.RideProblem
import app.caroule.domain.model.RideStats
import app.caroule.domain.model.RideStatus
import app.caroule.domain.model.RideStatus.Phase
import app.caroule.domain.service.FlushResult
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SendTrackPointsUseCaseTest {
    private var now = 1_000L
    private val trackingTestWiring = TrackingTestWiring(clock = { now })
    private val caRouleApi = trackingTestWiring.caRouleApi
    private val recordTrackPointUseCase = trackingTestWiring.recordTrackPointUseCase
    private val sendTrackPointsUseCase = trackingTestWiring.sendTrackPointsUseCase

    @Test
    fun `status while tracking`() = runTest {
        trackingTestWiring.startRideUseCase.start()
        recordTrackPointUseCase.record(point(1))
        recordTrackPointUseCase.record(point(2))
        now = 5_000
        sendTrackPointsUseCase.send()
        assertEquals(
            RideStatus(
                Phase.TRACKING,
                RideInProgress("r1", "https://x/s/r1", 42, accuratePointReceived = true),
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
        trackingTestWiring.startRideUseCase.start()
        recordTrackPointUseCase.record(point(1))
        recordTrackPointUseCase.record(point(2))
        assertEquals(FlushResult.Done, sendTrackPointsUseCase.send())
        recordTrackPointUseCase.record(point(3))
        sendTrackPointsUseCase.send()

        assertEquals(listOf(listOf(1L, 2L), listOf(3L)), caRouleApi.sentTimes())
        assertEquals(0, trackingTestWiring.rideStatus.pendingTrackPointPackets)
    }

    @Test
    fun `without new points nothing is sent`() = runTest {
        trackingTestWiring.startRideUseCase.start()
        sendTrackPointsUseCase.send()
        assertTrue(caRouleApi.sent.isEmpty())
    }

    @Test
    fun `status counts the packets waiting for the network, then clears the problem`() = runTest {
        trackingTestWiring.startRideUseCase.start()
        caRouleApi.online = false
        recordTrackPointUseCase.record(point(1))
        sendTrackPointsUseCase.send()
        recordTrackPointUseCase.record(point(2))
        sendTrackPointsUseCase.send()
        trackingTestWiring.rideStatus.let {
            assertEquals(2, it.pendingTrackPointPackets)
            assertEquals(RideProblem.SendFailed("offline"), it.problem)
            assertNull(it.lastSentAt)
        }

        caRouleApi.online = true
        sendTrackPointsUseCase.send()
        trackingTestWiring.rideStatus.let {
            assertEquals(0, it.pendingTrackPointPackets)
            assertNull(it.problem)
        }
    }

    @Test
    fun `packets are kept offline and resent in order`() = runTest {
        trackingTestWiring.startRideUseCase.start()
        caRouleApi.online = false
        recordTrackPointUseCase.record(point(1))
        assertTrue(sendTrackPointsUseCase.send() is FlushResult.Failed)
        recordTrackPointUseCase.record(point(2))
        sendTrackPointsUseCase.send()
        assertEquals(2, trackingTestWiring.rideStatus.pendingTrackPointPackets)

        caRouleApi.online = true
        recordTrackPointUseCase.record(point(3))
        assertEquals(FlushResult.Done, sendTrackPointsUseCase.send())
        assertEquals(listOf(1L, 2L, 3L), caRouleApi.sent.map { it.t })
        assertEquals(0, trackingTestWiring.rideStatus.pendingTrackPointPackets)
    }

    @Test
    fun `with a refused token, packets stay queued and are retried at each send, like without network`() = runTest {
        trackingTestWiring.startRideUseCase.start()
        caRouleApi.tokenValid = false
        recordTrackPointUseCase.record(point(1))
        assertTrue(sendTrackPointsUseCase.send() is FlushResult.Failed)
        recordTrackPointUseCase.record(point(2))
        sendTrackPointsUseCase.send()
        assertEquals(2, caRouleApi.sendAttempts)
        assertEquals(RideProblem.TokenRejected, trackingTestWiring.rideStatus.problem)
        assertEquals(2, trackingTestWiring.rideStatus.pendingTrackPointPackets)

        caRouleApi.tokenValid = true
        assertEquals(FlushResult.Done, sendTrackPointsUseCase.send())
        assertNull(trackingTestWiring.rideStatus.problem)
        assertEquals(listOf(1L, 2L), caRouleApi.sent.map { it.t })
    }

    @Test
    fun `a rejected packet is dropped so it does not block the queue`() = runTest {
        trackingTestWiring.startRideUseCase.start()
        caRouleApi.reject = true
        recordTrackPointUseCase.record(point(1))
        assertEquals(FlushResult.Done, sendTrackPointsUseCase.send())
        assertEquals(0, trackingTestWiring.rideStatus.pendingTrackPointPackets)
    }

    @Test
    fun `a ride ended by the server ends on the phone too, as after a stop`() = runTest {
        trackingTestWiring.startRideUseCase.start()
        caRouleApi.rideEnded = true
        recordTrackPointUseCase.record(point(1))

        assertEquals(FlushResult.RideEnded, sendTrackPointsUseCase.send())
        assertEquals(RideStatus(), trackingTestWiring.rideStatus)
        assertNull(trackingTestWiring.rideInProgressStore.load())
        recordTrackPointUseCase.record(point(2))
        caRouleApi.rideEnded = false
        sendTrackPointsUseCase.send()
        assertEquals(emptyList<List<Long>>(), caRouleApi.sentTimes())
    }

    @Test
    fun `nothing is sent while the ride is stopping, the stop sends the last points`() = runTest {
        trackingTestWiring.startRideUseCase.start()
        recordTrackPointUseCase.record(point(1))
        trackingTestWiring.rideStatusFlow.value = trackingTestWiring.rideStatus.copy(phase = Phase.STOPPING)

        assertEquals(FlushResult.Done, sendTrackPointsUseCase.send())
        assertEquals(0, caRouleApi.sendAttempts)
    }

    @Test
    fun `a ride ended by the server publishes RideEnded`() = runTest {
        trackingTestWiring.startRideUseCase.start()
        recordTrackPointUseCase.record(point(1))
        caRouleApi.rideEnded = true
        sendTrackPointsUseCase.send()
        assertEquals(listOf(RideEvent.RideStarted, RideEvent.RideEnded), trackingTestWiring.rideEvents)
    }
}
