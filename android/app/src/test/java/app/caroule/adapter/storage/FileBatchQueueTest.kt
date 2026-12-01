package app.caroule.adapter.storage

import app.caroule.domain.model.Batch
import app.caroule.domain.model.TrackPoint
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FileBatchQueueTest {
    private val dir = Files.createTempDirectory("queue").toFile()
    private val queue = FileBatchQueue(dir)
    private fun batch(t: Long) = Batch(listOf(TrackPoint(t, 45.0, 5.0, null)))

    @Test
    fun `returns batches in time order, whatever the number of digits`() {
        listOf(10_000L, 2L, 900L).forEach { queue.add(batch(it)) }
        assertEquals(2L, queue.oldest()?.t)
        queue.remove(batch(2))
        assertEquals(900L, queue.oldest()?.t)
        queue.remove(batch(900))
        assertEquals(10_000L, queue.oldest()?.t)
    }

    @Test
    fun `survives a new instance on the same directory`() {
        queue.add(batch(1))
        assertEquals(batch(1), FileBatchQueue(dir).oldest())
    }

    @Test
    fun `keeps every field, including a null accuracy`() {
        val batch = Batch(listOf(TrackPoint(1, 45.5, 5.25, 4.0), TrackPoint(2, -12.0, 170.0, null)))
        queue.add(batch)
        assertEquals(batch, FileBatchQueue(dir).oldest())
    }

    @Test
    fun `size and clear`() {
        queue.add(batch(1))
        queue.add(batch(2))
        assertEquals(2, queue.size())
        queue.clear()
        assertEquals(0, queue.size())
        assertNull(queue.oldest())
    }
}
