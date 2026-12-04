package app.caroule.ride.service

import app.caroule.ride.model.RideInProgress
import app.caroule.ride.model.RideType
import app.caroule.ride.model.TrackPoint
import app.caroule.ride.usecase.MemoryRideInProgressStore
import app.caroule.ride.usecase.TrackingTestWiring
import app.caroule.ride.usecase.point
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TrackPointSendScheduleTest {

    private fun TestScope.schedule(trackingTestWiring: TrackingTestWiring) = TrackPointSendSchedule(
        trackingTestWiring.rideEventFlow, trackingTestWiring.rideStatusFlow, backgroundScope,
        trackingTestWiring.sendTrackPointsUseCase,
    )

    @Test
    fun `the first accurate point is sent at once, with the points measured before it`() = runTest {
        val trackingTestWiring = TrackingTestWiring()
        schedule(trackingTestWiring)
        trackingTestWiring.startRideUseCase.start(RideType.CYCLING)
        runCurrent()

        trackingTestWiring.recordTrackPointUseCase.record(TrackPoint(1, 45.0, 5.0, 80.0))
        runCurrent()
        assertEquals(emptyList<List<Long>>(), trackingTestWiring.rideApi.sentTimes())

        trackingTestWiring.recordTrackPointUseCase.record(point(2))
        runCurrent()
        assertEquals(listOf(listOf(1L, 2L)), trackingTestWiring.rideApi.sentTimes())
    }

    @Test
    fun `then the new points are sent every 30 s`() = runTest {
        val trackingTestWiring = TrackingTestWiring()
        schedule(trackingTestWiring)
        trackingTestWiring.startRideUseCase.start(RideType.CYCLING)
        runCurrent()
        trackingTestWiring.recordTrackPointUseCase.record(point(1))
        runCurrent()
        trackingTestWiring.recordTrackPointUseCase.record(point(2))

        advanceTimeBy(29_999)
        runCurrent()
        assertEquals(listOf(listOf(1L)), trackingTestWiring.rideApi.sentTimes())
        advanceTimeBy(1)
        runCurrent()
        assertEquals(listOf(listOf(1L), listOf(2L)), trackingTestWiring.rideApi.sentTimes())
    }

    @Test
    fun `a resumed ride does not send its first accurate point again, and keeps sending every 30 s`() = runTest {
        val rideInProgress = RideInProgress("r1", "https://x/s/r1", 42, RideType.CYCLING, accuratePointReceived = true)
        val trackingTestWiring = TrackingTestWiring(rideInProgressStore = MemoryRideInProgressStore(rideInProgress))
        schedule(trackingTestWiring)
        trackingTestWiring.resumeRideUseCase.resume()
        runCurrent()

        trackingTestWiring.recordTrackPointUseCase.record(point(1))
        runCurrent()
        assertEquals(emptyList<List<Long>>(), trackingTestWiring.rideApi.sentTimes())
        advanceTimeBy(30_001)
        assertEquals(listOf(listOf(1L)), trackingTestWiring.rideApi.sentTimes())
    }

    @Test
    fun `nothing is sent after the ride is stopped`() = runTest {
        val trackingTestWiring = TrackingTestWiring()
        schedule(trackingTestWiring)
        trackingTestWiring.startRideUseCase.start(RideType.CYCLING)
        runCurrent()
        trackingTestWiring.recordTrackPointUseCase.record(point(1))
        trackingTestWiring.stopRideUseCase.stop()
        runCurrent()
        val sendAttempts = trackingTestWiring.rideApi.sendAttempts

        advanceTimeBy(60_001)
        assertEquals(sendAttempts, trackingTestWiring.rideApi.sendAttempts)
    }
}
