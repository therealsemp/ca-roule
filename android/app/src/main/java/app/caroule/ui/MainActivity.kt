package app.caroule.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.caroule.CaRouleApp
import app.caroule.account.model.SignInCheck
import app.caroule.ride.model.RideProblem
import app.caroule.ui.theme.CaRouleTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val caRouleApp = application as CaRouleApp

        setContent {
            CaRouleTheme {
                // Checked once per launch (US14), not again when the screen rotates; again on "Réessayer" if the
                // server could not be reached (US23).
                var signInChecked by rememberSaveable { mutableStateOf(false) }
                var signInCheckCount by rememberSaveable { mutableIntStateOf(0) }
                var signedIn by rememberSaveable { mutableStateOf(false) }
                var serverUnreachable by rememberSaveable { mutableStateOf(false) }
                var firstName by rememberSaveable { mutableStateOf(caRouleApp.checkSignInUseCase.load()?.user?.firstName) }
                // A newer version of the app (US19), looked for in the background, once per launch.
                var updateChecked by rememberSaveable { mutableStateOf(false) }
                var updateApkUrl by rememberSaveable { mutableStateOf<String?>(null) }
                // "Préparer ton téléphone" (US24): right after signing in, then from the home screen while a
                // permission is missing; read again each time the app comes back to the front.
                var preparingPhone by rememberSaveable { mutableStateOf(false) }
                var permissionsGranted by remember { mutableStateOf(PhonePermission.allGranted(this@MainActivity)) }
                LifecycleResumeEffect(preparingPhone) {
                    permissionsGranted = PhonePermission.allGranted(this@MainActivity)
                    onPauseOrDispose {}
                }
                LaunchedEffect(Unit) {
                    if (updateChecked) return@LaunchedEffect
                    updateApkUrl = caRouleApp.checkForUpdateUseCase.check()?.apkUrl
                    updateChecked = true
                }
                LaunchedEffect(signInCheckCount) {
                    if (signInChecked) return@LaunchedEffect
                    val signInCheck = caRouleApp.checkSignInUseCase.check()
                    val account = when (signInCheck) {
                        is SignInCheck.SignedIn -> signInCheck.account
                        is SignInCheck.ServerUnreachable -> signInCheck.account
                        SignInCheck.SignInNeeded -> null
                    }
                    signedIn = account != null
                    serverUnreachable = signInCheck is SignInCheck.ServerUnreachable
                    firstName = account?.user?.firstName
                    signInChecked = true
                }

                if (signInChecked && !signedIn) {
                    SignInScreen(
                        pickGoogleAccount = { signInWithGoogle(this@MainActivity) },
                        signIn = { googleIdToken ->
                            firstName = caRouleApp.signInWithGoogleUseCase.signIn(googleIdToken).user.firstName
                        },
                        onSignedIn = {
                            signedIn = true
                            preparingPhone = true
                        },
                    )
                } else if (preparingPhone) {
                    PreparePhoneScreen(onContinue = { preparingPhone = false })
                } else {
                    val contacts by caRouleApp.contactListFlow.collectAsStateWithLifecycle()
                    TrackingScreen(
                        status = caRouleApp.rideStatusFlow,
                        firstName = firstName,
                        contacts = contacts,
                        smsDeliveries = caRouleApp.notifyContactsAtStartUseCase.deliveries,
                        onSmsDeliveriesSeen = caRouleApp.notifyContactsAtStartUseCase::clearDeliveries,
                        onAddContact = { picked -> caRouleApp.addContactUseCase.add(picked.name, picked.phone, picked.photo) },
                        onRemoveContact = caRouleApp.removeContactUseCase::remove,
                        onPermissionDenied = { caRouleApp.reportRideProblemUseCase.report(RideProblem.LocationPermissionMissing) },
                        onSignInAgain = { signedIn = false },
                        checkingSignIn = !signInChecked,
                        serverUnreachable = serverUnreachable,
                        onRetry = {
                            signInChecked = false
                            signInCheckCount++
                        },
                        updateApkUrl = updateApkUrl,
                        onPreparePhone = if (permissionsGranted) null else ({ preparingPhone = true }),
                        lastRideType = caRouleApp.startRideUseCase.lastRideType(),
                    )
                }
            }
        }
    }
}
