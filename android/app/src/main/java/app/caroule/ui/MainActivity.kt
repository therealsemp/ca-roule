package app.caroule.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.caroule.CaRouleApp
import app.caroule.domain.model.RideProblem
import app.caroule.ui.theme.CaRouleTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val caRouleApp = application as CaRouleApp

        setContent {
            CaRouleTheme {
                // Checked once per launch (US14), not again when the screen rotates.
                var signInChecked by rememberSaveable { mutableStateOf(false) }
                var signedIn by rememberSaveable { mutableStateOf(false) }
                var firstName by rememberSaveable { mutableStateOf(caRouleApp.checkSignInUseCase.load()?.user?.firstName) }
                // A newer version of the app (US19), looked for in the background, once per launch.
                var updateChecked by rememberSaveable { mutableStateOf(false) }
                var updateApkUrl by rememberSaveable { mutableStateOf<String?>(null) }
                LaunchedEffect(Unit) {
                    if (updateChecked) return@LaunchedEffect
                    updateApkUrl = caRouleApp.checkForUpdateUseCase.check()?.apkUrl
                    updateChecked = true
                }
                LaunchedEffect(Unit) {
                    if (signInChecked) return@LaunchedEffect
                    val account = caRouleApp.checkSignInUseCase.check()
                    signedIn = account != null
                    firstName = account?.user?.firstName
                    signInChecked = true
                }

                if (signInChecked && !signedIn) {
                    SignInScreen(
                        pickGoogleAccount = { signInWithGoogle(this@MainActivity) },
                        signIn = { googleIdToken ->
                            firstName = caRouleApp.signInWithGoogleUseCase.signIn(googleIdToken).user.firstName
                        },
                        onSignedIn = { signedIn = true },
                    )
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
                        updateApkUrl = updateApkUrl,
                    )
                }
            }
        }
    }
}
