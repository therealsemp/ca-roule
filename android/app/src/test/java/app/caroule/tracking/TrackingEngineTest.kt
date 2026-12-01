package app.caroule.tracking

import app.caroule.net.CaRouleApi
import app.caroule.net.CreatedRide
import app.caroule.net.SendResult
import app.caroule.net.User
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackingEngineTest {
    private val api = FakeApi()
    private val store = MemoryRideStore()
    private val engine = TrackingEngine(api, BatchQueue(Files.createTempDirectory("queue").toFile()), store)
    private fun point(t: Long) = TrackPoint(t, 45.0, 5.0, 5.0)

    @Test
    fun `start creates a ride`() = runTest {
        val ride = engine.start()
        assertEquals(ActiveRide("r1", "https://x/s/r1"), ride)
        assertEquals(ride, engine.ride)
    }

    @Test(expected = IOException::class)
    fun `start fails without the server`() = runTest {
        api.online = false
        engine.start()
    }

    @Test
    fun `tick sends buffered points as batches`() = runTest {
        engine.start()
        engine.addPoint(point(1))
        engine.addPoint(point(2))
        assertEquals(FlushResult.Done, engine.tick())
        engine.addPoint(point(3))
        engine.tick()

        assertEquals(listOf(listOf(1L, 2L), listOf(3L)), api.sentTimes())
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
        assertEquals(listOf(1L, 2L, 3L), api.sent.map { it.t })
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
    fun `stop sends the last points then ends the ride`() = runTest {
        engine.start()
        engine.addPoint(point(1))
        assertEquals(FlushResult.Done, engine.stop())
        assertEquals(listOf(1L), api.sent.map { it.t })
        assertEquals(listOf("r1"), api.stopped)
        assertNull(engine.ride)
    }

    @Test
    fun `stop clears the local state even without network`() = runTest {
        engine.start()
        engine.addPoint(point(1))
        api.online = false
        assertTrue(engine.stop() is FlushResult.Failed)
        assertNull(engine.ride)
        assertEquals(0, engine.pendingBatches)
    }

    @Test
    fun `tracking continues after an engine restart`() = runTest {
        engine.start()
        engine.addPoint(point(1))
        engine.tick()

        val restarted = TrackingEngine(api, BatchQueue(Files.createTempDirectory("queue").toFile()), store)
        restarted.addPoint(point(2))
        restarted.tick()
        assertEquals(listOf(1L, 2L), api.sent.map { it.t })
        assertEquals(setOf("r1"), api.sentTo)
    }
}

private class FakeApi : CaRouleApi {
    var online = true
    var reject = false
    val sent = mutableListOf<Batch>()
    val sentTo = mutableSetOf<String>()
    val stopped = mutableListOf<String>()

    fun sentTimes() = sent.map { b -> b.points.map { it.t } }

    private fun checkOnline() {
        if (!online) throw IOException("offline")
    }

    override suspend fun me() = User(1, "test@example.com", "Test").also { checkOnline() }

    override suspend fun createRide(): CreatedRide {
        checkOnline()
        return CreatedRide("r1", "https://x/s/r1", 0)
    }

    override suspend fun sendBatch(rideId: String, batch: Batch): SendResult {
        checkOnline()
        if (reject) return SendResult.REJECTED
        sent += batch
        sentTo += rideId
        return SendResult.ACCEPTED
    }

    override suspend fun stopRide(rideId: String) {
        checkOnline()
        stopped += rideId
    }
}

private class MemoryRideStore : RideStore {
    private var ride: ActiveRide? = null
    override fun load() = ride
    override fun save(ride: ActiveRide) {
        this.ride = ride
    }
    override fun clear() {
        ride = null
    }
}
