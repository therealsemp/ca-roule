package app.caroule.domain.model

import kotlinx.serialization.Serializable

/**
 * Points sent together to the server. A batch is identified within its ride by [t], the time of its
 * earliest point: resending the same batch is harmless.
 */
@Serializable
data class Batch(val points: List<TrackPoint>) {
    init {
        require(points.isNotEmpty()) { "A batch has at least one point" }
    }

    val t: Long get() = points.minOf { it.t }
}
