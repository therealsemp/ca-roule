package app.caroule.adapter.outbound

import app.caroule.domain.model.RideInProgress
import app.caroule.domain.model.TrackPointPacket
import app.caroule.domain.model.ServerSettings
import app.caroule.domain.model.TrackPoint
import app.caroule.domain.model.User
import app.caroule.domain.port.SendResult
import app.caroule.domain.port.TokenRejectedException
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class HttpCaRouleApiTest {
    private val mockWebServer = MockWebServer()
    private lateinit var httpCaRouleApi: HttpCaRouleApi

    @Before
    fun setUp() {
        mockWebServer.start()
        // Trailing slash on purpose: it must be ignored.
        httpCaRouleApi = HttpCaRouleApi({ ServerSettings(mockWebServer.url("/").toString(), "secret") })
    }

    @After
    fun tearDown() = mockWebServer.close()

    private val packet = TrackPointPacket(listOf(TrackPoint(1000, 45.5, 5.25, 4.0), TrackPoint(2000, -12.0, 170.0, null)))

    private fun respond(code: Int, body: String = "") =
        mockWebServer.enqueue(MockResponse.Builder().code(code).body(body).build())

    @Test
    fun `me sends the bearer token`() = runTest {
        respond(200, """{"id":1,"email":"julien@example.com","firstName":"Julien"}""")
        assertEquals(User(1, "julien@example.com", "Julien"), httpCaRouleApi.me())
        val request = mockWebServer.takeRequest()
        assertEquals("/api/users/me", request.target)
        assertEquals("Bearer secret", request.headers["Authorization"])
    }

    @Test
    fun `createRide returns the ride and its share link`() = runTest {
        respond(201, """{"id":"abc","shareUrl":"https://x/s/t","startedAt":42}""")
        assertEquals(RideInProgress("abc", "https://x/s/t", 42), httpCaRouleApi.createRide())
        val request = mockWebServer.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/rides", request.target)
    }

    @Test
    fun `sendTrackPointPacket posts the points as JSON objects`() = runTest {
        respond(204)
        assertEquals(SendResult.ACCEPTED, httpCaRouleApi.sendTrackPointPacket("abc", packet))
        val request = mockWebServer.takeRequest()
        assertEquals("/api/rides/abc/track-point-packets", request.target)
        assertEquals(
            """{"p":[{"t":1000,"lat":45.5,"lon":5.25,"acc":4.0},{"t":2000,"lat":-12.0,"lon":170.0,"acc":null}]}""",
            request.body?.utf8(),
        )
    }

    @Test
    fun `stopRide posts to the ride`() = runTest {
        respond(200, """{"id":"abc","endedAt":42}""")
        httpCaRouleApi.stopRide("abc")
        assertEquals("/api/rides/abc/stop", mockWebServer.takeRequest().target)
    }

    @Test
    fun `sendTrackPointPacket reports an invalid packet as rejected`() = runTest {
        respond(400, """{"error":"invalid_track_point_packet","message":"x"}""")
        assertEquals(SendResult.REJECTED, httpCaRouleApi.sendTrackPointPacket("abc", packet))
    }

    @Test
    fun `sendTrackPointPacket reports an ended or unknown ride as ended`() = runTest {
        respond(409, """{"error":"ride_ended"}""")
        assertEquals(SendResult.RIDE_ENDED, httpCaRouleApi.sendTrackPointPacket("abc", packet))
        respond(404, """{"error":"ride_not_found"}""")
        assertEquals(SendResult.RIDE_ENDED, httpCaRouleApi.sendTrackPointPacket("abc", packet))
    }

    @Test
    fun `sendTrackPointPacket throws on mockWebServer errors, to be retried`() = runTest {
        respond(500)
        try {
            httpCaRouleApi.sendTrackPointPacket("abc", packet)
            fail("expected HttpException")
        } catch (e: HttpException) {
            assertEquals(500, e.status)
        }
    }

    @Test
    fun `a refused token is reported as such by every call`() = runTest {
        val calls = listOf<suspend () -> Unit>(
            { httpCaRouleApi.me() },
            { httpCaRouleApi.createRide() },
            { httpCaRouleApi.sendTrackPointPacket("abc", packet) },
            { httpCaRouleApi.stopRide("abc") },
        )
        for (call in calls) {
            respond(401, """{"error":"unauthorized"}""")
            try {
                call()
                fail("expected TokenRejectedException")
            } catch (_: TokenRejectedException) {
            }
        }
    }
}
