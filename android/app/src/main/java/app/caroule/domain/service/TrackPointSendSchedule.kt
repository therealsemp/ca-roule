package app.caroule.domain.service

import app.caroule.domain.model.RideEvent
import app.caroule.domain.model.RideStatus
import app.caroule.domain.usecase.SendTrackPointsUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * When the points are sent during a ride: the first accurate point at once, so that followers see the position
 * without waiting (US17), then the new points every [intervalMs] (US1). It runs from [RideEvent.RideStarted] to
 * [RideEvent.RideEnded], received from [rideEventFlow] in [scope], and must be created before the first ride starts.
 */
class TrackPointSendSchedule(
    rideEventFlow: SharedFlow<RideEvent>,
    private val rideStatusFlow: StateFlow<RideStatus>,
    private val scope: CoroutineScope,
    private val sendTrackPointsUseCase: SendTrackPointsUseCase,
    private val intervalMs: Long = TRACK_POINT_PACKET_INTERVAL_MS,
) {
    private var sendJob: Job? = null

    init {
        scope.launch {
            rideEventFlow.collect { rideEvent ->
                sendJob?.cancel()
                if (rideEvent == RideEvent.RideStarted) sendJob = sendDuringRide()
            }
        }
    }

    private fun sendDuringRide() = scope.launch {
        // A ride resumed after a restart has already sent its first accurate point.
        if (!accuratePointReceived(rideStatusFlow.value)) {
            launch {
                rideStatusFlow.first(::accuratePointReceived)
                sendTrackPointsUseCase.send()
            }
        }
        while (true) {
            delay(intervalMs)
            sendTrackPointsUseCase.send()
        }
    }

    private fun accuratePointReceived(rideStatus: RideStatus) = rideStatus.rideInProgress?.accuratePointReceived == true

    companion object {
        const val TRACK_POINT_PACKET_INTERVAL_MS = 30_000L
    }
}
