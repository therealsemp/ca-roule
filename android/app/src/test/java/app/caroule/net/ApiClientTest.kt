package app.caroule.net

import app.caroule.tracking.Batch
import app.caroule.tracking.TrackPoint
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class ApiClientTest {
    private val server = MockWebServer()
    private lateinit var client: ApiClient

    @Before
    fun setUp() {
        server.start()
        // Trailing slash on purpose: it must be ignored.
        client = ApiClient(server.url("/").toString(), "secret")
    }

    @After
    fun tearDown() = server.close()

    private val batch = Batch(listOf(TrackPoint(1, 45.0, 5.0, null)))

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
    fun `createRide parses the response`() = runTest {
        respond(201, """{"id":"abc","shareUrl":"https://x/s/t","startedAt":42}""")
        assertEquals(CreatedRide("abc", "https://x/s/t", 42), client.createRide())
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/rides", request.target)
    }

    @Test
    fun `sendBatch posts the batch JSON`() = runTest {
        respond(204)
        assertEquals(SendResult.ACCEPTED, client.sendBatch("abc", batch))
        val request = server.takeRequest()
        assertEquals("/api/rides/abc/batches", request.target)
        assertEquals(batch.toJson(), request.body?.utf8())
    }

    @Test
    fun `stopRide posts to the ride`() = runTest {
        respond(200, """{"id":"abc","endedAt":42}""")
        client.stopRide("abc")
        assertEquals("/api/rides/abc/stop", server.takeRequest().target)
    }

    @Test
    fun `sendBatch reports final refusals as rejected`() = runTest {
        for (code in listOf(400, 404, 409)) {
            respond(code, """{"error":"x"}""")
            assertEquals(SendResult.REJECTED, client.sendBatch("abc", batch))
        }
    }

    @Test
    fun `sendBatch throws on errors worth retrying`() = runTest {
        for (code in listOf(401, 500)) {
            respond(code)
            try {
                client.sendBatch("abc", batch)
                fail("expected HttpException for $code")
            } catch (e: HttpException) {
                assertEquals(code, e.status)
            }
        }
    }
}
