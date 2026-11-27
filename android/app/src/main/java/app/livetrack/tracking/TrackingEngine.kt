package app.livetrack.tracking

import app.livetrack.net.LiveTrackApi
import java.io.IOException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Tracking logic, independent of Android: collects points, cuts them into numbered batches,
 * queues the batches on disk and sends them in order.
 *
 * Thread-safety: [addPoint] may be called from any thread; the other operations are serialised.
 */
class TrackingEngine(
    private val api: LiveTrackApi,
    private val queue: BatchQueue,
    private val store: SessionStore,
) {
    private val mutex = Mutex()
    private val buffer = mutableListOf<Point>()

    /** The ride in progress, if any. */
    val session: ActiveSession? get() = store.load()

    /** Number of batches not yet acknowledged by the server. */
    val pendingBatches: Int get() = queue.size()

    /**
     * Creates a session on the server. Throws [IOException] if the server cannot be reached:
     * no session is started without the server.
     */
    suspend fun start(): ActiveSession = mutex.withLock {
        val created = api.createSession()
        synchronized(buffer) { buffer.clear() }
        queue.clear()
        ActiveSession(created.id, created.shareUrl, nextSeq = 0).also(store::save)
    }

    fun addPoint(point: Point) {
        synchronized(buffer) { buffer.add(point) }
    }

    /** Moves the buffered points into a new queued batch, then sends everything queued. */
    suspend fun tick(): FlushResult = mutex.withLock {
        cutBatch()
        flush()
    }

    /**
     * Sends the remaining points and closes the session. The local state is cleared even if
     * the server cannot be reached: points not sent by then are lost.
     */
    suspend fun stop(): FlushResult = mutex.withLock {
        val session = store.load() ?: return@withLock FlushResult.Done
        cutBatch()
        val result = flush()
        try {
            api.stopSession(session.id)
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
        val session = store.load() ?: return
        val points = synchronized(buffer) { buffer.toList().also { buffer.clear() } }
        if (points.isEmpty()) return
        queue.add(Batch(session.nextSeq, points))
        store.save(session.copy(nextSeq = session.nextSeq + 1))
    }

    /** Sends queued batches oldest first, stopping at the first one that must be retried. */
    private suspend fun flush(): FlushResult {
        val session = store.load() ?: return FlushResult.Done
        while (true) {
            val batch = queue.oldest() ?: return FlushResult.Done
            try {
                // Accepted or rejected for good (SendResult): in both cases the batch leaves the queue.
                api.sendBatch(session.id, batch)
            } catch (e: IOException) {
                return FlushResult.Failed(e)
            }
            queue.remove(batch.seq)
        }
    }
}

sealed interface FlushResult {
    data object Done : FlushResult
    data class Failed(val error: IOException) : FlushResult
}

