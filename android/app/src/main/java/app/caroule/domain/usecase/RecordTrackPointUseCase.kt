package app.caroule.domain.usecase

import app.caroule.domain.model.RideStats
import app.caroule.domain.model.RideStatus
import app.caroule.domain.model.TrackPoint
import app.caroule.domain.port.AltitudeProvider
import app.caroule.domain.port.RideInProgressStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Records a point measured by the GPS during the ride (US1), with the altitude of that instant if the phone measures
 * it (US15); it is sent with the next packet.
 */
class RecordTrackPointUseCase(
    private val rideInProgressStore: RideInProgressStore,
    private val altitudeProvider: AltitudeProvider,
    private val rideStatusFlow: MutableStateFlow<RideStatus>,
) {
    /**
     * Returns true for the first accurate point of the ride: the caller should then send at once
     * ([SendTrackPointsUseCase]), so that followers see the position without waiting for the send interval (US17).
     * A point received without a ride in progress (just after a stop) is ignored.
     */
    fun record(gpsPoint: TrackPoint): Boolean {
        val rideInProgress = rideInProgressStore.load() ?: return false
        val point = gpsPoint.atAltitude(altitudeProvider.currentAltitude())
        rideInProgressStore.addPoint(point)
        val firstAccurate = !rideInProgress.accuratePointReceived && RideStats.isAccurate(point)
        val recorded = if (firstAccurate) rideInProgress.copy(accuratePointReceived = true) else rideInProgress
        if (firstAccurate) rideInProgressStore.save(recorded)
        rideStatusFlow.update { it.pointRecorded(point, recorded) }
        return firstAccurate
    }
}
