package org.medleakcheck.record.data

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.medleakcheck.record.data.api.ApiClient
import org.medleakcheck.record.data.api.ApiException
import org.medleakcheck.record.data.api.BasicAuth
import org.medleakcheck.record.data.model.Selection
import org.medleakcheck.record.domain.ConsentSelections
import org.medleakcheck.record.domain.RiskLevel

/**
 * Runs the same sequence of calls the app makes against a REAL backend, with the app's own ApiClient, DTOs and
 * request-building logic. Skipped unless MEDLEAKCHECK_LIVE_URL is set (see live-check.sh).
 *
 *  MEDLEAKCHECK_LIVE_URL=http://localhost:8000      read-only: login, exposure, records, studies, evaluate, consents, alerts
 *  MEDLEAKCHECK_LIVE_WRITE=1                         also gives / withdraws a consent and marks alerts read (mutates the backend!)
 *  MEDLEAKCHECK_LIVE_USER / MEDLEAKCHECK_LIVE_PASSWORD   HTTP Basic credentials, if the server (reverse proxy) asks for them
 */
class LiveBackendTest {
    private val baseUrl: String? = System.getenv("MEDLEAKCHECK_LIVE_URL")
    private val write = System.getenv("MEDLEAKCHECK_LIVE_WRITE") == "1"
    private var token: String? = null
    private var unauthorized = 0

    private lateinit var repo: RemoteRecordRepository

    @Before fun setUp() {
        assumeTrue("set MEDLEAKCHECK_LIVE_URL to run the live backend check", !baseUrl.isNullOrBlank())
        val user = System.getenv("MEDLEAKCHECK_LIVE_USER").orEmpty()
        val basic = if (user.isNotBlank()) BasicAuth(user, System.getenv("MEDLEAKCHECK_LIVE_PASSWORD").orEmpty()) else null
        repo = RemoteRecordRepository(ApiClient({ baseUrl!! }, { token }, { unauthorized++ }, { basic }))
    }

    private fun log(msg: String) = println("[live] $msg")

    private fun expectFailure(kind: ApiException.Kind, block: suspend () -> Unit) = runBlocking {
        try {
            block()
            fail("expected $kind")
        } catch (e: ApiException) {
            assertEquals(e.message, kind, e.kind)
        }
    }

    @Test fun appCallSequenceOnEveryPersonaAndStudy() = runBlocking {
        val personas = repo.personas()
        assertTrue(personas.size >= 3)
        log("${personas.size} personas")
        val studies = repo.studies()
        assertTrue(studies.isNotEmpty())
        var evaluations = 0
        var suggestionChecks = 0

        for (persona in personas) {
            token = null
            val auth = repo.demoLogin(persona.id)
            token = auth.token
            assertEquals(persona.id, auth.patient.id)

            val exposure = repo.exposure()
            val records = repo.records()
            assertTrue("records of ${persona.name}", records.isNotEmpty())
            assertEquals("leaked record count == exposure.totals.records_leaked", exposure.totals.recordsLeaked, records.count { it.leaked })
            repo.alerts()
            repo.consents()
            log("${persona.name}: exposure ${exposure.exposureIndex} (${exposure.level}), ${exposure.totals.incidents} leaks, ${records.size} records")

            for (list in studies) {
                val study = repo.study(list.id)
                // 1. the minimum request, as the study list does it (body {})
                val minimum = repo.evaluate(study.id, null)
                assertEquals(ConsentSelections.minimum(study), minimum.selections)
                // 2. the all-items probe of consent step 1
                val all = repo.evaluate(study.id, ConsentSelections.all(study))
                assertEquals(study.requested.size, all.items.size)
                // 3. a hand-made selection: required items + every optional item at its coarsest allowed level
                var choices = ConsentSelections.initial(study)
                study.requested.filter { !it.required }.forEach { item ->
                    val hasData = all.items.first { i -> i.category == item.category }.hasData
                    if (hasData) {
                        choices = ConsentSelections.setEnabled(study, choices, item.category, true)
                        choices = ConsentSelections.setLevel(study, choices, item.category, item.allowedLevels.last().id)
                    }
                }
                val request = ConsentSelections.toRequest(study, choices)
                assertTrue(ConsentSelections.validate(study, request).isEmpty())
                val custom = repo.evaluate(study.id, request)
                evaluations += 3
                assertEquals(request, custom.selections)
                assertEquals(RiskLevel.fromScore(custom.current.overall), RiskLevel.fromApi(custom.current.level))
                assertTrue(custom.current.overall >= 0 && custom.current.overall <= 100)
                assertTrue("leaks can only raise the risk", custom.current.overall >= custom.baseline.overall - 1)

                // 4. every suggestion, applied with the app's logic, must give exactly the score the server promised
                for (s in custom.suggestions) {
                    val applied = repo.evaluate(study.id, ConsentSelections.toRequest(study, ConsentSelections.applySuggestion(study, choices, s)))
                    assertEquals("${persona.id} ${study.id} ${s.kind} ${s.category}", s.newOverall, applied.current.overall)
                    suggestionChecks++
                }
            }
        }
        log("$evaluations evaluations and $suggestionChecks suggestion applications decoded and consistent")

        // Lena / DIAB-NET: the demo script's headline numbers
        token = repo.demoLogin("P-1001").token
        val diab = repo.evaluate("STUDY-DIAB", null)
        log("Lena DIAB-NET minimum request: ${diab.baseline.overall} (${diab.baseline.level}) -> ${diab.current.overall} (${diab.current.level}), delta ${diab.delta}")
        assertNotNull(diab.summary)
    }

    @Test fun serverRejectsWhatTheAppNeverSends() {
        runBlocking { token = repo.demoLogin("P-1001").token }
        val diab = runBlocking { repo.study("STUDY-DIAB") }
        // 422: a required category is missing / a level is not allowed
        expectFailure(ApiException.Kind.UNPROCESSABLE) { repo.evaluate("STUDY-DIAB", ConsentSelections.minimum(diab).drop(1)) }
        expectFailure(ApiException.Kind.UNPROCESSABLE) {
            repo.evaluate("STUDY-DIAB", ConsentSelections.minimum(diab).map { if (it.category == "birth_date") Selection("birth_date", "exact") else it })
        }
        expectFailure(ApiException.Kind.NOT_FOUND) { repo.evaluate("STUDY-NOPE", null) }
    }

    @Test fun badTokenIsUnauthorizedAndSignsOut() {
        token = "P-1001.not-a-valid-signature"
        expectFailure(ApiException.Kind.UNAUTHORIZED) { repo.exposure() }
        assertEquals(1, unauthorized)
        token = null
        expectFailure(ApiException.Kind.UNAUTHORIZED) { repo.consents() }
        assertEquals(2, unauthorized)
    }

    @Test fun consentLifecycleGiveConflictWithdraw() {
        assumeTrue("MEDLEAKCHECK_LIVE_WRITE=1 required: this test mutates the backend", write)
        runBlocking {
            // Jonas has no consents in the seed data; use him so Lena's demo state stays untouched.
            token = repo.demoLogin("P-1004").token
            val study = repo.study("STUDY-VAX")
            repo.consents().filter { it.studyId == study.id && it.isActive }.forEach { repo.withdraw(it.id) }
            val request = ConsentSelections.minimum(study)
            val consent = repo.giveConsent(study.id, request)
            log("consent ${consent.id}: risk at consent ${consent.riskAtConsent.overall} (${consent.riskAtConsent.level})")
            assertTrue(consent.isActive)
            assertEquals(request, consent.selections)
            assertTrue(repo.consents().any { it.id == consent.id })

            expectFailure(ApiException.Kind.CONFLICT) { repo.giveConsent(study.id, request) }
            expectFailure(ApiException.Kind.UNPROCESSABLE) { repo.giveConsent("STUDY-DIAB", emptyList()) }

            val withdrawn = repo.withdraw(consent.id)
            assertEquals("withdrawn", withdrawn.status)
            assertFalse(withdrawn.isActive)
            assertNotNull(withdrawn.withdrawnAt)

            repo.alerts().firstOrNull { !it.read }?.let { assertTrue(repo.markAlertRead(it.id).read) }
            repo.markAllAlertsRead()
            assertTrue(repo.alerts().all { it.read })
        }
    }
}
