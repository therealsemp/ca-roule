package app.caroule

import android.app.Application
import app.caroule.adapter.android.AndroidSmsSender
import app.caroule.adapter.http.HttpRideServer
import app.caroule.adapter.storage.FileTrackPointPacketQueue
import app.caroule.adapter.storage.PrefsContactStore
import app.caroule.adapter.storage.PrefsRideStore
import app.caroule.adapter.storage.PrefsSettingsStore
import app.caroule.domain.TrackingEngine
import app.caroule.domain.model.ServerSettings
import app.caroule.domain.port.ContactStore
import app.caroule.domain.port.RideServer
import app.caroule.domain.port.SettingsStore
import app.caroule.domain.usecase.NotifyContactsAtStartUseCase
import java.io.File
import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient

/** Wiring: creates the adapters and plugs them into the domain ports (a tiny manual dependency container). */
class CaRouleApp : Application() {

    val settings: SettingsStore by lazy { PrefsSettingsStore(this) }

    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    /** The single engine of the app: the tracking service drives it, the screens observe its status. */
    val engine by lazy {
        TrackingEngine(HttpRideServer(settings::load, http), FileTrackPointPacketQueue(File(filesDir, "packets")), PrefsRideStore(this))
    }

    /** The contacts that may be notified at start (US20). */
    val contactStore: ContactStore by lazy { PrefsContactStore(this) }

    /** Sends the SMS at start; the tracking service drives it, the ride screen observes it. */
    val notifyContactsAtStartUseCase by lazy { NotifyContactsAtStartUseCase(contactStore, AndroidSmsSender(this)) }

    /** A server for settings not saved yet ("Test connection"). */
    fun server(candidate: ServerSettings): RideServer = HttpRideServer({ candidate }, http)
}
