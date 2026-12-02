package app.caroule.domain

import app.caroule.domain.model.ActiveRide
import app.caroule.domain.model.RideStats
import app.caroule.domain.model.TrackPointPacket
import app.caroule.domain.model.TrackPoint
import app.caroule.domain.model.TrackingProblem
import app.caroule.domain.model.TrackingStatus
import app.caroule.domain.model.TrackingStatus.Phase
import app.caroule.domain.model.User
import app.caroule.domain.port.TrackPointPacketQueue
import app.caroule.domain.port.RideServer
import app.caroule.domain.port.RideStore
import app.caroule.domain.port.SendResult
import app.caroule.domain.port.TokenRejectedException
import java.io.IOException
import org.junit.Assert.assertFalse
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackingEngineTest {
    private val api = FakeRideServer()
    private val store = MemoryRideStore()
    private var now = 1_000L
    private val engine = TrackingEngine(api, MemoryTrackPointPacketQueue(), store, clock = { now })
    private fun point(t: Long) = TrackPoint(t, 45.0, 5.0, 5.0)

    @Test
    fun `start creates a ride`() = runTest {
        val ride = engine.start()
        assertEquals(ActiveRide("r1", "https://x/s/r1", 42), ride)
        assertEquals(ride, engine.ride)
    }

    @Test
    fun `start without the server starts nothing and says why`() = runTest {
        api.online = false
        assertNull(engine.start())
        assertNull(engine.ride)
        assertEquals(TrackingStatus(problem = TrackingProblem.StartFailed("offline")), engine.status.value)
    }

    @Test
    fun `status while tracking`() = runTest {
        assertEquals(TrackingStatus(), engine.status.value)
        engine.start()
        assertEquals(TrackingStatus(Phase.TRACKING, shareUrl = "https://x/s/r1", startedAt = 42), engine.status.value)

        engine.addPoint(point(1))
        engine.addPoint(point(2))
        now = 5_000
        engine.tick()
        assertEquals(
            TrackingStatus(
                Phase.TRACKING,
                "https://x/s/r1",
                startedAt = 42,
                pointsSinceStart = 2,
                lastPointAt = 2,
                stats = RideStats().add(point(1)).add(point(2)),
                lastSentAt = 5_000,
            ),
            engine.status.value,
        )
    }

    @Test
    fun `status counts the packets waiting for the network, then clears the problem`() = runTest {
        engine.start()
        api.online = false
        engine.addPoint(point(1))
        engine.tick()
        engine.addPoint(point(2))
        engine.tick()
        engine.status.value.let {
            assertEquals(2, it.pendingTrackPointPackets)
            assertEquals(TrackingProblem.SendFailed("offline"), it.problem)
            assertNull(it.lastSentAt)
        }

        api.online = true
        engine.tick()
        engine.status.value.let {
            assertEquals(0, it.pendingTrackPointPackets)
            assertNull(it.problem)
        }
    }

    @Test
    fun `start is ignored while a ride is in progress`() = runTest {
        engine.start()
        assertNull(engine.start())
        assertEquals(1, api.created)
    }

    @Test
    fun `stop brings the status back to idle, keeping the link`() = runTest {
        engine.start()
        engine.addPoint(point(1))
        engine.stop()
        assertEquals(TrackingStatus(shareUrl = "https://x/s/r1"), engine.status.value)
    }

    @Test
    fun `stop when idle does nothing`() = runTest {
        assertEquals(FlushResult.Done, engine.stop())
        assertTrue(api.stopped.isEmpty())
    }

    @Test
    fun `a reported problem shows in the status`() {
        engine.report(TrackingProblem.LocationPermissionMissing)
        assertEquals(TrackingProblem.LocationPermissionMissing, engine.status.value.problem)
    }

    @Test
    fun `tick sends buffered points as packets`() = runTest {
        engine.start()
        engine.addPoint(point(1))
        engine.addPoint(point(2))
        assertEquals(FlushResult.Done, engine.tick())
        engine.addPoint(point(3))
        engine.tick()

        assertEquals(listOf(listOf(1L, 2L), listOf(3L)), api.sentTimes())
        assertEquals(0, engine.status.value.pendingTrackPointPackets)
    }

    @Test
    fun `the first accurate point asks to be sent at once, with the points measured before it`() = runTest {
        engine.start()
        assertFalse(engine.addPoint(TrackPoint(1, 45.0, 5.0, 80.0)))
        assertTrue(engine.addPoint(TrackPoint(2, 45.0, 5.0, 12.0)))
        engine.tick()
        assertEquals(listOf(listOf(1L, 2L)), api.sentTimes())

        assertFalse(engine.addPoint(point(3)))
    }

    @Test
    fun `a point of unknown accuracy counts as accurate`() = runTest {
        engine.start()
        assertTrue(engine.addPoint(TrackPoint(1, 45.0, 5.0, null)))
    }

    @Test
    fun `each new ride sends its first accurate point at once`() = runTest {
        engine.start()
        engine.addPoint(point(1))
        engine.stop()
        assertFalse(engine.addPoint(point(2)))

        engine.start()
        assertTrue(engine.addPoint(point(3)))
    }

    @Test
    fun `tick without new points sends nothing`() = runTest {
        engine.start()
        engine.tick()
        assertTrue(api.sent.isEmpty())
    }

    @Test
    fun `packets are kept offline and resent in order`() = runTest {
        engine.start()
        api.online = false
        engine.addPoint(point(1))
        assertTrue(engine.tick() is FlushResult.Failed)
        engine.addPoint(point(2))
        engine.tick()
        assertEquals(2, engine.status.value.pendingTrackPointPackets)

        api.online = true
        engine.addPoint(point(3))
        assertEquals(FlushResult.Done, engine.tick())
        assertEquals(listOf(1L, 2L, 3L), api.sent.map { it.t })
        assertEquals(0, engine.status.value.pendingTrackPointPackets)
    }

    @Test
    fun `start with a refused token starts nothing and says so`() = runTest {
        api.tokenValid = false
        assertNull(engine.start())
        assertEquals(TrackingStatus(problem = TrackingProblem.TokenRejected), engine.status.value)
    }

    @Test
    fun `with a refused token, packets wait for new settings instead of being resent at each tick`() = runTest {
        engine.start()
        api.tokenValid = false
        engine.addPoint(point(1))
        assertTrue(engine.tick() is FlushResult.Failed)
        engine.addPoint(point(2))
        engine.tick()
        assertEquals(1, api.sendAttempts)
        assertEquals(TrackingProblem.TokenRejected, engine.status.value.problem)
        assertEquals(2, engine.status.value.pendingTrackPointPackets)

        api.tokenValid = true
        engine.settingsChanged()
        assertNull(engine.status.value.problem)
        assertEquals(FlushResult.Done, engine.tick())
        assertEquals(listOf(1L, 2L), api.sent.map { it.t })
    }

    @Test
    fun `a rejected packet is dropped so it does not block the queue`() = runTest {
        engine.start()
        api.reject = true
        engine.addPoint(point(1))
        assertEquals(FlushResult.Done, engine.tick())
        assertEquals(0, engine.status.value.pendingTrackPointPackets)
    }

    @Test
    fun `a ride ended by the server ends on the phone too, as after a stop`() = runTest {
        engine.start()
        api.rideEnded = true
        engine.addPoint(point(1))

        assertEquals(FlushResult.RideEnded, engine.tick())
        assertEquals(TrackingStatus(shareUrl = "https://x/s/r1"), engine.status.value)
        assertNull(engine.ride)
        engine.addPoint(point(2))
        api.rideEnded = false
        engine.tick()
        assertEquals(emptyList<List<Long>>(), api.sentTimes())
    }

    @Test
    fun `stopping a ride already ended by the server does not stop it again`() = runTest {
        engine.start()
        api.rideEnded = true
        engine.addPoint(point(1))

        assertEquals(FlushResult.Done, engine.stop())
        assertEquals(emptyList<String>(), api.stopped)
        assertNull(engine.status.value.problem)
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
        assertEquals(TrackingProblem.StopFailed("offline"), engine.status.value.problem)
        assertEquals(Phase.IDLE, engine.status.value.phase)
        assertEquals(0, engine.status.value.pendingTrackPointPackets)
    }

    @Test
    fun `resume without a ride in progress does nothing`() {
        assertNull(engine.resume())
        assertFalse(engine.status.value.phase == Phase.TRACKING)
    }

    @Test
    fun `tracking continues after an engine restart`() = runTest {
        engine.start()
        engine.addPoint(point(1))
        engine.tick()

        val restarted = TrackingEngine(api, MemoryTrackPointPacketQueue(), store)
        assertEquals(ActiveRide("r1", "https://x/s/r1", 42), restarted.resume())
        assertEquals(Phase.TRACKING, restarted.status.value.phase)
        restarted.addPoint(point(2))
        restarted.tick()
        assertEquals(listOf(1L, 2L), api.sent.map { it.t })
        assertEquals(setOf("r1"), api.sentTo)
    }
}

private class FakeRideServer : RideServer {
    var online = true
    var tokenValid = true
    var reject = false
    var rideEnded = false
    var sendAttempts = 0
    val sent = mutableListOf<TrackPointPacket>()
    val sentTo = mutableSetOf<String>()
    val stopped = mutableListOf<String>()

    fun sentTimes() = sent.map { b -> b.points.map { it.t } }

    private fun checkOnline() {
        if (!online) throw IOException("offline")
        if (!tokenValid) throw TokenRejectedException("HTTP 401: unauthorized")
    }

    override suspend fun me() = User(1, "test@example.com", "Test").also { checkOnline() }

    var created = 0

    override suspend fun createRide(): ActiveRide {
        checkOnline()
        created++
        return ActiveRide("r1", "https://x/s/r1", 42)
    }

    override suspend fun sendTrackPointPacket(rideId: String, packet: TrackPointPacket): SendResult {
        sendAttempts++
        checkOnline()
        if (reject) return SendResult.REJECTED
        if (rideEnded) return SendResult.RIDE_ENDED
        sent += packet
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

private class MemoryTrackPointPacketQueue : TrackPointPacketQueue {
    private val packets = sortedMapOf<Long, TrackPointPacket>()
    override fun add(packet: TrackPointPacket) {
        packets[packet.t] = packet
    }
    override fun oldest() = packets.values.firstOrNull()
    override fun remove(packet: TrackPointPacket) {
        packets.remove(packet.t)
    }
    override fun size() = packets.size
    override fun clear() = packets.clear()
}
