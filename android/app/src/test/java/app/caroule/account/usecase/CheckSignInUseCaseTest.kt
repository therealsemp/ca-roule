package app.caroule.account.usecase

import app.caroule.account.model.Account
import app.caroule.account.model.SignInCheck
import app.caroule.account.model.User
import app.caroule.ride.model.RideInProgress
import app.caroule.ride.model.RideStatus
import app.caroule.ride.model.RideType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CheckSignInUseCaseTest {
    private val account = Account("secret", User(1, "test@example.com", "Old name"))
    private val accountApi = FakeAccountApi()
    private val accountStore = MemoryAccountStore(account)
    private val rideStatusFlow = MutableStateFlow(RideStatus())
    private val checkSignInUseCase = CheckSignInUseCase(accountApi, accountStore, rideStatusFlow)

    @Test
    fun `never signed in, the cyclist must sign in without the server being asked`() = runTest {
        val neverSignedIn = CheckSignInUseCase(accountApi, MemoryAccountStore(), rideStatusFlow)
        assertEquals(SignInCheck.SignInNeeded, neverSignedIn.check())
        assertEquals(0, accountApi.meCalls)
    }

    @Test
    fun `a token the server accepts leads home, with the user refreshed`() = runTest {
        val refreshed = Account("secret", User(1, "test@example.com", "Test"))
        assertEquals(SignInCheck.SignedIn(refreshed), checkSignInUseCase.check())
        assertEquals(refreshed, accountStore.load())
    }

    @Test
    fun `a token the server refuses is forgotten, the cyclist must sign in again`() = runTest {
        accountApi.tokenValid = false
        assertEquals(SignInCheck.SignInNeeded, checkSignInUseCase.check())
        assertNull(accountStore.load())
    }

    @Test
    fun `without the server, the saved account is kept but the server is reported unreachable`() = runTest {
        accountApi.online = false
        assertEquals(SignInCheck.ServerUnreachable(account), checkSignInUseCase.check())
        assertEquals(account, accountStore.load())
    }

    @Test
    fun `during a ride, the server is not asked`() = runTest {
        rideStatusFlow.value = RideStatus().rideStarted(RideInProgress("r1", "https://x/s/r1", 42, RideType.CYCLING))
        accountApi.online = false
        assertEquals(SignInCheck.SignedIn(account), checkSignInUseCase.check())
        assertEquals(0, accountApi.meCalls)
    }

    @Test
    fun `checking again once the server is back leads home`() = runTest {
        accountApi.online = false
        assertEquals(SignInCheck.ServerUnreachable(account), checkSignInUseCase.check())
        accountApi.online = true
        assertEquals(SignInCheck.SignedIn(Account("secret", User(1, "test@example.com", "Test"))), checkSignInUseCase.check())
    }

    @Test
    fun `load gives the saved account before it is checked`() {
        assertEquals(account, checkSignInUseCase.load())
    }
}
