package app.caroule.contact.model

/** A person the cyclist may notify by SMS at start (US20). [photoPath] is a local copy of the contact's photo. */
data class Contact(val id: String, val name: String, val phone: String, val photoPath: String?) {
    /** What the face shows under it: the first word of the name. */
    val firstName: String get() = name.trim().substringBefore(' ')
}
