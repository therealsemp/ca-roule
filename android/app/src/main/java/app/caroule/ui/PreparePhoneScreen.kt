package app.caroule.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.caroule.R
import app.caroule.ui.theme.brand

/** A permission of the "Préparer ton téléphone" screen (US24): the Android permissions it asks for, and why. */
internal enum class PhonePermission(val androidPermissions: List<String>, @StringRes val title: Int, @StringRes val reason: Int) {
    Location(
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION),
        R.string.prepare_location,
        R.string.prepare_location_reason,
    ),
    Notifications(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList(),
        R.string.prepare_notifications,
        R.string.prepare_notifications_reason,
    ),
    Sms(listOf(Manifest.permission.SEND_SMS), R.string.prepare_sms, R.string.prepare_sms_reason),
    Contacts(listOf(Manifest.permission.READ_CONTACTS), R.string.prepare_contacts, R.string.prepare_contacts_reason),
    ;

    /** The first one decides: precise location, not the approximate one alone. */
    fun isGranted(context: Context) = androidPermissions.firstOrNull()
        ?.let { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED } ?: true

    companion object {
        /** The permissions asked on this phone: notifications need none before Android 13. */
        val onThisPhone = entries.filter { it.androidPermissions.isNotEmpty() }

        fun allGranted(context: Context) = onThisPhone.all { it.isGranted(context) }
    }
}

/** Where a permission stands on the screen. */
internal enum class PermissionState {
    Granted,

    /** "Autoriser" shows Android's dialog. */
    ToAsk,

    /** Android no longer shows its dialog (refused twice, or the SMS blocked as "restricted settings"). */
    Refused,
}

/**
 * "Préparer ton téléphone" (US24): every permission at once, right after signing in or from the home screen.
 * Nothing is blocking: [onContinue] (or back) leads home at any time.
 */
@Composable
fun PreparePhoneScreen(onContinue: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val activity = LocalActivity.current
    // Read again when coming back to the app (from the settings, say), so that each line shows its new state.
    var checks by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        checks++
        onPauseOrDispose {}
    }
    var refused by rememberSaveable { mutableStateOf(emptySet<PhonePermission>()) }
    var asked by rememberSaveable { mutableStateOf<PhonePermission?>(null) }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val permission = asked ?: return@rememberLauncherForActivityResult
        // Still refused, and Android would not explain it again: it will not show its dialog any more.
        if (!permission.isGranted(context) && activity != null &&
            !ActivityCompat.shouldShowRequestPermissionRationale(activity, permission.androidPermissions.first())
        ) {
            refused = refused + permission
        }
        checks++
    }

    BackHandler(onBack = onContinue)
    val states = remember(checks, refused) {
        PhonePermission.onThisPhone.associateWith {
            when {
                it.isGranted(context) -> PermissionState.Granted
                it in refused -> PermissionState.Refused
                else -> PermissionState.ToAsk
            }
        }
    }
    PreparePhoneContent(
        states = states,
        onAllow = {
            asked = it
            request.launch(it.androidPermissions.toTypedArray())
        },
        onOpenSettings = {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
            )
        },
        onContinue = onContinue,
        modifier = modifier,
    )
}

@Composable
internal fun PreparePhoneContent(
    states: Map<PhonePermission, PermissionState>,
    onAllow: (PhonePermission) -> Unit,
    onOpenSettings: () -> Unit,
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxSize().background(brand.background).statusBarsPadding().navigationBarsPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 24.dp),
    ) {
        Text(stringResource(R.string.prepare_title), style = MaterialTheme.typography.headlineMedium, color = brand.text)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.prepare_text), style = MaterialTheme.typography.bodyLarge, color = brand.muted)
        Spacer(Modifier.height(24.dp))
        states.forEach { (permission, state) ->
            PermissionCard(permission, state, onAllow = { onAllow(permission) }, onOpenSettings = onOpenSettings)
            Spacer(Modifier.height(12.dp))
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onContinue,
            shape = RoundedCornerShape(30.dp),
            colors = ButtonDefaults.buttonColors(containerColor = brand.violet, contentColor = Color.White),
            modifier = Modifier.fillMaxWidth().height(60.dp),
        ) {
            Text(stringResource(R.string.prepare_continue), style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun PermissionCard(permission: PhonePermission, state: PermissionState, onAllow: () -> Unit, onOpenSettings: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(brand.surface)
            .border(1.dp, brand.border, RoundedCornerShape(16.dp)).padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(permission.title), style = MaterialTheme.typography.titleMedium, color = brand.text)
                Text(stringResource(permission.reason), style = MaterialTheme.typography.bodyMedium, color = brand.muted)
            }
            Spacer(Modifier.width(12.dp))
            when (state) {
                PermissionState.Granted -> Icon(
                    painterResource(R.drawable.ic_check),
                    contentDescription = stringResource(R.string.prepare_granted),
                    tint = brand.green,
                    modifier = Modifier.size(32.dp).clip(CircleShape).background(brand.greenSoft).padding(6.dp),
                )
                PermissionState.ToAsk -> OutlinedButton(onClick = onAllow) {
                    Text(stringResource(R.string.prepare_allow), color = brand.violetText)
                }
                PermissionState.Refused -> Unit
            }
        }
        if (state == PermissionState.Refused) {
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (permission == PhonePermission.Sms) {
                    Text(stringResource(R.string.prepare_sms_blocked), style = MaterialTheme.typography.titleSmall, color = brand.red)
                    Text(stringResource(R.string.prepare_sms_blocked_text), style = MaterialTheme.typography.bodyMedium, color = brand.text)
                    Text(stringResource(R.string.prepare_sms_blocked_step_1), style = MaterialTheme.typography.bodyMedium, color = brand.text)
                    Text(stringResource(R.string.prepare_sms_blocked_step_2), style = MaterialTheme.typography.bodyMedium, color = brand.text)
                    Text(stringResource(R.string.prepare_sms_blocked_note), style = MaterialTheme.typography.bodySmall, color = brand.muted)
                } else {
                    Text(stringResource(R.string.prepare_refused), style = MaterialTheme.typography.bodyMedium, color = brand.red)
                }
                OutlinedButton(onClick = onOpenSettings, modifier = Modifier.padding(top = 4.dp)) {
                    Text(stringResource(R.string.prepare_open_settings), color = brand.violetText)
                }
            }
        }
    }
}
