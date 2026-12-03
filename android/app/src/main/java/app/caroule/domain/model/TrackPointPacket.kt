package app.caroule.domain.model

/**
 * Points sent together to the server. A packet is identified within its ride by [t], the time of its
 * earliest point: resending the same packet is harmless.
 */
data class TrackPointPacket(val points: List<TrackPoint>) {
    init {
        require(points.isNotEmpty()) { "A packet has at least one point" }
    }

    val t: Long get() = points.minOf { it.t }
}
