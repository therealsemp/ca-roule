package app.caroule.ride.model

import org.junit.Assert.assertEquals
import org.junit.Test

class RideTypeTest {
    @Test
    fun `the GPS measures every 2 s by bike, 3 s running and 5 s walking`() {
        assertEquals(2_000L, RideType.CYCLING.measurementIntervalMs)
        assertEquals(3_000L, RideType.RUNNING.measurementIntervalMs)
        assertEquals(5_000L, RideType.WALKING.measurementIntervalMs)
    }
}
