package app.caroule.account.adapter.outbound

import app.caroule.account.model.Account
import app.caroule.account.model.User
import app.caroule.account.usecase.MemoryAccountStore
import app.caroule.shared.adapter.outbound.CaRouleHttpClient
import java.io.IOException
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class AccountTokenInterceptorTest {
    private val mockWebServer = MockWebServer()
    private val accountStore = MemoryAccountStore()
    private lateinit var caRouleHttpClient: CaRouleHttpClient

    @Before
    fun setUp() {
        mockWebServer.start()
        val okHttpClient = OkHttpClient.Builder().addInterceptor(AccountTokenInterceptor(accountStore)).build()
        caRouleHttpClient = CaRouleHttpClient(mockWebServer.url("/").toString(), okHttpClient)
    }

    @After
    fun tearDown() = mockWebServer.close()

    private fun respondOk() = mockWebServer.enqueue(MockResponse.Builder().code(200).build())

    @Test
    fun `the token of the signed-in account is added to the calls that need it, read at each call`() = runTest {
        accountStore.save(Account("first", User(1, "test@example.com", "Test")))
        respondOk()
        caRouleHttpClient.call("GET", "/api/users/me") {}
        assertEquals("Bearer first", mockWebServer.takeRequest().headers["Authorization"])

        accountStore.save(Account("second", User(1, "test@example.com", "Test")))
        respondOk()
        caRouleHttpClient.call("GET", "/api/users/me") {}
        assertEquals("Bearer second", mockWebServer.takeRequest().headers["Authorization"])
    }

    @Test
    fun `calls that need the token fail when not signed in, without reaching the server`() = runTest {
        try {
            caRouleHttpClient.call("POST", "/api/rides", caRouleHttpClient.emptyBody) {}
            fail("expected IOException")
        } catch (e: IOException) {
            assertEquals("Not signed in", e.message)
        }
        assertEquals(0, mockWebServer.requestCount)
    }

    @Test
    fun `calls that need no token are sent without it, even when signed in`() = runTest {
        accountStore.save(Account("secret", User(1, "test@example.com", "Test")))
        respondOk()
        caRouleHttpClient.call("GET", "/app/version.json", authenticated = false) {}
        assertNull(mockWebServer.takeRequest().headers["Authorization"])
    }
}
