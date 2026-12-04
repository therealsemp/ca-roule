package app.caroule.contact.adapter.outbound

import android.Manifest
import android.app.Application
import android.telephony.SmsManager
import androidx.test.core.app.ApplicationProvider
import app.caroule.contact.model.SmsFailure
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * On a simulated phone. Robolectric does not simulate the SMS service itself (splitting and sending the text):
 * the sending is checked on the emulator.
 */
@RunWith(RobolectricTestRunner::class)
class AndroidSmsSenderTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `without the permission nothing is sent`() = runBlocking {
        shadowOf(application).denyPermissions(Manifest.permission.SEND_SMS)
        assertEquals(SmsFailure.PermissionMissing, AndroidSmsSender(application).send("+33600000001", "t"))
    }

    @Test
    fun `no mobile network and airplane mode are told apart from other refusals`() {
        assertEquals(SmsFailure.NoService, failureOf(SmsManager.RESULT_ERROR_NO_SERVICE))
        assertEquals(SmsFailure.NoService, failureOf(SmsManager.RESULT_ERROR_RADIO_OFF))
        assertEquals(SmsFailure.Other, failureOf(SmsManager.RESULT_ERROR_GENERIC_FAILURE))
    }
}
