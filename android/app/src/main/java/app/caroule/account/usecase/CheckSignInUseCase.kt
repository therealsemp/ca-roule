package app.caroule.account.usecase

import app.caroule.account.model.Account
import app.caroule.account.model.SignInCheck
import app.caroule.account.port.AccountApi
import app.caroule.account.port.AccountStore
import app.caroule.ride.model.RideStatus
import app.caroule.ride.model.RideStatus.Phase
import app.caroule.shared.port.TokenRejectedException
import java.io.IOException
import kotlinx.coroutines.flow.StateFlow

/**
 * At launch, tells whether the cyclist is still signed in (US14) and the server reachable (US23): the app is usable
 * only once signed in, and a ride starts only once the server answered.
 */
class CheckSignInUseCase(
    private val accountApi: AccountApi,
    private val accountStore: AccountStore,
    private val rideStatusFlow: StateFlow<RideStatus>,
) {
    /** The account saved on the phone, not checked yet: its first name is shown while checking. */
    fun load(): Account? = accountStore.load()

    /**
     * Whether the cyclist may use the app: never signed in, or a token the server refuses (then it is forgotten),
     * leads to signing in with Google. The server is asked each time, which also refreshes the user (their first
     * name may have changed), except during a ride. If the server cannot be reached, no ride can start until a new
     * check reaches it (US23).
     */
    suspend fun check(): SignInCheck {
        val account = accountStore.load() ?: return SignInCheck.SignInNeeded
        if (rideStatusFlow.value.phase != Phase.IDLE) return SignInCheck.SignedIn(account)
        return try {
            SignInCheck.SignedIn(account.copy(user = accountApi.me()).also(accountStore::save))
        } catch (_: TokenRejectedException) {
            accountStore.clear()
            SignInCheck.SignInNeeded
        } catch (_: IOException) {
            SignInCheck.ServerUnreachable(account)
        }
    }
}
