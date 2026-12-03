package app.caroule.ui

import android.app.Activity
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import app.caroule.BuildConfig
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential

/** What the Google account picker gave. */
sealed interface GoogleSignInResult {
    /** [idToken] proves to the server that the cyclist owns [email]. */
    data class SignedIn(val idToken: String, val email: String) : GoogleSignInResult

    /** The cyclist closed the account picker. */
    data object Cancelled : GoogleSignInResult

    /** No Google account on the phone, or none allowed for the app (not a test user of the Google Cloud project). */
    data object NoGoogleAccount : GoogleSignInResult

    data class Failed(val cause: String?) : GoogleSignInResult
}

/**
 * Shows Google's account picker ("Sign in with Google", Credential Manager) and returns an ID token meant for the
 * server: its audience is the Web client of the Google Cloud project (docs/google-cloud-setup.md).
 */
suspend fun signInWithGoogle(activity: Activity): GoogleSignInResult {
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID).build())
        .build()
    val credential = try {
        CredentialManager.create(activity).getCredential(activity, request).credential
    } catch (_: GetCredentialCancellationException) {
        return GoogleSignInResult.Cancelled
    } catch (_: NoCredentialException) {
        return GoogleSignInResult.NoGoogleAccount
    } catch (e: GetCredentialException) {
        return GoogleSignInResult.Failed(e.message)
    }
    if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
        return GoogleSignInResult.Failed("Unexpected credential ${credential.type}")
    }
    val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
    return GoogleSignInResult.SignedIn(googleIdTokenCredential.idToken, googleIdTokenCredential.id)
}
