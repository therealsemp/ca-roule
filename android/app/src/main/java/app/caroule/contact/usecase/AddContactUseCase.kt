package app.caroule.contact.usecase

import app.caroule.contact.model.Contact
import app.caroule.contact.port.ContactStore
import kotlinx.coroutines.flow.MutableStateFlow

/** Adds a contact picked in the phone's contacts to the ones that may be notified at start (US20). */
class AddContactUseCase(
    private val contactStore: ContactStore,
    private val contactListFlow: MutableStateFlow<List<Contact>>,
) {
    /**
     * Adds the contact and publishes the new list. A number already in the list is not added twice: the contact
     * already there is returned. [photo] is the contact's picture, if any.
     */
    fun add(name: String, phone: String, photo: ByteArray?): Contact {
        contactStore.list().find { digits(it.phone) == digits(phone) }?.let { return it }
        return contactStore.add(name, phone, photo).also { contactListFlow.value = contactStore.list() }
    }

    /** "+33 6 00-00" and "+33600 00" are the same number. */
    private fun digits(phone: String) = phone.filter { it.isDigit() || it == '+' }
}
