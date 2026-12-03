package app.caroule.domain.usecase

import app.caroule.domain.model.Account
import app.caroule.domain.model.RideInProgress
import app.caroule.domain.model.RideStatus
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
        assertNull(neverSignedIn.checkSignInUseCase.check())
        assertEquals(0, neverSignedIn.caRouleApi.meCalls)
    }

    @Test
    fun `a token the server accepts leads home, with the user refreshed`() = runTest {
        val refreshed = Account("secret", User(1, "test@example.com", "Test"))
        assertEquals(refreshed, checkSignInUseCase.check())
        assertEquals(refreshed, trackingTestWiring.accountStore.load())
    }

    @Test
    fun `a token the server refuses is forgotten, the cyclist must sign in again`() = runTest {
        caRouleApi.tokenValid = false
        assertNull(checkSignInUseCase.check())
        assertNull(trackingTestWiring.accountStore.load())
    }

    @Test
    fun `without the server, the saved account is trusted`() = runTest {
        caRouleApi.online = false
        assertEquals(account, checkSignInUseCase.check())
        assertEquals(account, trackingTestWiring.accountStore.load())
    }

    @Test
    fun `during a ride, the server is not asked`() = runTest {
        trackingTestWiring.rideStatusFlow.value = RideStatus().rideStarted(RideInProgress("r1", "https://x/s/r1", 42))
        caRouleApi.tokenValid = false
        assertEquals(account, checkSignInUseCase.check())
        assertEquals(0, caRouleApi.meCalls)
    }

    @Test
    fun `load gives the saved account before it is checked`() {
        assertEquals(account, checkSignInUseCase.load())
    }
}
