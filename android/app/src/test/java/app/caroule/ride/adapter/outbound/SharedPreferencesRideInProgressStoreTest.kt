package app.caroule.ride.adapter.outbound

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.caroule.ride.model.RideInProgress
import app.caroule.ride.model.RideType
import app.caroule.ride.model.TrackPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SharedPreferencesRideInProgressStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `nothing is stored at first`() {
        assertNull(SharedPreferencesRideInProgressStore(context).load())
    }

    @Test
    fun `the ride survives a new instance, until cleared`() {
        val rideInProgress = RideInProgress("r1", "https://x/s/r1", 42, RideType.CYCLING)
        SharedPreferencesRideInProgressStore(context).save(rideInProgress)
        assertEquals(rideInProgress, SharedPreferencesRideInProgressStore(context).load())

        SharedPreferencesRideInProgressStore(context).clear()
        assertNull(SharedPreferencesRideInProgressStore(context).load())
    }

    @Test
    fun `the ride type is kept with the ride`() {
        val rideInProgress = RideInProgress("r1", "https://x/s/r1", 42, RideType.WALKING)
        SharedPreferencesRideInProgressStore(context).save(rideInProgress)
        assertEquals(RideType.WALKING, SharedPreferencesRideInProgressStore(context).load()?.type)
    }

    @Test
    fun `the first accurate point received is kept with the ride`() {
        val rideInProgress = RideInProgress("r1", "https://x/s/r1", 42, RideType.CYCLING, accuratePointReceived = true)
        SharedPreferencesRideInProgressStore(context).save(rideInProgress)
        assertEquals(rideInProgress, SharedPreferencesRideInProgressStore(context).load())
    }

    @Test
    fun `the points are kept in memory, taken once, and forgotten with the ride`() {
        val rideInProgressStore = SharedPreferencesRideInProgressStore(context)
        rideInProgressStore.addPoint(TrackPoint(1, 45.0, 5.0, 5.0))
        rideInProgressStore.addPoint(TrackPoint(2, 45.0, 5.0, 5.0))
        assertEquals(listOf(1L, 2L), rideInProgressStore.takePoints().map { it.t })
        assertEquals(emptyList<TrackPoint>(), rideInProgressStore.takePoints())

        rideInProgressStore.addPoint(TrackPoint(3, 45.0, 5.0, 5.0))
        assertEquals(emptyList<TrackPoint>(), SharedPreferencesRideInProgressStore(context).takePoints())
        rideInProgressStore.clear()
        assertEquals(emptyList<TrackPoint>(), rideInProgressStore.takePoints())
    }
}
