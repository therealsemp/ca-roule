package app.caroule.domain.model

import kotlinx.serialization.Serializable

/** A GPS fix (docs/api.md): [t] in ms since epoch, [acc] accuracy radius in metres, null when unknown. */
@Serializable
data class TrackPoint(val t: Long, val lat: Double, val lon: Double, val acc: Double?)
