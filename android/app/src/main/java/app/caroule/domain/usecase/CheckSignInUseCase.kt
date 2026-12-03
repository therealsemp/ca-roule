package app.caroule.domain.usecase

import app.caroule.domain.model.Account
import app.caroule.domain.model.RideStatus
import app.caroule.domain.model.RideStatus.Phase
import app.caroule.domain.port.AccountStore
import app.caroule.domain.port.CaRouleApi
import app.caroule.domain.port.TokenRejectedException
import java.io.IOException
import kotlinx.coroutines.flow.StateFlow

/** At launch, tells whether the cyclist is still signed in (US14): the app is usable only once signed in. */
class CheckSignInUseCase(
    private val caRouleApi: CaRouleApi,
    private val accountStore: AccountStore,
    private val rideStatusFlow: StateFlow<RideStatus>,
) {
    /** The account saved on the phone, not checked yet: its first name is shown while checking. */
    fun load(): Account? = accountStore.load()

    /**
     * The account to show the home screen with, or null if the cyclist must sign in with Google: never signed in,
     * or the server refused the token (then it is forgotten). The server is asked each time, which also refreshes
     * the user (their first name may have changed), except during a ride. If the server cannot be reached, the account is trusted: starting a ride
     * will tell.
     */
    suspend fun check(): Account? {
        val account = accountStore.load() ?: return null
        if (rideStatusFlow.value.phase != Phase.IDLE) return account
        return try {
            account.copy(user = caRouleApi.me()).also(accountStore::save)
        } catch (_: TokenRejectedException) {
            accountStore.clear()
            null
        } catch (_: IOException) {
            account
        }
    }
}
