package app.caroule.ride.model

/** The ride in progress: its id on the server, the link to share with followers, its start time and its type. */
data class RideInProgress(
    val id: String,
    val shareUrl: String,
    val startedAt: Long,
    val type: RideType,
    /** An accurate point was received: the first one was sent at once, the next ones wait for the send interval (US17). */
    val accuratePointReceived: Boolean = false,
)
