package org.medleakcheck.record.data.model

import kotlinx.serialization.Serializable

@Serializable
data class Consent(
    val id: String,
    val studyId: String,
    val studyTitle: String = "",
    val institution: String = "",
    /** "active" or "withdrawn". */
    val status: String,
    val grantedAt: String = "",
    val withdrawnAt: String? = null,
    val selections: List<Selection> = emptyList(),
    val riskAtConsent: RiskScores,
    val riskNow: RiskScores,
    /** "up", "down" or "same" (server rule: change of >= 5 points). */
    val riskChange: String = "same",
    val newLeaksSince: List<IncidentRef> = emptyList(),
) {
    val isActive: Boolean get() = status == "active"
}

@Serializable
data class ConsentRequest(val studyId: String, val selections: List<Selection>)

@Serializable
data class AlertItem(
    val id: String,
    /** "new_leak", "leak_update" or "consent_risk". */
    val kind: String,
    val title: String,
    val body: String = "",
    val createdAt: String = "",
    val read: Boolean = false,
    val incidentId: String? = null,
    val consentId: String? = null,
)
