package app.caroule.domain.usecase

import app.caroule.domain.model.Account
import app.caroule.domain.model.RideStatus
import app.caroule.domain.port.AccountStore
import app.caroule.domain.port.CaRouleApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Signs the cyclist in with the Google ID token they got on the phone (US14). */
class SignInWithGoogleUseCase(
    private val caRouleApi: CaRouleApi,
    private val accountStore: AccountStore,
    private val rideStatusFlow: MutableStateFlow<RideStatus>,
) {
    /**
     * Exchanges [googleIdToken] for an API token and keeps the account. Throws
     * [app.caroule.domain.port.UnknownEmailException] when the address was not declared by the admin, and an
     * IOException when the server cannot be reached.
     */
    suspend fun signIn(googleIdToken: String): Account {
        val account = caRouleApi.signInWithGoogle(googleIdToken)
        accountStore.save(account)
        rideStatusFlow.update { it.signedIn() }
        return account
    }
}
