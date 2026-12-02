package app.caroule.domain.usecase

import app.caroule.domain.model.RideInProgress
import app.caroule.domain.model.ServerSettings
import app.caroule.domain.model.TrackPoint
import app.caroule.domain.model.TrackPointPacket
import app.caroule.domain.model.RideStatus
import app.caroule.domain.model.User
import app.caroule.domain.port.RideInProgressStore
import app.caroule.domain.port.CaRouleApi
import app.caroule.domain.port.SendResult
import app.caroule.domain.port.SettingsStore
import app.caroule.domain.port.TokenRejectedException
import app.caroule.domain.port.TrackPointPacketQueue
import app.caroule.domain.service.TrackPointPacketSender
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex

/**
 * The ride use cases wired to in-memory ports, as CaRouleApp wires them to the real adapters. A new wiring on the
 * same [caRouleApi], [rideInProgressStore] and [settingsStore] stands for the app after a restart.
 */
class TrackingTestWiring(
    val caRouleApi: FakeCaRouleApi = FakeCaRouleApi(),
    val rideInProgressStore: MemoryRideInProgressStore = MemoryRideInProgressStore(),
    val settingsStore: MemorySettingsStore = MemorySettingsStore(),
    clock: () -> Long = { 0 },
) {
    val trackPointPacketQueue = MemoryTrackPointPacketQueue()
    val rideStatusFlow = MutableStateFlow(RideStatus())
    private val rideMutex = Mutex()
    private val trackPointPacketSender = TrackPointPacketSender(caRouleApi, trackPointPacketQueue, rideInProgressStore)

    val startRideUseCase =
        StartRideUseCase(caRouleApi, trackPointPacketQueue, rideInProgressStore, settingsStore, rideStatusFlow, rideMutex)
    val resumeRideUseCase = ResumeRideUseCase(trackPointPacketQueue, rideInProgressStore, rideStatusFlow)
    val recordTrackPointUseCase = RecordTrackPointUseCase(rideInProgressStore, rideStatusFlow)
    val sendTrackPointsUseCase =
        SendTrackPointsUseCase(trackPointPacketSender, trackPointPacketQueue, settingsStore, rideStatusFlow, rideMutex, clock)
    val stopRideUseCase = StopRideUseCase(caRouleApi, rideInProgressStore, trackPointPacketSender, rideStatusFlow, rideMutex)
    val reportRideProblemUseCase = ReportRideProblemUseCase(rideStatusFlow)

    /** The settings the server was asked about by [configureServerUseCase]. */
    val checkedSettings = mutableListOf<ServerSettings>()
    val configureServerUseCase = ConfigureServerUseCase(settingsStore, { checkedSettings += it; caRouleApi }, rideStatusFlow)

    val rideStatus get() = rideStatusFlow.value
}

/** An accurate point at time [t]. */
fun point(t: Long) = TrackPoint(t, 45.0, 5.0, 5.0)

class FakeCaRouleApi : CaRouleApi {
    var online = true
    var tokenValid = true
    var reject = false
    var rideEnded = false
    var sendAttempts = 0
    var created = 0
    val sent = mutableListOf<TrackPointPacket>()
    val sentTo = mutableSetOf<String>()
    val stopped = mutableListOf<String>()

    fun sentTimes() = sent.map { packet -> packet.points.map { it.t } }

    private fun checkOnline() {
        if (!online) throw IOException("offline")
        if (!tokenValid) throw TokenRejectedException("HTTP 401: unauthorized")
    }

    override suspend fun me() = User(1, "test@example.com", "Test").also { checkOnline() }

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

class MemorySettingsStore : SettingsStore {
    private var settings: ServerSettings? = null
    private var firstName: String? = null
    private var tokenRejected = false
    override fun load() = settings
    override fun loadFirstName() = firstName
    override fun save(settings: ServerSettings, firstName: String) {
        this.settings = settings
        this.firstName = firstName
        tokenRejected = false
    }
    override fun loadTokenRejected() = tokenRejected
    override fun saveTokenRejected(rejected: Boolean) {
        tokenRejected = rejected
    }
}
