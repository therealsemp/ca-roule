package app.caroule.domain.usecase

import app.caroule.domain.model.Account
import app.caroule.domain.model.RideStatus
import app.caroule.domain.model.RideStatus.Phase
import app.caroule.domain.model.SignInCheck
import app.caroule.domain.port.AccountStore
import app.caroule.domain.port.CaRouleApi
import app.caroule.domain.port.TokenRejectedException
import java.io.IOException
import kotlinx.coroutines.flow.StateFlow

/**
 * At launch, tells whether the cyclist is still signed in (US14) and the server reachable (US23): the app is usable
 * only once signed in, and a ride starts only once the server answered.
 */
class CheckSignInUseCase(
    private val caRouleApi: CaRouleApi,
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
            SignInCheck.SignedIn(account.copy(user = caRouleApi.me()).also(accountStore::save))
        } catch (_: TokenRejectedException) {
            accountStore.clear()
            SignInCheck.SignInNeeded
        } catch (_: IOException) {
            SignInCheck.ServerUnreachable(account)
        }
    }
}
