package app.caroule.ui

import android.content.Context
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.util.Log
import androidx.core.net.toUri

/** A contact chosen in Android's picker: name, number and photo (null if none or not readable). */
class PickedContact(val name: String, val phone: String, val photo: ByteArray?)

/**
 * Reads the phone number picked with `ACTION_PICK` on [Phone.CONTENT_URI]. The picker grants access to that entry
 * only: the name and number need no permission, the photo needs READ_CONTACTS.
 */
fun readPickedContact(context: Context, uri: Uri): PickedContact? {
    val resolver = context.contentResolver
    val columns = arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER, Phone.PHOTO_URI)
    val (name, phone, photoUri) = resolver.query(uri, columns, null, null, null)?.use { cursor ->
        if (!cursor.moveToFirst()) return null
        Triple(cursor.getString(0), cursor.getString(1), cursor.getString(2))
    } ?: return null
    if (phone.isNullOrBlank()) return null
    val photo = photoUri?.let {
        try {
            resolver.openInputStream(it.toUri())?.use { stream -> stream.readBytes() }
        } catch (e: Exception) {
            // The photo is a nicety: the initial is shown instead.
            Log.w("ContactPicking", "Contact photo not readable", e)
            null
        }
    }
    return PickedContact(name?.takeIf { it.isNotBlank() } ?: phone, phone, photo)
}
