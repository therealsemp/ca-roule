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
                    TrackingScreen(
                        status = app.engine.status,
                        firstName = app.settings.loadFirstName(),
                        onPermissionDenied = { app.engine.report(TrackingProblem.LocationPermissionMissing) },
                        onEditSettings = { editingSettings = true },
                    )
                }
            }
        }
    }
}
