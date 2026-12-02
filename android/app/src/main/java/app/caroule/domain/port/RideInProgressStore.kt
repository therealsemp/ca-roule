package app.caroule.domain.port

import app.caroule.domain.model.RideInProgress
import app.caroule.domain.model.TrackPoint

/**
 * Keeps the ride in progress, so tracking can resume if the app process is restarted, and the points measured
 * since the last packet. The points are kept in memory only: those not yet in a packet are lost on a restart.
 */
interface RideInProgressStore {
    fun load(): RideInProgress?
    fun save(rideInProgress: RideInProgress)

    fun addPoint(point: TrackPoint)

    /** The points not yet put in a packet, in the order they were added; the store forgets them. */
    fun takePoints(): List<TrackPoint>

    /** Forgets the ride and its points. */
    fun clear()
}
