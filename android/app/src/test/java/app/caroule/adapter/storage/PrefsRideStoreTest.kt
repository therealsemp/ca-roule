package app.caroule.adapter.storage

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.caroule.domain.model.ActiveRide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PrefsRideStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun `nothing is stored at first`() {
        assertNull(PrefsRideStore(context).load())
    }

    @Test
    fun `the ride survives a new instance, until cleared`() {
        val ride = ActiveRide("r1", "https://x/s/r1", 42)
        PrefsRideStore(context).save(ride)
        assertEquals(ride, PrefsRideStore(context).load())

        PrefsRideStore(context).clear()
        assertNull(PrefsRideStore(context).load())
    }
}
