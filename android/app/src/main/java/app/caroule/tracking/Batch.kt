package app.caroule.tracking

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A GPS fix (docs/api.md): [t] in ms since epoch, [acc] accuracy radius in metres, null when unknown. */
@Serializable
data class TrackPoint(val t: Long, val lat: Double, val lon: Double, val acc: Double?)

/**
 * Points sent together to `POST /api/rides/:id/batches`. A batch is identified within its ride by
 * [t], the time of its earliest point: resending the same batch is harmless.
 */
@Serializable
data class Batch(val points: List<TrackPoint>) {
    init {
        require(points.isNotEmpty()) { "A batch has at least one point" }
    }

    val t: Long get() = points.minOf { it.t }

    /** JSON body: `{"points": [{"t": …, "lat": …, "lon": …, "acc": …|null}, …]}`. */
    fun toJson(): String = Json.encodeToString(this)

    companion object {
        fun fromJson(text: String): Batch = Json.decodeFromString(text)
    }
}
