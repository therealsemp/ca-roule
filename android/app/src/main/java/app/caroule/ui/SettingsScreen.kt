package app.caroule.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.caroule.domain.model.User
import app.caroule.domain.model.ServerSettings
import java.io.IOException
import kotlinx.coroutines.launch

/** Server URL and token, entered once (US4). */
@Composable
fun SettingsScreen(
    initial: ServerSettings?,
    testConnection: suspend (ServerSettings) -> User,
    onSave: (ServerSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    var url by remember { mutableStateOf(initial?.serverUrl ?: "https://") }
    var token by remember { mutableStateOf(initial?.token ?: "") }
    var testResult by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val settings = ServerSettings(url.trim(), token.trim())
    val complete = settings.serverUrl.startsWith("http") && settings.token.isNotEmpty()

    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(
            value = url,
            onValueChange = { url = it; testResult = null },
            label = { Text("Server URL") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = token,
            onValueChange = { token = it; testResult = null },
            label = { Text("Personal token") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                enabled = complete && !testing,
                onClick = {
                    testing = true
                    scope.launch {
                        testResult = try {
                            "Connected as ${testConnection(settings).firstName}"
                        } catch (e: IOException) {
                            "Connection failed: ${e.message}"
                        } catch (e: IllegalArgumentException) {
                            "Invalid server URL"
                        }
                        testing = false
                    }
                },
            ) { Text(if (testing) "Testing…" else "Test connection") }
            Button(enabled = complete, onClick = { onSave(settings) }) { Text("Save") }
        }
        testResult?.let { Text(it) }
    }
}
