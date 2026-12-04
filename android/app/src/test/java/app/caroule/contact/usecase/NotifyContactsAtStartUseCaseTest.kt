package app.caroule.contact.usecase

import app.caroule.contact.model.Contact
import app.caroule.contact.model.SmsDelivery
import app.caroule.contact.model.SmsDelivery.State
import app.caroule.contact.model.SmsFailure
import app.caroule.contact.port.ContactStore
import app.caroule.contact.port.SmsSender
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class NotifyContactsAtStartUseCaseTest {
    private val marie = Contact("1", "Marie Dupont", "+33600000001", null)
    private val paul = Contact("2", "Paul", "+33600000002", null)
    private val sophie = Contact("3", "Sophie", "+33600000003", null)

    /** Records the SMS; numbers in [failing] fail with the given reason. */
    private class FakeSmsSender : SmsSender {
        val sent = mutableListOf<Pair<String, String>>()
        val failing = mutableMapOf<String, SmsFailure>()
        override suspend fun send(phone: String, text: String): SmsFailure? {
            failing[phone]?.let { return it }
            sent += phone to text
            return null
        }
    }

    private class FakeContactStore(val contacts: List<Contact>) : ContactStore {
        override fun list() = contacts
        override fun add(name: String, phone: String, photo: ByteArray?) = throw UnsupportedOperationException()
        override fun remove(id: String) = throw UnsupportedOperationException()
    }

    private val smsSender = FakeSmsSender()
    private val notifyContactsAtStartUseCase = NotifyContactsAtStartUseCase(FakeContactStore(listOf(marie, paul, sophie)), smsSender)

    @Test
    fun `nothing is sent before a ride`() {
        assertEquals(emptyList<SmsDelivery>(), notifyContactsAtStartUseCase.deliveries.value)
    }

    @Test
    fun `each chosen contact gets the text, and the deliveries say so`() = runTest {
        notifyContactsAtStartUseCase.notify(listOf("1", "2"), "Suis ma sortie : https://x/s/r1")

        assertEquals(listOf("+33600000001" to "Suis ma sortie : https://x/s/r1", "+33600000002" to "Suis ma sortie : https://x/s/r1"), smsSender.sent)
        assertEquals(listOf(SmsDelivery(marie, State.Sent), SmsDelivery(paul, State.Sent)), notifyContactsAtStartUseCase.deliveries.value)
    }

    @Test
    fun `contacts not chosen, and ids no longer in the list, get nothing`() = runTest {
        notifyContactsAtStartUseCase.notify(listOf("3", "removed"), "t")

        assertEquals(listOf("+33600000003" to "t"), smsSender.sent)
        assertEquals(listOf(SmsDelivery(sophie, State.Sent)), notifyContactsAtStartUseCase.deliveries.value)
    }

    @Test
    fun `a failure is shown with its reason and does not stop the others`() = runTest {
        smsSender.failing["+33600000001"] = SmsFailure.NoService
        notifyContactsAtStartUseCase.notify(listOf("1", "2"), "t")

        assertEquals(
            listOf(SmsDelivery(marie, State.Failed(SmsFailure.NoService)), SmsDelivery(paul, State.Sent)),
            notifyContactsAtStartUseCase.deliveries.value,
        )
    }

    @Test
    fun `once seen, the deliveries are forgotten`() = runTest {
        notifyContactsAtStartUseCase.notify(listOf("1"), "t")
        notifyContactsAtStartUseCase.clearDeliveries()
        assertEquals(emptyList<SmsDelivery>(), notifyContactsAtStartUseCase.deliveries.value)
    }

    @Test
    fun `a new ride replaces the deliveries of the previous one`() = runTest {
        notifyContactsAtStartUseCase.notify(listOf("1", "2"), "t")
        notifyContactsAtStartUseCase.notify(emptyList(), "t")
        assertEquals(emptyList<SmsDelivery>(), notifyContactsAtStartUseCase.deliveries.value)
    }
}
