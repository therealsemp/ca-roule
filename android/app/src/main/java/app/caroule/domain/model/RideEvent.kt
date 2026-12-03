package app.caroule.domain.model

/**
 * What happened to the ride, published by the use cases for whoever must react (the barometer, US15). Unlike
 * [RideStatus], which is the current state, an event is delivered once, to the subscribers listening at that moment.
 */
sealed interface RideEvent {
    /** Tracking begins: a ride was started, or picked up after Android restarted the app. */
    data object RideStarted : RideEvent

    /** Tracking is over: the cyclist stopped, or the server ended the ride. */
    data object RideEnded : RideEvent
}
