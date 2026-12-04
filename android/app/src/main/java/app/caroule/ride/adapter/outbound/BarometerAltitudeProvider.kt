package app.caroule.ride.adapter.outbound

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import app.caroule.ride.model.RideEvent
import app.caroule.ride.port.AltitudeProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch

/**
 * [AltitudeProvider] from the phone's barometer (pressure sensor, no permission needed); null on phones without one.
 * The sensor is listened to during rides only: from [RideEvent.RideStarted] to [RideEvent.RideEnded], received from
 * [rideEventFlow] in [scope]. It must be created before the first ride starts, so as not to miss the event.
 */
class BarometerAltitudeProvider(context: Context, rideEventFlow: SharedFlow<RideEvent>, scope: CoroutineScope) : AltitudeProvider {

    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private val barometer: Sensor? = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE)

    @Volatile
    private var altitude: Double? = null

    private val pressureListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            // Standard atmosphere: the absolute altitude may be off with the weather, its variations are right.
            altitude = SensorManager.getAltitude(SensorManager.PRESSURE_STANDARD_ATMOSPHERE, event.values[0]).toDouble()
        }

        override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
    }

    init {
        if (barometer != null) {
            scope.launch {
                rideEventFlow.collect { rideEvent ->
                    when (rideEvent) {
                        is RideEvent.RideStarted -> sensorManager.registerListener(pressureListener, barometer, MEASURE_INTERVAL_US)
                        RideEvent.RideEnded -> {
                            sensorManager.unregisterListener(pressureListener)
                            // Not carried over to the next ride, whose first points would get an old altitude.
                            altitude = null
                        }
                    }
                }
            }
        }
    }

    // Rounded to 10 cm, more than the barometer's precision, to keep the packets short.
    override fun currentAltitude(): Double? = altitude?.let { Math.round(it * 10) / 10.0 }

    private companion object {
        /** One measure per second is plenty for points every 2 s. */
        const val MEASURE_INTERVAL_US = 1_000_000
    }
}
