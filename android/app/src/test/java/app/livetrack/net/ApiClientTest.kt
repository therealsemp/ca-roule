package app.livetrack.net

import app.livetrack.tracking.Batch
import app.livetrack.tracking.Point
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

    private fun respond(code: Int, body: String = "") =
        server.enqueue(MockResponse.Builder().code(code).body(body).build())

    @Test
    fun `me sends the bearer token`() = runTest {
        respond(200, """{"id":1,"name":"Julien"}""")
        assertEquals(User(1, "Julien"), client.me())
        val request = server.takeRequest()
        assertEquals("/api/me", request.target)
        assertEquals("Bearer secret", request.headers["Authorization"])
    }

    @Test
    fun `createSession parses the response`() = runTest {
        respond(201, """{"id":"abc","shareUrl":"https://x/s/t","startedAt":42}""")
        assertEquals(CreatedSession("abc", "https://x/s/t", 42), client.createSession())
        assertEquals("POST", server.takeRequest().method)
    }

    @Test
    fun `sendBatch posts the batch JSON`() = runTest {
        respond(204)
        val batch = Batch(0, listOf(Point(1, 45.0, 5.0, null)))
        assertEquals(SendResult.ACCEPTED, client.sendBatch("abc", batch))
        val request = server.takeRequest()
        assertEquals("/api/sessions/abc/batches", request.target)
        assertEquals(batch.toJson(), request.body?.utf8())
    }

    @Test
    fun `sendBatch reports final refusals as rejected`() = runTest {
        for (code in listOf(400, 404, 409)) {
            respond(code, """{"error":"x"}""")
            assertEquals(SendResult.REJECTED, client.sendBatch("abc", Batch(0, emptyList())))
        }
    }

    @Test
    fun `sendBatch throws on errors worth retrying`() = runTest {
        for (code in listOf(401, 500)) {
            respond(code)
            try {
                client.sendBatch("abc", Batch(0, emptyList()))
                fail("expected HttpException for $code")
            } catch (e: HttpException) {
                assertEquals(code, e.status)
            }
        }
    }
}
