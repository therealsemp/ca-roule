package app.livetrack.tracking

import org.junit.Assert.assertEquals
import org.junit.Test

class BatchTest {
    private val batch = Batch(3, listOf(Point(1_000, 45.5, 5.25, 4.0), Point(2_000, -12.0, 170.0, null)))

    @Test
    fun `encodes the API format`() {
        assertEquals("""{"seq":3,"points":[[1000,45.5,5.25,4.0],[2000,-12.0,170.0,null]]}""", batch.toJson())
    }

    @Test
    fun `decodes what it encodes`() {
        assertEquals(batch, Batch.fromJson(batch.toJson()))
    }
}
