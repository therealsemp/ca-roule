package app.caroule.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class BatchTest {
    @Test
    fun `is identified by its earliest point`() {
        val batch = Batch(listOf(TrackPoint(2_000, 45.5, 5.25, 4.0), TrackPoint(1_000, -12.0, 170.0, null)))
        assertEquals(1_000, batch.t)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `cannot be empty`() {
        Batch(emptyList())
    }
}
