package app.livetrack.tracking

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BatchQueueTest {
    private val dir = Files.createTempDirectory("queue").toFile()
    private val queue = BatchQueue(dir)
    private fun batch(seq: Int) = Batch(seq, listOf(Point(seq.toLong() + 1, 45.0, 5.0, null)))

    @Test
    fun `returns batches in seq order, including beyond 9`() {
        listOf(10, 2, 9).forEach { queue.add(batch(it)) }
        assertEquals(2, queue.oldest()?.seq)
        queue.remove(2)
        assertEquals(9, queue.oldest()?.seq)
        queue.remove(9)
        assertEquals(10, queue.oldest()?.seq)
    }

    @Test
    fun `survives a new instance on the same directory`() {
        queue.add(batch(0))
        assertEquals(batch(0), BatchQueue(dir).oldest())
    }

    @Test
    fun `size and clear`() {
        queue.add(batch(0))
        queue.add(batch(1))
        assertEquals(2, queue.size())
        queue.clear()
        assertEquals(0, queue.size())
        assertNull(queue.oldest())
    }
}
