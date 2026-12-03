package app.caroule.domain.usecase

import app.caroule.domain.model.AppVersion
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CheckForUpdateUseCaseTest {
    private val caRouleApi = FakeCaRouleApi()
    private val checkForUpdateUseCase = CheckForUpdateUseCase(caRouleApi, installedVersionCode = 100)

    private fun published(versionCode: Int) = AppVersion(versionCode, "2026.12.03 (1b96611)", "https://x/app/caroule.apk")

    @Test
    fun `a newer published version is offered`() = runTest {
        caRouleApi.publishedAppVersion = published(101)
        assertEquals(published(101), checkForUpdateUseCase.check())
    }

    @Test
    fun `the installed version or an older one is not offered`() = runTest {
        caRouleApi.publishedAppVersion = published(100)
        assertNull(checkForUpdateUseCase.check())
        caRouleApi.publishedAppVersion = published(99)
        assertNull(checkForUpdateUseCase.check())
    }

    @Test
    fun `nothing is offered without a published version or without network`() = runTest {
        assertNull(checkForUpdateUseCase.check())
        caRouleApi.publishedAppVersion = published(101)
        caRouleApi.online = false
        assertNull(checkForUpdateUseCase.check())
    }
}
