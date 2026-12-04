package app.caroule.account.usecase

import app.caroule.account.model.Account
import app.caroule.account.model.User
import app.caroule.account.port.AccountApi
import app.caroule.account.port.AccountStore
import app.caroule.account.port.UnknownEmailException
import app.caroule.shared.port.TokenRejectedException
import java.io.IOException

class FakeAccountApi : AccountApi {
    var online = true
    var tokenValid = true
    /** The Google addresses the admin declared; the fake Google ID token is the address itself. */
    var declaredEmails = setOf("test@example.com")
    var meCalls = 0

    override suspend fun signInWithGoogle(googleIdToken: String): Account {
        if (!online) throw IOException("offline")
        if (googleIdToken !in declaredEmails) throw UnknownEmailException("HTTP 403: unknown_email")
        tokenValid = true
        return Account("token-of-$googleIdToken", User(1, googleIdToken, "Test"))
    }

    override suspend fun me(): User {
        meCalls++
        if (!online) throw IOException("offline")
        if (!tokenValid) throw TokenRejectedException("HTTP 401: unauthorized")
        return User(1, "test@example.com", "Test")
    }
}

class MemoryAccountStore(private var account: Account? = null) : AccountStore {
    override fun load() = account
    override fun save(account: Account) {
        this.account = account
    }
    override fun clear() {
        account = null
    }
}
