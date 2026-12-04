package app.caroule.contact.adapter.outbound

import android.content.Context
import androidx.core.content.edit
import app.caroule.contact.model.Contact
import app.caroule.contact.port.ContactStore
import java.io.File
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Contacts as a JSON list in SharedPreferences; their photos as files in `files/contacts/`. */
class SharedPreferencesContactStore(context: Context) : ContactStore {
    private val sharedPreferences = context.getSharedPreferences("contacts", Context.MODE_PRIVATE)
    private val photos = File(context.filesDir, "contacts")

    @Serializable
    private data class StoredContact(val id: String, val name: String, val phone: String, val photoPath: String? = null)

    override fun list(): List<Contact> =
        load().map { Contact(it.id, it.name, it.phone, it.photoPath) }

    override fun add(name: String, phone: String, photo: ByteArray?): Contact {
        val id = UUID.randomUUID().toString()
        val photoPath = photo?.let { bytes ->
            photos.mkdirs()
            File(photos, "$id.jpg").apply { writeBytes(bytes) }.path
        }
        save(load() + StoredContact(id, name, phone, photoPath))
        return Contact(id, name, phone, photoPath)
    }

    override fun remove(id: String) {
        val (removed, kept) = load().partition { it.id == id }
        removed.forEach { contact -> contact.photoPath?.let { File(it).delete() } }
        save(kept)
    }

    private fun load(): List<StoredContact> =
        sharedPreferences.getString(KEY, null)?.let { Json.decodeFromString<List<StoredContact>>(it) } ?: emptyList()

    private fun save(contacts: List<StoredContact>) {
        sharedPreferences.edit { putString(KEY, Json.encodeToString(contacts)) }
    }

    private companion object {
        const val KEY = "contacts"
    }
}
