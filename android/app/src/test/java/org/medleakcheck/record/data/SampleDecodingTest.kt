package org.medleakcheck.record.data

import kotlinx.serialization.encodeToString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.medleakcheck.record.Samples
import org.medleakcheck.record.data.api.ApiJson
import org.medleakcheck.record.data.model.ConsentRequest
import org.medleakcheck.record.data.model.DemoLoginRequest
import org.medleakcheck.record.data.model.EvaluateRequest
import org.medleakcheck.record.data.model.Selection

/** The DTOs must decode every real backend response in docs/samples (and unknown keys must not break them). */
class SampleDecodingTest {

    @Test fun personas() {
        val personas = Samples.personas
        assertEquals(12, personas.size)
        val lena = personas.first { it.id == "P-1001" }
        assertEquals("Lena Hoffmann", lena.name)
        assertEquals("SYN-10016830", lena.insuranceId)
        assertTrue(lena.tags.contains("3 leaks"))
    }

    @Test fun authToken() {
        val auth = Samples.authToken
        assertTrue(auth.token.startsWith("P-1001."))
        assertEquals("Lena", auth.patient.firstName)
        assertEquals("20359", auth.patient.postalCode)
    }

    @Test fun records() {
        val records = Samples.records
        assertEquals(77, records.size)
        val leaked = records.filter { it.leaked }
        assertEquals(29, leaked.size) // matches exposure.totals.records_leaked
        assertTrue(leaked.all { it.leakedIn.isNotEmpty() })
        val glucose = records.first { it.id == "R-1001-015" }
        assertEquals("Fasting glucose", glucose.title)
        assertEquals("132 mg/dL", glucose.value)
        assertEquals("high", glucose.metaText().toMap()["flag"])
        // value / detail are nullable in the API
        assertTrue(records.any { it.value == null })
    }

    @Test fun exposure() {
        val e = Samples.exposure
        assertEquals(96, e.exposureIndex)
        assertEquals("critical", e.level)
        assertEquals(3, e.totals.incidents)
        assertEquals(2, e.totals.identifiedIncidents)
        assertEquals(29, e.totals.recordsLeaked)
        assertEquals(77, e.totals.recordsTotal)
        assertEquals(3, e.incidents.size)
        assertEquals(3, e.timeline.size)
        assertEquals(e.timeline.map { it.exposureAfter }.sorted(), e.timeline.map { it.exposureAfter }) // accumulates
        assertEquals("linkable", e.linkage.first().status)
        assertEquals(1L, e.linkage.first().crowdSize)
        assertTrue(e.insights.isNotEmpty())
        assertTrue(e.actions.isNotEmpty())
        val named = e.incidents.first { it.role == "identified" }
        assertTrue(named.incident.isIdentified)
        assertTrue(named.categories.isNotEmpty())
        assertTrue(e.incidents.any { it.incident.identifiers.isNotEmpty() })
        assertTrue(e.signature.isNotBlank())
    }

    @Test fun studies() {
        val studies = Samples.studies
        assertEquals(6, studies.size)
        val diab = studies.first { it.id == "STUDY-DIAB" }
        assertEquals("DIAB-NET", diab.shortTitle)
        assertEquals(9, diab.requested.size)
        assertEquals(6, diab.requested.count { it.required })
        val birth = diab.requested.first { it.category == "birth_date" }
        assertEquals("year", birth.defaultLevel)
        assertTrue(birth.allowedLevels.map { it.id }.containsAll(listOf("month", "year")))
        assertTrue(birth.reason.isNotBlank())
        assertTrue(studies.all { it.requested.all { item -> item.allowedLevels.any { l -> l.id == item.defaultLevel } } })
    }

    @Test fun evaluation() {
        val ev = Samples.evaluation
        assertEquals("STUDY-DIAB", ev.studyId)
        assertEquals(26, ev.baseline.overall)
        assertEquals("moderate", ev.baseline.level)
        assertEquals(100, ev.current.overall)
        assertEquals("critical", ev.current.level)
        assertEquals(1L, ev.current.crowdSize)
        assertEquals(812_275L, ev.baseline.crowdSize)
        assertEquals(74, ev.delta)
        assertEquals(26.3, ev.bitsNeeded, 0.001)
        assertEquals(83_000_000L, ev.population)
        assertEquals(6, ev.items.size)
        val lab = ev.items.first { it.category == "lab_results" }
        assertTrue(lab.leaked)
        assertEquals(0.71, lab.leakCoverage, 0.001)
        assertEquals("14 entries", lab.preview)
        assertEquals(6, ev.drivers.size)
        assertEquals("high", ev.drivers.first().severity)
        assertEquals(3, ev.suggestions.size)
        assertEquals("coarsen", ev.suggestions.first().kind)
        assertEquals("state", ev.suggestions.first().toLevel)
        assertTrue(ev.summary.contains("26"))
    }

    @Test fun consents() {
        val c = Samples.consents.first()
        assertEquals("CON-1001-DIA", c.id)
        assertTrue(c.isActive)
        assertEquals("up", c.riskChange)
        assertEquals(26, c.riskAtConsent.overall)
        assertEquals(100, c.riskNow.overall)
        assertEquals(3, c.newLeaksSince.size)
        assertEquals("INC-2024-02", c.newLeaksSince.first().id)
        assertNull(c.withdrawnAt)
    }

    @Test fun alerts() {
        val alerts = Samples.alerts
        assertTrue(alerts.isNotEmpty())
        val a = alerts.first()
        assertEquals("new_leak", a.kind)
        assertFalse(a.read)
        assertNotNull(a.incidentId)
        assertNull(a.consentId)
        val consentAlert = alerts.first { it.kind == "consent_risk" }
        assertEquals("CON-1001-DIA", consentAlert.consentId)
        assertNull(consentAlert.incidentId)
        assertEquals(2, alerts.count { it.read })
    }

    @Test fun incidents() {
        val incidents = Samples.incidents
        assertEquals(6, incidents.size)
        assertTrue(incidents.any { it.isIdentified })
        assertTrue(incidents.any { !it.isIdentified })
        assertTrue(incidents.all { it.source.name.isNotBlank() })
    }

    @Test fun unknownKeysAreIgnored() {
        val json = """{"id":"X","title":"t","date":"2020-01-01","brand_new_field":{"a":1}}"""
        val ref = ApiJson.decodeFromString<org.medleakcheck.record.data.model.IncidentRef>(json)
        assertEquals("X", ref.id)
    }

    // ----------------------------------------------------------------------------- request bodies
    @Test fun evaluateRequestWithoutSelectionsIsEmptyObject() {
        assertEquals("{}", ApiJson.encodeToString(EvaluateRequest(null)))
    }

    @Test fun evaluateRequestUsesSnakeCaseFreeFieldNames() {
        val body = ApiJson.encodeToString(EvaluateRequest(listOf(Selection("birth_date", "year"), Selection("sex", "full"))))
        assertEquals("""{"selections":[{"category":"birth_date","level":"year"},{"category":"sex","level":"full"}]}""", body)
    }

    @Test fun consentAndLoginRequestsUseSnakeCase() {
        assertEquals("""{"patient_id":"P-1001"}""", ApiJson.encodeToString(DemoLoginRequest("P-1001")))
        assertEquals(
            """{"study_id":"STUDY-DIAB","selections":[{"category":"sex","level":"full"}]}""",
            ApiJson.encodeToString(ConsentRequest("STUDY-DIAB", listOf(Selection("sex", "full")))),
        )
    }
}
