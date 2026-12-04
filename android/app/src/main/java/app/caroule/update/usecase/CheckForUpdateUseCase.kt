package app.caroule.update.usecase

import app.caroule.update.model.AppVersion
import app.caroule.update.port.AppVersionApi
import java.io.IOException

/** At launch, tells whether a newer version of the app is published (US19), so that the home screen offers it. */
class CheckForUpdateUseCase(
    private val appVersionApi: AppVersionApi,
    /** The version code of the app running. */
    private val installedVersionCode: Int,
) {
    /**
     * The published version if it is newer than the installed one; null otherwise, without network, or when the
     * server publishes no version (local server).
     */
    suspend fun check(): AppVersion? {
        val published = try {
            appVersionApi.latestAppVersion()
        } catch (_: IOException) {
            null
        }
        return published?.takeIf { it.versionCode > installedVersionCode }
    }
}
