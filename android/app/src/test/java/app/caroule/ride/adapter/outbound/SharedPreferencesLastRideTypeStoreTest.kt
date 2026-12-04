package app.caroule.ride.adapter.outbound

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.caroule.ride.model.RideType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SharedPreferencesLastRideTypeStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `nothing is stored before the first ride`() {
        assertNull(SharedPreferencesLastRideTypeStore(context).load())
    }

    @Test
    fun `the last type survives a new instance and the end of the ride`() {
        SharedPreferencesLastRideTypeStore(context).save(RideType.RUNNING)
        SharedPreferencesRideInProgressStore(context).clear()
        assertEquals(RideType.RUNNING, SharedPreferencesLastRideTypeStore(context).load())
    }
}
