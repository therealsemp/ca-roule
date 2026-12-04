package app.caroule.shared.adapter.outbound

import app.caroule.shared.port.TokenRejectedException
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
 * Marks a request that needs the token of the signed-in account. Adding the token is left to an interceptor of the
 * [OkHttpClient] (the account's), so that the HTTP adapters never know where it comes from.
 */
object AccountTokenNeeded

/**
 * What the HTTP adapters of every domain share to call the Ça roule server at [serverUrl]: the JSON, the full
 * addresses, and the errors (a refused token, an unexpected status).
 */
class CaRouleHttpClient(private val serverUrl: String, private val okHttpClient: OkHttpClient) {
    val json = Json { ignoreUnknownKeys = true }
    val emptyBody = ByteArray(0).toRequestBody(null)
    val jsonType = "application/json".toMediaType()

    /** The full address of [path] on the server. */
    fun url(path: String) = serverUrl.trimEnd('/') + path

    inline fun <reified T> jsonBody(value: T): RequestBody = json.encodeToString(value).toRequestBody(jsonType)

    inline fun <reified T> decode(response: Response): T = json.decodeFromString(response.body.string())

    /**
     * Calls the server, with the account's token if [authenticated]: a 401 is then a [TokenRejectedException].
     * [timeoutSeconds], if given, replaces the client's call timeout.
     */
    suspend fun <T> call(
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
                .apply { if (authenticated) tag(AccountTokenNeeded::class.java, AccountTokenNeeded) }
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
}
