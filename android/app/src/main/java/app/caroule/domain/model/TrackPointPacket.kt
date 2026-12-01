package app.caroule.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Points sent together to the server. A packet is identified within its ride by [t], the time of its
 * earliest point: resending the same packet is harmless.
 */
@Serializable
data class TrackPointPacket(@SerialName("p") val points: List<TrackPoint>) {
    init {
        require(points.isNotEmpty()) { "A packet has at least one point" }
    }

    val t: Long get() = points.minOf { it.t }
}
