package app.caroule.ride.adapter.outbound

import android.content.Context
import androidx.core.content.edit
import app.caroule.ride.model.RideType
import app.caroule.ride.port.LastRideTypeStore

/** [LastRideTypeStore] in SharedPreferences, apart from the ride in progress, which is cleared at its end. */
class SharedPreferencesLastRideTypeStore(context: Context) : LastRideTypeStore {
    private val sharedPreferences = context.getSharedPreferences("last_ride_type", Context.MODE_PRIVATE)

    override fun load(): RideType? = sharedPreferences.getString(KEY_TYPE, null)?.let { rideTypeFromStoredName(it) }

    override fun save(rideType: RideType) {
        sharedPreferences.edit { putString(KEY_TYPE, rideType.storedName) }
    }

    private companion object {
        const val KEY_TYPE = "type"
    }
}

/** The stored name of each type, so that renaming the enum never loses the stored value. */
private val RideType.storedName
    get() = when (this) {
        RideType.CYCLING -> "cycling"
        RideType.RUNNING -> "running"
        RideType.WALKING -> "walking"
    }

/** Null for an unknown name. */
private fun rideTypeFromStoredName(name: String) = RideType.entries.firstOrNull { it.storedName == name }
