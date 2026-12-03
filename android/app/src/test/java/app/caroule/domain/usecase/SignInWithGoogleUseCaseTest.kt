package app.caroule.domain.usecase

import app.caroule.domain.model.Account
import app.caroule.domain.model.RideProblem
import app.caroule.domain.model.RideStatus
import app.caroule.domain.model.User
import app.caroule.domain.port.UnknownEmailException
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

class SignInWithGoogleUseCaseTest {
    private val trackingTestWiring = TrackingTestWiring()
    private val signInWithGoogleUseCase = trackingTestWiring.signInWithGoogleUseCase

    @Test
    fun `a declared address gets a token, kept on the phone`() = runTest {
        val account = signInWithGoogleUseCase.signIn("test@example.com")
        assertEquals(Account("token-of-test@example.com", User(1, "test@example.com", "Test")), account)
        assertEquals(account, trackingTestWiring.accountStore.load())
    }

    @Test
    fun `an address unknown to the server keeps the cyclist signed out`() = runTest {
        try {
            signInWithGoogleUseCase.signIn("stranger@example.com")
            fail("expected UnknownEmailException")
        } catch (_: UnknownEmailException) {
        }
        assertNull(trackingTestWiring.accountStore.load())
    }

    @Test
    fun `without the server, signing in fails`() = runTest {
        trackingTestWiring.caRouleApi.online = false
        try {
            signInWithGoogleUseCase.signIn("test@example.com")
            fail("expected IOException")
        } catch (_: IOException) {
        }
        assertNull(trackingTestWiring.accountStore.load())
    }

    @Test
    fun `signing in again clears the refused token shown at start`() = runTest {
        trackingTestWiring.rideStatusFlow.value = RideStatus(problem = RideProblem.TokenRejected)
        signInWithGoogleUseCase.signIn("test@example.com")
        assertNull(trackingTestWiring.rideStatus.problem)
    }
}
