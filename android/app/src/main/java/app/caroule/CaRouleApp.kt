package app.caroule

import android.app.Application
import app.caroule.net.ApiClient
import app.caroule.settings.ServerSettings
import app.caroule.settings.SettingsStore
import app.caroule.tracking.BatchQueue
import app.caroule.tracking.PrefsRideStore
import app.caroule.tracking.TrackingEngine
import java.io.File
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/** Holds the app-wide objects (a tiny manual dependency container). */
class CaRouleApp : Application() {

    val settings by lazy { SettingsStore(this) }

    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    fun api(settings: ServerSettings) = ApiClient(settings.serverUrl, settings.token, http)

    /** Engine for the configured server, or null if the app is not configured yet. */
    fun engine(): TrackingEngine? {
        val current = settings.load() ?: return null
        return TrackingEngine(api(current), BatchQueue(File(filesDir, "batches")), PrefsRideStore(this))
    }
}
