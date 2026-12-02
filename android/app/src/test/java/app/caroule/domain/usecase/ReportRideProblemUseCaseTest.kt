package app.caroule.domain.usecase

import app.caroule.domain.model.RideProblem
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
