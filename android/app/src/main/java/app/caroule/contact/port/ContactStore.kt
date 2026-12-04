package app.caroule.contact.port

import app.caroule.contact.model.Contact

/** The contacts the cyclist may notify at start (US20), kept on the phone. */
interface ContactStore {
    /** In the order they were added. */
    fun list(): List<Contact>

    /** Adds a contact; [photo] is the contact's picture, if any (copied by the store). */
    fun add(name: String, phone: String, photo: ByteArray?): Contact

    fun remove(id: String)
}
