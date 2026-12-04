package app.caroule.ride.usecase

import app.caroule.ride.model.RideEvent
import app.caroule.ride.model.RideInProgress
import app.caroule.ride.model.RideProblem
import app.caroule.ride.model.RideStatus
import app.caroule.ride.model.RideStatus.Phase
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StartRideUseCaseTest {
    private val trackingTestWiring = TrackingTestWiring()
    private val rideApi = trackingTestWiring.rideApi
    private val startRideUseCase = trackingTestWiring.startRideUseCase

    @Test
    fun `start creates a ride, kept for a restart`() = runTest {
        val rideInProgress = startRideUseCase.start()
        assertEquals(RideInProgress("r1", "https://x/s/r1", 42), rideInProgress)
        assertEquals(rideInProgress, trackingTestWiring.rideInProgressStore.load())
        assertEquals(RideStatus(Phase.TRACKING, RideInProgress("r1", "https://x/s/r1", 42)), trackingTestWiring.rideStatus)
    }

    @Test
    fun `start without the server starts nothing and says why`() = runTest {
        rideApi.online = false
        assertNull(startRideUseCase.start())
        assertNull(trackingTestWiring.rideInProgressStore.load())
        assertEquals(RideStatus(problem = RideProblem.StartFailed("offline")), trackingTestWiring.rideStatus)
    }

    @Test
    fun `start with a refused token starts nothing and says so`() = runTest {
        rideApi.tokenValid = false
        assertNull(startRideUseCase.start())
        assertEquals(RideStatus(problem = RideProblem.TokenRejected), trackingTestWiring.rideStatus)
    }

    @Test
    fun `start is ignored while a ride is in progress`() = runTest {
        startRideUseCase.start()
        assertNull(startRideUseCase.start())
        assertEquals(1, rideApi.created)
    }

    @Test
    fun `start publishes RideStarted, and nothing when no ride is started`() = runTest {
        rideApi.online = false
        startRideUseCase.start()
        assertEquals(emptyList<RideEvent>(), trackingTestWiring.rideEvents)

        rideApi.online = true
        startRideUseCase.start()
        assertEquals(listOf(RideEvent.RideStarted), trackingTestWiring.rideEvents)
    }
}
