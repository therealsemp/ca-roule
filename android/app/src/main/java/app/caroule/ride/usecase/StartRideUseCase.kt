package app.caroule.ride.usecase

import app.caroule.ride.model.RideEvent
import app.caroule.ride.model.RideInProgress
import app.caroule.ride.model.RideProblem
import app.caroule.ride.model.RideStatus
import app.caroule.ride.model.RideStatus.Phase
import app.caroule.ride.model.RideType
import app.caroule.ride.model.moveFrom
import app.caroule.ride.port.LastRideTypeStore
import app.caroule.ride.port.RideApi
import app.caroule.ride.port.RideInProgressStore
import app.caroule.ride.port.TrackPointPacketQueue
import app.caroule.shared.port.TokenRejectedException
import java.io.IOException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Starts a ride (US1): no ride is started without the server, which gives its id and share link. */
class StartRideUseCase(
    private val rideApi: RideApi,
    private val trackPointPacketQueue: TrackPointPacketQueue,
    private val rideInProgressStore: RideInProgressStore,
    private val lastRideTypeStore: LastRideTypeStore,
    private val rideStatusFlow: MutableStateFlow<RideStatus>,
    private val rideEventFlow: MutableSharedFlow<RideEvent>,
    private val rideMutex: Mutex,
) {
    /** The type to preselect: the last one started, a bike ride the first time (US16). */
    fun lastRideType(): RideType = lastRideTypeStore.load() ?: RideType.CYCLING

    /**
     * Creates a ride of [rideType] on the server. Returns null if a ride is already starting or in progress, if the
     * server refuses the token ([RideProblem.TokenRejected]) or cannot be reached ([RideProblem.StartFailed]).
     */
    suspend fun start(rideType: RideType): RideInProgress? {
        if (!rideStatusFlow.moveFrom(Phase.IDLE, to = Phase.STARTING)) return null
        return rideMutex.withLock {
            val rideInProgress = try {
                rideApi.createRide(rideType)
            } catch (e: TokenRejectedException) {
                rideStatusFlow.update { it.startFailed(RideProblem.TokenRejected) }
                return@withLock null
            } catch (e: IOException) {
                rideStatusFlow.update { it.startFailed(RideProblem.StartFailed(e.message)) }
                return@withLock null
            }
            trackPointPacketQueue.clear()
            rideInProgressStore.clear()
            rideInProgressStore.save(rideInProgress)
            lastRideTypeStore.save(rideType)
            rideStatusFlow.update { it.rideStarted(rideInProgress) }
            rideEventFlow.tryEmit(RideEvent.RideStarted(rideType))
            rideInProgress
        }
    }
}
