package app.caroule.account.adapter.outbound

import app.caroule.account.port.AccountStore
import app.caroule.shared.adapter.outbound.AccountTokenNeeded
import java.io.IOException
import okhttp3.Interceptor
import okhttp3.Response

/**
 * Adds the token of the account signed in on the phone to the requests that need it ([AccountTokenNeeded]), for
 * the HTTP adapters of every domain. The token is read at each request, so signing in again applies at once.
 */
class AccountTokenInterceptor(private val accountStore: AccountStore) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.tag(AccountTokenNeeded::class.java) == null) return chain.proceed(request)
        val token = accountStore.load()?.token ?: throw IOException("Not signed in")
        return chain.proceed(request.newBuilder().header("Authorization", "Bearer $token").build())
    }
}
