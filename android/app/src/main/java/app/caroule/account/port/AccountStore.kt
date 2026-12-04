package app.caroule.account.port

import app.caroule.account.model.Account

/** Keeps the account signed in on this phone; the token must never be stored in clear text. */
interface AccountStore {
    /** Null until the cyclist signs in. */
    fun load(): Account?

    fun save(account: Account)

    /** Forgets the account: the cyclist has to sign in again. */
    fun clear()
}
