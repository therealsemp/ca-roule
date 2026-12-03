package app.caroule.domain.usecase

import app.caroule.domain.model.TrackPoint
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecordTrackPointUseCaseTest {
    private val trackingTestWiring = TrackingTestWiring()
    private val recordTrackPointUseCase = trackingTestWiring.recordTrackPointUseCase

    @Test
    fun `the first accurate point asks to be sent at once, with the points measured before it`() = runTest {
        trackingTestWiring.startRideUseCase.start()
        assertFalse(recordTrackPointUseCase.record(TrackPoint(1, 45.0, 5.0, 80.0)))
        assertTrue(recordTrackPointUseCase.record(TrackPoint(2, 45.0, 5.0, 12.0)))
        trackingTestWiring.sendTrackPointsUseCase.send()
        assertEquals(listOf(listOf(1L, 2L)), trackingTestWiring.caRouleApi.sentTimes())

        assertFalse(recordTrackPointUseCase.record(point(3)))
    }

    @Test
    fun `a point of unknown accuracy counts as accurate`() = runTest {
        trackingTestWiring.startRideUseCase.start()
        assertTrue(recordTrackPointUseCase.record(TrackPoint(1, 45.0, 5.0, null)))
    }

    @Test
    fun `each new ride sends its first accurate point at once`() = runTest {
        trackingTestWiring.startRideUseCase.start()
        recordTrackPointUseCase.record(point(1))
        trackingTestWiring.stopRideUseCase.stop()
        assertFalse(recordTrackPointUseCase.record(point(2)))

        trackingTestWiring.startRideUseCase.start()
        assertTrue(recordTrackPointUseCase.record(point(3)))
    }

    @Test
    fun `the first accurate point is sent at once only once, even after an app restart`() = runTest {
        trackingTestWiring.startRideUseCase.start()
        assertTrue(recordTrackPointUseCase.record(point(1)))

        val restarted = TrackingTestWiring(trackingTestWiring.caRouleApi, trackingTestWiring.rideInProgressStore)
        restarted.resumeRideUseCase.resume()
        assertFalse(restarted.recordTrackPointUseCase.record(point(2)))
    }

    @Test
    fun `a point without a ride in progress is ignored`() {
        assertFalse(recordTrackPointUseCase.record(point(1)))
        assertEquals(0, trackingTestWiring.rideStatus.pointsSinceStart)
    }

    @Test
    fun `each point gets the altitude of the instant it is recorded`() = runTest {
        trackingTestWiring.startRideUseCase.start()
        trackingTestWiring.altitudeProvider.altitude = 212.4
        recordTrackPointUseCase.record(point(1))
        trackingTestWiring.altitudeProvider.altitude = 215.0
        recordTrackPointUseCase.record(point(2))
        trackingTestWiring.sendTrackPointsUseCase.send()
        assertEquals(listOf(212.4, 215.0), trackingTestWiring.caRouleApi.sent.single().points.map { it.alt })
    }

    @Test
    fun `without a barometer, points have no altitude`() = runTest {
        trackingTestWiring.startRideUseCase.start()
        recordTrackPointUseCase.record(point(1))
        trackingTestWiring.sendTrackPointsUseCase.send()
        assertEquals(null, trackingTestWiring.caRouleApi.sent.single().points.single().alt)
    }
}
