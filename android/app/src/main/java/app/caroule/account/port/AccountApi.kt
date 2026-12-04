package app.caroule.account.port

import app.caroule.account.model.Account
import app.caroule.account.model.User
import app.caroule.shared.port.TokenRejectedException
import java.io.IOException

/** The accounts on the Ça roule server (docs/api.md). Every call throws [IOException] when the server cannot be reached. */
interface AccountApi {
    /**
     * Exchanges a Google ID token for a new API token (US14). Needs no account; throws [UnknownEmailException] when
     * the address was not declared by the admin.
     */
    suspend fun signInWithGoogle(googleIdToken: String): Account

    /**
     * The signed-in user; throws [TokenRejectedException] when the server refuses the token. Checked at launch: gives
     * up after a few seconds, so as not to keep the cyclist waiting without network.
     */
    suspend fun me(): User
}

/** The Google address the cyclist signed in with was not declared by the admin. */
class UnknownEmailException(message: String) : IOException(message)
