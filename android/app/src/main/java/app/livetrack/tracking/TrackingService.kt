package app.livetrack.tracking

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.livetrack.LiveTrackApp
import app.livetrack.R
import app.livetrack.tracking.TrackingStatus.Phase
import app.livetrack.ui.MainActivity
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service that tracks the ride (US1–US3): requests GPS updates, and every
 * [BATCH_INTERVAL_MS] queues the new points as a batch and sends the queue to the server.
 */
class TrackingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val locationClient by lazy { LocationServices.getFusedLocationProviderClient(this) }

    private var engine: TrackingEngine? = null
    private var tickJob: Job? = null

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val engine = engine ?: return
            result.locations.forEach { engine.addPoint(it.toPoint()) }
            TrackingState.update { it.copy(pointsSinceStart = it.pointsSinceStart + result.locations.size) }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> start()
            ACTION_STOP -> stop()
            // Restarted by the system after the process was killed: resume the ride in progress, if any.
            else -> resume()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        locationClient.removeLocationUpdates(locationCallback)
        scope.cancel()
        super.onDestroy()
    }

    private fun start() {
        if (TrackingState.status.value.phase != Phase.IDLE) return
        goForeground(getString(R.string.notification_starting))
        TrackingState.update { TrackingStatus(phase = Phase.STARTING) }

        val engine = (application as LiveTrackApp).engine()
        if (engine == null) return fail("The app is not configured")

        scope.launch {
            try {
                val session = engine.start()
                track(engine, session)
            } catch (e: IOException) {
                Log.w(TAG, "Cannot start session", e)
                fail("Cannot start the ride: ${e.message}")
            }
        }
    }

    private fun resume() {
        val engine = (application as LiveTrackApp).engine()
        val session = engine?.session
        if (engine == null || session == null) {
            stopSelf()
            return
        }
        goForeground(getString(R.string.notification_title))
        track(engine, session)
    }

    private fun track(engine: TrackingEngine, session: ActiveSession) {
        this.engine = engine
        TrackingState.update {
            it.copy(phase = Phase.TRACKING, shareUrl = session.shareUrl, pendingBatches = engine.pendingBatches, error = null)
        }
        updateNotification()

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, LOCATION_INTERVAL_MS)
            .setMinUpdateIntervalMillis(LOCATION_MIN_INTERVAL_MS)
            .build()
        try {
            locationClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
        } catch (e: SecurityException) {
            Log.w(TAG, "Location permission missing", e)
            TrackingState.update { it.copy(error = "Location permission missing") }
        }

        tickJob = scope.launch {
            while (isActive) {
                delay(BATCH_INTERVAL_MS)
                report(engine.tick())
            }
        }
    }

    private fun stop() {
        val engine = engine
        if (engine == null || TrackingState.status.value.phase != Phase.TRACKING) return
        TrackingState.update { it.copy(phase = Phase.STOPPING) }
        locationClient.removeLocationUpdates(locationCallback)
        tickJob?.cancel()

        scope.launch {
            val result = engine.stop()
            this@TrackingService.engine = null
            TrackingState.update {
                TrackingStatus(
                    shareUrl = it.shareUrl,
                    error = (result as? FlushResult.Failed)?.let { f -> "Ride stopped, but the server could not be reached: ${f.error.message}" },
                )
            }
            ServiceCompat.stopForeground(this@TrackingService, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun report(result: FlushResult) {
        val pending = engine?.pendingBatches ?: 0
        TrackingState.update {
            when (result) {
                FlushResult.Done -> it.copy(pendingBatches = pending, lastSentAt = System.currentTimeMillis(), error = null)
                is FlushResult.Failed -> it.copy(pendingBatches = pending, error = "Not sent yet: ${result.error.message}")
            }
        }
        updateNotification()
    }

    private fun fail(message: String) {
        TrackingState.update { TrackingStatus(error = message) }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // --- Notification ----------------------------------------------------------------------

    private fun goForeground(text: String) {
        createChannel()
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(text), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
    }

    private fun updateNotification() {
        val status = TrackingState.status.value
        val text = buildString {
            append("${status.pointsSinceStart} points")
            if (status.pendingBatches > 0) append(" · ${status.pendingBatches} batches waiting for network")
        }
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(text))
    }

    private fun notification(text: String): Notification {
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, TrackingService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(text)
            .setContentIntent(openApp)
            .addAction(0, getString(R.string.notification_stop), stop)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun createChannel() {
        val channel = NotificationChannel(CHANNEL_ID, getString(R.string.notification_channel), NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        private const val TAG = "TrackingService"
        private const val ACTION_START = "app.livetrack.START"
        private const val ACTION_STOP = "app.livetrack.STOP"
        private const val CHANNEL_ID = "tracking"
        private const val NOTIFICATION_ID = 1

        const val LOCATION_INTERVAL_MS = 3_000L
        const val LOCATION_MIN_INTERVAL_MS = 2_000L
        const val BATCH_INTERVAL_MS = 30_000L

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, TrackingService::class.java).setAction(ACTION_START))
        }

        fun stop(context: Context) {
            context.startService(Intent(context, TrackingService::class.java).setAction(ACTION_STOP))
        }
    }
}

private fun Location.toPoint() = Point(
    timestamp = time,
    lat = latitude,
    lon = longitude,
    accuracy = if (hasAccuracy()) accuracy.toDouble() else null,
)
