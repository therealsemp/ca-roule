package app.caroule.adapter.inbound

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
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.caroule.CaRouleApp
import app.caroule.R
import app.caroule.domain.service.FlushResult
import app.caroule.domain.model.TrackPoint
import app.caroule.domain.model.RideProblem
import app.caroule.domain.model.RideStatus
import app.caroule.domain.model.RideStatus.Phase
import app.caroule.ui.MainActivity
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground service that keeps tracking alive with the screen off (US1–US3), the entry point that drives the
 * tracking use cases: it records the GPS updates, and every [TRACK_POINT_PACKET_INTERVAL_MS] sends the new points.
 * All the tracking state lives in the domain (the use cases and the ride status they publish); this class only wires
 * Android to it.
 */
class TrackingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val locationClient by lazy { LocationServices.getFusedLocationProviderClient(this) }
    private val caRouleApp: CaRouleApp get() = application as CaRouleApp
    private var tickJob: Job? = null

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.locations.forEach { location ->
                // The first accurate point is sent at once (US17); the others wait for the next tick.
                if (caRouleApp.recordTrackPointUseCase.record(location.toPoint())) {
                    scope.launch {
                        caRouleApp.sendTrackPointsUseCase.send()
                        updateNotification()
                    }
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> start(intent.getStringArrayListExtra(EXTRA_CONTACT_IDS).orEmpty())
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

    /** Starts the ride, then tells the contacts chosen on the home screen (US20). */
    private fun start(contactIds: List<String>) {
        if (caRouleApp.rideStatusFlow.value.phase != Phase.IDLE) return
        goForeground(getString(R.string.notification_starting))
        scope.launch {
            val rideInProgress = caRouleApp.startRideUseCase.start() ?: return@launch quit()
            track()
            caRouleApp.notifyContactsAtStartUseCase.notify(contactIds, getString(R.string.sms_ride_started, rideInProgress.shareUrl))
        }
    }

    private fun resume() {
        if (caRouleApp.resumeRideUseCase.resume() == null) return quit()
        goForeground(getString(R.string.notification_title))
        track()
    }

    private fun track() {
        updateNotification()
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, LOCATION_INTERVAL_MS)
            .setMinUpdateIntervalMillis(LOCATION_MIN_INTERVAL_MS)
            .build()
        try {
            locationClient.requestLocationUpdates(request, locationCallback, Looper.getMainLooper())
        } catch (e: SecurityException) {
            Log.w(TAG, "Location permission missing", e)
            caRouleApp.reportRideProblemUseCase.report(RideProblem.LocationPermissionMissing)
        }

        tickJob = scope.launch {
            launch {
                // Keeps the age of the last send in the notification current between two sends.
                while (isActive) {
                    delay(NOTIFICATION_REFRESH_MS)
                    updateNotification()
                }
            }
            while (isActive) {
                delay(TRACK_POINT_PACKET_INTERVAL_MS)
                if (caRouleApp.sendTrackPointsUseCase.send() == FlushResult.RideEnded) return@launch endedByServer()
                updateNotification()
            }
        }
    }

    private fun stop() {
        if (caRouleApp.rideStatusFlow.value.phase != Phase.TRACKING) return
        locationClient.removeLocationUpdates(locationCallback)
        tickJob?.cancel()
        scope.launch {
            caRouleApp.stopRideUseCase.stop()
            quit()
        }
    }

    /** The server has ended the ride (e.g. forgotten for 12 h, US10): tracking stops as after a normal stop. */
    private fun endedByServer() {
        locationClient.removeLocationUpdates(locationCallback)
        tickJob?.cancel()
        quit()
    }

    private fun quit() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // --- Notification ----------------------------------------------------------------------

    private fun goForeground(text: String) {
        createChannel()
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(text), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
    }

    private fun updateNotification() {
        val text = notificationText(this, caRouleApp.rideStatusFlow.value, System.currentTimeMillis())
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
        // Default importance so the icon shows in the status bar (Android hides the icons of low-importance,
        // "silent" notifications), but no sound, no vibration, no pop-up (that needs high importance), and no dot
        // on the launcher icon.
        val channel = NotificationChannel(CHANNEL_ID, getString(R.string.notification_channel), NotificationManager.IMPORTANCE_DEFAULT)
        channel.setSound(null, null)
        channel.enableVibration(false)
        channel.setShowBadge(false)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    companion object {
        private const val TAG = "TrackingService"
        internal const val ACTION_START = "app.caroule.START"
        internal const val ACTION_STOP = "app.caroule.STOP"
        private const val EXTRA_CONTACT_IDS = "contact_ids"
        // A channel's importance cannot be raised once created: a new id applies the settings above.
        private const val CHANNEL_ID = "ride_tracking"
        private const val NOTIFICATION_ID = 1

        const val LOCATION_INTERVAL_MS = 2_000L
        const val LOCATION_MIN_INTERVAL_MS = 2_000L
        const val TRACK_POINT_PACKET_INTERVAL_MS = 30_000L
        private const val NOTIFICATION_REFRESH_MS = 10_000L

        /** Starts a ride and sends the SMS to the contacts [contactIds]. */
        fun start(context: Context, contactIds: List<String>) {
            val intent = Intent(context, TrackingService::class.java)
                .setAction(ACTION_START)
                .putStringArrayListExtra(EXTRA_CONTACT_IDS, ArrayList(contactIds))
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, TrackingService::class.java).setAction(ACTION_STOP))
        }
    }
}

private fun Location.toPoint() = TrackPoint(
    t = time,
    lat = latitude,
    lon = longitude,
    acc = if (hasAccuracy()) accuracy.toDouble() else null,
)

/**
 * Text of the ride notification: start time and age of the last successful send, which tells that all is well
 * and up to date; then the problem, if any.
 */
internal fun notificationText(context: Context, status: RideStatus, now: Long): String = buildString {
    status.rideInProgress?.startedAt?.let {
        val time = Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("H 'h' mm"))
        append(context.getString(R.string.notification_started_at, time))
        append(" · ")
    }
    val sentAt = status.lastSentAt
    if (sentAt == null) {
        append(context.getString(R.string.notification_not_sent_yet))
    } else {
        val seconds = ((now - sentAt) / 1000).coerceAtLeast(0)
        val age = if (seconds < 60) context.getString(R.string.notification_age_s, seconds)
        else context.getString(R.string.notification_age_min, seconds / 60)
        append(context.getString(R.string.notification_sent, age))
    }
    if (status.problem == RideProblem.TokenRejected) {
        append(" · ")
        append(context.getString(R.string.notification_token_rejected))
    } else if (status.pendingTrackPointPackets > 0) {
        val pending = status.pendingTrackPointPackets
        append(" · ")
        append(context.resources.getQuantityString(R.plurals.notification_track_point_packets_waiting, pending, pending))
    }
}
