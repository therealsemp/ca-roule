package app.caroule.ride.usecase

import app.caroule.ride.model.RideProblem
import org.junit.Assert.assertEquals
import org.junit.Test

class ReportRideProblemUseCaseTest {
    private val trackingTestWiring = TrackingTestWiring()

    @Test
    fun `a reported problem shows in the ride status`() {
        trackingTestWiring.reportRideProblemUseCase.report(RideProblem.LocationPermissionMissing)
        assertEquals(RideProblem.LocationPermissionMissing, trackingTestWiring.rideStatus.problem)
    }
}
