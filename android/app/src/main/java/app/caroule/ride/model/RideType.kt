package app.caroule.ride.model

/**
 * What the cyclist is doing (US16). It only sets how often the GPS measures a position, so that the points are far
 * enough apart for the GPS noise and close enough for the corners; everything else is the same for every type.
 */
enum class RideType(val measurementIntervalMs: Long) {
    CYCLING(2_000),
    RUNNING(3_000),
    WALKING(5_000),
}
