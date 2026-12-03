package app.caroule.domain.model

/**
 * A GPS fix (docs/api.md): [t] in ms since epoch, [acc] accuracy radius in metres, null when unknown; [alt] altitude
 * in metres from the barometer (US15), null without one.
 */
data class TrackPoint(val t: Long, val lat: Double, val lon: Double, val acc: Double?, val alt: Double? = null) {
    /** This point at [altitude] (null: unknown). */
    fun atAltitude(altitude: Double?) = copy(alt = altitude)
}
