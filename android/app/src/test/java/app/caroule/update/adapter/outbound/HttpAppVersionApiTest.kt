package app.caroule.update.adapter.outbound

import app.caroule.shared.adapter.outbound.CaRouleHttpClient
import app.caroule.update.model.AppVersion
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class HttpAppVersionApiTest {
    private val mockWebServer = MockWebServer()
    private lateinit var httpAppVersionApi: HttpAppVersionApi

    @Before
    fun setUp() {
        mockWebServer.start()
        httpAppVersionApi = HttpAppVersionApi(CaRouleHttpClient(mockWebServer.url("/").toString(), OkHttpClient()))
    }

    @After
    fun tearDown() = mockWebServer.close()

    private fun respond(code: Int, body: String = "") =
        mockWebServer.enqueue(MockResponse.Builder().code(code).body(body).build())

    @Test
    fun `latestAppVersion reads the published version, without the API token, and gives the full APK address`() = runTest {
        respond(200, """{"versionCode":3567120,"versionName":"2026.12.03 (1b96611)","apkUrl":"/app/caroule.apk"}""")
        assertEquals(
            AppVersion(3567120, "2026.12.03 (1b96611)", mockWebServer.url("/app/caroule.apk").toString()),
            httpAppVersionApi.latestAppVersion(),
        )
        val request = mockWebServer.takeRequest()
        assertEquals("GET", request.method)
        assertEquals("/app/version.json", request.target)
        assertNull(request.headers["Authorization"])
    }

    @Test
    fun `latestAppVersion is null when the server publishes no version`() = runTest {
        respond(404)
        assertNull(httpAppVersionApi.latestAppVersion())
    }
}
