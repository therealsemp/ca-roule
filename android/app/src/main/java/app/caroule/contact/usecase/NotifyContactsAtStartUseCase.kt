package app.caroule.contact.usecase

import app.caroule.contact.model.Contact
import app.caroule.contact.model.SmsDelivery
import app.caroule.contact.model.SmsDelivery.State
import app.caroule.contact.port.ContactStore
import app.caroule.contact.port.SmsSender
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Tells the contacts chosen at start that the ride has begun, by SMS (US20), and publishes where each SMS stands
 * in [deliveries]. No retry: if an SMS fails, the cyclist shares the link by hand.
 */
class NotifyContactsAtStartUseCase(private val contactStore: ContactStore, private val smsSender: SmsSender) {
    private val _deliveries = MutableStateFlow<List<SmsDelivery>>(emptyList())

    /** The SMS of the current ride, in the order of the contact list; empty once the cyclist has seen them. */
    val deliveries: StateFlow<List<SmsDelivery>> = _deliveries.asStateFlow()

    /**
     * Sends [text] to the contacts [contactIds], one after the other; ids no longer in the contact list are
     * ignored. Replaces the deliveries of the previous ride.
     */
    suspend fun notify(contactIds: List<String>, text: String) {
        val contacts = contactStore.list().filter { it.id in contactIds }
        _deliveries.value = contacts.map { SmsDelivery(it, State.Sending) }
        contacts.forEach { contact ->
            val failure = smsSender.send(contact.phone, text)
            setState(contact, if (failure == null) State.Sent else State.Failed(failure))
        }
    }

    /** Forgets the deliveries once the cyclist has seen them, so that they are shown only once. */
    fun clearDeliveries() {
        _deliveries.value = emptyList()
    }

    private fun setState(contact: Contact, state: State) {
        _deliveries.update { list -> list.map { if (it.contact.id == contact.id) it.copy(state = state) else it } }
    }
}
