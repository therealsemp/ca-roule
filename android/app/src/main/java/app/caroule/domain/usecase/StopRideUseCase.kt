package app.caroule.domain.usecase

import app.caroule.domain.model.RideEvent
import app.caroule.domain.model.RideProblem
import app.caroule.domain.model.RideStatus
import app.caroule.domain.model.RideStatus.Phase
import app.caroule.domain.model.moveFrom
import app.caroule.domain.port.CaRouleApi
import app.caroule.domain.port.RideInProgressStore
import app.caroule.domain.service.FlushResult
import app.caroule.domain.service.TrackPointPacketSender
import java.io.IOException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Stops the ride (US3). */
class StopRideUseCase(
    private val caRouleApi: CaRouleApi,
    private val rideInProgressStore: RideInProgressStore,
    private val trackPointPacketSender: TrackPointPacketSender,
    private val rideStatusFlow: MutableStateFlow<RideStatus>,
    private val rideEventFlow: MutableSharedFlow<RideEvent>,
    private val rideMutex: Mutex,
) {
    /**
     * Sends the remaining points and ends the ride on the server. The ride is forgotten on the phone even if the
     * server cannot be reached: points not sent by then are lost ([RideProblem.StopFailed]).
     */
    suspend fun stop(): FlushResult {
        if (!rideStatusFlow.moveFrom(Phase.TRACKING, to = Phase.STOPPING)) return FlushResult.Done
        return rideMutex.withLock {
            var result: FlushResult = FlushResult.Done
            rideInProgressStore.load()?.let { rideInProgress ->
                trackPointPacketSender.cutTrackPointPacket()
                result = trackPointPacketSender.sendQueue()
                // A ride already ended by the server needs no stop.
                if (result == FlushResult.RideEnded) {
                    result = FlushResult.Done
                } else {
                    try {
                        caRouleApi.stopRide(rideInProgress.id)
                    } catch (e: IOException) {
                        result = FlushResult.Failed(e)
                    }
                }
            }
            trackPointPacketSender.forgetRide()
            val problem = (result as? FlushResult.Failed)?.let { RideProblem.StopFailed(it.error.message) }
            rideStatusFlow.update { it.rideEnded(problem) }
            rideEventFlow.tryEmit(RideEvent.RideEnded)
            result
        }
    }
}
