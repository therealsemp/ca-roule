package app.caroule.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate as rotateDrawing
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.caroule.BuildConfig
import app.caroule.R
import app.caroule.contact.model.Contact
import app.caroule.contact.model.SmsDelivery
import app.caroule.contact.model.SmsFailure
import app.caroule.ride.adapter.inbound.RideForegroundService
import app.caroule.ride.model.RideProblem
import app.caroule.ride.model.RideStatus
import app.caroule.ride.model.RideStatus.Phase
import app.caroule.ride.model.RideType
import app.caroule.ui.theme.brand
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow

/** Without a fix for longer than this, the GPS indicator turns yellow. */
private const val GPS_STALE_MS = 15_000L

/** How long the SMS bubble stays once every SMS is sent, or when one failed. */
internal const val SMS_SENT_SHOWN_MS = 4_000L
internal const val SMS_FAILED_SHOWN_MS = 10_000L
internal const val SMS_FADE_MS = 500

/**
 * Home screen (contacts to notify and start, US1 and US20) and ride screen (status, figures, SMS sent, stop and
 * share, US3, US5 and US20). While [checkingSignIn], the home screen waits for the server to check the token
 * (US14): a spinner instead of the contacts and the start button. If it could not reach the server, the start
 * button stays disabled until [onRetry] reaches it (US23).
 */
@Composable
fun TrackingScreen(
    status: StateFlow<RideStatus>,
    /** The cyclist's first name for the home title, null if unknown. */
    firstName: String?,
    contacts: List<Contact>,
    smsDeliveries: StateFlow<List<SmsDelivery>>,
    /** Called once the SMS bubble of the ride screen has faded out: it is shown only once. */
    onSmsDeliveriesSeen: () -> Unit,
    /** Adds the picked contact, or finds it if its number is already in the list; null if it was not added. */
    onAddContact: (PickedContact) -> Contact?,
    onRemoveContact: (Contact) -> Unit,
    onPermissionDenied: () -> Unit,
    /** Leads to the sign-in screen, when the server refused the token at start. */
    onSignInAgain: () -> Unit,
    modifier: Modifier = Modifier,
    checkingSignIn: Boolean = false,
    /** The server could not be reached at launch (US23): no ride can start until [onRetry] reaches it. */
    serverUnreachable: Boolean = false,
    /** Checks the sign-in again, when the server could not be reached. */
    onRetry: () -> Unit = {},
    /** The APK of a newer version of the app (US19), offered on the home screen; null if none. */
    updateApkUrl: String? = null,
    /** Opens "Préparer ton téléphone" (US24); null when every permission is granted. */
    onPreparePhone: (() -> Unit)? = null,
    /** The type preselected on the home screen: the last one started (US16). */
    lastRideType: RideType = RideType.CYCLING,
) {
    val context = LocalContext.current
    val status by status.collectAsStateWithLifecycle()
    val deliveries by smsDeliveries.collectAsStateWithLifecycle()
    // Chosen anew for each ride: nobody is selected when the home screen shows up again after a ride.
    var selected by rememberSaveable(status.rideInProgress?.id) { mutableStateOf(emptySet<String>()) }
    var rideType by rememberSaveable { mutableStateOf(lastRideType) }
    val start = { RideForegroundService.start(context, rideType, contacts.map { it.id }.filter { it in selected }) }

    val requestPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        // Without the SMS permission the ride starts anyway; the ride screen then says the SMS could not be sent.
        if (granted[Manifest.permission.ACCESS_FINE_LOCATION] ?: hasPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)) start()
        else onPermissionDenied()
    }
    val pickContact = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        // The contact just added is selected: it was added to be notified (the only exception to "nobody is preselected").
        val added = result.data?.data?.let { uri -> readPickedContact(context, uri) }?.let(onAddContact)
        if (added != null) selected = selected + added.id
    }
    val openContactPicker = { pickContact.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)) }
    // The picker gives the name and number without any permission; the photo needs READ_CONTACTS. Refused, the
    // contact is added anyway and shows its initial.
    val requestContactsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { openContactPicker() }

    when (status.phase) {
        Phase.IDLE, Phase.STARTING -> HomeContent(
            status = status,
            firstName = firstName,
            checkingSignIn = checkingSignIn,
            serverUnreachable = serverUnreachable,
            onRetry = onRetry,
            contacts = { enabled ->
                ContactsRow(
                    contacts = contacts,
                    selected = selected,
                    onToggle = { contact -> selected = if (contact.id in selected) selected - contact.id else selected + contact.id },
                    onAdd = {
                        if (hasPermission(context, Manifest.permission.READ_CONTACTS)) openContactPicker()
                        else requestContactsPermission.launch(Manifest.permission.READ_CONTACTS)
                    },
                    onRemove = { contact -> selected = selected - contact.id; onRemoveContact(contact) },
                    enabled = enabled,
                )
            },
            notified = contacts.filter { it.id in selected },
            rideType = rideType,
            onRideTypeChange = { rideType = it },
            onStart = {
                val missing = buildList {
                    add(Manifest.permission.ACCESS_FINE_LOCATION)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
                    if (selected.isNotEmpty()) add(Manifest.permission.SEND_SMS)
                }.filterNot { hasPermission(context, it) }
                if (missing.isEmpty()) start() else requestPermissions.launch(missing.toTypedArray())
            },
            onSignInAgain = onSignInAgain,
            // The browser downloads the APK; the cyclist opens it to install, as the first time (US18).
            onUpdate = updateApkUrl?.let { url -> { context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) } },
            onPreparePhone = onPreparePhone,
            modifier = modifier,
        )
        Phase.TRACKING, Phase.STOPPING -> RideContent(
            status = status,
            smsDeliveries = deliveries,
            onSmsDeliveriesSeen = onSmsDeliveriesSeen,
            onStop = { RideForegroundService.stop(context) },
            onShare = { url -> shareLink(context, url, status.rideInProgress?.type ?: RideType.CYCLING) },
            modifier = modifier,
        )
    }
}

// --- Home ------------------------------------------------------------------------------------

@Composable
private fun HomeContent(
    status: RideStatus,
    firstName: String?,
    checkingSignIn: Boolean,
    serverUnreachable: Boolean,
    onRetry: () -> Unit,
    /** The contacts row, enabled or not. */
    contacts: @Composable (enabled: Boolean) -> Unit,
    /** The contacts selected, named on the start button. */
    notified: List<Contact>,
    rideType: RideType,
    onRideTypeChange: (RideType) -> Unit,
    onStart: () -> Unit,
    onSignInAgain: () -> Unit,
    /** Installs the newer version of the app; null if there is none. */
    onUpdate: (() -> Unit)?,
    /** Opens "Préparer ton téléphone"; null when every permission is granted. */
    onPreparePhone: (() -> Unit)?,
    modifier: Modifier,
) {
    HomeBackground(modifier) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // The title sits high; the free space goes between it and the start block, which stays near the thumb.
            Spacer(Modifier.weight(0.15f))
            Image(painterResource(R.drawable.logo_mark), contentDescription = null, modifier = Modifier.size(104.dp))
            Spacer(Modifier.height(4.dp))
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
            // A wide gap after the title, which only greets; the contacts, the ride type and the button go together,
            // low, near the thumb.
            Spacer(Modifier.weight(0.8f).heightIn(min = 48.dp))
            if (checkingSignIn) {
                val checking = stringResource(R.string.tracking_checking_sign_in)
                CircularProgressIndicator(
                    color = brand.violet,
                    strokeWidth = 3.dp,
                    modifier = Modifier.size(36.dp).semantics { contentDescription = checking },
                )
            } else {
                HomeActions(status, serverUnreachable, contacts, notified, rideType, onRideTypeChange, onStart, onSignInAgain, onRetry)
                // Discreet, below the start button: an update never stands in the way of a ride (US19).
                onUpdate?.let { DiscreetLine(stringResource(R.string.tracking_update_available), it) }
                // Discreet too (a missing permission is asked again at start anyway, US24), but a warning.
                onPreparePhone?.let { DiscreetLine(stringResource(R.string.tracking_permissions_incomplete), it, warning = true) }
            }
            // Little free space below the button: the block sits low, near the thumb, a little above the cyclist (raised
            // by 70% of the start button's height after a test on a phone).
            Spacer(Modifier.weight(0.05f))
            Spacer(Modifier.height(42.dp))
            VersionBehindCyclist()
        }
    }
}

/**
 * A line below the start button, discreet: it never stands in the way of a ride. A [warning] (something is
 * missing) is in the warning colour, with the alert icon; otherwise in violet, like a link.
 */
@Composable
private fun DiscreetLine(text: String, onClick: () -> Unit, warning: Boolean = false) {
    val color = if (warning) brand.yellow else brand.violetText
    TextButton(onClick = onClick, modifier = Modifier.padding(top = 8.dp)) {
        if (warning) {
            Icon(painterResource(R.drawable.ic_alert), contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}

/**
 * The room of the hills, with the version of the app hidden below the cyclist: tapping the cyclist 5 times in a row
 * shows it (the date and commit of the deployment, "dev" for a local build), to know which build runs on a phone.
 * Hidden, it keeps its place, so that nothing moves when it shows.
 */
@Composable
internal fun VersionBehindCyclist() {
    var shown by rememberSaveable { mutableStateOf(false) }
    var taps by remember { mutableIntStateOf(0) }
    var lastTapAt by remember { mutableLongStateOf(0L) }
    // Over the cyclist, low in the middle of the hills: the mountain tops above it are left to the start block.
    Box(
        Modifier.width(140.dp).height(100.dp).clickable(interactionSource = null, indication = null) {
            val now = System.currentTimeMillis()
            taps = if (now - lastTapAt < TAP_IN_A_ROW_MS) taps + 1 else 1
            lastTapAt = now
            if (taps >= TAPS_TO_SHOW_VERSION) shown = true
        },
    )
    Text(
        stringResource(R.string.tracking_version, BuildConfig.VERSION_NAME),
        style = MaterialTheme.typography.labelSmall,
        color = Color.White.copy(alpha = if (shown) 0.6f else 0f),
        modifier = Modifier.padding(bottom = 8.dp),
    )
}

private const val TAPS_TO_SHOW_VERSION = 5

/** Longest pause between two taps that still counts them in a row. */
private const val TAP_IN_A_ROW_MS = 600L

/**
 * The contacts to notify, the ride type, the problem of the last start if any, and the start button. When the server
 * could not be reached at launch, no ride can start: only the card that says so, with "Réessayer", in their place.
 */
@Composable
private fun HomeActions(
    status: RideStatus,
    serverUnreachable: Boolean,
    contacts: @Composable (enabled: Boolean) -> Unit,
    notified: List<Contact>,
    rideType: RideType,
    onRideTypeChange: (RideType) -> Unit,
    onStart: () -> Unit,
    onSignInAgain: () -> Unit,
    onRetry: () -> Unit,
) {
    if (serverUnreachable) {
        AlertCard(
            stringResource(R.string.tracking_server_unreachable),
            stringResource(R.string.tracking_server_unreachable_retry),
            onRetry,
            largeButton = true,
        )
        return
    }
    val starting = status.phase == Phase.STARTING
    contacts(!starting)
    // A little more room between the two choices (who, which ride) than between the type and the button it goes with.
    Spacer(Modifier.height(24.dp))
    RideTypeChips(rideType, onRideTypeChange, enabled = !starting)
    Spacer(Modifier.height(16.dp))
    status.problem?.let {
        ProblemCard(it, onSignInAgain)
        Spacer(Modifier.height(16.dp))
    }
    Button(
        onClick = onStart,
        enabled = !starting,
        shape = RoundedCornerShape(30.dp),
        // Starting, the button stays almost as is: the start is under way.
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
            when {
                starting -> stringResource(R.string.tracking_starting)
                notified.isEmpty() -> stringResource(R.string.tracking_start)
                notified.size == 1 -> stringResource(R.string.tracking_start_and_notify_one, notified.single().firstName)
                else -> stringResource(R.string.tracking_start_and_notify_many, notified.size)
            },
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The ride types, one chip each, the icon above the name: large enough to hit with gloves (US16). */
@Composable
private fun RideTypeChips(selected: RideType, onSelect: (RideType) -> Unit, enabled: Boolean) {
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        RideType.entries.forEach { rideType ->
            val isSelected = rideType == selected
            val shape = RoundedCornerShape(16.dp)
            Column(
                Modifier
                    .weight(1f)
                    .clip(shape)
                    .background(if (isSelected) brand.violetSoft else brand.surface)
                    .border(if (isSelected) 2.dp else 1.dp, if (isSelected) brand.violet else brand.border, shape)
                    .selectable(selected = isSelected, enabled = enabled, role = Role.RadioButton) { onSelect(rideType) }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val color = if (isSelected) brand.violetText else brand.muted
                Icon(painterResource(rideType.icon), contentDescription = null, tint = color, modifier = Modifier.size(24.dp))
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(rideType.label),
                    style = MaterialTheme.typography.labelMedium,
                    color = color,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private val RideType.icon
    get() = when (this) {
        RideType.CYCLING -> R.drawable.ic_bike
        RideType.RUNNING -> R.drawable.ic_run
        RideType.WALKING -> R.drawable.ic_walk
    }

private val RideType.label
    get() = when (this) {
        RideType.CYCLING -> R.string.tracking_ride_type_cycling
        RideType.RUNNING -> R.string.tracking_ride_type_running
        RideType.WALKING -> R.string.tracking_ride_type_walking
    }

/** The background of the home screen, also behind the sign-in screen: a violet glow and the hills at the bottom. */
@Composable
internal fun HomeBackground(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(0.45f to brand.background, 1f to brand.backgroundGlow)),
    ) {
        Hills(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(300.dp))
        content()
    }
}

/**
 * Bottom of the home screen: a light rising between two mountains, and a cyclist climbing the dark front slope
 * in the middle, as a silhouette.
 */
@Composable
private fun Hills(modifier: Modifier) {
    val dark = brand.isDark
    val mountainTop = if (dark) Color(0xFF2E2560) else Color(0xFFCFC4F7)
    val mountainBottom = if (dark) Color(0xFF17132E) else Color(0xFFB4A3F1)
    val farRange = if (dark) Color(0xFF3A2F74).copy(alpha = 0.7f) else Color(0xFFDDD4FA)
    val slope = if (dark) Color(0xFF0B0A12) else Color(0xFF8A72E4)
    val rider = if (dark) Color(0xFF0B0A12) else brand.text
    val core = if (dark) Color(0xFFD9CCFF) else Color.White
    val violet = brand.violet
    val cyclist = painterResource(R.drawable.home_cyclist)

    Canvas(modifier) {
        val w = size.width
        val h = size.height
        fun Path.closedAtBottom() = apply { lineTo(w, h); lineTo(0f, h); close() }

        // Sharp ridges: straight segments between irregular peaks, a paler range behind for depth.
        fun ridge(vararg xy: Float) = Path().apply {
            moveTo(w * xy[0], h * xy[1])
            for (i in 2 until xy.size step 2) lineTo(w * xy[i], h * xy[i + 1])
        }.closedAtBottom()
        drawPath(ridge(0f, 0.46f, 0.1f, 0.4f, 0.17f, 0.45f, 0.26f, 0.5f, 0.38f, 0.62f, 0.5f, 0.84f, 0.62f, 0.62f, 0.72f, 0.42f, 0.8f, 0.36f, 0.86f, 0.4f, 1f, 0.44f), farRange)
        // The light source, low in the middle, between the mountains.
        val light = Offset(w * 0.5f, h * 0.68f)
        val reach = w * 0.62f
        drawCircle(
            Brush.radialGradient(
                0f to core.copy(alpha = 0.95f),
                0.12f to violet.copy(alpha = 0.85f),
                0.45f to violet.copy(alpha = 0.3f),
                1f to Color.Transparent,
                center = light,
                radius = reach,
            ),
            radius = reach,
            center = light,
        )

        val mountains = Brush.verticalGradient(listOf(mountainTop, mountainBottom), startY = h * 0.25f, endY = h)
        drawPath(ridge(0f, 0.36f, 0.06f, 0.33f, 0.1f, 0.38f, 0.15f, 0.42f, 0.22f, 0.56f, 0.3f, 0.7f, 0.4f, 0.86f), mountains)
        drawPath(ridge(0.58f, 0.86f, 0.68f, 0.62f, 0.75f, 0.45f, 0.8f, 0.36f, 0.85f, 0.26f, 0.9f, 0.3f, 0.94f, 0.27f, 1f, 0.33f), mountains)

        // The front slope, a rounded climb that flattens to the right; the cyclist rides it in the middle.
        val start = Offset(0f, h * 0.96f)
        val control = Offset(w * 0.55f, h * 0.6f)
        val end = Offset(w, h * 0.64f)
        drawPath(Path().apply { moveTo(start.x, start.y); quadraticTo(control.x, control.y, end.x, end.y) }.closedAtBottom(), slope)
        fun road(t: Float) = start * ((1 - t) * (1 - t)) + control * (2 * (1 - t) * t) + end * (t * t)

        // Both wheels on the road, which bends: the front wheel a wheelbase away from the rear one along the road,
        // the bike centred on the middle of the screen.
        val bike = cyclist.intrinsicSize
        val wheelbase = bike.width * (FRONT_WHEEL - REAR_WHEEL)
        fun frontWheelOn(rear: Float) = bisect(rear, 1f) { t -> (road(t) - road(rear)).getDistance() < wheelbase }
        val rearT = bisect(0f, 1f) { t -> (road(t).x + road(frontWheelOn(t)).x) / 2 < w * 0.5f }
        val rear = road(rearT)
        val front = road(frontWheelOn(rearT))
        val angle = Math.toDegrees(kotlin.math.atan2(front.y - rear.y, front.x - rear.x).toDouble()).toFloat()
        rotateDrawing(angle, pivot = rear) {
            translate(rear.x - bike.width * REAR_WHEEL, rear.y - bike.height + 0.5.dp.toPx()) {
                with(cyclist) { draw(bike, colorFilter = ColorFilter.tint(rider)) }
            }
        }
    }
}

/** Where the wheels of R.drawable.home_cyclist touch the ground, as fractions of its width. */
private const val REAR_WHEEL = 0.204f
private const val FRONT_WHEEL = 0.798f

/** The last value between [low] and [high] for which [isBefore] holds, assuming it holds up to some point only. */
private fun bisect(low: Float, high: Float, isBefore: (Float) -> Boolean): Float {
    var before = low
    var after = high
    repeat(30) {
        val middle = (before + after) / 2
        if (isBefore(middle)) before = middle else after = middle
    }
    return before
}

// --- Ride in progress ------------------------------------------------------------------------

@Composable
private fun RideContent(
    status: RideStatus,
    smsDeliveries: List<SmsDelivery>,
    onSmsDeliveriesSeen: () -> Unit,
    onStop: () -> Unit,
    onShare: (String) -> Unit,
    modifier: Modifier,
) {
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
        PulseRing(status.rideInProgress?.type ?: RideType.CYCLING, Modifier.size(240.dp))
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
        SmsBubble(smsDeliveries, onSmsDeliveriesSeen)
        status.rideInProgress?.shareUrl?.let { url ->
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
private fun PulseRing(rideType: RideType, modifier: Modifier) {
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
        Icon(painterResource(rideType.icon), contentDescription = null, tint = violet, modifier = Modifier.size(64.dp))
    }
}

/** The pill under the ring: last send, waiting for the network, or a problem. */
@Composable
private fun StatusPill(status: RideStatus, now: Long) {
    val problem = status.problem
    val pending = status.pendingTrackPointPackets
    val (icon, tone) = when {
        status.phase == Phase.STOPPING -> R.drawable.ic_hourglass to Tone.Neutral
        problem == RideProblem.LocationPermissionMissing || problem == RideProblem.TokenRejected -> R.drawable.ic_alert to Tone.Error
        pending > 0 -> R.drawable.ic_alert to Tone.Warning
        status.lastSentAt != null -> R.drawable.ic_check to Tone.Ok
        else -> R.drawable.ic_hourglass to Tone.Neutral
    }
    val title = when {
        status.phase == Phase.STOPPING -> stringResource(R.string.tracking_stopping)
        problem == RideProblem.LocationPermissionMissing -> stringResource(R.string.tracking_problem_location_permission)
        problem == RideProblem.TokenRejected -> stringResource(R.string.tracking_token_rejected_title)
        pending > 0 -> stringResource(R.string.tracking_offline_title)
        status.lastSentAt != null -> stringResource(R.string.tracking_sent_title)
        else -> stringResource(R.string.tracking_waiting_title)
    }
    val text = when {
        status.phase == Phase.STOPPING || problem == RideProblem.LocationPermissionMissing -> null
        pending > 0 -> pluralStringResource(R.plurals.tracking_track_point_packets_waiting, pending, pending)
        problem == RideProblem.TokenRejected -> stringResource(R.string.tracking_token_rejected_text)
        status.lastSentAt != null -> formatAge(now - status.lastSentAt)
        else -> stringResource(R.string.tracking_waiting_text)
    }
    Pill(icon, tone, title, text)
}

/** The rounded bubble of the ride screen: an icon in a coloured circle, a title and an optional text. */
@Composable
private fun Pill(icon: Int, tone: Tone, title: String, text: String?, modifier: Modifier = Modifier) {
    val (accent, soft) = when (tone) {
        Tone.Ok -> brand.green to brand.greenSoft
        Tone.Warning -> brand.yellow to brand.yellowSoft
        Tone.Error -> brand.red to brand.redSoft
        Tone.Neutral -> brand.violetText to brand.violetSoft
    }

    Row(
        modifier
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

/**
 * The SMS sent at start (US20), shown once: "sending", then the result, which fades out by itself or on a tap.
 * A failure stays longer and says to share the link by hand; there is no retry.
 */
@Composable
private fun SmsBubble(deliveries: List<SmsDelivery>, onSeen: () -> Unit) {
    var visible by remember { mutableStateOf(true) }
    // What the bubble shows, kept while it fades out even if the deliveries are cleared meanwhile.
    var shown by remember { mutableStateOf(deliveries) }
    if (deliveries.isNotEmpty()) shown = deliveries
    val settled = shown.isNotEmpty() && shown.none { it.state == SmsDelivery.State.Sending }
    val failed = shown.filter { it.state is SmsDelivery.State.Failed }
    LaunchedEffect(settled, visible) {
        if (settled && visible) {
            delay(if (failed.isEmpty()) SMS_SENT_SHOWN_MS else SMS_FAILED_SHOWN_MS)
            visible = false
        }
        if (!visible) {
            delay(SMS_FADE_MS.toLong())
            onSeen()
        }
    }

    AnimatedVisibility(visible = visible && deliveries.isNotEmpty(), enter = fadeIn(), exit = fadeOut(tween(SMS_FADE_MS))) {
        val modifier = Modifier.padding(bottom = 16.dp).clickable { visible = false }
        when {
            !settled -> Pill(R.drawable.ic_hourglass, Tone.Neutral, stringResource(R.string.tracking_sms_sending_title), toNames(shown), modifier)
            failed.isEmpty() -> Pill(R.drawable.ic_check, Tone.Ok, stringResource(R.string.tracking_sms_sent_title), toNames(shown), modifier)
            else -> Pill(
                R.drawable.ic_alert,
                Tone.Warning,
                stringResource(R.string.tracking_sms_failed_title, names(failed)),
                stringResource(R.string.tracking_sms_failed_text, failureText((failed.first().state as SmsDelivery.State.Failed).reason)),
                modifier,
            )
        }
    }
}

@Composable
private fun toNames(deliveries: List<SmsDelivery>) = stringResource(R.string.tracking_sms_to, names(deliveries))

/** "Marie", "Marie et Paul", "Marie, Paul et Sophie". */
@Composable
private fun names(deliveries: List<SmsDelivery>): String {
    val firstNames = deliveries.map { it.contact.firstName }
    return if (firstNames.size == 1) firstNames.single()
    else stringResource(R.string.tracking_sms_names_and, firstNames.dropLast(1).joinToString(", "), firstNames.last())
}

@Composable
private fun failureText(reason: SmsFailure): String = stringResource(
    when (reason) {
        SmsFailure.NoService -> R.string.tracking_sms_failure_no_service
        SmsFailure.PermissionMissing -> R.string.tracking_sms_failure_permission
        SmsFailure.Other -> R.string.tracking_sms_failure_other
    },
)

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
private fun ProblemCard(problem: RideProblem, onSignInAgain: () -> Unit) {
    val text = when (problem) {
        RideProblem.TokenRejected -> stringResource(R.string.tracking_problem_token_rejected)
        is RideProblem.StartFailed -> stringResource(R.string.tracking_problem_start_failed, problem.cause.orEmpty())
        is RideProblem.StopFailed -> stringResource(R.string.tracking_problem_stop_failed, problem.cause.orEmpty())
        RideProblem.LocationPermissionMissing -> stringResource(R.string.tracking_problem_location_permission)
        // Sending problems belong to a ride in progress; once back home they no longer matter.
        is RideProblem.SendFailed -> return
    }
    if (problem == RideProblem.TokenRejected) AlertCard(text, stringResource(R.string.tracking_token_rejected_sign_in), onSignInAgain)
    else AlertCard(text)
}

/**
 * A problem on the home screen, in red, with a button to deal with it if there is one; a [largeButton] when it
 * stands in for the start button, as large as it (gloves).
 */
@Composable
private fun AlertCard(text: String, buttonText: String? = null, onClick: () -> Unit = {}, largeButton: Boolean = false) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(brand.redSoft).padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_alert), contentDescription = null, tint = brand.red, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            Text(text, color = brand.text, style = MaterialTheme.typography.bodyMedium)
        }
        if (buttonText != null) {
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onClick,
                shape = RoundedCornerShape(30.dp),
                border = BorderStroke(1.dp, brand.red),
                modifier = if (largeButton) Modifier.fillMaxWidth().height(60.dp) else Modifier,
            ) {
                Text(buttonText, color = brand.red, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

private fun hasPermission(context: Context, permission: String) =
    ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

private fun shareLink(context: Context, url: String, rideType: RideType) {
    val message = when (rideType) {
        RideType.CYCLING -> R.string.tracking_share_message_cycling
        RideType.RUNNING -> R.string.tracking_share_message_running
        RideType.WALKING -> R.string.tracking_share_message_walking
    }
    val send = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, context.getString(message, url))
    context.startActivity(Intent.createChooser(send, context.getString(R.string.tracking_share_link)))
}
