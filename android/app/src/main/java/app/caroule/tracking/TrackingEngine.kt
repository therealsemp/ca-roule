package app.caroule.tracking

import app.caroule.net.CaRouleApi
import java.io.IOException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Tracking logic, independent of Android: collects points, cuts them into batches, queues the
 * batches on disk and sends them in chronological order.
 *
 * Thread-safety: [addPoint] may be called from any thread; the other operations are serialised.
 */
class TrackingEngine(
    private val api: CaRouleApi,
    private val queue: BatchQueue,
    private val store: RideStore,
) {
    private val mutex = Mutex()
    private val buffer = mutableListOf<TrackPoint>()

    /** The ride in progress, if any. */
    val ride: ActiveRide? get() = store.load()

    /** Number of batches not yet acknowledged by the server. */
    val pendingBatches: Int get() = queue.size()

    /**
     * Creates a ride on the server. Throws [IOException] if the server cannot be reached:
     * no ride is started without the server.
     */
    suspend fun start(): ActiveRide = mutex.withLock {
        val created = api.createRide()
        synchronized(buffer) { buffer.clear() }
        queue.clear()
        ActiveRide(created.id, created.shareUrl).also(store::save)
    }

    fun addPoint(point: TrackPoint) {
        synchronized(buffer) { buffer.add(point) }
    }

    /** Moves the buffered points into a new queued batch, then sends everything queued. */
    suspend fun tick(): FlushResult = mutex.withLock {
        cutBatch()
        flush()
    }

    /**
     * Sends the remaining points and ends the ride. The local state is cleared even if
     * the server cannot be reached: points not sent by then are lost.
     */
    suspend fun stop(): FlushResult = mutex.withLock {
        val ride = store.load() ?: return@withLock FlushResult.Done
        cutBatch()
        val result = flush()
        try {
            api.stopRide(ride.id)
        } catch (e: IOException) {
            return@withLock FlushResult.Failed(e).also { clear() }
        }
        clear()
        result
    }

    private fun clear() {
        synchronized(buffer) { buffer.clear() }
        queue.clear()
        store.clear()
    }

    private fun cutBatch() {
        if (store.load() == null) return
        val points = synchronized(buffer) { buffer.toList().also { buffer.clear() } }
        if (points.isNotEmpty()) queue.add(Batch(points))
    }

    /** Sends queued batches oldest first, stopping at the first one that must be retried. */
    private suspend fun flush(): FlushResult {
        val ride = store.load() ?: return FlushResult.Done
        while (true) {
            val batch = queue.oldest() ?: return FlushResult.Done
            try {
                // Accepted or rejected for good (SendResult): in both cases the batch leaves the queue.
                api.sendBatch(ride.id, batch)
            } catch (e: IOException) {
                return FlushResult.Failed(e)
            }
            queue.remove(batch)
        }
    }
}

sealed interface FlushResult {
    data object Done : FlushResult
    data class Failed(val error: IOException) : FlushResult
}
