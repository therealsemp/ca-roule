package app.caroule.domain.service

import app.caroule.domain.model.TrackPointPacket
import app.caroule.domain.port.RideInProgressStore
import app.caroule.domain.port.CaRouleApi
import app.caroule.domain.port.SendResult
import app.caroule.domain.port.TrackPointPacketQueue
import java.io.IOException

/**
 * How the points reach the server, shared by the use cases that send and stop: the points measured since the
 * last send make a packet; the packets wait in a queue that survives a restart and are sent oldest first.
 */
class TrackPointPacketSender(
    private val caRouleApi: CaRouleApi,
    private val trackPointPacketQueue: TrackPointPacketQueue,
    private val rideInProgressStore: RideInProgressStore,
) {
    /** Moves the points not yet in a packet into a new queued packet. */
    fun cutTrackPointPacket() {
        val points = rideInProgressStore.takePoints()
        if (points.isNotEmpty()) trackPointPacketQueue.add(TrackPointPacket(points))
    }

    /**
     * Sends the queued packets oldest first, stopping at the first one that must be retried. A packet refused for
     * good leaves the queue so that it does not block the others.
     */
    suspend fun sendQueue(): FlushResult {
        val rideInProgress = rideInProgressStore.load() ?: return FlushResult.Done
        while (true) {
            val packet = trackPointPacketQueue.oldest() ?: return FlushResult.Done
            val result = try {
                caRouleApi.sendTrackPointPacket(rideInProgress.id, packet)
            } catch (e: IOException) {
                return FlushResult.Failed(e)
            }
            if (result == SendResult.RIDE_ENDED) return FlushResult.RideEnded
            // Accepted or rejected for good: in both cases the packet leaves the queue.
            trackPointPacketQueue.remove(packet)
        }
    }

    /** Clears the ride, its points and its packets from the phone. */
    fun forgetRide() {
        trackPointPacketQueue.clear()
        rideInProgressStore.clear()
    }
}

sealed interface FlushResult {
    data object Done : FlushResult
    /** The server has ended the ride (or it no longer exists): tracking stops. */
    data object RideEnded : FlushResult
    data class Failed(val error: IOException) : FlushResult
}
