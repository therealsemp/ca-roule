package app.caroule.contact.port

import app.caroule.contact.model.SmsFailure

/** Sends SMS from the phone. */
interface SmsSender {
    /** Sends [text] to [phone] and waits for the phone's answer: null once sent, otherwise why it failed. */
    suspend fun send(phone: String, text: String): SmsFailure?
}
