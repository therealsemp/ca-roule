package app.caroule

import android.app.Application
import app.caroule.adapter.inbound.GpsListener
import app.caroule.adapter.outbound.AndroidSmsSender
import app.caroule.adapter.outbound.BarometerAltitudeProvider
import app.caroule.adapter.outbound.SharedPreferencesAccountStore
import app.caroule.adapter.outbound.FileTrackPointPacketQueue
import app.caroule.adapter.outbound.HttpCaRouleApi
import app.caroule.adapter.outbound.SharedPreferencesRideInProgressStore
import app.caroule.adapter.outbound.SharedPreferencesContactStore
import app.caroule.domain.model.Contact
import app.caroule.domain.model.RideEvent
import app.caroule.domain.model.RideStatus
import app.caroule.domain.port.AccountStore
import app.caroule.domain.port.AltitudeProvider
import app.caroule.domain.port.RideInProgressStore
import app.caroule.domain.port.CaRouleApi
import app.caroule.domain.port.ContactStore
import app.caroule.domain.port.TrackPointPacketQueue
import app.caroule.domain.service.TrackPointPacketSender
import app.caroule.domain.service.TrackPointSendSchedule
import app.caroule.domain.usecase.AddContactUseCase
import app.caroule.domain.usecase.CheckForUpdateUseCase
import app.caroule.domain.usecase.CheckSignInUseCase
import app.caroule.domain.usecase.NotifyContactsAtStartUseCase
import app.caroule.domain.usecase.RecordTrackPointUseCase
import app.caroule.domain.usecase.RemoveContactUseCase
import app.caroule.domain.usecase.ReportRideProblemUseCase
import app.caroule.domain.usecase.ResumeRideUseCase
import app.caroule.domain.usecase.SendTrackPointsUseCase
import app.caroule.domain.usecase.SignInWithGoogleUseCase
import app.caroule.domain.usecase.StartRideUseCase
import app.caroule.domain.usecase.StopRideUseCase
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import okhttp3.OkHttpClient

/** Wiring: creates the adapters and plugs them into the domain ports (a tiny manual dependency container). */
class CaRouleApp : Application() {

    // --- Outbound adapters -----------------------------------------------------------------

    private val accountStore: AccountStore by lazy { SharedPreferencesAccountStore(this) }

    /** The contacts that may be notified at start (US20). */
    private val contactStore: ContactStore by lazy { SharedPreferencesContactStore(this) }

    private val okHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .build()
    }
    private val caRouleApi: CaRouleApi by lazy { HttpCaRouleApi(BuildConfig.SERVER_URL, { accountStore.load()?.token }, okHttpClient) }
    private val trackPointPacketQueue: TrackPointPacketQueue by lazy { FileTrackPointPacketQueue(File(filesDir, "packets")) }
    private val rideInProgressStore: RideInProgressStore by lazy { SharedPreferencesRideInProgressStore(this) }

    /** Created at launch (onCreate): it listens to the ride events, and must not miss the first ride's start. */
    private lateinit var altitudeProvider: AltitudeProvider

    /** For the objects that react to the ride events; lives as long as the app. */
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        altitudeProvider = BarometerAltitudeProvider(this, rideEventFlow, applicationScope)
        // Also created at launch, for the same reason: the GPS, which records the positions during rides, and the
        // schedule that sends them.
        GpsListener(this, rideEventFlow, applicationScope, recordTrackPointUseCase, reportRideProblemUseCase)
        TrackPointSendSchedule(rideEventFlow, rideStatusFlow, applicationScope, sendTrackPointsUseCase)
    }

    // --- Domain ----------------------------------------------------------------------------

    /** The status of the ride, published by the use cases. */
    private val mutableRideStatusFlow = MutableStateFlow(RideStatus())

    /** Observed by the ride's foreground service (notification) and the screens. */
    val rideStatusFlow: StateFlow<RideStatus> = mutableRideStatusFlow.asStateFlow()

    /**
     * Ride events (started, ended), published by the use cases. A buffer, so that publishing never waits for the
     * subscribers; no replay: an event reaches only those listening at that moment.
     */
    private val rideEventFlow = MutableSharedFlow<RideEvent>(extraBufferCapacity = 8)

    /** Held by the use cases that call the server about the ride, so that starting, sending and stopping never overlap. */
    private val rideMutex = Mutex()

    private val trackPointPacketSender by lazy { TrackPointPacketSender(caRouleApi, trackPointPacketQueue, rideInProgressStore) }

    val startRideUseCase by lazy {
        StartRideUseCase(caRouleApi, trackPointPacketQueue, rideInProgressStore, mutableRideStatusFlow, rideEventFlow, rideMutex)
    }
    val resumeRideUseCase by lazy { ResumeRideUseCase(trackPointPacketQueue, rideInProgressStore, mutableRideStatusFlow, rideEventFlow) }
    val recordTrackPointUseCase by lazy { RecordTrackPointUseCase(rideInProgressStore, altitudeProvider, mutableRideStatusFlow) }
    val sendTrackPointsUseCase by lazy {
        SendTrackPointsUseCase(trackPointPacketSender, trackPointPacketQueue, mutableRideStatusFlow, rideEventFlow, rideMutex)
    }
    val stopRideUseCase by lazy { StopRideUseCase(caRouleApi, rideInProgressStore, trackPointPacketSender, mutableRideStatusFlow, rideEventFlow, rideMutex) }
    val reportRideProblemUseCase by lazy { ReportRideProblemUseCase(mutableRideStatusFlow) }
    val checkSignInUseCase by lazy { CheckSignInUseCase(caRouleApi, accountStore, rideStatusFlow) }
    val checkForUpdateUseCase by lazy { CheckForUpdateUseCase(caRouleApi, BuildConfig.VERSION_CODE) }
    val signInWithGoogleUseCase by lazy { SignInWithGoogleUseCase(caRouleApi, accountStore, mutableRideStatusFlow) }

    /** The contacts that may be notified at start, published by the use cases that change them. */
    private val mutableContactListFlow by lazy { MutableStateFlow(contactStore.list()) }

    /** Observed by the home screen. */
    val contactListFlow: StateFlow<List<Contact>> by lazy { mutableContactListFlow.asStateFlow() }

    val addContactUseCase by lazy { AddContactUseCase(contactStore, mutableContactListFlow) }
    val removeContactUseCase by lazy { RemoveContactUseCase(contactStore, mutableContactListFlow) }

    /** Sends the SMS at start; the ride's foreground service drives it, the ride screen observes it. */
    val notifyContactsAtStartUseCase by lazy { NotifyContactsAtStartUseCase(contactStore, AndroidSmsSender(this)) }
}
