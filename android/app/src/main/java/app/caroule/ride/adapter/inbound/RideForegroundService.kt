package app.caroule.ride.adapter.inbound

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.caroule.CaRouleApp
import app.caroule.R
import app.caroule.ride.model.RideProblem
import app.caroule.ride.model.RideStatus
import app.caroule.ride.model.RideStatus.Phase
import app.caroule.ride.model.RideType
import app.caroule.ui.MainActivity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The Android foreground service of the ride: it keeps the app alive with the screen off (US1–US3), which Android
 * requires to receive the GPS positions in the background, and shows the ride in its notification. It starts,
 * resumes and stops the ride, and quits once the ride is over, whoever ended it. The positions are recorded through
 * [GpsListener] and sent by the domain ([app.caroule.ride.service.TrackPointSendSchedule]).
 */
class RideForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val caRouleApp: CaRouleApp get() = application as CaRouleApp

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> start(
                RideType.valueOf(intent.getStringExtra(EXTRA_RIDE_TYPE) ?: RideType.CYCLING.name),
                intent.getStringArrayListExtra(EXTRA_CONTACT_IDS).orEmpty(),
            )
            ACTION_STOP -> stop()
            // Restarted by the system after the process was killed: resume the ride in progress, if any.
            else -> resume()
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    /** Starts a ride of [rideType], then tells the contacts chosen on the home screen (US20). */
    private fun start(rideType: RideType, contactIds: List<String>) {
        if (caRouleApp.rideStatusFlow.value.phase != Phase.IDLE) return
        goForeground(getString(R.string.notification_starting))
        scope.launch {
            val rideInProgress = caRouleApp.startRideUseCase.start(rideType) ?: return@launch quit()
            showRide()
            val smsText = when (rideType) {
                RideType.CYCLING -> R.string.sms_ride_started_cycling
                RideType.RUNNING -> R.string.sms_ride_started_running
                RideType.WALKING -> R.string.sms_ride_started_walking
            }
            caRouleApp.notifyContactsAtStartUseCase.notify(contactIds, getString(smsText, rideInProgress.shareUrl))
        }
    }

    private fun resume() {
        if (caRouleApp.resumeRideUseCase.resume() == null) return quit()
        goForeground(getString(R.string.notification_title))
        showRide()
    }

    /** Shows the ride in the notification until it is over: stopped, or ended by the server (US10). */
    private fun showRide() {
        scope.launch {
            val notificationJob = launch {
                launch {
                    // Follows the ride status (a send, a problem…), and keeps the age of the last send current between two.
                    caRouleApp.rideStatusFlow
                        .map { notificationText(this@RideForegroundService, it, System.currentTimeMillis()) }
                        .distinctUntilChanged()
                        .collect(::showInNotification)
                }
                while (true) {
                    delay(NOTIFICATION_REFRESH_MS)
                    updateNotification()
                }
            }
            caRouleApp.rideStatusFlow.first { it.phase == Phase.IDLE }
            // So that the notification removed by quit() is not shown again.
            notificationJob.cancel()
            quit()
        }
    }

    private fun stop() {
        scope.launch { caRouleApp.stopRideUseCase.stop() }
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
        showInNotification(notificationText(this, caRouleApp.rideStatusFlow.value, System.currentTimeMillis()))
    }

    private fun showInNotification(text: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(text))
    }

    private fun notification(text: String): Notification {
        val openApp = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, RideForegroundService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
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
        internal const val ACTION_START = "app.caroule.START"
        internal const val ACTION_STOP = "app.caroule.STOP"
        private const val EXTRA_CONTACT_IDS = "contact_ids"
        private const val EXTRA_RIDE_TYPE = "ride_type"
        // A channel's importance cannot be raised once created: a new id applies the settings above.
        private const val CHANNEL_ID = "ride_tracking"
        private const val NOTIFICATION_ID = 1

        private const val NOTIFICATION_REFRESH_MS = 10_000L

        /** Starts a ride of [rideType] and sends the SMS to the contacts [contactIds]. */
        fun start(context: Context, rideType: RideType, contactIds: List<String>) {
            val intent = Intent(context, RideForegroundService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_RIDE_TYPE, rideType.name)
                .putStringArrayListExtra(EXTRA_CONTACT_IDS, ArrayList(contactIds))
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.startService(Intent(context, RideForegroundService::class.java).setAction(ACTION_STOP))
        }
    }
}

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
