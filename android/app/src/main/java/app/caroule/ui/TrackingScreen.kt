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
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
        Text("Ça roule", style = MaterialTheme.typography.headlineMedium)

        when (status.phase) {
            Phase.IDLE -> Button(
                onClick = {
                    if (hasLocationPermission(context)) TrackingService.start(context)
                    else requestPermissions.launch(permissions.toTypedArray())
                },
                modifier = Modifier.fillMaxWidth().height(96.dp),
            ) { Text("Start ride", style = MaterialTheme.typography.headlineSmall) }

            Phase.STARTING -> Text("Starting…")

            Phase.TRACKING -> Button(
                onClick = { TrackingService.stop(context) },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth().height(96.dp),
            ) { Text("Stop ride", style = MaterialTheme.typography.headlineSmall) }

            Phase.STOPPING -> Text("Sending the last points…")
        }

        if (status.phase == Phase.TRACKING) {
            Text("${status.pointsSinceStart} points recorded")
            if (status.pendingBatches > 0) Text("${status.pendingBatches} batches waiting for network")
            status.lastSentAt?.let { Text("Last sent at ${DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(it))}") }
        }

        status.problem?.let { Text(it.text(), color = MaterialTheme.colorScheme.error) }

        status.shareUrl?.takeIf { status.phase != Phase.IDLE }?.let { url ->
            OutlinedButton(onClick = { shareLink(context, url) }, modifier = Modifier.fillMaxWidth()) {
                Text("Share tracking link")
            }
        }

        if (status.phase == Phase.IDLE) {
            TextButton(onClick = onEditSettings) { Text("Settings") }
        }
    }
}

private fun TrackingProblem.text(): String = when (this) {
    is TrackingProblem.StartFailed -> "Cannot start the ride: $cause"
    is TrackingProblem.SendFailed -> "Not sent yet: $cause"
    is TrackingProblem.StopFailed -> "Ride stopped, but the server could not be reached: $cause"
    TrackingProblem.LocationPermissionMissing -> "Location permission is required to track the ride"
}

private fun hasLocationPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

private fun shareLink(context: Context, url: String) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, "Follow my bike ride live: $url")
    context.startActivity(Intent.createChooser(send, "Share tracking link"))
}
