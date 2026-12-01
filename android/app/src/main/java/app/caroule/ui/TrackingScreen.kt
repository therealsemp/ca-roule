package app.caroule.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.rotate as rotateDrawing
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.caroule.R
import app.caroule.adapter.android.TrackingService
import app.caroule.domain.model.TrackingProblem
import app.caroule.domain.model.TrackingStatus
import app.caroule.domain.model.TrackingStatus.Phase
import app.caroule.ui.theme.brand
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

/** Without a fix for longer than this, the GPS indicator turns yellow. */
private const val GPS_STALE_MS = 15_000L

/** Home screen (start the ride, US1) and ride screen (status, figures, stop and share, US3 and US5). */
@Composable
fun TrackingScreen(
    status: StateFlow<TrackingStatus>,
    /** The cyclist's first name for the home title, null if unknown. */
    firstName: String?,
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

    when (status.phase) {
        Phase.IDLE, Phase.STARTING -> HomeContent(
            status = status,
            firstName = firstName,
            onStart = {
                if (hasLocationPermission(context)) TrackingService.start(context)
                else requestPermissions.launch(permissions.toTypedArray())
            },
            onEditSettings = onEditSettings,
            modifier = modifier,
        )
        Phase.TRACKING, Phase.STOPPING -> RideContent(
            status = status,
            onStop = { TrackingService.stop(context) },
            onShare = { url -> shareLink(context, url) },
            modifier = modifier,
        )
    }
}

// --- Home ------------------------------------------------------------------------------------

@Composable
private fun HomeContent(
    status: TrackingStatus,
    firstName: String?,
    onStart: () -> Unit,
    onEditSettings: () -> Unit,
    modifier: Modifier,
) {
    val starting = status.phase == Phase.STARTING
    Box(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(0.45f to brand.background, 1f to brand.backgroundGlow)),
    ) {
        Hills(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(300.dp))

        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = onEditSettings, enabled = !starting) {
                    Icon(
                        painterResource(R.drawable.ic_settings),
                        contentDescription = stringResource(R.string.tracking_settings_button),
                        tint = brand.muted,
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            Image(painterResource(R.drawable.logo_mark), contentDescription = null, modifier = Modifier.size(132.dp))
            Spacer(Modifier.height(12.dp))
            if (firstName == null) {
                Text(stringResource(R.string.tracking_home_question), style = MaterialTheme.typography.displayLarge, color = brand.text)
            } else {
                Text(stringResource(R.string.tracking_home_greeting), style = MaterialTheme.typography.displayLarge, color = brand.text)
                Text(
                    stringResource(R.string.tracking_home_name, firstName),
                    style = MaterialTheme.typography.displayMedium,
                    color = brand.violetText,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(48.dp))

            status.problem?.let { ProblemCard(it) }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onStart,
                enabled = !starting,
                shape = RoundedCornerShape(30.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = brand.violet,
                    disabledContainerColor = brand.violet.copy(alpha = 0.6f),
                    disabledContentColor = Color.White,
                ),
                modifier = Modifier.fillMaxWidth().height(60.dp),
            ) {
                if (starting) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(12.dp))
                }
                Text(
                    stringResource(if (starting) R.string.tracking_starting else R.string.tracking_start),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            // The free space goes below the button, then the hills keep their own room.
            Spacer(Modifier.weight(0.6f))
            Spacer(Modifier.height(170.dp))
        }
    }
}

/** Hills against a violet glow, with a backlit cyclist on the front ridge, at the bottom of the home screen. */
@Composable
private fun Hills(modifier: Modifier) {
    val dark = brand.isDark
    val far = if (dark) Color(0xFF3A2D7A) else Color(0xFFDCD3FA)
    val middle = if (dark) Color(0xFF231B47) else Color(0xFFC4B6F5)
    val front = if (dark) Color(0xFF0E0C16) else Color(0xFF9F8AEC)
    val rider = if (dark) Color(0xFF0E0C16) else brand.text
    val light = Color(0xFF9277F0)
    val glow = brand.violet.copy(alpha = if (dark) 0.55f else 0.35f)
    val cyclist = painterResource(R.drawable.home_cyclist)

    Canvas(modifier) {
        val w = size.width
        val h = size.height
        fun hill(startY: Float, vararg curves: Float) = Path().apply {
            moveTo(0f, h * startY)
            for (i in curves.indices step 6) {
                cubicTo(w * curves[i], h * curves[i + 1], w * curves[i + 2], h * curves[i + 3], w * curves[i + 4], h * curves[i + 5])
            }
        }
        fun Path.closedAtBottom() = apply { lineTo(w, h); lineTo(0f, h); close() }

        // The light comes from behind the hills, where the cyclist rides.
        drawCircle(
            Brush.radialGradient(listOf(glow, Color.Transparent), center = Offset(w * 0.68f, h * 0.7f), radius = w * 0.75f),
            radius = w * 0.75f,
            center = Offset(w * 0.68f, h * 0.7f),
        )
        drawPath(hill(0.55f, 0.2f, 0.38f, 0.35f, 0.33f, 0.5f, 0.45f, 0.65f, 0.56f, 0.8f, 0.3f, 1f, 0.4f).closedAtBottom(), far)
        drawPath(hill(0.72f, 0.2f, 0.56f, 0.4f, 0.68f, 0.55f, 0.64f, 0.75f, 0.58f, 0.9f, 0.68f, 1f, 0.66f).closedAtBottom(), middle)
        // Front ridge, its crest at (0.68, 0.8) where the cyclist stands, lit along its edge.
        val ridge = hill(0.97f, 0.3f, 0.94f, 0.48f, 0.82f, 0.68f, 0.8f, 0.85f, 0.785f, 0.95f, 0.83f, 1f, 0.86f)
        drawPath(ridge, light.copy(alpha = 0.6f), style = Stroke(width = 1.5.dp.toPx()))
        drawPath(ridge.closedAtBottom(), front)

        val bike = Size(112.dp.toPx(), 84.dp.toPx())
        val crest = Offset(w * 0.68f, h * 0.8f + 1.dp.toPx())
        rotateDrawing(-6f, pivot = crest) {
            // Drawn twice: a violet copy shifted up-left gives the rim of light of a backlit silhouette.
            translate(crest.x - bike.width / 2 - 1.2.dp.toPx(), crest.y - bike.height - 1.2.dp.toPx()) {
                with(cyclist) { draw(bike, colorFilter = ColorFilter.tint(light.copy(alpha = 0.8f))) }
            }
            translate(crest.x - bike.width / 2, crest.y - bike.height) {
                with(cyclist) { draw(bike, colorFilter = ColorFilter.tint(rider)) }
            }
        }
    }
}

// --- Ride in progress ------------------------------------------------------------------------

@Composable
private fun RideContent(status: TrackingStatus, onStop: () -> Unit, onShare: (String) -> Unit, modifier: Modifier) {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(1_000)
            value = System.currentTimeMillis()
        }
    }
    val stopping = status.phase == Phase.STOPPING

    Column(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(0f to brand.background, 1f to brand.backgroundGlow))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(brand.green))
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.tracking_active), color = brand.green, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.weight(1f))
            val gpsOk = status.lastPointAt != null && now - status.lastPointAt < GPS_STALE_MS
            val gpsColor = if (gpsOk) brand.text else brand.yellow
            Icon(painterResource(R.drawable.ic_signal), contentDescription = null, tint = gpsColor, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.tracking_gps), color = gpsColor, style = MaterialTheme.typography.titleMedium)
        }

        Spacer(Modifier.weight(1f))
        PulseRing(Modifier.size(240.dp))
        Spacer(Modifier.height(28.dp))
        StatusPill(status, now)
        Spacer(Modifier.weight(1f))

        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
            Stat(R.drawable.ic_pin, formatDistance(status.stats.distanceM), stringResource(R.string.tracking_stat_distance), Modifier.weight(1f))
            VerticalDivider()
            Stat(R.drawable.ic_clock, formatDuration(status.stats.durationMs), stringResource(R.string.tracking_stat_duration), Modifier.weight(1f))
            VerticalDivider()
            Stat(R.drawable.ic_gauge, formatSpeed(status.stats.avgSpeedKmh), stringResource(R.string.tracking_stat_speed), Modifier.weight(1f))
        }

        Spacer(Modifier.weight(1f))
        status.shareUrl?.let { url ->
            OutlinedButton(
                onClick = { onShare(url) },
                shape = RoundedCornerShape(30.dp),
                border = BorderStroke(1.dp, brand.border),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Icon(painterResource(R.drawable.ic_share), contentDescription = null, tint = brand.violetText, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.tracking_share_link), color = brand.violetText, style = MaterialTheme.typography.labelLarge)
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onStop,
            enabled = !stopping,
            shape = RoundedCornerShape(30.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = brand.surface,
                contentColor = brand.text,
                disabledContainerColor = brand.surface,
                disabledContentColor = brand.muted,
            ),
            modifier = Modifier.fillMaxWidth().height(60.dp).border(1.dp, brand.border, RoundedCornerShape(30.dp)),
        ) {
            if (stopping) {
                CircularProgressIndicator(color = brand.muted, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            } else {
                Icon(painterResource(R.drawable.ic_stop), contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(12.dp))
            Text(
                stringResource(if (stopping) R.string.tracking_stopping else R.string.tracking_stop),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

/** The ring of the mockup: a slowly turning violet arc around the bike. */
@Composable
private fun PulseRing(modifier: Modifier) {
    val rotation by rememberInfiniteTransition(label = "ring").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(4_000, easing = LinearEasing), RepeatMode.Restart),
        label = "rotation",
    )
    val violet = brand.violet
    val border = brand.border
    val surface = brand.surface
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2
            drawCircle(border, radius = r, style = Stroke(1.dp.toPx()))
            drawCircle(surface, radius = r * 0.62f)
            drawCircle(violet.copy(alpha = 0.18f), radius = r * 0.8f, style = Stroke(4.dp.toPx()))
        }
        Canvas(Modifier.fillMaxSize().rotate(rotation)) {
            val r = size.minDimension / 2 * 0.8f
            val c = Offset(size.width / 2, size.height / 2)
            drawArc(
                brush = Brush.sweepGradient(listOf(violet.copy(alpha = 0f), violet), center = c),
                startAngle = 0f,
                sweepAngle = 300f,
                useCenter = false,
                topLeft = Offset(c.x - r, c.y - r),
                size = Size(2 * r, 2 * r),
                style = Stroke(4.dp.toPx(), cap = StrokeCap.Round),
            )
        }
        Icon(painterResource(R.drawable.ic_bike), contentDescription = null, tint = violet, modifier = Modifier.size(64.dp))
    }
}

/** The pill under the ring: last send, waiting for the network, or a problem. */
@Composable
private fun StatusPill(status: TrackingStatus, now: Long) {
    val problem = status.problem
    val pending = status.pendingTrackPointPackets
    val (icon, tone) = when {
        status.phase == Phase.STOPPING -> R.drawable.ic_hourglass to Tone.Neutral
        problem == TrackingProblem.LocationPermissionMissing -> R.drawable.ic_alert to Tone.Error
        pending > 0 -> R.drawable.ic_alert to Tone.Warning
        status.lastSentAt != null -> R.drawable.ic_check to Tone.Ok
        else -> R.drawable.ic_hourglass to Tone.Neutral
    }
    val title = when {
        status.phase == Phase.STOPPING -> stringResource(R.string.tracking_stopping)
        problem == TrackingProblem.LocationPermissionMissing -> stringResource(R.string.tracking_problem_location_permission)
        pending > 0 -> stringResource(R.string.tracking_offline_title)
        status.lastSentAt != null -> stringResource(R.string.tracking_sent_title)
        else -> stringResource(R.string.tracking_waiting_title)
    }
    val text = when {
        status.phase == Phase.STOPPING || problem == TrackingProblem.LocationPermissionMissing -> null
        pending > 0 -> pluralStringResource(R.plurals.tracking_track_point_packets_waiting, pending, pending)
        status.lastSentAt != null -> formatAge(now - status.lastSentAt)
        else -> stringResource(R.string.tracking_waiting_text)
    }
    val (accent, soft) = when (tone) {
        Tone.Ok -> brand.green to brand.greenSoft
        Tone.Warning -> brand.yellow to brand.yellowSoft
        Tone.Error -> brand.red to brand.redSoft
        Tone.Neutral -> brand.violetText to brand.violetSoft
    }

    Row(
        Modifier
            .clip(RoundedCornerShape(32.dp))
            .background(brand.surface)
            .border(1.dp, brand.border, RoundedCornerShape(32.dp))
            .padding(start = 12.dp, end = 24.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(if (tone == Tone.Ok) accent else soft), contentAlignment = Alignment.Center) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                tint = if (tone == Tone.Ok) Color.White else accent,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(title, color = brand.text, style = MaterialTheme.typography.titleMedium)
            text?.let { Text(it, color = brand.muted, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}

private enum class Tone { Ok, Warning, Error, Neutral }

@Composable
private fun Stat(icon: Int, value: String, label: String, modifier: Modifier) {
    Column(modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(painterResource(icon), contentDescription = null, tint = brand.violet, modifier = Modifier.size(26.dp))
        Spacer(Modifier.height(10.dp))
        Text(value, color = brand.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(2.dp))
        Text(label, color = brand.muted, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun VerticalDivider(height: Dp = 56.dp) {
    Box(Modifier.width(1.dp).height(height).background(brand.border))
}

// --- Problems on the home screen ---------------------------------------------------------------

@Composable
private fun ProblemCard(problem: TrackingProblem) {
    val text = when (problem) {
        is TrackingProblem.StartFailed -> stringResource(R.string.tracking_problem_start_failed, problem.cause.orEmpty())
        is TrackingProblem.StopFailed -> stringResource(R.string.tracking_problem_stop_failed, problem.cause.orEmpty())
        TrackingProblem.LocationPermissionMissing -> stringResource(R.string.tracking_problem_location_permission)
        // Sending problems belong to a ride in progress; once back home they no longer matter.
        is TrackingProblem.SendFailed -> return
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(brand.redSoft).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_alert), contentDescription = null, tint = brand.red, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, color = brand.text, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun hasLocationPermission(context: Context) =
    ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

private fun shareLink(context: Context, url: String) {
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, context.getString(R.string.tracking_share_message, url))
    context.startActivity(Intent.createChooser(send, context.getString(R.string.tracking_share_link)))
}
