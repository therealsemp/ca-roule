package app.caroule.ride.usecase

import app.caroule.ride.model.RideEvent
import app.caroule.ride.model.RideInProgress
import app.caroule.ride.model.RideProblem
import app.caroule.ride.model.RideStatus
import app.caroule.ride.model.RideStatus.Phase
import app.caroule.ride.model.RideType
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
        val rideInProgress = startRideUseCase.start(RideType.CYCLING)
        assertEquals(RideInProgress("r1", "https://x/s/r1", 42, RideType.CYCLING), rideInProgress)
        assertEquals(rideInProgress, trackingTestWiring.rideInProgressStore.load())
        assertEquals(RideStatus(Phase.TRACKING, RideInProgress("r1", "https://x/s/r1", 42, RideType.CYCLING)), trackingTestWiring.rideStatus)
    }

    @Test
    fun `start without the server starts nothing and says why`() = runTest {
        rideApi.online = false
        assertNull(startRideUseCase.start(RideType.CYCLING))
        assertNull(trackingTestWiring.rideInProgressStore.load())
        assertEquals(RideStatus(problem = RideProblem.StartFailed("offline")), trackingTestWiring.rideStatus)
    }

    @Test
    fun `start with a refused token starts nothing and says so`() = runTest {
        rideApi.tokenValid = false
        assertNull(startRideUseCase.start(RideType.CYCLING))
        assertEquals(RideStatus(problem = RideProblem.TokenRejected), trackingTestWiring.rideStatus)
    }

    @Test
    fun `start is ignored while a ride is in progress`() = runTest {
        startRideUseCase.start(RideType.CYCLING)
        assertNull(startRideUseCase.start(RideType.CYCLING))
        assertEquals(1, rideApi.created)
    }

    @Test
    fun `start publishes RideStarted, and nothing when no ride is started`() = runTest {
        rideApi.online = false
        startRideUseCase.start(RideType.CYCLING)
        assertEquals(emptyList<RideEvent>(), trackingTestWiring.rideEvents)

        rideApi.online = true
        startRideUseCase.start(RideType.CYCLING)
        assertEquals(listOf(RideEvent.RideStarted(RideType.CYCLING)), trackingTestWiring.rideEvents)
    }

    @Test
    fun `the type of the ride started is kept with the ride and published with RideStarted`() = runTest {
        val rideInProgress = startRideUseCase.start(RideType.WALKING)
        assertEquals(RideType.WALKING, rideInProgress?.type)
        assertEquals(RideType.WALKING, trackingTestWiring.rideInProgressStore.load()?.type)
        assertEquals(listOf(RideEvent.RideStarted(RideType.WALKING)), trackingTestWiring.rideEvents)
    }

    @Test
    fun `a bike ride is preselected the first time, then the last type started`() = runTest {
        assertEquals(RideType.CYCLING, startRideUseCase.lastRideType())

        rideApi.online = false
        startRideUseCase.start(RideType.RUNNING)
        assertEquals(RideType.CYCLING, startRideUseCase.lastRideType())

        rideApi.online = true
        startRideUseCase.start(RideType.RUNNING)
        assertEquals(RideType.RUNNING, startRideUseCase.lastRideType())
    }
}
