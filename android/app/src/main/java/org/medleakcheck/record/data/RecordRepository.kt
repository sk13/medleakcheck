package org.medleakcheck.record.data

import org.medleakcheck.record.data.api.ApiClient
import org.medleakcheck.record.data.model.AlertItem
import org.medleakcheck.record.data.model.AuthToken
import org.medleakcheck.record.data.model.Consent
import org.medleakcheck.record.data.model.ConsentRequest
import org.medleakcheck.record.data.model.DemoLoginRequest
import org.medleakcheck.record.data.model.EvaluateRequest
import org.medleakcheck.record.data.model.ExposureReport
import org.medleakcheck.record.data.model.Persona
import org.medleakcheck.record.data.model.RecordItem
import org.medleakcheck.record.data.model.RiskEvaluation
import org.medleakcheck.record.data.model.Selection
import org.medleakcheck.record.data.model.Study

/** What the UI needs from the backend. An interface so ViewModels can be tested with a fake. */
interface RecordRepository {
    suspend fun personas(): List<Persona>
    suspend fun demoLogin(patientId: String): AuthToken
    suspend fun exposure(): ExposureReport
    suspend fun records(): List<RecordItem>
    suspend fun studies(): List<Study>
    suspend fun study(id: String): Study

    /** [selections] == null evaluates the minimum request (required items only). */
    suspend fun evaluate(studyId: String, selections: List<Selection>?): RiskEvaluation
    suspend fun consents(): List<Consent>
    suspend fun giveConsent(studyId: String, selections: List<Selection>): Consent
    suspend fun withdraw(consentId: String): Consent
    suspend fun alerts(): List<AlertItem>
    suspend fun markAlertRead(id: String): AlertItem
    suspend fun markAllAlertsRead()
}

class RemoteRecordRepository(private val api: ApiClient) : RecordRepository {
    override suspend fun personas(): List<Persona> = api.get("/api/demo/personas", auth = false)

    override suspend fun demoLogin(patientId: String): AuthToken =
        api.post("/api/auth/demo-login", DemoLoginRequest(patientId), auth = false)

    override suspend fun exposure(): ExposureReport = api.get("/api/me/exposure")
    override suspend fun records(): List<RecordItem> = api.get("/api/me/records")
    override suspend fun studies(): List<Study> = api.get("/api/studies", auth = false)
    override suspend fun study(id: String): Study = api.get("/api/studies/$id", auth = false)

    override suspend fun evaluate(studyId: String, selections: List<Selection>?): RiskEvaluation =
        api.post("/api/me/studies/$studyId/evaluate", EvaluateRequest(selections))

    override suspend fun consents(): List<Consent> = api.get("/api/me/consents")

    override suspend fun giveConsent(studyId: String, selections: List<Selection>): Consent =
        api.post("/api/me/consents", ConsentRequest(studyId, selections))

    override suspend fun withdraw(consentId: String): Consent = api.postEmpty("/api/me/consents/$consentId/withdraw")
    override suspend fun alerts(): List<AlertItem> = api.get("/api/me/alerts")
    override suspend fun markAlertRead(id: String): AlertItem = api.postEmpty("/api/me/alerts/$id/read")
    override suspend fun markAllAlertsRead() = api.postNoContent("/api/me/alerts/read-all")
}
