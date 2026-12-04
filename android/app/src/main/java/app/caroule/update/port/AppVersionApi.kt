package app.caroule.update.port

import app.caroule.update.model.AppVersion
import java.io.IOException

/** The version of the app published by the Ça roule server (docs/api.md). */
interface AppVersionApi {
    /**
     * The version published with its APK (US19); null if the server publishes none. Needs no account; throws
     * [IOException] when the server cannot be reached.
     */
    suspend fun latestAppVersion(): AppVersion?
}
