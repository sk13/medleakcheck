package org.medleakcheck.record.data

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.medleakcheck.record.Samples
import org.medleakcheck.record.data.api.ApiClient
import org.medleakcheck.record.data.api.ApiException
import org.medleakcheck.record.data.api.isValidServerUrl
import org.medleakcheck.record.data.api.normalizeServerUrl
import org.medleakcheck.record.data.api.parseErrorDetail
import org.medleakcheck.record.data.model.Selection

class ApiClientTest {
    private lateinit var server: MockWebServer
    private var unauthorizedCalls = 0
    private var token: String? = "P-1001.secret"
    private lateinit var repo: RemoteRecordRepository

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        unauthorizedCalls = 0
        val api = ApiClient(
            baseUrl = { server.url("/").toString().trimEnd('/') },
            token = { token },
            onUnauthorized = { unauthorizedCalls++ },
        )
        repo = RemoteRecordRepository(api)
    }

    @After fun tearDown() = server.shutdown()

    private fun json(body: String, code: Int = 200) = MockResponse().setResponseCode(code).setHeader("Content-Type", "application/json").setBody(body)

    private fun failure(block: suspend () -> Unit): ApiException = runBlocking {
        try {
            block()
            fail("expected ApiException")
            error("unreachable")
        } catch (e: ApiException) {
            e
        }
    }

    @Test fun sendsBearerTokenAndDecodesExposure() = runBlocking {
        server.enqueue(json(Samples.text("me_exposure_lena")))
        val report = repo.exposure()
        assertEquals(96, report.exposureIndex)
        val request = server.takeRequest()
        assertEquals("/api/me/exposure", request.path)
        assertEquals("Bearer P-1001.secret", request.getHeader("Authorization"))
    }

    @Test fun publicEndpointsSendNoToken() = runBlocking {
        server.enqueue(json(Samples.text("personas")))
        assertEquals(12, repo.personas().size)
        assertNull(server.takeRequest().getHeader("Authorization"))
    }

    @Test fun demoLoginPostsPatientId() = runBlocking {
        server.enqueue(json(Samples.text("auth_token")))
        val auth = repo.demoLogin("P-1001")
        assertEquals("Lena Hoffmann", auth.patient.name)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/auth/demo-login", request.path)
        assertEquals("""{"patient_id":"P-1001"}""", request.body.readUtf8())
        assertNull(request.getHeader("Authorization"))
    }

    @Test fun minimumEvaluationSendsEmptyObject() = runBlocking {
        server.enqueue(json(Samples.text("evaluate_diab_lena")))
        repo.evaluate("STUDY-DIAB", null)
        val request = server.takeRequest()
        assertEquals("/api/me/studies/STUDY-DIAB/evaluate", request.path)
        assertEquals("{}", request.body.readUtf8())
    }

    @Test fun evaluationWithSelectionsSendsThem() = runBlocking {
        server.enqueue(json(Samples.text("evaluate_diab_lena")))
        repo.evaluate("STUDY-DIAB", listOf(Selection("sex", "full")))
        assertEquals("""{"selections":[{"category":"sex","level":"full"}]}""", server.takeRequest().body.readUtf8())
    }

    @Test fun http401SignsOut() {
        server.enqueue(json("""{"detail":"Invalid token"}""", 401))
        val e = failure { repo.exposure() }
        assertEquals(ApiException.Kind.UNAUTHORIZED, e.kind)
        assertEquals(1, unauthorizedCalls)
    }

    @Test fun http409IsAConflict() {
        server.enqueue(json("""{"detail":"You already gave consent to this study."}""", 409))
        val e = failure { repo.giveConsent("STUDY-DIAB", listOf(Selection("sex", "full"))) }
        assertEquals(ApiException.Kind.CONFLICT, e.kind)
        assertEquals("You already gave consent to this study.", e.message)
        assertEquals(0, unauthorizedCalls)
    }

    @Test fun http422CarriesTheServerMessage() {
        server.enqueue(json("""{"detail":"Missing required category: sex"}""", 422))
        val e = failure { repo.evaluate("STUDY-DIAB", emptyList()) }
        assertEquals(ApiException.Kind.UNPROCESSABLE, e.kind)
        assertEquals("Missing required category: sex", e.message)
    }

    @Test fun http500AndGarbageAreHandled() {
        server.enqueue(MockResponse().setResponseCode(500).setBody("oops"))
        assertEquals(ApiException.Kind.SERVER, failure { repo.exposure() }.kind)
        server.enqueue(json("this is not json"))
        assertEquals(ApiException.Kind.PARSE, failure { repo.exposure() }.kind)
    }

    @Test fun unreachableServerIsANetworkError() {
        val url = server.url("/").toString().trimEnd('/')
        server.shutdown()
        val api = ApiClient({ url }, { token }, {})
        val e = failure { RemoteRecordRepository(api).personas() }
        assertEquals(ApiException.Kind.NETWORK, e.kind)
    }

    @Test fun markAllReadAcceptsNoContent() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(204))
        repo.markAllAlertsRead()
        assertEquals("/api/me/alerts/read-all", server.takeRequest().path)
    }

    @Test fun withdrawPostsToTheConsent() = runBlocking {
        val withdrawn = Samples.text("me_consents_lena").trim().removePrefix("[").removeSuffix("]").replace("\"active\"", "\"withdrawn\"")
        server.enqueue(json(withdrawn))
        assertEquals("withdrawn", repo.withdraw("CON-1001-DIA").status)
        assertEquals("/api/me/consents/CON-1001-DIA/withdraw", server.takeRequest().path)
    }

    // ----------------------------------------------------------------------------- helpers
    @Test fun serverUrlNormalisation() {
        assertEquals("http://10.0.2.2:8000", normalizeServerUrl("  10.0.2.2:8000/ "))
        assertEquals("http://192.168.1.20:8000", normalizeServerUrl("http://192.168.1.20:8000///"))
        assertEquals("https://example.org", normalizeServerUrl("https://example.org"))
        assertEquals("", normalizeServerUrl("   "))
        assertTrue(isValidServerUrl("10.0.2.2:8000"))
        assertFalse(isValidServerUrl(""))
        assertFalse(isValidServerUrl("http://"))
    }

    @Test fun fastApiErrorDetailParsing() {
        assertEquals("Invalid token", parseErrorDetail("""{"detail":"Invalid token"}"""))
        assertEquals(
            "Field required; level not allowed",
            parseErrorDetail("""{"detail":[{"loc":["body","x"],"msg":"Field required","type":"missing"},{"msg":"level not allowed"}]}"""),
        )
        assertNull(parseErrorDetail(""))
        assertNull(parseErrorDetail("<html>502</html>"))
        assertNull(parseErrorDetail("""{"other":1}"""))
    }
}
