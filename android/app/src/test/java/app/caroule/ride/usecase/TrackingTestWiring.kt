package app.caroule.ride.usecase

import app.caroule.ride.model.RideEvent
import app.caroule.ride.model.RideInProgress
import app.caroule.ride.model.RideStatus
import app.caroule.ride.model.RideType
import app.caroule.ride.model.TrackPoint
import app.caroule.ride.model.TrackPointPacket
import app.caroule.ride.port.AltitudeProvider
import app.caroule.ride.port.LastRideTypeStore
import app.caroule.ride.port.RideApi
import app.caroule.ride.port.RideInProgressStore
import app.caroule.ride.port.SendResult
import app.caroule.ride.port.TrackPointPacketQueue
import app.caroule.ride.service.TrackPointPacketSender
import app.caroule.shared.port.TokenRejectedException
import java.io.IOException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex

/**
 * The ride use cases wired to in-memory ports, as CaRouleApp wires them to the real adapters. A new wiring on the
 * same [rideApi] and [rideInProgressStore] stands for the app after a restart.
 */
class TrackingTestWiring(
    val rideApi: FakeRideApi = FakeRideApi(),
    val rideInProgressStore: MemoryRideInProgressStore = MemoryRideInProgressStore(),
    clock: () -> Long = { 0 },
) {
    val trackPointPacketQueue = MemoryTrackPointPacketQueue()
    val altitudeProvider = FakeAltitudeProvider()
    val lastRideTypeStore = MemoryLastRideTypeStore()
    val rideStatusFlow = MutableStateFlow(RideStatus())
    /** Replays everything, so that tests read the events published so far ([rideEvents]). */
    val rideEventFlow = MutableSharedFlow<RideEvent>(replay = Int.MAX_VALUE)
    private val rideMutex = Mutex()
    private val trackPointPacketSender = TrackPointPacketSender(rideApi, trackPointPacketQueue, rideInProgressStore)

    val startRideUseCase =
        StartRideUseCase(rideApi, trackPointPacketQueue, rideInProgressStore, lastRideTypeStore, rideStatusFlow, rideEventFlow, rideMutex)
    val resumeRideUseCase = ResumeRideUseCase(trackPointPacketQueue, rideInProgressStore, rideStatusFlow, rideEventFlow)
    val recordTrackPointUseCase = RecordTrackPointUseCase(rideInProgressStore, altitudeProvider, rideStatusFlow)
    val sendTrackPointsUseCase =
        SendTrackPointsUseCase(trackPointPacketSender, trackPointPacketQueue, rideStatusFlow, rideEventFlow, rideMutex, clock)
    val stopRideUseCase = StopRideUseCase(rideApi, rideInProgressStore, trackPointPacketSender, rideStatusFlow, rideEventFlow, rideMutex)
    val reportRideProblemUseCase = ReportRideProblemUseCase(rideStatusFlow)

    val rideStatus get() = rideStatusFlow.value

    /** The ride events published so far. */
    val rideEvents get() = rideEventFlow.replayCache
}

/** An accurate point at time [t]. */
fun point(t: Long) = TrackPoint(t, 45.0, 5.0, 5.0)

class MemoryLastRideTypeStore(private var rideType: RideType? = null) : LastRideTypeStore {
    override fun load() = rideType
    override fun save(rideType: RideType) {
        this.rideType = rideType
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

class FakeRideApi : RideApi {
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

    override suspend fun createRide(rideType: RideType): RideInProgress {
        checkOnline()
        created++
        return RideInProgress("r1", "https://x/s/r1", 42, rideType)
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
