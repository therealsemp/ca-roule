package app.caroule.ride.usecase

import app.caroule.ride.model.RideStatus.Phase
import app.caroule.ride.model.RideType
import app.caroule.ride.model.TrackPoint
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class RecordTrackPointUseCaseTest {
    private val trackingTestWiring = TrackingTestWiring()
    private val recordTrackPointUseCase = trackingTestWiring.recordTrackPointUseCase

    private val accuratePointReceived get() = trackingTestWiring.rideStatus.rideInProgress?.accuratePointReceived

    @Test
    fun `the first accurate point marks the ride, so that it is sent at once`() = runTest {
        trackingTestWiring.startRideUseCase.start(RideType.CYCLING)
        recordTrackPointUseCase.record(TrackPoint(1, 45.0, 5.0, 80.0))
        assertEquals(false, accuratePointReceived)
        recordTrackPointUseCase.record(TrackPoint(2, 45.0, 5.0, 12.0))
        assertEquals(true, accuratePointReceived)
        assertEquals(true, trackingTestWiring.rideInProgressStore.load()?.accuratePointReceived)
    }

    @Test
    fun `a point of unknown accuracy counts as accurate`() = runTest {
        trackingTestWiring.startRideUseCase.start(RideType.CYCLING)
        recordTrackPointUseCase.record(TrackPoint(1, 45.0, 5.0, null))
        assertEquals(true, accuratePointReceived)
    }

    @Test
    fun `each new ride waits for its own first accurate point`() = runTest {
        trackingTestWiring.startRideUseCase.start(RideType.CYCLING)
        recordTrackPointUseCase.record(point(1))
        trackingTestWiring.stopRideUseCase.stop()

        trackingTestWiring.startRideUseCase.start(RideType.CYCLING)
        assertEquals(false, accuratePointReceived)
        recordTrackPointUseCase.record(point(3))
        assertEquals(true, accuratePointReceived)
    }

    @Test
    fun `the mark survives an app restart`() = runTest {
        trackingTestWiring.startRideUseCase.start(RideType.CYCLING)
        recordTrackPointUseCase.record(point(1))

        val restarted = TrackingTestWiring(trackingTestWiring.rideApi, trackingTestWiring.rideInProgressStore)
        restarted.resumeRideUseCase.resume()
        assertEquals(true, restarted.rideStatus.rideInProgress?.accuratePointReceived)
    }

    @Test
    fun `a point measured while the ride is stopping is ignored`() = runTest {
        trackingTestWiring.startRideUseCase.start(RideType.CYCLING)
        recordTrackPointUseCase.record(point(1))
        trackingTestWiring.rideStatusFlow.value = trackingTestWiring.rideStatus.copy(phase = Phase.STOPPING)

        recordTrackPointUseCase.record(point(2))
        assertEquals(1, trackingTestWiring.rideStatus.pointsSinceStart)
    }

    @Test
    fun `a point without a ride in progress is ignored`() {
        recordTrackPointUseCase.record(point(1))
        assertEquals(0, trackingTestWiring.rideStatus.pointsSinceStart)
    }

    @Test
    fun `each point gets the altitude of the instant it is recorded`() = runTest {
        trackingTestWiring.startRideUseCase.start(RideType.CYCLING)
        trackingTestWiring.altitudeProvider.altitude = 212.4
        recordTrackPointUseCase.record(point(1))
        trackingTestWiring.altitudeProvider.altitude = 215.0
        recordTrackPointUseCase.record(point(2))
        trackingTestWiring.sendTrackPointsUseCase.send()
        assertEquals(listOf(212.4, 215.0), trackingTestWiring.rideApi.sent.single().points.map { it.alt })
    }

    @Test
    fun `without a barometer, points have no altitude`() = runTest {
        trackingTestWiring.startRideUseCase.start(RideType.CYCLING)
        recordTrackPointUseCase.record(point(1))
        trackingTestWiring.sendTrackPointsUseCase.send()
        assertEquals(null, trackingTestWiring.rideApi.sent.single().points.single().alt)
    }
}
