package app.caroule.adapter.http

import app.caroule.domain.model.ActiveRide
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

class HttpRideServerTest {
    private val server = MockWebServer()
    private lateinit var client: HttpRideServer

    @Before
    fun setUp() {
        server.start()
        // Trailing slash on purpose: it must be ignored.
        client = HttpRideServer({ ServerSettings(server.url("/").toString(), "secret") })
    }

    @After
    fun tearDown() = server.close()

    private val packet = TrackPointPacket(listOf(TrackPoint(1000, 45.5, 5.25, 4.0), TrackPoint(2000, -12.0, 170.0, null)))

    private fun respond(code: Int, body: String = "") =
        server.enqueue(MockResponse.Builder().code(code).body(body).build())

    @Test
    fun `me sends the bearer token`() = runTest {
        respond(200, """{"id":1,"email":"julien@example.com","firstName":"Julien"}""")
        assertEquals(User(1, "julien@example.com", "Julien"), client.me())
        val request = server.takeRequest()
        assertEquals("/api/users/me", request.target)
        assertEquals("Bearer secret", request.headers["Authorization"])
    }

    @Test
    fun `createRide returns the ride and its share link`() = runTest {
        respond(201, """{"id":"abc","shareUrl":"https://x/s/t","startedAt":42}""")
        assertEquals(ActiveRide("abc", "https://x/s/t", 42), client.createRide())
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/rides", request.target)
    }

    @Test
    fun `sendTrackPointPacket posts the points as JSON objects`() = runTest {
        respond(204)
        assertEquals(SendResult.ACCEPTED, client.sendTrackPointPacket("abc", packet))
        val request = server.takeRequest()
        assertEquals("/api/rides/abc/track-point-packets", request.target)
        assertEquals(
            """{"p":[{"t":1000,"lat":45.5,"lon":5.25,"acc":4.0},{"t":2000,"lat":-12.0,"lon":170.0,"acc":null}]}""",
            request.body?.utf8(),
        )
    }

    @Test
    fun `stopRide posts to the ride`() = runTest {
        respond(200, """{"id":"abc","endedAt":42}""")
        client.stopRide("abc")
        assertEquals("/api/rides/abc/stop", server.takeRequest().target)
    }

    @Test
    fun `sendTrackPointPacket reports an invalid packet as rejected`() = runTest {
        respond(400, """{"error":"invalid_track_point_packet","message":"x"}""")
        assertEquals(SendResult.REJECTED, client.sendTrackPointPacket("abc", packet))
    }

    @Test
    fun `sendTrackPointPacket reports an ended or unknown ride as ended`() = runTest {
        respond(409, """{"error":"ride_ended"}""")
        assertEquals(SendResult.RIDE_ENDED, client.sendTrackPointPacket("abc", packet))
        respond(404, """{"error":"ride_not_found"}""")
        assertEquals(SendResult.RIDE_ENDED, client.sendTrackPointPacket("abc", packet))
    }

    @Test
    fun `sendTrackPointPacket throws on server errors, to be retried`() = runTest {
        respond(500)
        try {
            client.sendTrackPointPacket("abc", packet)
            fail("expected HttpException")
        } catch (e: HttpException) {
            assertEquals(500, e.status)
        }
    }

    @Test
    fun `a refused token is reported as such by every call`() = runTest {
        val calls = listOf<suspend () -> Unit>(
            { client.me() },
            { client.createRide() },
            { client.sendTrackPointPacket("abc", packet) },
            { client.stopRide("abc") },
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
