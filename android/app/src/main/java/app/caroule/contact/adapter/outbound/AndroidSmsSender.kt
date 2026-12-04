package app.caroule.contact.adapter.outbound

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.telephony.SmsManager
import android.util.Log
import androidx.core.content.ContextCompat
import app.caroule.contact.model.SmsFailure
import app.caroule.contact.port.SmsSender
import java.util.UUID
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/**
 * SMS through Android's [SmsManager]. A long text is split into several parts; the SMS counts as sent once the
 * phone has confirmed every part.
 */
class AndroidSmsSender(private val context: Context) : SmsSender {

    override suspend fun send(phone: String, text: String): SmsFailure? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            return SmsFailure.PermissionMissing
        }
        // The phone normally answers within seconds; without an answer, the SMS is reported as failed.
        val answer = withTimeoutOrNull(ANSWER_TIMEOUT_MS) { sendAndWait(phone, text) } ?: return SmsFailure.Other
        return answer.failure
    }

    /** Sends the parts and waits until the phone has answered for each of them. */
    private suspend fun sendAndWait(phone: String, text: String): Answer {
        val sms = context.getSystemService(SmsManager::class.java)
        val parts = try {
            sms.divideMessage(text)
        } catch (e: RuntimeException) {
            // E.g. a device without telephony.
            Log.w(TAG, "SMS not supported", e)
            return Answer(SmsFailure.Other)
        }
        return suspendCancellableCoroutine { continuation -> waitForAnswers(continuation, sms, phone, parts) }
    }

    private fun waitForAnswers(continuation: CancellableContinuation<Answer>, sms: SmsManager, phone: String, parts: ArrayList<String>) {
        val action = "$ACTION_SENT.${UUID.randomUUID()}"
        var remaining = parts.size
        var failure: SmsFailure? = null

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (resultCode != Activity.RESULT_OK && failure == null) failure = failureOf(resultCode)
                remaining--
                if (remaining == 0) {
                    context.unregisterReceiver(this)
                    if (continuation.isActive) continuation.resume(Answer(failure))
                }
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
        continuation.invokeOnCancellation { runCatching { context.unregisterReceiver(receiver) } }

        val sentIntents = ArrayList(parts.indices.map {
            PendingIntent.getBroadcast(context, it, Intent(action).setPackage(context.packageName), PendingIntent.FLAG_IMMUTABLE)
        })
        try {
            sms.sendMultipartTextMessage(phone, null, parts, sentIntents, null)
        } catch (e: RuntimeException) {
            Log.w(TAG, "SMS refused", e)
            runCatching { context.unregisterReceiver(receiver) }
            continuation.resume(Answer(SmsFailure.Other))
        }
    }

    /** The phone's answer: [failure] is null once sent. Told apart from a timeout, which gives no answer. */
    private class Answer(val failure: SmsFailure?)

    private companion object {
        const val TAG = "AndroidSmsSender"
        const val ACTION_SENT = "app.caroule.SMS_SENT"
        const val ANSWER_TIMEOUT_MS = 60_000L
    }
}

/** The failure for the result code the phone gives for a part of an SMS. */
internal fun failureOf(resultCode: Int): SmsFailure = when (resultCode) {
    SmsManager.RESULT_ERROR_NO_SERVICE, SmsManager.RESULT_ERROR_RADIO_OFF -> SmsFailure.NoService
    else -> SmsFailure.Other
}
