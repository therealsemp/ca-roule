package app.caroule.domain.model

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Distance, duration and average speed of the ride so far, built point by point. Same rules as the
 * tracking page (`server/public/stats.js`): inaccurate points and impossible jumps are ignored.
 */
data class RideStats(
    val distanceM: Double = 0.0,
    /** Time of the first and last points kept, null before the first one. */
    val firstT: Long? = null,
    val lastT: Long? = null,
    private val lastKept: TrackPoint? = null,
) {
    val durationMs: Long get() = if (firstT == null || lastT == null) 0 else lastT - firstT

    /** Null until two points at different times have been kept. */
    val avgSpeedKmh: Double? get() = if (durationMs > 0) distanceM / 1000 / (durationMs / 3_600_000.0) else null

    fun add(point: TrackPoint): RideStats {
        if (point.acc != null && point.acc > MAX_ACCURACY_M) return this
        val previous = lastKept ?: return copy(firstT = point.t, lastT = point.t, lastKept = point)
        val hours = (point.t - previous.t) / 3_600_000.0
        if (hours <= 0) return this
        val meters = haversine(previous, point)
        if (meters / 1000 / hours > MAX_SPEED_KMH) return this
        return copy(distanceM = distanceM + meters, lastT = point.t, lastKept = point)
    }

    companion object {
        /** Points less accurate than this are ignored. */
        const val MAX_ACCURACY_M = 30.0

        /** A jump faster than this from the previous kept point is treated as a GPS glitch. */
        const val MAX_SPEED_KMH = 80.0

        private const val EARTH_RADIUS_M = 6_371_000.0

        /** Great-circle distance in metres. */
        fun haversine(a: TrackPoint, b: TrackPoint): Double {
            val dLat = Math.toRadians(b.lat - a.lat)
            val dLon = Math.toRadians(b.lon - a.lon)
            val h = sin(dLat / 2).let { it * it } +
                cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2).let { it * it }
            return 2 * EARTH_RADIUS_M * asin(sqrt(h))
        }
    }
}
