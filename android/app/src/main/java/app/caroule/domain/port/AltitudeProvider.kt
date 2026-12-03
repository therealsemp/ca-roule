package app.caroule.domain.port

/** The phone's altitude, added to each point for the elevation gain (US15). */
interface AltitudeProvider {
    /** Altitude in metres at this instant, null if the phone cannot measure it. Only its variations are meaningful. */
    fun currentAltitude(): Double?
}
