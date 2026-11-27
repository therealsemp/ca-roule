package app.livetrack.ui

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
import app.livetrack.tracking.TrackingService
import app.livetrack.tracking.TrackingState
import app.livetrack.tracking.TrackingStatus.Phase
import java.text.DateFormat
import java.util.Date

/** Start/stop the ride (US1, US3) and share the tracking link (US5). */
@Composable
fun TrackingScreen(onEditSettings: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val status by TrackingState.status.collectAsStateWithLifecycle()

    val permissions = buildList {
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
    }
    val requestPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted[Manifest.permission.ACCESS_FINE_LOCATION] == true) TrackingService.start(context)
        else TrackingState.update { it.copy(error = "Location permission is required to track the ride") }
    }

    Column(
        modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("LiveTrack", style = MaterialTheme.typography.headlineMedium)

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

        status.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }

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

private fun hasLocationPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

private fun shareLink(context: Context, url: String) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, "Follow my bike ride live: $url")
    context.startActivity(Intent.createChooser(send, "Share tracking link"))
}
