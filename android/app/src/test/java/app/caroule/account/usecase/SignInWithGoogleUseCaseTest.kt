package app.caroule.account.usecase

import app.caroule.account.model.Account
import app.caroule.account.model.User
import app.caroule.account.port.UnknownEmailException
import app.caroule.ride.model.RideProblem
import app.caroule.ride.model.RideStatus
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

class SignInWithGoogleUseCaseTest {
    private val accountApi = FakeAccountApi()
    private val accountStore = MemoryAccountStore()
    private val rideStatusFlow = MutableStateFlow(RideStatus())
    private val signInWithGoogleUseCase = SignInWithGoogleUseCase(accountApi, accountStore, rideStatusFlow)

    @Test
    fun `a declared address gets a token, kept on the phone`() = runTest {
        val account = signInWithGoogleUseCase.signIn("test@example.com")
        assertEquals(Account("token-of-test@example.com", User(1, "test@example.com", "Test")), account)
        assertEquals(account, accountStore.load())
    }

    @Test
    fun `an address unknown to the server keeps the cyclist signed out`() = runTest {
        try {
            signInWithGoogleUseCase.signIn("stranger@example.com")
            fail("expected UnknownEmailException")
        } catch (_: UnknownEmailException) {
        }
        assertNull(accountStore.load())
    }

    @Test
    fun `without the server, signing in fails`() = runTest {
        accountApi.online = false
        try {
            signInWithGoogleUseCase.signIn("test@example.com")
            fail("expected IOException")
        } catch (_: IOException) {
        }
        assertNull(accountStore.load())
    }

    @Test
    fun `signing in again clears the refused token shown at start`() = runTest {
        rideStatusFlow.value = RideStatus(problem = RideProblem.TokenRejected)
        signInWithGoogleUseCase.signIn("test@example.com")
        assertNull(rideStatusFlow.value.problem)
    }
}
