package app.caroule.contact.model

/** The SMS sent to a contact at start (US20) and where it stands. */
data class SmsDelivery(val contact: Contact, val state: State) {
    sealed interface State {
        data object Sending : State
        data object Sent : State
        data class Failed(val reason: SmsFailure) : State
    }
}

/** Why an SMS could not be sent. */
enum class SmsFailure {
    /** No mobile network (or airplane mode). */
    NoService,
    /** The app is not allowed to send SMS. */
    PermissionMissing,
    /** Any other refusal of the phone. */
    Other,
}
