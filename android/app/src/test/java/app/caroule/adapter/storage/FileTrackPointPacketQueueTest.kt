package app.caroule.adapter.storage

import app.caroule.domain.model.TrackPointPacket
import app.caroule.domain.model.TrackPoint
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FileTrackPointPacketQueueTest {
    private val dir = Files.createTempDirectory("queue").toFile()
    private val queue = FileTrackPointPacketQueue(dir)
    private fun packet(t: Long) = TrackPointPacket(listOf(TrackPoint(t, 45.0, 5.0, null)))

    @Test
    fun `returns packets in time order, whatever the number of digits`() {
        listOf(10_000L, 2L, 900L).forEach { queue.add(packet(it)) }
        assertEquals(2L, queue.oldest()?.t)
        queue.remove(packet(2))
        assertEquals(900L, queue.oldest()?.t)
        queue.remove(packet(900))
        assertEquals(10_000L, queue.oldest()?.t)
    }

    @Test
    fun `survives a new instance on the same directory`() {
        queue.add(packet(1))
        assertEquals(packet(1), FileTrackPointPacketQueue(dir).oldest())
    }

    @Test
    fun `keeps every field, including a null accuracy`() {
        val packet = TrackPointPacket(listOf(TrackPoint(1, 45.5, 5.25, 4.0), TrackPoint(2, -12.0, 170.0, null)))
        queue.add(packet)
        assertEquals(packet, FileTrackPointPacketQueue(dir).oldest())
    }

    @Test
    fun `size and clear`() {
        queue.add(packet(1))
        queue.add(packet(2))
        assertEquals(2, queue.size())
        queue.clear()
        assertEquals(0, queue.size())
        assertNull(queue.oldest())
    }
}
