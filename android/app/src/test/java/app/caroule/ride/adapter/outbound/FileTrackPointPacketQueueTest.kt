package app.caroule.ride.adapter.outbound

import app.caroule.ride.model.TrackPoint
import app.caroule.ride.model.TrackPointPacket
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FileTrackPointPacketQueueTest {
    private val directory = Files.createTempDirectory("queue").toFile()
    private val fileTrackPointPacketQueue = FileTrackPointPacketQueue(directory)
    private fun packet(t: Long) = TrackPointPacket(listOf(TrackPoint(t, 45.0, 5.0, null)))

    @Test
    fun `returns packets in time order, whatever the number of digits`() {
        listOf(10_000L, 2L, 900L).forEach { fileTrackPointPacketQueue.add(packet(it)) }
        assertEquals(2L, fileTrackPointPacketQueue.oldest()?.t)
        fileTrackPointPacketQueue.remove(packet(2))
        assertEquals(900L, fileTrackPointPacketQueue.oldest()?.t)
        fileTrackPointPacketQueue.remove(packet(900))
        assertEquals(10_000L, fileTrackPointPacketQueue.oldest()?.t)
    }

    @Test
    fun `survives a new instance on the same directory`() {
        fileTrackPointPacketQueue.add(packet(1))
        assertEquals(packet(1), FileTrackPointPacketQueue(directory).oldest())
    }

    @Test
    fun `keeps every field, including a null accuracy`() {
        val packet = TrackPointPacket(listOf(TrackPoint(1, 45.5, 5.25, 4.0, alt = 212.4), TrackPoint(2, -12.0, 170.0, null)))
        fileTrackPointPacketQueue.add(packet)
        assertEquals(packet, FileTrackPointPacketQueue(directory).oldest())
    }

    @Test
    fun `size and clear`() {
        fileTrackPointPacketQueue.add(packet(1))
        fileTrackPointPacketQueue.add(packet(2))
        assertEquals(2, fileTrackPointPacketQueue.size())
        fileTrackPointPacketQueue.clear()
        assertEquals(0, fileTrackPointPacketQueue.size())
        assertNull(fileTrackPointPacketQueue.oldest())
    }

    @Test
    fun `stores the points with the short names of the API, and reads the files of older versions`() {
        fileTrackPointPacketQueue.add(TrackPointPacket(listOf(TrackPoint(1, 45.5, 5.25, 4.0, alt = 212.4))))
        assertEquals(
            """{"p":[{"t":1,"lat":45.5,"lon":5.25,"acc":4.0,"alt":212.4}]}""",
            File(directory, "%019d.json".format(1)).readText(),
        )
        fileTrackPointPacketQueue.clear()

        // Written before US15: no altitude.
        File(directory, "%019d.json".format(2)).writeText("""{"p":[{"t":2,"lat":45.0,"lon":5.0,"acc":null}]}""")
        assertEquals(packet(2), fileTrackPointPacketQueue.oldest())
    }
}
