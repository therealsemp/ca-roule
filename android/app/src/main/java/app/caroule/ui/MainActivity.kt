package app.caroule.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.caroule.CaRouleApp
import app.caroule.domain.model.TrackingProblem
import app.caroule.ui.theme.CaRouleTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as CaRouleApp

        setContent {
            CaRouleTheme {
                var editingSettings by remember { mutableStateOf(app.settings.load() == null) }
                if (editingSettings) {
                    val initial = app.settings.load()
                    SettingsScreen(
                        initial = initial,
                        testConnection = { app.server(it).me() },
                        onSave = { settings, firstName ->
                            app.settings.save(settings, firstName)
                            app.engine.settingsChanged()
                            editingSettings = false
                        },
                        onBack = if (initial != null) ({ editingSettings = false }) else null,
                    )
                } else {
                    var contacts by remember { mutableStateOf(app.contactStore.list()) }
                    TrackingScreen(
                        status = app.engine.status,
                        firstName = app.settings.loadFirstName(),
                        contacts = contacts,
                        smsDeliveries = app.notifyContactsAtStartUseCase.deliveries,
                        onSmsDeliveriesSeen = app.notifyContactsAtStartUseCase::clearDeliveries,
                        onAddContact = { picked ->
                            // A number already in the list is not added twice: the contact already there is returned.
                            val number = picked.phone.filter { it.isDigit() || it == '+' }
                            contacts.find { it.phone.filter { c -> c.isDigit() || c == '+' } == number }
                                ?: app.contactStore.add(picked.name, picked.phone, picked.photo).also { contacts = app.contactStore.list() }
                        },
                        onRemoveContact = { contact ->
                            app.contactStore.remove(contact.id)
                            contacts = app.contactStore.list()
                        },
                        onPermissionDenied = { app.engine.report(TrackingProblem.LocationPermissionMissing) },
                        onEditSettings = { editingSettings = true },
                    )
                }
            }
        }
    }
}
