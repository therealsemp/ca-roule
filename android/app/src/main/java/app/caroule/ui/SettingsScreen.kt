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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.caroule.domain.model.User
import app.caroule.R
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
    var testResult by remember { mutableStateOf<TestResult?>(null) }
    var testing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val settings = ServerSettings(url.trim(), token.trim())
    val complete = settings.serverUrl.startsWith("http") && settings.token.isNotEmpty()

    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(
            value = url,
            onValueChange = { url = it; testResult = null },
            label = { Text(stringResource(R.string.settings_server_url)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = token,
            onValueChange = { token = it; testResult = null },
            label = { Text(stringResource(R.string.settings_token)) },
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
                            TestResult.Connected(testConnection(settings).firstName)
                        } catch (e: IOException) {
                            TestResult.Failed(e.message.orEmpty())
                        } catch (_: IllegalArgumentException) {
                            TestResult.InvalidUrl
                        }
                        testing = false
                    }
                },
            ) { Text(stringResource(if (testing) R.string.settings_testing else R.string.settings_test)) }
            Button(enabled = complete, onClick = { onSave(settings) }) { Text(stringResource(R.string.settings_save)) }
        }
        testResult?.let { Text(it.text()) }
    }
}

/** Outcome of the "Test connection" button. */
private sealed interface TestResult {
    data class Connected(val firstName: String) : TestResult
    data class Failed(val cause: String) : TestResult
    data object InvalidUrl : TestResult
}

@Composable
private fun TestResult.text(): String = when (this) {
    is TestResult.Connected -> stringResource(R.string.settings_connected_as, firstName)
    is TestResult.Failed -> stringResource(R.string.settings_connection_failed, cause)
    TestResult.InvalidUrl -> stringResource(R.string.settings_invalid_url)
}
