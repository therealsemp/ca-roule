package app.caroule.account.model

/** The cyclist signed in on this phone (US14): the API token given by the server and the user it belongs to. */
data class Account(val token: String, val user: User)
