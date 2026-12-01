package app.caroule.tracking

import android.content.Context
import androidx.core.content.edit

/** The ride in progress, persisted so tracking can resume if the app process is restarted. */
data class ActiveRide(val id: String, val shareUrl: String)

interface RideStore {
    fun load(): ActiveRide?
    fun save(ride: ActiveRide)
    fun clear()
}

class PrefsRideStore(context: Context) : RideStore {
    private val prefs = context.getSharedPreferences("ride", Context.MODE_PRIVATE)

    override fun load(): ActiveRide? {
        val id = prefs.getString(KEY_ID, null) ?: return null
        val shareUrl = prefs.getString(KEY_SHARE_URL, null) ?: return null
        return ActiveRide(id, shareUrl)
    }

    override fun save(ride: ActiveRide) {
        prefs.edit(commit = true) {
            putString(KEY_ID, ride.id)
            putString(KEY_SHARE_URL, ride.shareUrl)
        }
    }

    override fun clear() {
        prefs.edit(commit = true) { clear() }
    }

    private companion object {
        const val KEY_ID = "id"
        const val KEY_SHARE_URL = "share_url"
    }
}
