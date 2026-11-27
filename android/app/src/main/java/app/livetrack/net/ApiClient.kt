package app.livetrack.net

import app.livetrack.tracking.Batch
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

@Serializable
data class User(val id: Int, val name: String)

@Serializable
data class CreatedSession(val id: String, val shareUrl: String, val startedAt: Long)

/** The server answered with an unexpected HTTP status. */
class HttpException(val status: Int, message: String) : IOException("HTTP $status: $message")

/** Outcome of sending a batch. */
enum class SendResult {
    /** Stored (or already stored): remove it from the queue. */
    ACCEPTED,

    /** Refused for good (invalid, unknown or ended session): retrying will not help, drop it. */
    REJECTED,
}

/** The server API used by the app (docs/api.md). */
interface LiveTrackApi {
    suspend fun me(): User
    suspend fun createSession(): CreatedSession
    /** Throws [IOException] when the batch should be retried later (network error, server error, bad token). */
    suspend fun sendBatch(sessionId: String, batch: Batch): SendResult
    suspend fun stopSession(sessionId: String)
}

class ApiClient(
    baseUrl: String,
    private val token: String,
    private val http: OkHttpClient = OkHttpClient(),
) : LiveTrackApi {

    private val baseUrl = baseUrl.trim().trimEnd('/')
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonType = "application/json".toMediaType()
    private val emptyBody = ByteArray(0).toRequestBody(null)

    override suspend fun me(): User = call("GET", "/api/me") { decode(it) }

    override suspend fun createSession(): CreatedSession = call("POST", "/api/sessions", emptyBody) { decode(it) }

    override suspend fun sendBatch(sessionId: String, batch: Batch): SendResult =
        try {
            call("POST", "/api/sessions/$sessionId/batches", batch.toJson().toRequestBody(jsonType)) {}
            SendResult.ACCEPTED
        } catch (e: HttpException) {
            // 400 invalid batch, 404 unknown session, 409 session ended: resending would fail again.
            if (e.status in setOf(400, 404, 409)) SendResult.REJECTED else throw e
        }

    override suspend fun stopSession(sessionId: String) {
        call("POST", "/api/sessions/$sessionId/stop", emptyBody) {}
    }

    private inline fun <reified T> decode(response: Response): T = json.decodeFromString(response.body.string())

    private suspend fun <T> call(method: String, path: String, body: RequestBody? = null, read: (Response) -> T): T =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(baseUrl + path)
                .header("Authorization", "Bearer $token")
                .method(method, body)
                .build()
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw HttpException(response.code, response.body.string().take(200))
                read(response)
            }
        }
}
