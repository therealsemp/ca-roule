package app.livetrack.tracking

import app.livetrack.net.CreatedSession
import app.livetrack.net.LiveTrackApi
import app.livetrack.net.SendResult
import app.livetrack.net.User
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackingEngineTest {
    private val api = FakeApi()
    private val store = MemorySessionStore()
    private val engine = TrackingEngine(api, BatchQueue(Files.createTempDirectory("queue").toFile()), store)
    private fun point(ts: Long) = Point(ts, 45.0, 5.0, 5.0)

    @Test
    fun `start creates a session`() = runTest {
        val session = engine.start()
        assertEquals(ActiveSession("s1", "https://x/s/abc", 0), session)
        assertEquals(session, engine.session)
    }

    @Test(expected = IOException::class)
    fun `start fails without the server`() = runTest {
        api.online = false
        engine.start()
    }

    @Test
    fun `tick sends buffered points as numbered batches`() = runTest {
        engine.start()
        engine.addPoint(point(1))
        engine.addPoint(point(2))
        assertEquals(FlushResult.Done, engine.tick())
        engine.addPoint(point(3))
        engine.tick()

        assertEquals(listOf(0 to listOf(1L, 2L), 1 to listOf(3L)), api.sentSeqsAndTimestamps())
        assertEquals(0, engine.pendingBatches)
    }

    @Test
    fun `tick without new points sends nothing`() = runTest {
        engine.start()
        engine.tick()
        assertTrue(api.sent.isEmpty())
    }

    @Test
    fun `batches are kept offline and resent in order`() = runTest {
        engine.start()
        api.online = false
        engine.addPoint(point(1))
        assertTrue(engine.tick() is FlushResult.Failed)
        engine.addPoint(point(2))
        engine.tick()
        assertEquals(2, engine.pendingBatches)

        api.online = true
        engine.addPoint(point(3))
        assertEquals(FlushResult.Done, engine.tick())
        assertEquals(listOf(0, 1, 2), api.sent.map { it.seq })
        assertEquals(0, engine.pendingBatches)
    }

    @Test
    fun `a rejected batch is dropped so it does not block the queue`() = runTest {
        engine.start()
        api.reject = true
        engine.addPoint(point(1))
        assertEquals(FlushResult.Done, engine.tick())
        assertEquals(0, engine.pendingBatches)
    }

    @Test
    fun `stop sends the last points then closes the session`() = runTest {
        engine.start()
        engine.addPoint(point(1))
        assertEquals(FlushResult.Done, engine.stop())
        assertEquals(listOf(0), api.sent.map { it.seq })
        assertEquals(listOf("s1"), api.stopped)
        assertNull(engine.session)
    }

    @Test
    fun `stop clears the local state even without network`() = runTest {
        engine.start()
        engine.addPoint(point(1))
        api.online = false
        assertTrue(engine.stop() is FlushResult.Failed)
        assertNull(engine.session)
        assertEquals(0, engine.pendingBatches)
    }

    @Test
    fun `seq continues after an engine restart`() = runTest {
        engine.start()
        engine.addPoint(point(1))
        engine.tick()

        val restarted = TrackingEngine(api, BatchQueue(Files.createTempDirectory("queue").toFile()), store)
        restarted.addPoint(point(2))
        restarted.tick()
        assertEquals(listOf(0, 1), api.sent.map { it.seq })
    }
}

private class FakeApi : LiveTrackApi {
    var online = true
    var reject = false
    val sent = mutableListOf<Batch>()
    val stopped = mutableListOf<String>()

    fun sentSeqsAndTimestamps() = sent.map { b -> b.seq to b.points.map { it.timestamp } }

    private fun checkOnline() {
        if (!online) throw IOException("offline")
    }

    override suspend fun me() = User(1, "Test").also { checkOnline() }

    override suspend fun createSession(): CreatedSession {
        checkOnline()
        return CreatedSession("s1", "https://x/s/abc", 0)
    }

    override suspend fun sendBatch(sessionId: String, batch: Batch): SendResult {
        checkOnline()
        if (reject) return SendResult.REJECTED
        sent += batch
        return SendResult.ACCEPTED
    }

    override suspend fun stopSession(sessionId: String) {
        checkOnline()
        stopped += sessionId
    }
}

private class MemorySessionStore : SessionStore {
    private var session: ActiveSession? = null
    override fun load() = session
    override fun save(session: ActiveSession) {
        this.session = session
    }
    override fun clear() {
        session = null
    }
}
