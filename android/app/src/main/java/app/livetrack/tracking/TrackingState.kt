package app.livetrack.tracking

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** What the screen shows about tracking. Published by [TrackingService]. */
data class TrackingStatus(
    val phase: Phase = Phase.IDLE,
    val shareUrl: String? = null,
    val pointsSinceStart: Int = 0,
    val pendingBatches: Int = 0,
    val lastSentAt: Long? = null,
    val error: String? = null,
) {
    enum class Phase { IDLE, STARTING, TRACKING, STOPPING }
}

object TrackingState {
    private val _status = MutableStateFlow(TrackingStatus())
    val status: StateFlow<TrackingStatus> = _status.asStateFlow()

    fun update(transform: (TrackingStatus) -> TrackingStatus) = _status.update(transform)
}
