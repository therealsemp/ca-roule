package app.caroule.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.caroule.R
import java.util.Locale

// French formats, the same as on the tracking page (server/public/ride-view.js).

private fun oneDecimal(value: Double) = String.format(Locale.FRANCE, "%.1f", value)

/** "26,8 km" */
@Composable
fun formatDistance(meters: Double): String = stringResource(R.string.tracking_format_distance_km, oneDecimal(meters / 1000))

/** "28,4 km/h", or a dash when unknown. */
@Composable
fun formatSpeed(kmh: Double?): String =
    if (kmh == null) stringResource(R.string.tracking_format_none) else stringResource(R.string.tracking_format_speed_kmh, oneDecimal(kmh))

/** "12 min", "1 h 05" */
@Composable
fun formatDuration(ms: Long): String {
    val minutes = (ms / 60_000).toInt()
    return if (minutes < 60) stringResource(R.string.tracking_format_duration_min, minutes)
    else stringResource(R.string.tracking_format_duration_h, minutes / 60, minutes % 60)
}

/** "il y a 8 s", "il y a 12 min" */
@Composable
fun formatAge(ms: Long): String {
    val seconds = (ms.coerceAtLeast(0) / 1000).toInt()
    return if (seconds < 60) stringResource(R.string.tracking_format_age_s, seconds)
    else stringResource(R.string.tracking_format_age, formatDuration(ms))
}
