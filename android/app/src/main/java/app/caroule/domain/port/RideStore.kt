package app.caroule.domain.port

import app.caroule.domain.model.ActiveRide

/** Keeps the ride in progress, so tracking can resume if the app process is restarted. */
interface RideStore {
    fun load(): ActiveRide?
    fun save(ride: ActiveRide)
    fun clear()
}
