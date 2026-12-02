package app.caroule.domain

import app.caroule.domain.model.ActiveRide
import app.caroule.domain.model.RideStats
import app.caroule.domain.model.TrackPointPacket
import app.caroule.domain.model.TrackPoint
import app.caroule.domain.model.TrackingProblem
import app.caroule.domain.model.TrackingStatus
import app.caroule.domain.model.TrackingStatus.Phase
import app.caroule.domain.port.TrackPointPacketQueue
import app.caroule.domain.port.RideServer
import app.caroule.domain.port.RideStore
import app.caroule.domain.port.SendResult
import app.caroule.domain.port.TokenRejectedException
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Tracking logic, independent of Android: starts and stops the ride, collects points, cuts them into
 * packets, queues the packets and sends them in chronological order. Publishes its [status].
 *
 * Thread-safety: [addPoint] and [report] may be called from any thread; the other operations are serialised.
 */
class TrackingEngine(
    private val server: RideServer,
    private val queue: TrackPointPacketQueue,
    private val store: RideStore,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()
    private val buffer = mutableListOf<TrackPoint>()
    private val _status = MutableStateFlow(TrackingStatus())

    /** Set when the server refused the token: sending waits for new settings instead of retrying in a loop. */
    @Volatile private var tokenRejected = false

    /** Set at start until the first accurate point, which is sent at once instead of after the send interval. */
    @Volatile private var waitingForFirstAccuratePoint = false

    val status: StateFlow<TrackingStatus> = _status.asStateFlow()

    /** The ride in progress, if any. */
    val ride: ActiveRide? get() = store.load()

    /**
     * Creates a ride on the server. Returns null if tracking is not idle, if the server refuses the token
     * ([TrackingProblem.TokenRejected]) or cannot be reached ([TrackingProblem.StartFailed]): no ride is
     * started without the server.
     */
    suspend fun start(): ActiveRide? {
        if (!moveFrom(Phase.IDLE, to = Phase.STARTING)) return null
        return mutex.withLock {
            val ride = try {
                server.createRide().also { tokenRejected = false }
            } catch (e: TokenRejectedException) {
                _status.value = TrackingStatus(problem = TrackingProblem.TokenRejected)
                return@withLock null
            } catch (e: IOException) {
                _status.value = TrackingStatus(problem = TrackingProblem.StartFailed(e.message))
                return@withLock null
            }
            synchronized(buffer) { buffer.clear() }
            queue.clear()
            store.save(ride)
            waitingForFirstAccuratePoint = true
            _status.value = TrackingStatus(phase = Phase.TRACKING, shareUrl = ride.shareUrl, startedAt = ride.startedAt)
            ride
        }
    }

    /** Picks up the ride in progress after the app process was restarted. Returns null if there is none. */
    fun resume(): ActiveRide? {
        val ride = store.load() ?: return null
        _status.update {
            it.copy(phase = Phase.TRACKING, shareUrl = ride.shareUrl, startedAt = ride.startedAt, pendingTrackPointPackets = queue.size())
        }
        return ride
    }

    /**
     * Adds a measured point. Returns true for the first accurate point of the ride: the caller should then [tick]
     * at once, so that followers see the position without waiting for the send interval.
     */
    fun addPoint(point: TrackPoint): Boolean {
        val firstAccurate = synchronized(buffer) {
            buffer.add(point)
            (waitingForFirstAccuratePoint && RideStats.isAccurate(point)).also { if (it) waitingForFirstAccuratePoint = false }
        }
        _status.update {
            it.copy(pointsSinceStart = it.pointsSinceStart + 1, lastPointAt = point.t, stats = it.stats.add(point))
        }
        return firstAccurate
    }

    fun report(problem: TrackingProblem) {
        _status.update { it.copy(problem = problem) }
    }

    /** The server settings were changed: if the token had been refused, sending resumes at the next tick. */
    fun settingsChanged() {
        tokenRejected = false
        _status.update { if (it.problem == TrackingProblem.TokenRejected) it.copy(problem = null) else it }
    }

    /**
     * Moves the buffered points into a new queued packet, then sends everything queued, unless the token was
     * refused: then the packets wait for [settingsChanged]. If the server has ended the ride
     * ([FlushResult.RideEnded]), the ride is over on the phone too: the caller stops tracking.
     */
    suspend fun tick(): FlushResult = mutex.withLock {
        cutTrackPointPacket()
        val result = if (tokenRejected) FlushResult.Failed(TokenRejectedException("Token refused")) else flush()
        if (result == FlushResult.RideEnded) {
            forgetRide()
            _status.update { TrackingStatus(shareUrl = it.shareUrl) }
            return@withLock result
        }
        if (result is FlushResult.Failed && result.error is TokenRejectedException) tokenRejected = true
        _status.update {
            when {
                result == FlushResult.Done -> it.copy(pendingTrackPointPackets = 0, lastSentAt = clock(), problem = null)
                tokenRejected -> it.copy(pendingTrackPointPackets = queue.size(), problem = TrackingProblem.TokenRejected)
                else -> it.copy(
                    pendingTrackPointPackets = queue.size(),
                    problem = TrackingProblem.SendFailed((result as FlushResult.Failed).error.message),
                )
            }
        }
        result
    }

    /**
     * Sends the remaining points and ends the ride. The local state is cleared even if
     * the server cannot be reached: points not sent by then are lost ([TrackingProblem.StopFailed]).
     */
    suspend fun stop(): FlushResult {
        if (!moveFrom(Phase.TRACKING, to = Phase.STOPPING)) return FlushResult.Done
        return mutex.withLock {
            var result: FlushResult = FlushResult.Done
            store.load()?.let { ride ->
                cutTrackPointPacket()
                result = flush()
                // A ride already ended by the server needs no stop.
                if (result == FlushResult.RideEnded) {
                    result = FlushResult.Done
                } else {
                    try {
                        server.stopRide(ride.id)
                    } catch (e: IOException) {
                        result = FlushResult.Failed(e)
                    }
                }
            }
            forgetRide()
            val problem = (result as? FlushResult.Failed)?.let { TrackingProblem.StopFailed(it.error.message) }
            _status.update { TrackingStatus(shareUrl = it.shareUrl, problem = problem) }
            result
        }
    }

    /** Clears the ride, its points and its packets from the phone. */
    private fun forgetRide() {
        synchronized(buffer) { buffer.clear() }
        queue.clear()
        store.clear()
        tokenRejected = false
        waitingForFirstAccuratePoint = false
    }

    /** Atomically changes the phase if it is [phase]; returns false otherwise. */
    private fun moveFrom(phase: Phase, to: Phase): Boolean {
        while (true) {
            val current = _status.value
            if (current.phase != phase) return false
            if (_status.compareAndSet(current, current.copy(phase = to, problem = null))) return true
        }
    }

    private fun cutTrackPointPacket() {
        if (store.load() == null) return
        val points = synchronized(buffer) { buffer.toList().also { buffer.clear() } }
        if (points.isNotEmpty()) queue.add(TrackPointPacket(points))
    }

    /** Sends queued packets oldest first, stopping at the first one that must be retried. */
    private suspend fun flush(): FlushResult {
        val ride = store.load() ?: return FlushResult.Done
        while (true) {
            val packet = queue.oldest() ?: return FlushResult.Done
            val result = try {
                server.sendTrackPointPacket(ride.id, packet)
            } catch (e: IOException) {
                return FlushResult.Failed(e)
            }
            if (result == SendResult.RIDE_ENDED) return FlushResult.RideEnded
            // Accepted or rejected for good: in both cases the packet leaves the queue.
            queue.remove(packet)
        }
    }
}

sealed interface FlushResult {
    data object Done : FlushResult
    /** The server has ended the ride (or it no longer exists): tracking stops. */
    data object RideEnded : FlushResult
    data class Failed(val error: IOException) : FlushResult
}
