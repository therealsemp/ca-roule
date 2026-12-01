package app.caroule.domain.port

import app.caroule.domain.model.ActiveRide
import app.caroule.domain.model.TrackPointPacket
import app.caroule.domain.model.User
import java.io.IOException

/** The Ça roule server (docs/api.md). Every call throws [IOException] when the server cannot be reached. */
interface RideServer {
    suspend fun me(): User

    suspend fun createRide(): ActiveRide

    /** Throws [IOException] when the packet should be retried later (network error, server error, bad token). */
    suspend fun sendTrackPointPacket(rideId: String, packet: TrackPointPacket): SendResult

    suspend fun stopRide(rideId: String)
}

/** Outcome of sending a packet. */
enum class SendResult {
    /** Stored (or already stored): remove it from the queue. */
    ACCEPTED,

    /** Refused for good (invalid packet, unknown or ended ride): retrying will not help, drop it. */
    REJECTED,
}
