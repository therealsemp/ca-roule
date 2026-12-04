package app.caroule.ride.adapter.inbound

import android.content.Context
import android.location.Location
import android.os.Looper
import android.util.Log
import app.caroule.ride.model.RideEvent
import app.caroule.ride.model.RideProblem
import app.caroule.ride.model.RideType
import app.caroule.ride.model.TrackPoint
import app.caroule.ride.usecase.RecordTrackPointUseCase
import app.caroule.ride.usecase.ReportRideProblemUseCase
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch

/**
 * Listens to the GPS during rides, from [RideEvent.RideStarted] to [RideEvent.RideEnded] (received from
 * [rideEventFlow] in [scope]), and records each position (US1). It must be created before the first ride starts, so
 * as not to miss the event. The positions come from Google's fused location provider, which combines the GPS with
 * Wi-Fi, the mobile network and the motion sensors.
 */
class GpsListener(
    context: Context,
    rideEventFlow: SharedFlow<RideEvent>,
    scope: CoroutineScope,
    private val recordTrackPointUseCase: RecordTrackPointUseCase,
    private val reportRideProblemUseCase: ReportRideProblemUseCase,
) {
    private val locationClient by lazy { LocationServices.getFusedLocationProviderClient(context) }

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.locations.forEach { recordTrackPointUseCase.record(it.toPoint()) }
        }
    }

    init {
        scope.launch {
            rideEventFlow.collect { rideEvent ->
                when (rideEvent) {
                    is RideEvent.RideStarted -> listen(rideEvent.rideType)
                    RideEvent.RideEnded -> locationClient.removeLocationUpdates(locationCallback)
                }
            }
        }
    }

    /** One position every [RideType.measurementIntervalMs], always in high accuracy (US16). */
    private fun listen(rideType: RideType) {
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, rideType.measurementIntervalMs)
            .setMinUpdateIntervalMillis(rideType.measurementIntervalMs)
            .build()
        try {
            locationClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
        } catch (e: SecurityException) {
            Log.w(TAG, "Location permission missing", e)
            reportRideProblemUseCase.report(RideProblem.LocationPermissionMissing)
        }
    }

    private companion object {
        const val TAG = "GpsListener"
    }
}

private fun Location.toPoint() = TrackPoint(
    t = time,
    lat = latitude,
    lon = longitude,
    acc = if (hasAccuracy()) accuracy.toDouble() else null,
)
