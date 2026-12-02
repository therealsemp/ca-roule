package app.caroule.domain.usecase

import app.caroule.domain.model.ServerSettings
import app.caroule.domain.model.User
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConfigureServerUseCaseTest {
    private val trackingTestWiring = TrackingTestWiring()
    private val configureServerUseCase = trackingTestWiring.configureServerUseCase
    private val settings = ServerSettings("https://x", "secret")

    @Test
    fun `check asks the server described by the settings being checked, without saving them`() = runTest {
        assertEquals(User(1, "test@example.com", "Test"), configureServerUseCase.check(settings))
        assertEquals(listOf(settings), trackingTestWiring.checkedSettings)
        assertNull(trackingTestWiring.settingsStore.load())
    }

    @Test
    fun `save keeps the settings and the first name`() {
        assertNull(configureServerUseCase.load())
        configureServerUseCase.save(settings, "Julien")
        assertEquals(settings, configureServerUseCase.load())
        assertEquals("Julien", configureServerUseCase.loadFirstName())
    }
}
