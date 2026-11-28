package org.medleakcheck.record

import kotlinx.serialization.decodeFromString
import org.medleakcheck.record.data.api.ApiJson
import org.medleakcheck.record.data.model.AlertItem
import org.medleakcheck.record.data.model.AuthToken
import org.medleakcheck.record.data.model.Consent
import org.medleakcheck.record.data.model.ExposureReport
import org.medleakcheck.record.data.model.Incident
import org.medleakcheck.record.data.model.Persona
import org.medleakcheck.record.data.model.RecordItem
import org.medleakcheck.record.data.model.RiskEvaluation
import org.medleakcheck.record.data.model.Study

/** Loads the real API samples from docs/samples (copied to src/test/resources/samples). */
object Samples {
    fun text(name: String): String =
        checkNotNull(Samples::class.java.classLoader?.getResource("samples/$name.json")) { "missing sample $name" }.readText()

    val personas: List<Persona> get() = ApiJson.decodeFromString(text("personas"))
    val authToken: AuthToken get() = ApiJson.decodeFromString(text("auth_token"))
    val records: List<RecordItem> get() = ApiJson.decodeFromString(text("me_records_lena"))
    val exposure: ExposureReport get() = ApiJson.decodeFromString(text("me_exposure_lena"))
    val studies: List<Study> get() = ApiJson.decodeFromString(text("studies"))
    val evaluation: RiskEvaluation get() = ApiJson.decodeFromString(text("evaluate_diab_lena"))
    val consents: List<Consent> get() = ApiJson.decodeFromString(text("me_consents_lena"))
    val alerts: List<AlertItem> get() = ApiJson.decodeFromString(text("me_alerts_lena"))
    val incidents: List<Incident> get() = ApiJson.decodeFromString(text("incidents"))

    fun study(id: String): Study = studies.first { it.id == id }
}
