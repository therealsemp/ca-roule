package app.caroule.ride.port

import app.caroule.ride.model.RideType

/** The type of the last ride started, preselected for the next one (US16). */
interface LastRideTypeStore {
    /** Null before the first ride. */
    fun load(): RideType?
    fun save(rideType: RideType)
}
