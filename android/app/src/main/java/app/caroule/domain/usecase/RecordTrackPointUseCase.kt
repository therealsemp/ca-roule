package app.caroule.domain.usecase

import app.caroule.domain.model.RideStats
import app.caroule.domain.model.RideStatus
import app.caroule.domain.model.TrackPoint
import app.caroule.domain.port.RideInProgressStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Records a point measured by the GPS during the ride (US1); it is sent with the next packet. */
class RecordTrackPointUseCase(
    private val rideInProgressStore: RideInProgressStore,
    private val rideStatusFlow: MutableStateFlow<RideStatus>,
) {
    /**
     * Returns true for the first accurate point of the ride: the caller should then send at once
     * ([SendTrackPointsUseCase]), so that followers see the position without waiting for the send interval (US17).
     * A point received without a ride in progress (just after a stop) is ignored.
     */
    fun record(point: TrackPoint): Boolean {
        val rideInProgress = rideInProgressStore.load() ?: return false
        rideInProgressStore.addPoint(point)
        val firstAccurate = !rideInProgress.accuratePointReceived && RideStats.isAccurate(point)
        val recorded = if (firstAccurate) rideInProgress.copy(accuratePointReceived = true) else rideInProgress
        if (firstAccurate) rideInProgressStore.save(recorded)
        rideStatusFlow.update { it.pointRecorded(point, recorded) }
        return firstAccurate
    }
}
