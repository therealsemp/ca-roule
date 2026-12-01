package app.caroule.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RideStatsTest {
    // 0.01° of latitude is about 1112 m.
    private fun point(t: Long, lat: Double, acc: Double? = 5.0) = TrackPoint(t, lat, 5.0, acc)
    private fun stats(vararg points: TrackPoint) = points.fold(RideStats()) { s, p -> s.add(p) }

    @Test
    fun `empty before the first point`() {
        val s = RideStats()
        assertEquals(0.0, s.distanceM, 0.0)
        assertEquals(0, s.durationMs)
        assertNull(s.avgSpeedKmh)
        assertNull(s.firstT)
    }

    @Test
    fun `adds distance and duration point by point`() {
        val s = stats(point(0, 45.00), point(60_000, 45.01), point(120_000, 45.02))
        assertEquals(2224.0, s.distanceM, 2.0)
        assertEquals(120_000, s.durationMs)
        assertEquals(66.7, s.avgSpeedKmh!!, 0.1)
    }

    @Test
    fun `ignores inaccurate points but keeps those of unknown accuracy`() {
        val s = stats(point(0, 45.00), point(60_000, 45.01, acc = 50.0), point(120_000, 45.01, acc = null))
        assertEquals(1112.0, s.distanceM, 2.0)
        assertEquals(120_000, s.durationMs)
    }

    @Test
    fun `ignores points going back in time`() {
        val s = stats(point(60_000, 45.00), point(60_000, 45.10), point(30_000, 45.00), point(120_000, 45.01))
        assertEquals(1112.0, s.distanceM, 2.0)
        assertEquals(60_000, s.durationMs)
    }

    @Test
    fun `keeps fast points`() {
        // 0.1° in one minute is about 667 km/h.
        val s = stats(point(0, 45.00), point(60_000, 45.10))
        assertEquals(11_120.0, s.distanceM, 20.0)
    }
}
