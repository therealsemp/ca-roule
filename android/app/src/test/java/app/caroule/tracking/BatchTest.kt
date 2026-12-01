package app.caroule.tracking

import org.junit.Assert.assertEquals
import org.junit.Test

class BatchTest {
    private val batch = Batch(listOf(TrackPoint(2_000, 45.5, 5.25, 4.0), TrackPoint(1_000, -12.0, 170.0, null)))

    @Test
    fun `encodes the API format, with null accuracy`() {
        assertEquals(
            """{"points":[{"t":2000,"lat":45.5,"lon":5.25,"acc":4.0},{"t":1000,"lat":-12.0,"lon":170.0,"acc":null}]}""",
            batch.toJson(),
        )
    }

    @Test
    fun `decodes what it encodes`() {
        assertEquals(batch, Batch.fromJson(batch.toJson()))
    }

    @Test
    fun `is identified by its earliest point`() {
        assertEquals(1_000, batch.t)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `cannot be empty`() {
        Batch(emptyList())
    }
}
