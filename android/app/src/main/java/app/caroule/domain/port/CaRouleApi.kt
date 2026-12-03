package app.caroule.domain.port

import app.caroule.domain.model.Account
import app.caroule.domain.model.AppVersion
import app.caroule.domain.model.RideInProgress
import app.caroule.domain.model.TrackPointPacket
import app.caroule.domain.model.User
import java.io.IOException

/**
 * The Ça roule server (docs/api.md). Every call throws [IOException] when the server cannot be reached, and
 * [TokenRejectedException] when it refuses the token of the signed-in account.
 */
interface CaRouleApi {
    /**
     * Exchanges a Google ID token for a new API token (US14). Needs no account; throws [UnknownEmailException] when
     * the address was not declared by the admin.
     */
    suspend fun signInWithGoogle(googleIdToken: String): Account

    /** Checked at launch: gives up after a few seconds, so as not to keep the cyclist waiting without network. */
    suspend fun me(): User

    suspend fun createRide(): RideInProgress

    /**
     * Throws [TokenRejectedException] when the token is refused, and
     * [IOException] when the packet should be retried later (network or server error).
     */
    suspend fun sendTrackPointPacket(rideId: String, packet: TrackPointPacket): SendResult

    suspend fun stopRide(rideId: String)

    /** The version of the app published with its APK (US19); null if the server publishes none. Needs no account. */
    suspend fun latestAppVersion(): AppVersion?
}

/** The server refused the token (missing, unknown or revoked): the cyclist has to sign in again. */
class TokenRejectedException(message: String) : IOException(message)

/** The Google address the cyclist signed in with was not declared by the admin. */
class UnknownEmailException(message: String) : IOException(message)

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
