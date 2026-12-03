package app.caroule.domain.usecase

import app.caroule.domain.model.RideEvent
import app.caroule.domain.model.RideInProgress
import app.caroule.domain.model.RideProblem
import app.caroule.domain.model.RideStatus
import app.caroule.domain.model.RideStatus.Phase
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StartRideUseCaseTest {
    private val trackingTestWiring = TrackingTestWiring()
    private val caRouleApi = trackingTestWiring.caRouleApi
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
        caRouleApi.online = false
        assertNull(startRideUseCase.start())
        assertNull(trackingTestWiring.rideInProgressStore.load())
        assertEquals(RideStatus(problem = RideProblem.StartFailed("offline")), trackingTestWiring.rideStatus)
    }

    @Test
    fun `start with a refused token starts nothing and says so`() = runTest {
        caRouleApi.tokenValid = false
        assertNull(startRideUseCase.start())
        assertEquals(RideStatus(problem = RideProblem.TokenRejected), trackingTestWiring.rideStatus)
    }

    @Test
    fun `start is ignored while a ride is in progress`() = runTest {
        startRideUseCase.start()
        assertNull(startRideUseCase.start())
        assertEquals(1, caRouleApi.created)
    }

    @Test
    fun `start publishes RideStarted, and nothing when no ride is started`() = runTest {
        caRouleApi.online = false
        startRideUseCase.start()
        assertEquals(emptyList<RideEvent>(), trackingTestWiring.rideEvents)

        caRouleApi.online = true
        startRideUseCase.start()
        assertEquals(listOf(RideEvent.RideStarted), trackingTestWiring.rideEvents)
    }
}
