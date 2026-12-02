package app.caroule.domain.port

import app.caroule.domain.model.SmsFailure

/** Sends SMS from the phone. */
interface SmsSender {
    /** Sends [text] to [phone] and waits for the phone's answer: null once sent, otherwise why it failed. */
    suspend fun send(phone: String, text: String): SmsFailure?
}
