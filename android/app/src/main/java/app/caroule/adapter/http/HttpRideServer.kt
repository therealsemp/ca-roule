package app.caroule.adapter.http

import app.caroule.domain.model.ActiveRide
import app.caroule.domain.model.TrackPointPacket
import app.caroule.domain.model.ServerSettings
import app.caroule.domain.model.User
import app.caroule.domain.port.RideServer
import app.caroule.domain.port.SendResult
import app.caroule.domain.port.TokenRejectedException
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

/** The server answered with an unexpected HTTP status. */
class HttpException(val status: Int, message: String) : IOException("HTTP $status: $message")

/**
 * [RideServer] over HTTP with OkHttp, authenticated with the user's token. [settings] is read at each
 * call, so a change in the settings applies without recreating anything; null means not configured.
 */
class HttpRideServer(
    private val settings: () -> ServerSettings?,
    private val http: OkHttpClient = OkHttpClient(),
) : RideServer {

    /** Response of `POST /api/rides`. */
    @Serializable
    private data class CreatedRide(val id: String, val shareUrl: String, val startedAt: Long)

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonType = "application/json".toMediaType()
    private val emptyBody = ByteArray(0).toRequestBody(null)

    override suspend fun me(): User = call("GET", "/api/users/me") { decode(it) }

    override suspend fun createRide(): ActiveRide =
        call("POST", "/api/rides", emptyBody) { decode<CreatedRide>(it) }.let { ActiveRide(it.id, it.shareUrl, it.startedAt) }

    override suspend fun sendTrackPointPacket(rideId: String, packet: TrackPointPacket): SendResult =
        try {
            call("POST", "/api/rides/$rideId/track-point-packets", json.encodeToString(packet).toRequestBody(jsonType)) {}
            SendResult.ACCEPTED
        } catch (e: HttpException) {
            // 400 invalid packet, 404 unknown ride, 409 ride ended: resending would fail again.
            if (e.status in setOf(400, 404, 409)) SendResult.REJECTED else throw e
        }

    override suspend fun stopRide(rideId: String) {
        call("POST", "/api/rides/$rideId/stop", emptyBody) {}
    }

    private inline fun <reified T> decode(response: Response): T = json.decodeFromString(response.body.string())

    private suspend fun <T> call(method: String, path: String, body: RequestBody? = null, read: (Response) -> T): T =
        withContext(Dispatchers.IO) {
            val current = settings() ?: throw IOException("The app is not configured")
            val request = Request.Builder()
                .url(current.serverUrl.trim().trimEnd('/') + path)
                .header("Authorization", "Bearer ${current.token}")
                .method(method, body)
                .build()
            http.newCall(request).execute().use { response ->
                if (response.code == 401) throw TokenRejectedException("HTTP 401: " + response.body.string().take(200))
                if (!response.isSuccessful) throw HttpException(response.code, response.body.string().take(200))
                read(response)
            }
        }
}
