package app.caroule.account.adapter.outbound

import app.caroule.account.model.Account
import app.caroule.account.model.User
import app.caroule.account.port.UnknownEmailException
import app.caroule.account.usecase.MemoryAccountStore
import app.caroule.shared.adapter.outbound.CaRouleHttpClient
import app.caroule.shared.adapter.outbound.HttpException
import app.caroule.shared.port.TokenRejectedException
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** The account routes, with the token added as in CaRouleApp ([AccountTokenInterceptor]). */
class HttpAccountApiTest {
    private val mockWebServer = MockWebServer()
    private val accountStore = MemoryAccountStore()
    private lateinit var httpAccountApi: HttpAccountApi

    @Before
    fun setUp() {
        mockWebServer.start()
        val okHttpClient = OkHttpClient.Builder().addInterceptor(AccountTokenInterceptor(accountStore)).build()
        httpAccountApi = HttpAccountApi(CaRouleHttpClient(mockWebServer.url("/").toString(), okHttpClient))
    }

    @After
    fun tearDown() = mockWebServer.close()

    private fun respond(code: Int, body: String = "") =
        mockWebServer.enqueue(MockResponse.Builder().code(code).body(body).build())

    private fun signIn() = accountStore.save(Account("secret", User(1, "julien@example.com", "Julien")))

    @Test
    fun `signInWithGoogle sends the Google ID token without any API token and returns the account`() = runTest {
        respond(201, """{"token":"new-token","user":{"id":1,"email":"julien@example.com","firstName":"Julien"}}""")
        assertEquals(Account("new-token", User(1, "julien@example.com", "Julien")), httpAccountApi.signInWithGoogle("google-jwt"))
        val request = mockWebServer.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/auth/google", request.target)
        assertEquals("""{"googleIdToken":"google-jwt"}""", request.body?.utf8())
        assertEquals(null, request.headers["Authorization"])
    }

    @Test
    fun `signInWithGoogle reports an address the admin did not declare`() = runTest {
        respond(403, """{"error":"unknown_email"}""")
        try {
            httpAccountApi.signInWithGoogle("google-jwt")
            fail("expected UnknownEmailException")
        } catch (_: UnknownEmailException) {
        }
    }

    @Test
    fun `signInWithGoogle reports a refused Google ID token as an error, not as a refused API token`() = runTest {
        respond(401, """{"error":"invalid_google_id_token"}""")
        try {
            httpAccountApi.signInWithGoogle("google-jwt")
            fail("expected HttpException")
        } catch (e: HttpException) {
            assertEquals(401, e.status)
        }
    }

    @Test
    fun `me sends the bearer token`() = runTest {
        signIn()
        respond(200, """{"id":1,"email":"julien@example.com","firstName":"Julien"}""")
        assertEquals(User(1, "julien@example.com", "Julien"), httpAccountApi.me())
        val request = mockWebServer.takeRequest()
        assertEquals("/api/users/me", request.target)
        assertEquals("Bearer secret", request.headers["Authorization"])
    }

    @Test
    fun `me reports a refused token`() = runTest {
        signIn()
        respond(401, """{"error":"unauthorized"}""")
        try {
            httpAccountApi.me()
            fail("expected TokenRejectedException")
        } catch (_: TokenRejectedException) {
        }
    }
}
