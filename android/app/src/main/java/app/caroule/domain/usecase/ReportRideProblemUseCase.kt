package app.caroule.domain.usecase

import app.caroule.domain.model.RideProblem
import app.caroule.domain.model.RideStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Shows a problem found outside the domain, e.g. the location permission refused by the cyclist. */
class ReportRideProblemUseCase(private val rideStatusFlow: MutableStateFlow<RideStatus>) {
    fun report(problem: RideProblem) {
        rideStatusFlow.update { it.problemReported(problem) }
    }
}
