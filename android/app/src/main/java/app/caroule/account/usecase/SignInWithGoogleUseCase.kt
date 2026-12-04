package app.caroule.account.usecase

import app.caroule.account.model.Account
import app.caroule.account.port.AccountApi
import app.caroule.account.port.AccountStore
import app.caroule.ride.model.RideStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Signs the cyclist in with the Google ID token they got on the phone (US14). */
class SignInWithGoogleUseCase(
    private val accountApi: AccountApi,
    private val accountStore: AccountStore,
    private val rideStatusFlow: MutableStateFlow<RideStatus>,
) {
    /**
     * Exchanges [googleIdToken] for an API token and keeps the account. Throws
     * [app.caroule.account.port.UnknownEmailException] when the address was not declared by the admin, and an
     * IOException when the server cannot be reached.
     */
    suspend fun signIn(googleIdToken: String): Account {
        val account = accountApi.signInWithGoogle(googleIdToken)
        accountStore.save(account)
        rideStatusFlow.update { it.signedIn() }
        return account
    }
}
