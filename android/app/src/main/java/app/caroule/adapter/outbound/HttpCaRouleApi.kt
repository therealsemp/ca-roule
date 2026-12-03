package app.caroule.adapter.outbound

import app.caroule.domain.model.Account
import app.caroule.domain.model.AppVersion
import app.caroule.domain.model.RideInProgress
import app.caroule.domain.model.TrackPoint
import app.caroule.domain.model.TrackPointPacket
import app.caroule.domain.model.User
import app.caroule.domain.port.CaRouleApi
import app.caroule.domain.port.SendResult
import app.caroule.domain.port.TokenRejectedException
import app.caroule.domain.port.UnknownEmailException
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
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
 * [CaRouleApi] over HTTP with OkHttp, on the server at [serverUrl], authenticated with the token of the signed-in
 * account. [token] is read at each call, so signing in again applies without recreating anything; null means not
 * signed in.
 */
class HttpCaRouleApi(
    private val serverUrl: String,
    private val token: () -> String?,
    private val okHttpClient: OkHttpClient = OkHttpClient(),
) : CaRouleApi {

    /** Response of `POST /api/rides`. */
    @Serializable
    private data class CreatedRide(val id: String, val shareUrl: String, val startedAt: Long)

    /** Body of `POST /api/auth/google`. */
    @Serializable
    private data class GoogleSignIn(val googleIdToken: String)

    /** Response of `POST /api/auth/google`. */
    @Serializable
    private data class CreatedToken(val token: String, val user: UserBody)

    /** A user, in `POST /api/auth/google` and `GET /api/users/me`. */
    @Serializable
    private data class UserBody(val id: Int, val email: String, val firstName: String) {
        fun toUser() = User(id, email, firstName)
    }

    /** Body of `POST /api/rides/:id/track-point-packets` (docs/api.md, short JSON names). */
    @Serializable
    private data class TrackPointPacketBody(@SerialName("p") val points: List<TrackPointBody>)

    /** A `TrackPoint` of docs/api.md; [altitude] is left out of the JSON when null (not encoded at its default). */
    @Serializable
    private data class TrackPointBody(
        @SerialName("t") val time: Long,
        @SerialName("lat") val latitude: Double,
        @SerialName("lon") val longitude: Double,
        @SerialName("acc") val accuracy: Double?,
        @SerialName("alt") val altitude: Double? = null,
    )

    /** `GET /app/version.json`, written by each deployment (docs/api.md). */
    @Serializable
    private data class PublishedVersion(
        @SerialName("versionCode") val versionCode: Int,
        @SerialName("versionName") val versionName: String,
        @SerialName("apkUrl") val apkUrl: String,
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val jsonType = "application/json".toMediaType()
    private val emptyBody = ByteArray(0).toRequestBody(null)

    override suspend fun signInWithGoogle(googleIdToken: String): Account =
        try {
            val body = json.encodeToString(GoogleSignIn(googleIdToken)).toRequestBody(jsonType)
            call("POST", "/api/auth/google", body, authenticated = false) { decode<CreatedToken>(it) }
                .let { Account(it.token, it.user.toUser()) }
        } catch (e: HttpException) {
            if (e.status == 403) throw UnknownEmailException(e.message.orEmpty()) else throw e
        }

    override suspend fun me(): User = call("GET", "/api/users/me", timeoutSeconds = ME_TIMEOUT_SECONDS) { decode<UserBody>(it).toUser() }

    override suspend fun createRide(): RideInProgress =
        call("POST", "/api/rides", emptyBody) { decode<CreatedRide>(it) }.let { RideInProgress(it.id, it.shareUrl, it.startedAt) }

    override suspend fun sendTrackPointPacket(rideId: String, packet: TrackPointPacket): SendResult =
        try {
            val body = json.encodeToString(TrackPointPacketBody(packet.points.map { it.toBody() })).toRequestBody(jsonType)
            call("POST", "/api/rides/$rideId/track-point-packets", body) {}
            SendResult.ACCEPTED
        } catch (e: HttpException) {
            when (e.status) {
                400 -> SendResult.REJECTED
                404, 409 -> SendResult.RIDE_ENDED
                else -> throw e
            }
        }

    override suspend fun stopRide(rideId: String) {
        call("POST", "/api/rides/$rideId/stop", emptyBody) {}
    }

    override suspend fun latestAppVersion(): AppVersion? =
        try {
            call("GET", "/app/version.json", authenticated = false) { decode<PublishedVersion>(it) }
                // The APK address is relative to the server, which the app knows.
                .let { AppVersion(it.versionCode, it.versionName, url(it.apkUrl)) }
        } catch (e: HttpException) {
            // No version published: a local server, or an instance deployed before US19.
            if (e.status == 404) null else throw e
        }

    private fun TrackPoint.toBody() = TrackPointBody(time = t, latitude = lat, longitude = lon, accuracy = acc, altitude = alt)

    /** The full address of [path] on the server. */
    private fun url(path: String) = serverUrl.trimEnd('/') + path

    private inline fun <reified T> decode(response: Response): T = json.decodeFromString(response.body.string())

    /**
     * Calls the server, with the account's token if [authenticated]; [timeoutSeconds], if given, replaces the
     * client's call timeout.
     */
    private suspend fun <T> call(
        method: String,
        path: String,
        body: RequestBody? = null,
        authenticated: Boolean = true,
        timeoutSeconds: Long? = null,
        read: (Response) -> T,
    ): T =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url(url(path))
                .method(method, body)
                .apply {
                    if (authenticated) header("Authorization", "Bearer ${token() ?: throw IOException("Not signed in")}")
                }
                .build()
            val httpCall = okHttpClient.newCall(request)
            timeoutSeconds?.let { httpCall.timeout().timeout(it, TimeUnit.SECONDS) }
            httpCall.execute().use { response ->
                if (response.code == 401 && authenticated) {
                    throw TokenRejectedException("HTTP 401: " + response.body.string().take(200))
                }
                if (!response.isSuccessful) throw HttpException(response.code, response.body.string().take(200))
                read(response)
            }
        }

    private companion object {
        /** `me` is asked at launch, behind a loading screen: without network, the home screen shows after this. */
        const val ME_TIMEOUT_SECONDS = 10L
    }
}
