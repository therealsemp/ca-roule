package app.caroule.domain.model

/** The ride in progress: its id on the server and the link to share with followers. */
data class ActiveRide(val id: String, val shareUrl: String)
