package app.caroule.domain.usecase

import app.caroule.domain.model.RideEvent
import app.caroule.domain.model.RideProblem
import app.caroule.domain.model.RideStatus
import app.caroule.domain.model.RideStatus.Phase
import app.caroule.domain.port.TokenRejectedException
import app.caroule.domain.port.TrackPointPacketQueue
import app.caroule.domain.service.FlushResult
import app.caroule.domain.service.TrackPointPacketSender
import app.caroule.domain.service.TrackPointSendSchedule
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Sends the points measured since the last send (US1, US2 offline), when [TrackPointSendSchedule] says so. */
class SendTrackPointsUseCase(
    private val trackPointPacketSender: TrackPointPacketSender,
    private val trackPointPacketQueue: TrackPointPacketQueue,
    private val rideStatusFlow: MutableStateFlow<RideStatus>,
    private val rideEventFlow: MutableSharedFlow<RideEvent>,
    private val rideMutex: Mutex,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /**
     * Puts the new points in a packet, then sends everything queued. Packets that could not be sent, even because
     * the token was refused, are retried at the next send. If the server has ended the ride
     * ([FlushResult.RideEnded]), the ride is over on the phone too ([RideEvent.RideEnded]). Nothing is sent while the
     * ride is stopping: the stop sends the last points.
     */
    suspend fun send(): FlushResult = rideMutex.withLock {
        if (rideStatusFlow.value.phase != Phase.TRACKING) return@withLock FlushResult.Done
        trackPointPacketSender.cutTrackPointPacket()
        val result = trackPointPacketSender.sendQueue()
        when {
            result == FlushResult.RideEnded -> {
                trackPointPacketSender.forgetRide()
                rideStatusFlow.update { it.rideEnded() }
                rideEventFlow.tryEmit(RideEvent.RideEnded)
            }
            result == FlushResult.Done -> rideStatusFlow.update { it.sent(clock()) }
            result is FlushResult.Failed && result.error is TokenRejectedException ->
                rideStatusFlow.update { it.sendFailed(trackPointPacketQueue.size(), RideProblem.TokenRejected) }
            else -> {
                val problem = RideProblem.SendFailed((result as FlushResult.Failed).error.message)
                rideStatusFlow.update { it.sendFailed(trackPointPacketQueue.size(), problem) }
            }
        }
        result
    }
}
