package app.caroule.ride.port

import app.caroule.ride.model.RideInProgress
import app.caroule.ride.model.RideType
import app.caroule.ride.model.TrackPointPacket
import app.caroule.shared.port.TokenRejectedException
import java.io.IOException

/**
 * The rides on the Ça roule server (docs/api.md). Every call throws [IOException] when the server cannot be reached,
 * and [TokenRejectedException] when it refuses the token of the signed-in account.
 */
interface RideApi {
    suspend fun createRide(rideType: RideType): RideInProgress

    /** Throws [IOException] when the packet should be retried later (network or server error). */
    suspend fun sendTrackPointPacket(rideId: String, packet: TrackPointPacket): SendResult

    suspend fun stopRide(rideId: String)
}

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
