package app.caroule.account.adapter.outbound

import app.caroule.account.model.Account
import app.caroule.account.model.User
import app.caroule.account.port.AccountApi
import app.caroule.account.port.UnknownEmailException
import app.caroule.shared.adapter.outbound.CaRouleHttpClient
import app.caroule.shared.adapter.outbound.HttpException
import kotlinx.serialization.Serializable

/** [AccountApi] over HTTP. */
class HttpAccountApi(private val caRouleHttpClient: CaRouleHttpClient) : AccountApi {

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

    override suspend fun signInWithGoogle(googleIdToken: String): Account =
        try {
            val body = caRouleHttpClient.jsonBody(GoogleSignIn(googleIdToken))
            caRouleHttpClient.call("POST", "/api/auth/google", body, authenticated = false) {
                caRouleHttpClient.decode<CreatedToken>(it)
            }.let { Account(it.token, it.user.toUser()) }
        } catch (e: HttpException) {
            if (e.status == 403) throw UnknownEmailException(e.message.orEmpty()) else throw e
        }

    override suspend fun me(): User =
        caRouleHttpClient.call("GET", "/api/users/me", timeoutSeconds = ME_TIMEOUT_SECONDS) { caRouleHttpClient.decode<UserBody>(it).toUser() }

    private companion object {
        /** `me` is asked at launch, behind a loading screen: without network, the home screen shows after this. */
        const val ME_TIMEOUT_SECONDS = 10L
    }
}
