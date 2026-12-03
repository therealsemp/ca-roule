package app.caroule.domain.model

import app.caroule.domain.model.RideStatus.Phase
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Where the ride stands, as shown on the screen and in the notification: none, starting, in progress or stopping,
 * with the ride in progress and its figures, how its points are being sent and the problem to show, if any.
 * Immutable: the use cases publish a new status through the transitions below.
 */
data class RideStatus(
    val phase: Phase = Phase.IDLE,
    /** Null when idle or starting: the figures below only make sense with a ride in progress. */
    val rideInProgress: RideInProgress? = null,
    val pointsSinceStart: Int = 0,
    /** Time of the last GPS fix received, accurate or not: tells whether the GPS is working. */
    val lastPointAt: Long? = null,
    val stats: RideStats = RideStats(),
    val pendingTrackPointPackets: Int = 0,
    val lastSentAt: Long? = null,
    val problem: RideProblem? = null,
) {
    enum class Phase { IDLE, STARTING, TRACKING, STOPPING }

    /** [rideInProgress] has just been created by the server: tracking, no point yet. */
    fun rideStarted(rideInProgress: RideInProgress) = RideStatus(phase = Phase.TRACKING, rideInProgress = rideInProgress)

    /** No ride could be started, because of [problem]. */
    fun startFailed(problem: RideProblem) = RideStatus(problem = problem)

    /** [rideInProgress] is picked up after an app restart, with [pendingTrackPointPackets] packets still to send. */
    fun rideResumed(rideInProgress: RideInProgress, pendingTrackPointPackets: Int) = copy(
        phase = Phase.TRACKING,
        rideInProgress = rideInProgress,
        pendingTrackPointPackets = pendingTrackPointPackets,
    )

    /** [point] was recorded for [rideInProgress], which may have changed (its first accurate point). */
    fun pointRecorded(point: TrackPoint, rideInProgress: RideInProgress) = copy(
        rideInProgress = rideInProgress,
        pointsSinceStart = pointsSinceStart + 1,
        lastPointAt = point.t,
        stats = stats.add(point),
    )

    /** Every packet reached the server at [at]. */
    fun sent(at: Long) = copy(pendingTrackPointPackets = 0, lastSentAt = at, problem = null)

    /** [pendingTrackPointPackets] packets are still waiting, because of [problem]. */
    fun sendFailed(pendingTrackPointPackets: Int, problem: RideProblem) =
        copy(pendingTrackPointPackets = pendingTrackPointPackets, problem = problem)

    /** The ride is over on the phone (stopped, or ended by the server). */
    fun rideEnded(problem: RideProblem? = null) = RideStatus(problem = problem)

    fun problemReported(problem: RideProblem) = copy(problem = problem)

    /** The cyclist signed in again: a refused token is no longer the problem. */
    fun signedIn() = if (problem == RideProblem.TokenRejected) copy(problem = null) else this
}

/**
 * Atomically changes the phase of the published status if it is [phase], clearing the problem; returns false
 * otherwise (e.g. a second tap on "Démarrer" while the first one is being handled).
 */
fun MutableStateFlow<RideStatus>.moveFrom(phase: Phase, to: Phase): Boolean {
    while (true) {
        val current = value
        if (current.phase != phase) return false
        if (compareAndSet(current, current.copy(phase = to, problem = null))) return true
    }
}

/** Something the cyclist should know about the ride. The UI turns it into a text. */
sealed interface RideProblem {
    /** The ride could not be created on the server: nothing is tracked. */
    data class StartFailed(val cause: String?) : RideProblem

    /**
     * The server refused the token. No ride is started; during a ride, packets stay queued and are retried at each
     * send, like without network.
     */
    data object TokenRejected : RideProblem

    /** Packets could not be sent yet; they stay queued and are retried at the next send. */
    data class SendFailed(val cause: String?) : RideProblem

    /** The ride was stopped, but the last points or the stop did not reach the server. */
    data class StopFailed(val cause: String?) : RideProblem

    data object LocationPermissionMissing : RideProblem
}
