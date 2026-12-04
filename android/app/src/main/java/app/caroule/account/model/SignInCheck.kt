package app.caroule.account.model

/** What the check at launch found out about the cyclist's sign-in (US14, US23). */
sealed interface SignInCheck {
    /** The server accepted the token, or was not asked (during a ride): the home screen can start a ride. */
    data class SignedIn(val account: Account) : SignInCheck

    /** Never signed in on this phone, or the server refused the token: the cyclist must sign in with Google. */
    data object SignInNeeded : SignInCheck

    /** The server could not be reached: the saved [account] is shown, but no ride can start until it answers. */
    data class ServerUnreachable(val account: Account) : SignInCheck
}
