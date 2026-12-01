package app.caroule.adapter.storage

import android.content.Context
import androidx.core.content.edit
import app.caroule.domain.model.ActiveRide
import app.caroule.domain.port.RideStore

/** [RideStore] in SharedPreferences. */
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
