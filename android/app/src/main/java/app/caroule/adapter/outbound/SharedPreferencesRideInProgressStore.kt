package app.caroule.adapter.outbound

import android.content.Context
import androidx.core.content.edit
import app.caroule.domain.model.RideInProgress
import app.caroule.domain.model.TrackPoint
import app.caroule.domain.port.RideInProgressStore

/**
 * [RideInProgressStore]: the ride in SharedPreferences, the points not yet in a packet in memory (a single instance
 * is created, by CaRouleApp).
 */
class SharedPreferencesRideInProgressStore(context: Context) : RideInProgressStore {
    private val sharedPreferences = context.getSharedPreferences("ride", Context.MODE_PRIVATE)
    private val points = mutableListOf<TrackPoint>()

    override fun load(): RideInProgress? {
        val id = sharedPreferences.getString(KEY_ID, null) ?: return null
        val shareUrl = sharedPreferences.getString(KEY_SHARE_URL, null) ?: return null
        val startedAt = sharedPreferences.getLong(KEY_STARTED_AT, -1).takeIf { it >= 0 } ?: return null
        return RideInProgress(id, shareUrl, startedAt, sharedPreferences.getBoolean(KEY_ACCURATE_POINT_RECEIVED, false))
    }

    override fun save(rideInProgress: RideInProgress) {
        sharedPreferences.edit(commit = true) {
            putString(KEY_ID, rideInProgress.id)
            putString(KEY_SHARE_URL, rideInProgress.shareUrl)
            putLong(KEY_STARTED_AT, rideInProgress.startedAt)
            putBoolean(KEY_ACCURATE_POINT_RECEIVED, rideInProgress.accuratePointReceived)
        }
    }

    override fun addPoint(point: TrackPoint) {
        synchronized(points) { points.add(point) }
    }

    override fun takePoints(): List<TrackPoint> = synchronized(points) { points.toList().also { points.clear() } }

    override fun clear() {
        synchronized(points) { points.clear() }
        sharedPreferences.edit(commit = true) { clear() }
    }

    private companion object {
        const val KEY_ID = "id"
        const val KEY_SHARE_URL = "share_url"
        const val KEY_STARTED_AT = "started_at"
        const val KEY_ACCURATE_POINT_RECEIVED = "accurate_point_received"
    }
}
