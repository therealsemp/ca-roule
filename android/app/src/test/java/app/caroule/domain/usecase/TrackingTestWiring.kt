package app.caroule.domain.usecase

import app.caroule.domain.model.Account
import app.caroule.domain.model.AppVersion
import app.caroule.domain.model.RideEvent
import app.caroule.domain.model.RideInProgress
import app.caroule.domain.model.TrackPoint
import app.caroule.domain.model.TrackPointPacket
import app.caroule.domain.model.RideStatus
import app.caroule.domain.model.User
import app.caroule.domain.port.AccountStore
import app.caroule.domain.port.AltitudeProvider
import app.caroule.domain.port.RideInProgressStore
import app.caroule.domain.port.CaRouleApi
import app.caroule.domain.port.SendResult
import app.caroule.domain.port.TokenRejectedException
import app.caroule.domain.port.UnknownEmailException
import app.caroule.domain.port.TrackPointPacketQueue
import app.caroule.domain.service.TrackPointPacketSender
import java.io.IOException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex

/**
 * The use cases wired to in-memory ports, as CaRouleApp wires them to the real adapters. A new wiring on the same
 * [caRouleApi], [rideInProgressStore] and [accountStore] stands for the app after a restart.
 */
class TrackingTestWiring(
    val caRouleApi: FakeCaRouleApi = FakeCaRouleApi(),
    val rideInProgressStore: MemoryRideInProgressStore = MemoryRideInProgressStore(),
    val accountStore: MemoryAccountStore = MemoryAccountStore(),
    clock: () -> Long = { 0 },
) {
    val trackPointPacketQueue = MemoryTrackPointPacketQueue()
    val altitudeProvider = FakeAltitudeProvider()
    val rideStatusFlow = MutableStateFlow(RideStatus())
    /** Replays everything, so that tests read the events published so far ([rideEvents]). */
    val rideEventFlow = MutableSharedFlow<RideEvent>(replay = Int.MAX_VALUE)
    private val rideMutex = Mutex()
    private val trackPointPacketSender = TrackPointPacketSender(caRouleApi, trackPointPacketQueue, rideInProgressStore)

    val startRideUseCase =
        StartRideUseCase(caRouleApi, trackPointPacketQueue, rideInProgressStore, rideStatusFlow, rideEventFlow, rideMutex)
    val resumeRideUseCase = ResumeRideUseCase(trackPointPacketQueue, rideInProgressStore, rideStatusFlow, rideEventFlow)
    val recordTrackPointUseCase = RecordTrackPointUseCase(rideInProgressStore, altitudeProvider, rideStatusFlow)
    val sendTrackPointsUseCase =
        SendTrackPointsUseCase(trackPointPacketSender, trackPointPacketQueue, rideStatusFlow, rideEventFlow, rideMutex, clock)
    val stopRideUseCase = StopRideUseCase(caRouleApi, rideInProgressStore, trackPointPacketSender, rideStatusFlow, rideEventFlow, rideMutex)
    val reportRideProblemUseCase = ReportRideProblemUseCase(rideStatusFlow)

    val checkSignInUseCase = CheckSignInUseCase(caRouleApi, accountStore, rideStatusFlow)
    val signInWithGoogleUseCase = SignInWithGoogleUseCase(caRouleApi, accountStore, rideStatusFlow)

    val rideStatus get() = rideStatusFlow.value

    /** The ride events published so far. */
    val rideEvents get() = rideEventFlow.replayCache
}

/** An accurate point at time [t]. */
fun point(t: Long) = TrackPoint(t, 45.0, 5.0, 5.0)

class FakeCaRouleApi : CaRouleApi {
    var online = true
    var tokenValid = true
    /** The Google addresses the admin declared; the fake Google ID token is the address itself. */
    var declaredEmails = setOf("test@example.com")
    var meCalls = 0
    var reject = false
    var rideEnded = false
    var sendAttempts = 0
    var created = 0
    val sent = mutableListOf<TrackPointPacket>()
    val sentTo = mutableSetOf<String>()
    val stopped = mutableListOf<String>()
    /** The version of the app published by the server (US19); null: none. */
    var publishedAppVersion: AppVersion? = null

    fun sentTimes() = sent.map { packet -> packet.points.map { it.t } }

    private fun checkOnline() {
        if (!online) throw IOException("offline")
        if (!tokenValid) throw TokenRejectedException("HTTP 401: unauthorized")
    }

    override suspend fun signInWithGoogle(googleIdToken: String): Account {
        if (!online) throw IOException("offline")
        if (googleIdToken !in declaredEmails) throw UnknownEmailException("HTTP 403: unknown_email")
        tokenValid = true
        return Account("token-of-$googleIdToken", User(1, googleIdToken, "Test"))
    }

    override suspend fun me(): User {
        meCalls++
        checkOnline()
        return User(1, "test@example.com", "Test")
    }

    override suspend fun createRide(): RideInProgress {
        checkOnline()
        created++
        return RideInProgress("r1", "https://x/s/r1", 42)
    }

    override suspend fun sendTrackPointPacket(rideId: String, packet: TrackPointPacket): SendResult {
        sendAttempts++
        checkOnline()
        if (reject) return SendResult.REJECTED
        if (rideEnded) return SendResult.RIDE_ENDED
        sent += packet
        sentTo += rideId
        return SendResult.ACCEPTED
    }

    override suspend fun stopRide(rideId: String) {
        checkOnline()
        stopped += rideId
    }

    override suspend fun latestAppVersion(): AppVersion? {
        if (!online) throw IOException("offline")
        return publishedAppVersion
    }
}

class MemoryRideInProgressStore(private var rideInProgress: RideInProgress? = null) : RideInProgressStore {
    private val points = mutableListOf<TrackPoint>()
    override fun load() = rideInProgress
    override fun save(rideInProgress: RideInProgress) {
        this.rideInProgress = rideInProgress
    }
    override fun addPoint(point: TrackPoint) {
        points += point
    }
    override fun takePoints() = points.toList().also { points.clear() }
    override fun clear() {
        rideInProgress = null
        points.clear()
    }
}

class MemoryTrackPointPacketQueue : TrackPointPacketQueue {
    private val packets = sortedMapOf<Long, TrackPointPacket>()
    override fun add(packet: TrackPointPacket) {
        packets[packet.t] = packet
    }
    override fun oldest() = packets.values.firstOrNull()
    override fun remove(packet: TrackPointPacket) {
        packets.remove(packet.t)
    }
    override fun size() = packets.size
    override fun clear() = packets.clear()
}

/** A phone whose altitude is [altitude]; null stands for a phone without a barometer. */
class FakeAltitudeProvider(var altitude: Double? = null) : AltitudeProvider {
    override fun currentAltitude() = altitude
}

class MemoryAccountStore(private var account: Account? = null) : AccountStore {
    override fun load() = account
    override fun save(account: Account) {
        this.account = account
    }
    override fun clear() {
        account = null
    }
}
