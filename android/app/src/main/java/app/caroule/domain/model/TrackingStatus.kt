package app.caroule.domain.model

/** Where tracking stands, as shown on the screen and in the notification. */
data class TrackingStatus(
    val phase: Phase = Phase.IDLE,
    val shareUrl: String? = null,
    /** Start time of the ride in progress, as given by the server. */
    val startedAt: Long? = null,
    val pointsSinceStart: Int = 0,
    /** Time of the last GPS fix received, accurate or not: tells whether the GPS is working. */
    val lastPointAt: Long? = null,
    val stats: RideStats = RideStats(),
    val pendingTrackPointPackets: Int = 0,
    val lastSentAt: Long? = null,
    val problem: TrackingProblem? = null,
) {
    enum class Phase { IDLE, STARTING, TRACKING, STOPPING }
}

/** Something the cyclist should know about. The UI turns it into a text. */
sealed interface TrackingProblem {
    /** The ride could not be created on the server: nothing is tracked. */
    data class StartFailed(val cause: String?) : TrackingProblem

    /**
     * The server refused the token. No ride is started; during a ride, packets stay queued and nothing is sent
     * until the settings are changed.
     */
    data object TokenRejected : TrackingProblem

    /** Packets could not be sent yet; they stay queued and are retried at the next tick. */
    data class SendFailed(val cause: String?) : TrackingProblem

    /** The ride was stopped, but the last points or the stop did not reach the server. */
    data class StopFailed(val cause: String?) : TrackingProblem

    data object LocationPermissionMissing : TrackingProblem
}
