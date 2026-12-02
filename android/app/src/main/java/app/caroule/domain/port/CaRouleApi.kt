package app.caroule.domain.port

import app.caroule.domain.model.RideInProgress
import app.caroule.domain.model.TrackPointPacket
import app.caroule.domain.model.User
import java.io.IOException

/**
 * The Ça roule server (docs/api.md). Every call throws [IOException] when the server cannot be reached, and
 * [TokenRejectedException] when it refuses the token.
 */
interface CaRouleApi {
    suspend fun me(): User

    suspend fun createRide(): RideInProgress

    /**
     * Throws [TokenRejectedException] when the token is refused (retry only with other settings), and
     * [IOException] when the packet should be retried later (network or server error).
     */
    suspend fun sendTrackPointPacket(rideId: String, packet: TrackPointPacket): SendResult

    suspend fun stopRide(rideId: String)
}

/** The server refused the token (missing, unknown or replaced): retrying with the same settings cannot work. */
class TokenRejectedException(message: String) : IOException(message)

/** Outcome of sending a packet. */
enum class SendResult {
    /** Stored (or already stored): remove it from the queue. */
    ACCEPTED,

    /** Refused for good (invalid packet): retrying will not help, drop it. */
    REJECTED,

    /**
     * The ride is ended or no longer exists on the server, e.g. ended automatically 12 h after its start (US10):
     * tracking must stop.
     */
    RIDE_ENDED,
}
