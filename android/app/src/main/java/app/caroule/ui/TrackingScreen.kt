package app.caroule.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.caroule.R
import app.caroule.adapter.android.TrackingService
import app.caroule.domain.model.TrackingProblem
import app.caroule.domain.model.TrackingStatus
import app.caroule.domain.model.TrackingStatus.Phase
import java.text.DateFormat
import kotlinx.coroutines.flow.StateFlow
import java.util.Date

/** Start/stop the ride (US1, US3) and share the tracking link (US5). */
@Composable
fun TrackingScreen(
    status: StateFlow<TrackingStatus>,
    onPermissionDenied: () -> Unit,
    onEditSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val status by status.collectAsStateWithLifecycle()

    val permissions = buildList {
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }
    val requestPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted[Manifest.permission.ACCESS_FINE_LOCATION] == true) TrackingService.start(context)
        else onPermissionDenied()
    }

    Column(
        modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineMedium)

        when (status.phase) {
            Phase.IDLE -> Button(
                onClick = {
                    if (hasLocationPermission(context)) TrackingService.start(context)
                    else requestPermissions.launch(permissions.toTypedArray())
                },
                modifier = Modifier.fillMaxWidth().height(96.dp),
            ) { Text(stringResource(R.string.tracking_start), style = MaterialTheme.typography.headlineSmall) }

            Phase.STARTING -> Text(stringResource(R.string.tracking_starting))

            Phase.TRACKING -> Button(
                onClick = { TrackingService.stop(context) },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth().height(96.dp),
            ) { Text(stringResource(R.string.tracking_stop), style = MaterialTheme.typography.headlineSmall) }

            Phase.STOPPING -> Text(stringResource(R.string.tracking_stopping))
        }

        if (status.phase == Phase.TRACKING) {
            Text(pluralStringResource(R.plurals.tracking_points_recorded, status.pointsSinceStart, status.pointsSinceStart))
            if (status.pendingTrackPointPackets > 0) {
                Text(pluralStringResource(R.plurals.tracking_track_point_packets_waiting, status.pendingTrackPointPackets, status.pendingTrackPointPackets))
            }
            status.lastSentAt?.let { Text(stringResource(R.string.tracking_last_sent_at, DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it)))) }
        }

        status.problem?.let { Text(it.text(), color = MaterialTheme.colorScheme.error) }

        status.shareUrl?.takeIf { status.phase != Phase.IDLE }?.let { url ->
            OutlinedButton(onClick = { shareLink(context, url) }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.tracking_share_link))
            }
        }

        if (status.phase == Phase.IDLE) {
            TextButton(onClick = onEditSettings) { Text(stringResource(R.string.tracking_settings_button)) }
        }
    }
}

@Composable
private fun TrackingProblem.text(): String = when (this) {
    is TrackingProblem.StartFailed -> stringResource(R.string.tracking_problem_start_failed, cause.orEmpty())
    is TrackingProblem.SendFailed -> stringResource(R.string.tracking_problem_send_failed, cause.orEmpty())
    is TrackingProblem.StopFailed -> stringResource(R.string.tracking_problem_stop_failed, cause.orEmpty())
    TrackingProblem.LocationPermissionMissing -> stringResource(R.string.tracking_problem_location_permission)
}

private fun hasLocationPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

private fun shareLink(context: Context, url: String) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, context.getString(R.string.tracking_share_message, url))
    context.startActivity(Intent.createChooser(send, context.getString(R.string.tracking_share_link)))
}
