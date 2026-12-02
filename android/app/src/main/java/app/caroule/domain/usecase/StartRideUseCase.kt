package app.caroule.domain.usecase

import app.caroule.domain.model.RideInProgress
import app.caroule.domain.model.RideProblem
import app.caroule.domain.model.RideStatus
import app.caroule.domain.model.RideStatus.Phase
import app.caroule.domain.model.moveFrom
import app.caroule.domain.port.RideInProgressStore
import app.caroule.domain.port.CaRouleApi
import app.caroule.domain.port.SettingsStore
import app.caroule.domain.port.TokenRejectedException
import app.caroule.domain.port.TrackPointPacketQueue
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Starts a ride (US1): no ride is started without the server, which gives its id and share link. */
class StartRideUseCase(
    private val caRouleApi: CaRouleApi,
    private val trackPointPacketQueue: TrackPointPacketQueue,
    private val rideInProgressStore: RideInProgressStore,
    private val settingsStore: SettingsStore,
    private val rideStatusFlow: MutableStateFlow<RideStatus>,
    private val rideMutex: Mutex,
) {
    /**
     * Creates a ride on the server. Returns null if a ride is already starting or in progress, if the server
     * refuses the token ([RideProblem.TokenRejected]) or cannot be reached ([RideProblem.StartFailed]).
     */
    suspend fun start(): RideInProgress? {
        if (!rideStatusFlow.moveFrom(Phase.IDLE, to = Phase.STARTING)) return null
        return rideMutex.withLock {
            val rideInProgress = try {
                caRouleApi.createRide()
            } catch (e: TokenRejectedException) {
                rideStatusFlow.update { it.startFailed(RideProblem.TokenRejected) }
                return@withLock null
            } catch (e: IOException) {
                rideStatusFlow.update { it.startFailed(RideProblem.StartFailed(e.message)) }
                return@withLock null
            }
            // The server accepted the token: a refusal noted earlier no longer holds.
            settingsStore.saveTokenRejected(false)
            trackPointPacketQueue.clear()
            rideInProgressStore.clear()
            rideInProgressStore.save(rideInProgress)
            rideStatusFlow.update { it.rideStarted(rideInProgress) }
            rideInProgress
        }
    }
}
