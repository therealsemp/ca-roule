package app.caroule.net

import app.caroule.tracking.Batch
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
data class User(val id: Int, val email: String, val firstName: String)

@Serializable
data class CreatedRide(val id: String, val shareUrl: String, val startedAt: Long)

/** The server answered with an unexpected HTTP status. */
class HttpException(val status: Int, message: String) : IOException("HTTP $status: $message")

/** Outcome of sending a batch. */
enum class SendResult {
    /** Stored (or already stored): remove it from the queue. */
    ACCEPTED,

    /** Refused for good (invalid batch, unknown or ended ride): retrying will not help, drop it. */
    REJECTED,
}

/** The server API used by the app (docs/api.md). */
interface CaRouleApi {
    suspend fun me(): User
    suspend fun createRide(): CreatedRide
    /** Throws [IOException] when the batch should be retried later (network error, server error, bad token). */
    suspend fun sendBatch(rideId: String, batch: Batch): SendResult
    suspend fun stopRide(rideId: String)
}

class ApiClient(
    baseUrl: String,
    private val token: String,
    private val http: OkHttpClient = OkHttpClient(),
) : CaRouleApi {

    private val baseUrl = baseUrl.trim().trimEnd('/')
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonType = "application/json".toMediaType()
    private val emptyBody = ByteArray(0).toRequestBody(null)

    override suspend fun me(): User = call("GET", "/api/users/me") { decode(it) }

    override suspend fun createRide(): CreatedRide = call("POST", "/api/rides", emptyBody) { decode(it) }

    override suspend fun sendBatch(rideId: String, batch: Batch): SendResult =
        try {
            call("POST", "/api/rides/$rideId/batches", batch.toJson().toRequestBody(jsonType)) {}
            SendResult.ACCEPTED
        } catch (e: HttpException) {
            // 400 invalid batch, 404 unknown ride, 409 ride ended: resending would fail again.
            if (e.status in setOf(400, 404, 409)) SendResult.REJECTED else throw e
        }

    override suspend fun stopRide(rideId: String) {
        call("POST", "/api/rides/$rideId/stop", emptyBody) {}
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
