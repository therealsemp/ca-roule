package app.caroule.ride.adapter.outbound

import app.caroule.ride.model.RideInProgress
import app.caroule.ride.model.RideType
import app.caroule.ride.model.TrackPoint
import app.caroule.ride.model.TrackPointPacket
import app.caroule.ride.port.SendResult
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

class HttpRideApiTest {
    private val mockWebServer = MockWebServer()
    private lateinit var httpRideApi: HttpRideApi

    @Before
    fun setUp() {
        mockWebServer.start()
        // Trailing slash on purpose: it must be ignored.
        httpRideApi = HttpRideApi(CaRouleHttpClient(mockWebServer.url("/").toString(), OkHttpClient()))
    }

    @After
    fun tearDown() = mockWebServer.close()

    private val packet = TrackPointPacket(listOf(TrackPoint(1000, 45.5, 5.25, 4.0, alt = 212.4), TrackPoint(2000, -12.0, 170.0, null)))

    private fun respond(code: Int, body: String = "") =
        mockWebServer.enqueue(MockResponse.Builder().code(code).body(body).build())

    @Test
    fun `createRide sends the ride type and returns the ride and its share link`() = runTest {
        respond(201, """{"id":"abc","shareUrl":"https://x/s/t","startedAt":42}""")
        assertEquals(RideInProgress("abc", "https://x/s/t", 42, RideType.RUNNING), httpRideApi.createRide(RideType.RUNNING))
        val request = mockWebServer.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/rides", request.target)
        assertEquals("""{"type":"running"}""", request.body?.utf8())
    }

    @Test
    fun `createRide names every ride type as in the API`() = runTest {
        val expected = mapOf(RideType.CYCLING to "cycling", RideType.RUNNING to "running", RideType.WALKING to "walking")
        for ((rideType, apiName) in expected) {
            respond(201, """{"id":"abc","shareUrl":"https://x/s/t","startedAt":42}""")
            httpRideApi.createRide(rideType)
            assertEquals("""{"type":"$apiName"}""", mockWebServer.takeRequest().body?.utf8())
        }
    }

    @Test
    fun `sendTrackPointPacket posts the points as JSON objects, the altitude only when measured`() = runTest {
        respond(204)
        assertEquals(SendResult.ACCEPTED, httpRideApi.sendTrackPointPacket("abc", packet))
        val request = mockWebServer.takeRequest()
        assertEquals("/api/rides/abc/track-point-packets", request.target)
        assertEquals(
            """{"p":[{"t":1000,"lat":45.5,"lon":5.25,"acc":4.0,"alt":212.4},{"t":2000,"lat":-12.0,"lon":170.0,"acc":null}]}""",
            request.body?.utf8(),
        )
    }

    @Test
    fun `stopRide posts to the ride`() = runTest {
        respond(200, """{"id":"abc","endedAt":42}""")
        httpRideApi.stopRide("abc")
        assertEquals("/api/rides/abc/stop", mockWebServer.takeRequest().target)
    }

    @Test
    fun `sendTrackPointPacket reports an invalid packet as rejected`() = runTest {
        respond(400, """{"error":"invalid_track_point_packet","message":"x"}""")
        assertEquals(SendResult.REJECTED, httpRideApi.sendTrackPointPacket("abc", packet))
    }

    @Test
    fun `sendTrackPointPacket reports an ended or unknown ride as ended`() = runTest {
        respond(409, """{"error":"ride_ended"}""")
        assertEquals(SendResult.RIDE_ENDED, httpRideApi.sendTrackPointPacket("abc", packet))
        respond(404, """{"error":"ride_not_found"}""")
        assertEquals(SendResult.RIDE_ENDED, httpRideApi.sendTrackPointPacket("abc", packet))
    }

    @Test
    fun `sendTrackPointPacket throws on server errors, to be retried`() = runTest {
        respond(500)
        try {
            httpRideApi.sendTrackPointPacket("abc", packet)
            fail("expected HttpException")
        } catch (e: HttpException) {
            assertEquals(500, e.status)
        }
    }

    @Test
    fun `a refused token is reported as such by every call`() = runTest {
        val calls = listOf<suspend () -> Unit>(
            { httpRideApi.createRide(RideType.CYCLING) },
            { httpRideApi.sendTrackPointPacket("abc", packet) },
            { httpRideApi.stopRide("abc") },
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
