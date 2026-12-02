package app.caroule.domain.usecase

import app.caroule.domain.model.Contact
import app.caroule.domain.port.ContactStore
import kotlinx.coroutines.flow.MutableStateFlow

/** Removes a contact from the ones that may be notified at start (US20). */
class RemoveContactUseCase(
    private val contactStore: ContactStore,
    private val contactListFlow: MutableStateFlow<List<Contact>>,
) {
    /** Removes the contact and publishes the new list. */
    fun remove(contact: Contact) {
        contactStore.remove(contact.id)
        contactListFlow.value = contactStore.list()
    }
}
