package app.caroule.domain.usecase

import app.caroule.domain.model.RideProblem
import app.caroule.domain.model.RideStatus
import app.caroule.domain.port.SettingsStore
import app.caroule.domain.port.TokenRejectedException
import app.caroule.domain.port.TrackPointPacketQueue
import app.caroule.domain.service.FlushResult
import app.caroule.domain.service.TrackPointPacketSender
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Sends the points measured since the last send, at each send interval (US1, US2 offline). */
class SendTrackPointsUseCase(
    private val trackPointPacketSender: TrackPointPacketSender,
    private val trackPointPacketQueue: TrackPointPacketQueue,
    private val settingsStore: SettingsStore,
    private val rideStatusFlow: MutableStateFlow<RideStatus>,
    private val rideMutex: Mutex,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    /**
     * Puts the new points in a packet, then sends everything queued, unless the token was refused: then the
     * packets wait for new settings ([ConfigureServerUseCase]) instead of being refused again at each send. If
     * the server has ended the ride ([FlushResult.RideEnded]), the ride is over on the phone too: the caller
     * stops tracking.
     */
    suspend fun send(): FlushResult = rideMutex.withLock {
        trackPointPacketSender.cutTrackPointPacket()
        val tokenRejected = settingsStore.loadTokenRejected()
        val result =
            if (tokenRejected) FlushResult.Failed(TokenRejectedException("Token refused"))
            else trackPointPacketSender.sendQueue()
        when {
            result == FlushResult.RideEnded -> {
                trackPointPacketSender.forgetRide()
                rideStatusFlow.update { it.rideEnded() }
            }
            result == FlushResult.Done -> rideStatusFlow.update { it.sent(clock()) }
            result is FlushResult.Failed && result.error is TokenRejectedException -> {
                if (!tokenRejected) settingsStore.saveTokenRejected(true)
                rideStatusFlow.update { it.sendFailed(trackPointPacketQueue.size(), RideProblem.TokenRejected) }
            }
            else -> {
                val problem = RideProblem.SendFailed((result as FlushResult.Failed).error.message)
                rideStatusFlow.update { it.sendFailed(trackPointPacketQueue.size(), problem) }
            }
        }
        result
    }
}
