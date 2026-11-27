package app.livetrack.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.livetrack.LiveTrackApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as LiveTrackApp

        setContent {
            MaterialTheme(colorScheme = if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                var editingSettings by remember { mutableStateOf(app.settings.load() == null) }
                Scaffold(modifier = Modifier.fillMaxSize()) { padding ->
                    val modifier = Modifier.padding(padding)
                    if (editingSettings) {
                        SettingsScreen(
                            initial = app.settings.load(),
                            testConnection = { app.api(it).me() },
                            onSave = {
                                app.settings.save(it)
                                editingSettings = false
                            },
                            modifier = modifier,
                        )
                    } else {
                        TrackingScreen(onEditSettings = { editingSettings = true }, modifier = modifier)
                    }
                }
            }
        }
    }
}
