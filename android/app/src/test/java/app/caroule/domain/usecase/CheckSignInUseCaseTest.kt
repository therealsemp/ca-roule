package app.caroule.domain.usecase

import app.caroule.domain.model.Account
import app.caroule.domain.model.RideInProgress
import app.caroule.domain.model.RideStatus
import app.caroule.domain.model.SignInCheck
import app.caroule.domain.model.User
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CheckSignInUseCaseTest {
    private val account = Account("secret", User(1, "test@example.com", "Old name"))
    private val trackingTestWiring = TrackingTestWiring(accountStore = MemoryAccountStore(account))
    private val caRouleApi = trackingTestWiring.caRouleApi
    private val checkSignInUseCase = trackingTestWiring.checkSignInUseCase

    @Test
    fun `never signed in, the cyclist must sign in without the server being asked`() = runTest {
        val neverSignedIn = TrackingTestWiring()
        assertEquals(SignInCheck.SignInNeeded, neverSignedIn.checkSignInUseCase.check())
        assertEquals(0, neverSignedIn.caRouleApi.meCalls)
    }

    @Test
    fun `a token the server accepts leads home, with the user refreshed`() = runTest {
        val refreshed = Account("secret", User(1, "test@example.com", "Test"))
        assertEquals(SignInCheck.SignedIn(refreshed), checkSignInUseCase.check())
        assertEquals(refreshed, trackingTestWiring.accountStore.load())
    }

    @Test
    fun `a token the server refuses is forgotten, the cyclist must sign in again`() = runTest {
        caRouleApi.tokenValid = false
        assertEquals(SignInCheck.SignInNeeded, checkSignInUseCase.check())
        assertNull(trackingTestWiring.accountStore.load())
    }

    @Test
    fun `without the server, the saved account is kept but the server is reported unreachable`() = runTest {
        caRouleApi.online = false
        assertEquals(SignInCheck.ServerUnreachable(account), checkSignInUseCase.check())
        assertEquals(account, trackingTestWiring.accountStore.load())
    }

    @Test
    fun `during a ride, the server is not asked`() = runTest {
        trackingTestWiring.rideStatusFlow.value = RideStatus().rideStarted(RideInProgress("r1", "https://x/s/r1", 42))
        caRouleApi.online = false
        assertEquals(SignInCheck.SignedIn(account), checkSignInUseCase.check())
        assertEquals(0, caRouleApi.meCalls)
    }

    @Test
    fun `checking again once the server is back leads home`() = runTest {
        caRouleApi.online = false
        assertEquals(SignInCheck.ServerUnreachable(account), checkSignInUseCase.check())
        caRouleApi.online = true
        assertEquals(SignInCheck.SignedIn(Account("secret", User(1, "test@example.com", "Test"))), checkSignInUseCase.check())
    }

    @Test
    fun `load gives the saved account before it is checked`() {
        assertEquals(account, checkSignInUseCase.load())
    }
}
