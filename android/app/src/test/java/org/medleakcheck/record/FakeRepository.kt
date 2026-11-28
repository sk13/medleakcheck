package org.medleakcheck.record

import org.medleakcheck.record.data.RecordRepository
import org.medleakcheck.record.data.model.AlertItem
import org.medleakcheck.record.data.model.AuthToken
import org.medleakcheck.record.data.model.Consent
import org.medleakcheck.record.data.model.ExposureReport
import org.medleakcheck.record.data.model.Persona
import org.medleakcheck.record.data.model.RecordItem
import org.medleakcheck.record.data.model.RiskEvaluation
import org.medleakcheck.record.data.model.Selection
import org.medleakcheck.record.data.model.Study

/** Scriptable repository for ViewModel tests; records every call. */
open class FakeRepository : RecordRepository {
    var personas: List<Persona> = Samples.personas
    var exposure: ExposureReport = Samples.exposure
    var records: List<RecordItem> = Samples.records
    var studies: List<Study> = Samples.studies
    var consents: List<Consent> = Samples.consents
    var alerts: List<AlertItem> = Samples.alerts

    /** Builds the evaluation for a request; default: the DIAB sample with the requested selections. */
    var onEvaluate: suspend (studyId: String, selections: List<Selection>?) -> RiskEvaluation = { _, sel -> Samples.evaluation.copy(selections = sel.orEmpty()) }
    var onGiveConsent: suspend (studyId: String, selections: List<Selection>) -> Consent = { _, _ -> Samples.consents.first() }

    val evaluateCalls = mutableListOf<List<Selection>?>()
    val consentCalls = mutableListOf<List<Selection>>()
    val readAlertCalls = mutableListOf<String>()
    var alertCalls = 0

    override suspend fun personas() = personas
    override suspend fun demoLogin(patientId: String): AuthToken = Samples.authToken
    override suspend fun exposure() = exposure
    override suspend fun records() = records
    override suspend fun studies() = studies
    override suspend fun study(id: String): Study = studies.first { it.id == id }

    override suspend fun evaluate(studyId: String, selections: List<Selection>?): RiskEvaluation {
        evaluateCalls += selections
        return onEvaluate(studyId, selections)
    }

    override suspend fun consents() = consents

    override suspend fun giveConsent(studyId: String, selections: List<Selection>): Consent {
        consentCalls += selections
        return onGiveConsent(studyId, selections)
    }

    override suspend fun withdraw(consentId: String): Consent = consents.first { it.id == consentId }.copy(status = "withdrawn")
    override suspend fun alerts(): List<AlertItem> {
        alertCalls++
        return alerts
    }
    override suspend fun markAlertRead(id: String): AlertItem {
        readAlertCalls += id
        return alerts.first { it.id == id }.copy(read = true)
    }

    override suspend fun markAllAlertsRead() {}
}
