package app.caroule

import android.app.Application
import app.caroule.account.adapter.outbound.AccountTokenInterceptor
import app.caroule.account.adapter.outbound.HttpAccountApi
import app.caroule.account.adapter.outbound.SharedPreferencesAccountStore
import app.caroule.account.port.AccountApi
import app.caroule.account.port.AccountStore
import app.caroule.account.usecase.CheckSignInUseCase
import app.caroule.account.usecase.SignInWithGoogleUseCase
import app.caroule.contact.adapter.outbound.AndroidSmsSender
import app.caroule.contact.adapter.outbound.SharedPreferencesContactStore
import app.caroule.contact.model.Contact
import app.caroule.contact.port.ContactStore
import app.caroule.contact.usecase.AddContactUseCase
import app.caroule.contact.usecase.NotifyContactsAtStartUseCase
import app.caroule.contact.usecase.RemoveContactUseCase
import app.caroule.ride.adapter.inbound.GpsListener
import app.caroule.ride.adapter.outbound.BarometerAltitudeProvider
import app.caroule.ride.adapter.outbound.FileTrackPointPacketQueue
import app.caroule.ride.adapter.outbound.HttpRideApi
import app.caroule.ride.adapter.outbound.SharedPreferencesLastRideTypeStore
import app.caroule.ride.adapter.outbound.SharedPreferencesRideInProgressStore
import app.caroule.ride.model.RideEvent
import app.caroule.ride.model.RideStatus
import app.caroule.ride.port.AltitudeProvider
import app.caroule.ride.port.RideApi
import app.caroule.ride.port.RideInProgressStore
import app.caroule.ride.port.TrackPointPacketQueue
import app.caroule.ride.service.TrackPointPacketSender
import app.caroule.ride.service.TrackPointSendSchedule
import app.caroule.ride.usecase.RecordTrackPointUseCase
import app.caroule.ride.usecase.ReportRideProblemUseCase
import app.caroule.ride.usecase.ResumeRideUseCase
import app.caroule.ride.usecase.SendTrackPointsUseCase
import app.caroule.ride.usecase.StartRideUseCase
import app.caroule.ride.usecase.StopRideUseCase
import app.caroule.shared.adapter.outbound.CaRouleHttpClient
import app.caroule.update.adapter.outbound.HttpAppVersionApi
import app.caroule.update.port.AppVersionApi
import app.caroule.update.usecase.CheckForUpdateUseCase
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

    /** One client for the whole server, shared by the HTTP adapters; it adds the account's token where needed. */
    private val caRouleHttpClient by lazy {
        val okHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .addInterceptor(AccountTokenInterceptor(accountStore))
            .build()
        CaRouleHttpClient(BuildConfig.SERVER_URL, okHttpClient)
    }
    private val rideApi: RideApi by lazy { HttpRideApi(caRouleHttpClient) }
    private val accountApi: AccountApi by lazy { HttpAccountApi(caRouleHttpClient) }
    private val appVersionApi: AppVersionApi by lazy { HttpAppVersionApi(caRouleHttpClient) }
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

    private val trackPointPacketSender by lazy { TrackPointPacketSender(rideApi, trackPointPacketQueue, rideInProgressStore) }

    val startRideUseCase by lazy {
        StartRideUseCase(
            rideApi,
            trackPointPacketQueue,
            rideInProgressStore,
            SharedPreferencesLastRideTypeStore(this),
            mutableRideStatusFlow,
            rideEventFlow,
            rideMutex,
        )
    }
    val resumeRideUseCase by lazy { ResumeRideUseCase(trackPointPacketQueue, rideInProgressStore, mutableRideStatusFlow, rideEventFlow) }
    val recordTrackPointUseCase by lazy { RecordTrackPointUseCase(rideInProgressStore, altitudeProvider, mutableRideStatusFlow) }
    val sendTrackPointsUseCase by lazy {
        SendTrackPointsUseCase(trackPointPacketSender, trackPointPacketQueue, mutableRideStatusFlow, rideEventFlow, rideMutex)
    }
    val stopRideUseCase by lazy { StopRideUseCase(rideApi, rideInProgressStore, trackPointPacketSender, mutableRideStatusFlow, rideEventFlow, rideMutex) }
    val reportRideProblemUseCase by lazy { ReportRideProblemUseCase(mutableRideStatusFlow) }
    val checkSignInUseCase by lazy { CheckSignInUseCase(accountApi, accountStore, rideStatusFlow) }
    val checkForUpdateUseCase by lazy { CheckForUpdateUseCase(appVersionApi, BuildConfig.VERSION_CODE) }
    val signInWithGoogleUseCase by lazy { SignInWithGoogleUseCase(accountApi, accountStore, mutableRideStatusFlow) }

    /** The contacts that may be notified at start, published by the use cases that change them. */
    private val mutableContactListFlow by lazy { MutableStateFlow(contactStore.list()) }

    /** Observed by the home screen. */
    val contactListFlow: StateFlow<List<Contact>> by lazy { mutableContactListFlow.asStateFlow() }

    val addContactUseCase by lazy { AddContactUseCase(contactStore, mutableContactListFlow) }
    val removeContactUseCase by lazy { RemoveContactUseCase(contactStore, mutableContactListFlow) }

    /** Sends the SMS at start; the ride's foreground service drives it, the ride screen observes it. */
    val notifyContactsAtStartUseCase by lazy { NotifyContactsAtStartUseCase(contactStore, AndroidSmsSender(this)) }
}
