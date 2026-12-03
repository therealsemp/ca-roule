package app.caroule.domain.usecase

import app.caroule.domain.model.RideEvent
import app.caroule.domain.model.RideInProgress
import app.caroule.domain.model.RideStatus
import app.caroule.domain.port.RideInProgressStore
import app.caroule.domain.port.TrackPointPacketQueue
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Picks up the ride in progress after the system restarted the app process (US2). */
class ResumeRideUseCase(
    private val trackPointPacketQueue: TrackPointPacketQueue,
    private val rideInProgressStore: RideInProgressStore,
    private val rideStatusFlow: MutableStateFlow<RideStatus>,
    private val rideEventFlow: MutableSharedFlow<RideEvent>,
) {
    /** Returns the ride in progress, or null if there is none. */
    fun resume(): RideInProgress? {
        val rideInProgress = rideInProgressStore.load() ?: return null
        rideStatusFlow.update { it.rideResumed(rideInProgress, trackPointPacketQueue.size()) }
        rideEventFlow.tryEmit(RideEvent.RideStarted)
        return rideInProgress
    }
}
