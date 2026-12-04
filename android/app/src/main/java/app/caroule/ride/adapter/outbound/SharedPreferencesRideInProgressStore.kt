package app.caroule.ride.adapter.outbound

import android.content.Context
import androidx.core.content.edit
import app.caroule.ride.model.RideInProgress
import app.caroule.ride.model.RideType
import app.caroule.ride.model.TrackPoint
import app.caroule.ride.port.RideInProgressStore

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
        // A ride started before US16 has no type: it was a bike ride.
        val type = RideType.entries.firstOrNull { it.storedName == sharedPreferences.getString(KEY_TYPE, null) } ?: RideType.CYCLING
        return RideInProgress(id, shareUrl, startedAt, type, sharedPreferences.getBoolean(KEY_ACCURATE_POINT_RECEIVED, false))
    }

    override fun save(rideInProgress: RideInProgress) {
        sharedPreferences.edit(commit = true) {
            putString(KEY_ID, rideInProgress.id)
            putString(KEY_SHARE_URL, rideInProgress.shareUrl)
            putLong(KEY_STARTED_AT, rideInProgress.startedAt)
            putString(KEY_TYPE, rideInProgress.type.storedName)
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
        const val KEY_TYPE = "type"
        const val KEY_ACCURATE_POINT_RECEIVED = "accurate_point_received"
    }
}

/** The stored name of each type, so that renaming the enum never loses the stored value. */
private val RideType.storedName
    get() = when (this) {
        RideType.CYCLING -> "cycling"
        RideType.RUNNING -> "running"
        RideType.WALKING -> "walking"
    }
