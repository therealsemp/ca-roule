package app.caroule.contact.usecase

import app.caroule.contact.model.Contact
import app.caroule.contact.port.ContactStore

/** [ContactStore] in memory, for the contact use case tests. */
class MemoryContactStore : ContactStore {
    private val contacts = mutableListOf<Contact>()
    private var nextId = 1
    override fun list() = contacts.toList()
    override fun add(name: String, phone: String, photo: ByteArray?) = Contact("${nextId++}", name, phone, null).also { contacts += it }
    override fun remove(id: String) {
        contacts.removeAll { it.id == id }
    }
}
