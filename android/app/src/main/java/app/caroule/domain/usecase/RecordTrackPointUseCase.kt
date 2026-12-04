package app.caroule.domain.usecase

import app.caroule.domain.model.RideInProgress
import app.caroule.domain.model.RideStats
import app.caroule.domain.model.RideStatus
import app.caroule.domain.model.RideStatus.Phase
import app.caroule.domain.model.TrackPoint
import app.caroule.domain.port.AltitudeProvider
import app.caroule.domain.port.RideInProgressStore
import app.caroule.domain.service.TrackPointSendSchedule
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
     * Marks the ride when its first accurate point arrives ([RideInProgress.accuratePointReceived]), which
     * [TrackPointSendSchedule] sends at once (US17). A point received while the ride is stopping (its last points
     * are being sent) or without a ride in progress is ignored.
     */
    fun record(gpsPoint: TrackPoint) {
        if (rideStatusFlow.value.phase != Phase.TRACKING) return
        val rideInProgress = rideInProgressStore.load() ?: return
        val point = gpsPoint.atAltitude(altitudeProvider.currentAltitude())
        rideInProgressStore.addPoint(point)
        val firstAccurate = !rideInProgress.accuratePointReceived && RideStats.isAccurate(point)
        val recorded = if (firstAccurate) rideInProgress.copy(accuratePointReceived = true) else rideInProgress
        if (firstAccurate) rideInProgressStore.save(recorded)
        rideStatusFlow.update { it.pointRecorded(point, recorded) }
    }
}
