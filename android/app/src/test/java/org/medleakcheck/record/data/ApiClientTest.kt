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
import org.medleakcheck.record.data.api.BasicAuth
import org.medleakcheck.record.data.api.isValidBasicUsername
import org.medleakcheck.record.data.api.isValidServerUrl
import org.medleakcheck.record.data.api.normalizeServerUrl
import org.medleakcheck.record.data.api.parseErrorDetail
import org.medleakcheck.record.data.model.Selection

class ApiClientTest {
    private lateinit var server: MockWebServer
    private var unauthorizedCalls = 0
    private var token: String? = "P-1001.secret"
    private var basicAuth: BasicAuth? = null
    private lateinit var repo: RemoteRecordRepository

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        unauthorizedCalls = 0
        basicAuth = null
        val api = ApiClient(
            baseUrl = { server.url("/").toString().trimEnd('/') },
            token = { token },
            onUnauthorized = { unauthorizedCalls++ },
            basicAuth = { basicAuth },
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

    @Test fun sendsSessionTokenHeaderAndDecodesExposure() = runBlocking {
        server.enqueue(json(Samples.text("me_exposure_lena")))
        val report = repo.exposure()
        assertEquals(96, report.exposureIndex)
        val request = server.takeRequest()
        assertEquals("/api/me/exposure", request.path)
        assertEquals("P-1001.secret", request.getHeader("X-Session-Token"))
        // Authorization is left to HTTP Basic auth (and is empty when the server needs none)
        assertNull(request.getHeader("Authorization"))
    }

    @Test fun publicEndpointsSendNoToken() = runBlocking {
        server.enqueue(json(Samples.text("personas")))
        assertEquals(12, repo.personas().size)
        val request = server.takeRequest()
        assertNull(request.getHeader("X-Session-Token"))
        assertNull(request.getHeader("Authorization"))
    }

    // ----------------------------------------------------------------------------- HTTP Basic auth
    @Test fun basicAuthGoesIntoAuthorizationOfEveryRequestAndTheTokenStaysSeparate() = runBlocking {
        basicAuth = BasicAuth("demo", "pä:ss") // UTF-8 and a colon in the password are fine
        server.enqueue(json(Samples.text("personas")))
        server.enqueue(json(Samples.text("me_exposure_lena")))
        repo.personas() // before sign-in: Basic only
        repo.exposure() // signed in: Basic + session token
        val expected = "Basic " + java.util.Base64.getEncoder().encodeToString("demo:pä:ss".toByteArray(Charsets.UTF_8))
        val publicCall = server.takeRequest()
        assertEquals(expected, publicCall.getHeader("Authorization"))
        assertNull(publicCall.getHeader("X-Session-Token"))
        val signedIn = server.takeRequest()
        assertEquals(expected, signedIn.getHeader("Authorization"))
        assertEquals("P-1001.secret", signedIn.getHeader("X-Session-Token"))
    }

    @Test fun credentialChangesApplyToTheNextRequest() = runBlocking {
        server.enqueue(json(Samples.text("personas")))
        server.enqueue(json(Samples.text("personas")))
        basicAuth = BasicAuth("a", "1")
        repo.personas()
        basicAuth = null
        repo.personas()
        assertEquals("Basic " + java.util.Base64.getEncoder().encodeToString("a:1".toByteArray()), server.takeRequest().getHeader("Authorization"))
        assertNull(server.takeRequest().getHeader("Authorization"))
    }

    @Test fun basicChallengeIsNotASessionProblem() {
        server.enqueue(
            MockResponse().setResponseCode(401).setHeader("WWW-Authenticate", """Basic realm="MedLeakCheck", charset="UTF-8"""")
                .setBody("<html>Unauthorized</html>"),
        )
        val e = failure { repo.exposure() }
        assertEquals(ApiException.Kind.BASIC_AUTH, e.kind)
        assertEquals(401, e.httpCode)
        assertEquals("the person must stay signed in", 0, unauthorizedCalls)
    }

    @Test fun bearerChallengeStillMeansTheSessionIsGone() {
        server.enqueue(json("""{"detail":"Invalid token"}""", code = 401).setHeader("WWW-Authenticate", "Bearer"))
        assertEquals(ApiException.Kind.UNAUTHORIZED, failure { repo.exposure() }.kind)
        assertEquals(1, unauthorizedCalls)
    }

    @Test fun credentialsFollowRedirectsOnTheServerHostButNeverLeaveIt() = runBlocking {
        val loopback = java.net.InetAddress.getByName("127.0.0.1")
        val first = MockWebServer().also { it.start(loopback, 0) }
        val sameHost = MockWebServer().also { it.start(loopback, 0) }
        val otherHost = MockWebServer().also { it.start(loopback, 0) }
        try {
            val api = ApiClient({ "http://127.0.0.1:${first.port}" }, { null }, {}, { BasicAuth("demo", "secret") })
            val auth = "Basic " + java.util.Base64.getEncoder().encodeToString("demo:secret".toByteArray())
            // same host name, other port (like http -> https): the credentials are sent again
            first.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "http://127.0.0.1:${sameHost.port}/api/demo/personas"))
            sameHost.enqueue(json("[]"))
            api.execute("GET", "/api/demo/personas", null, auth = false)
            assertEquals(auth, first.takeRequest().getHeader("Authorization"))
            assertEquals(auth, sameHost.takeRequest().getHeader("Authorization"))
            // another host name: not a single byte of the credentials goes there
            first.enqueue(MockResponse().setResponseCode(302).setHeader("Location", "http://localhost:${otherHost.port}/api/demo/personas"))
            otherHost.enqueue(json("[]"))
            api.execute("GET", "/api/demo/personas", null, auth = false)
            assertEquals(auth, first.takeRequest().getHeader("Authorization"))
            assertNull(otherHost.takeRequest().getHeader("Authorization"))
        } finally {
            first.shutdown(); sameHost.shutdown(); otherHost.shutdown()
        }
    }

    @Test fun basicAuthDoesNotLeakThePasswordIntoLogs() {
        assertEquals("BasicAuth(username=demo, password=***)", BasicAuth("demo", "hunter2").toString())
        assertTrue(isValidBasicUsername("demo"))
        assertFalse(isValidBasicUsername("de:mo"))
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
        assertNull(request.getHeader("X-Session-Token"))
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
        assertEquals("https://medleakcheck.trustworthy6g.net", DEFAULT_SERVER_URL)
        assertEquals(DEFAULT_SERVER_URL, normalizeServerUrl("$DEFAULT_SERVER_URL/"))
        assertTrue(isValidServerUrl(DEFAULT_SERVER_URL))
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
