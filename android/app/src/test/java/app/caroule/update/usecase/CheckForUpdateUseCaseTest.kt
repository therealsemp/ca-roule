package app.caroule.update.usecase

import app.caroule.update.model.AppVersion
import app.caroule.update.port.AppVersionApi
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CheckForUpdateUseCaseTest {
    private class FakeAppVersionApi : AppVersionApi {
        var online = true
        /** The version of the app published by the server; null: none. */
        var publishedAppVersion: AppVersion? = null

        override suspend fun latestAppVersion(): AppVersion? {
            if (!online) throw IOException("offline")
            return publishedAppVersion
        }
    }

    private val appVersionApi = FakeAppVersionApi()
    private val checkForUpdateUseCase = CheckForUpdateUseCase(appVersionApi, installedVersionCode = 100)

    private fun published(versionCode: Int) = AppVersion(versionCode, "2026.12.03 (1b96611)", "https://x/app/caroule.apk")

    @Test
    fun `a newer published version is offered`() = runTest {
        appVersionApi.publishedAppVersion = published(101)
        assertEquals(published(101), checkForUpdateUseCase.check())
    }

    @Test
    fun `the installed version or an older one is not offered`() = runTest {
        appVersionApi.publishedAppVersion = published(100)
        assertNull(checkForUpdateUseCase.check())
        appVersionApi.publishedAppVersion = published(99)
        assertNull(checkForUpdateUseCase.check())
    }

    @Test
    fun `nothing is offered without a published version or without network`() = runTest {
        assertNull(checkForUpdateUseCase.check())
        appVersionApi.publishedAppVersion = published(101)
        appVersionApi.online = false
        assertNull(checkForUpdateUseCase.check())
    }
}
