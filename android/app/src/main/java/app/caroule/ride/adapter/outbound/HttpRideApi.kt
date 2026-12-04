package app.caroule.ride.adapter.outbound

import app.caroule.ride.model.RideInProgress
import app.caroule.ride.model.RideType
import app.caroule.ride.model.TrackPoint
import app.caroule.ride.model.TrackPointPacket
import app.caroule.ride.port.RideApi
import app.caroule.ride.port.SendResult
import app.caroule.shared.adapter.outbound.CaRouleHttpClient
import app.caroule.shared.adapter.outbound.HttpException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** [RideApi] over HTTP. */
class HttpRideApi(private val caRouleHttpClient: CaRouleHttpClient) : RideApi {

    /** Body of `POST /api/rides`. */
    @Serializable
    private data class CreateRideBody(@SerialName("type") val type: String)

    /** Response of `POST /api/rides`. */
    @Serializable
    private data class CreatedRide(val id: String, val shareUrl: String, val startedAt: Long)

    /** Body of `POST /api/rides/:id/track-point-packets` (docs/api.md, short JSON names). */
    @Serializable
    private data class TrackPointPacketBody(@SerialName("p") val points: List<TrackPointBody>)

    /** A `TrackPoint` of docs/api.md; [altitude] is left out of the JSON when null (not encoded at its default). */
    @Serializable
    private data class TrackPointBody(
        @SerialName("t") val time: Long,
        @SerialName("lat") val latitude: Double,
        @SerialName("lon") val longitude: Double,
        @SerialName("acc") val accuracy: Double?,
        @SerialName("alt") val altitude: Double? = null,
    )

    override suspend fun createRide(rideType: RideType): RideInProgress {
        val body = caRouleHttpClient.jsonBody(CreateRideBody(rideType.apiName))
        return caRouleHttpClient.call("POST", "/api/rides", body) { caRouleHttpClient.decode<CreatedRide>(it) }
            .let { RideInProgress(it.id, it.shareUrl, it.startedAt, rideType) }
    }

    override suspend fun sendTrackPointPacket(rideId: String, packet: TrackPointPacket): SendResult =
        try {
            val body = caRouleHttpClient.jsonBody(TrackPointPacketBody(packet.points.map { it.toBody() }))
            caRouleHttpClient.call("POST", "/api/rides/$rideId/track-point-packets", body) {}
            SendResult.ACCEPTED
        } catch (e: HttpException) {
            when (e.status) {
                400 -> SendResult.REJECTED
                404, 409 -> SendResult.RIDE_ENDED
                else -> throw e
            }
        }

    override suspend fun stopRide(rideId: String) {
        caRouleHttpClient.call("POST", "/api/rides/$rideId/stop", caRouleHttpClient.emptyBody) {}
    }

    /** The ride types of docs/api.md. */
    private val RideType.apiName
        get() = when (this) {
            RideType.CYCLING -> "cycling"
            RideType.RUNNING -> "running"
            RideType.WALKING -> "walking"
        }

    private fun TrackPoint.toBody() = TrackPointBody(time = t, latitude = lat, longitude = lon, accuracy = acc, altitude = alt)
}
