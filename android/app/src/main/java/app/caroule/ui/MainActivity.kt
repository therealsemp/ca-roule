package app.caroule.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
                var editingSettings by remember { mutableStateOf(caRouleApp.configureServerUseCase.load() == null) }
                if (editingSettings) {
                    val initial = caRouleApp.configureServerUseCase.load()
                    SettingsScreen(
                        initial = initial,
                        testConnection = caRouleApp.configureServerUseCase::check,
                        onSave = { settings, firstName ->
                            caRouleApp.configureServerUseCase.save(settings, firstName)
                            editingSettings = false
                        },
                        onBack = if (initial != null) ({ editingSettings = false }) else null,
                    )
                } else {
                    val contacts by caRouleApp.contactListFlow.collectAsStateWithLifecycle()
                    TrackingScreen(
                        status = caRouleApp.rideStatusFlow,
                        firstName = caRouleApp.configureServerUseCase.loadFirstName(),
                        contacts = contacts,
                        smsDeliveries = caRouleApp.notifyContactsAtStartUseCase.deliveries,
                        onSmsDeliveriesSeen = caRouleApp.notifyContactsAtStartUseCase::clearDeliveries,
                        onAddContact = { picked -> caRouleApp.addContactUseCase.add(picked.name, picked.phone, picked.photo) },
                        onRemoveContact = caRouleApp.removeContactUseCase::remove,
                        onPermissionDenied = { caRouleApp.reportRideProblemUseCase.report(RideProblem.LocationPermissionMissing) },
                        onEditSettings = { editingSettings = true },
                    )
                }
            }
        }
    }
}
