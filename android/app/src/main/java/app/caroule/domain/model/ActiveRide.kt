package app.caroule.domain.model

/** The ride in progress: its id on the server, the link to share with followers and its start time. */
data class ActiveRide(val id: String, val shareUrl: String, val startedAt: Long)
