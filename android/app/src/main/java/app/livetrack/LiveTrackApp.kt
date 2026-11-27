package app.livetrack

import android.app.Application
import app.livetrack.net.ApiClient
import app.livetrack.settings.ServerSettings
import app.livetrack.settings.SettingsStore
import app.livetrack.tracking.BatchQueue
import app.livetrack.tracking.PrefsSessionStore
import app.livetrack.tracking.TrackingEngine
import java.io.File
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/** Holds the app-wide objects (a tiny manual dependency container). */
class LiveTrackApp : Application() {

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
        return TrackingEngine(api(current), BatchQueue(File(filesDir, "batches")), PrefsSessionStore(this))
    }
}
