package app.caroule.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.caroule.R
import app.caroule.account.port.UnknownEmailException
import app.caroule.ui.theme.brand
import java.io.IOException
import kotlinx.coroutines.launch

/**
 * The only screen before the cyclist is signed in (US14): "Se connecter avec Google". [pickGoogleAccount] shows
 * Google's account picker, [signIn] exchanges the ID token with the server; [onSignedIn] follows a success.
 */
@Composable
fun SignInScreen(
    pickGoogleAccount: suspend () -> GoogleSignInResult,
    signIn: suspend (googleIdToken: String) -> Unit,
    onSignedIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var signingIn by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<SignInError?>(null) }
    val scope = rememberCoroutineScope()

    fun start() {
        signingIn = true
        error = null
        scope.launch {
            val picked = pickGoogleAccount()
            error = when (picked) {
                is GoogleSignInResult.SignedIn -> try {
                    signIn(picked.idToken)
                    null
                } catch (_: UnknownEmailException) {
                    SignInError.UnknownEmail(picked.email)
                } catch (e: IOException) {
                    SignInError.Failed(e.message)
                }
                GoogleSignInResult.Cancelled -> null
                GoogleSignInResult.NoGoogleAccount -> SignInError.NoGoogleAccount
                is GoogleSignInResult.Failed -> SignInError.Failed(picked.cause)
            }
            signingIn = false
            if (error == null && picked is GoogleSignInResult.SignedIn) onSignedIn()
        }
    }

    HomeBackground(modifier) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Same place for the logo and the title as on the home screen.
            Spacer(Modifier.weight(0.15f))
            Image(painterResource(R.drawable.logo_mark), contentDescription = null, modifier = Modifier.size(104.dp))
            Spacer(Modifier.height(4.dp))
            Text(stringResource(R.string.signin_title), style = MaterialTheme.typography.displayLarge, color = brand.text)
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(R.string.signin_text),
                style = MaterialTheme.typography.bodyLarge,
                color = brand.muted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.weight(0.8f).heightIn(min = 48.dp))
            error?.let {
                ErrorCard(it.text())
                Spacer(Modifier.height(16.dp))
            }
            Button(
                onClick = ::start,
                enabled = !signingIn,
                shape = RoundedCornerShape(30.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = brand.violet,
                    disabledContainerColor = brand.violet.copy(alpha = 0.6f),
                    disabledContentColor = Color.White,
                ),
                modifier = Modifier.fillMaxWidth().height(60.dp),
            ) {
                if (signingIn) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    // Google's G, in a white disc so that its colours stay as they are on the violet.
                    Box(Modifier.size(28.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                        Image(painterResource(R.drawable.ic_google_g), contentDescription = null, modifier = Modifier.size(16.dp))
                    }
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    stringResource(if (signingIn) R.string.signin_signing_in else R.string.signin_button),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            // As on the home screen: the button low, just above the cyclist, who hides the version here too.
            Spacer(Modifier.weight(0.05f))
            Spacer(Modifier.height(42.dp))
            VersionBehindCyclist()
        }
    }
}

@Composable
private fun ErrorCard(text: String) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(brand.redSoft).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        Icon(painterResource(R.drawable.ic_alert), contentDescription = null, tint = brand.red, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(text, color = brand.text, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Why signing in did not work. Closing Google's account picker is not an error. */
private sealed interface SignInError {
    data class UnknownEmail(val email: String) : SignInError
    data object NoGoogleAccount : SignInError
    data class Failed(val cause: String?) : SignInError
}

@Composable
private fun SignInError.text(): String = when (this) {
    is SignInError.UnknownEmail -> stringResource(R.string.signin_unknown_email, email)
    SignInError.NoGoogleAccount -> stringResource(R.string.signin_no_google_account)
    is SignInError.Failed -> stringResource(R.string.signin_failed, cause.orEmpty())
}
