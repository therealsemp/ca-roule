package app.caroule.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.caroule.R
import app.caroule.domain.model.ServerSettings
import app.caroule.domain.model.User
import app.caroule.ui.theme.brand
import java.io.IOException
import kotlinx.coroutines.launch

/** Server URL and token, entered once (US4). [onBack] is null when the app is not configured yet. */
@Composable
fun SettingsScreen(
    initial: ServerSettings?,
    testConnection: suspend (ServerSettings) -> User,
    onSave: (ServerSettings) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    var url by remember { mutableStateOf(initial?.serverUrl ?: "https://") }
    var token by remember { mutableStateOf(initial?.token ?: "") }
    var testResult by remember { mutableStateOf<TestResult?>(null) }
    var testing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val settings = ServerSettings(url.trim(), token.trim())
    val complete = settings.serverUrl.startsWith("http") && settings.token.isNotEmpty()
    if (onBack != null) BackHandler(onBack = onBack)

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = brand.violet,
        unfocusedBorderColor = brand.border,
        focusedLabelColor = brand.violetText,
        cursorColor = brand.violet,
        focusedContainerColor = brand.surface,
        unfocusedContainerColor = brand.surface,
    )

    Column(
        modifier
            .fillMaxSize()
            .background(brand.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(56.dp)) {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.ic_arrow_left), stringResource(R.string.settings_back), tint = brand.text)
                }
            } else {
                Image(painterResource(R.drawable.logo_mark), contentDescription = null, modifier = Modifier.size(36.dp))
                Spacer(Modifier.width(12.dp))
            }
            Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineSmall, color = brand.text)
        }

        OutlinedTextField(
            value = url,
            onValueChange = { url = it; testResult = null },
            label = { Text(stringResource(R.string.settings_server_url)) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = fieldColors,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = token,
            onValueChange = { token = it; testResult = null },
            label = { Text(stringResource(R.string.settings_token)) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = fieldColors,
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth(),
        )

        testResult?.let { result ->
            val ok = result is TestResult.Connected
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(if (ok) brand.greenSoft else brand.redSoft).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painterResource(if (ok) R.drawable.ic_check else R.drawable.ic_alert),
                    contentDescription = null,
                    tint = if (ok) brand.green else brand.red,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(12.dp))
                Text(result.text(), color = brand.text, style = MaterialTheme.typography.bodyMedium)
            }
        }

        Spacer(Modifier.weight(1f))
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
            shape = RoundedCornerShape(30.dp),
            border = BorderStroke(1.dp, brand.border),
            modifier = Modifier.fillMaxWidth().height(52.dp),
        ) {
            Text(
                stringResource(if (testing) R.string.settings_testing else R.string.settings_test),
                color = brand.violetText,
                style = MaterialTheme.typography.labelLarge,
            )
        }
        Button(
            enabled = complete,
            onClick = { onSave(settings) },
            shape = RoundedCornerShape(30.dp),
            colors = ButtonDefaults.buttonColors(containerColor = brand.violet),
            modifier = Modifier.fillMaxWidth().height(60.dp),
        ) { Text(stringResource(R.string.settings_save), style = MaterialTheme.typography.labelLarge) }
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
