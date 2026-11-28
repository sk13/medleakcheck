package org.medleakcheck.record.data.model

import kotlinx.serialization.Serializable

@Serializable
data class RiskScores(
    val bits: Double = 0.0,
    val crowdSize: Long = 0,
    val reidProbability: Double = 0.0,
    val reidScore: Int = 0,
    val harmScore: Int = 0,
    val overall: Int = 0,
    val level: String = "low",
)

/** Per requested category: what would be shared, and whether it already leaked. */
@Serializable
data class RiskItem(
    val category: String,
    val label: String,
    val group: String = "",
    val level: String,
    val levelLabel: String = "",
    val required: Boolean = false,
    val bits: Double = 0.0,
    val sensitivity: Int = 0,
    val hasData: Boolean = true,
    val leaked: Boolean = false,
    val leakCoverage: Double = 0.0,
    val leakedIn: List<IncidentRef> = emptyList(),
    val linkedBits: Double = 0.0,
    val recordCount: Int = 0,
    val preview: String = "",
)

@Serializable
data class Driver(
    val id: String,
    val title: String,
    val text: String,
    val severity: String = "low",
    val points: Int = 0,
    val categories: List<String> = emptyList(),
    val incidents: List<IncidentRef> = emptyList(),
)

/** A mitigation computed by the server: `kind` is "coarsen" (share less precisely) or "drop" (do not share). */
@Serializable
data class Suggestion(
    val kind: String,
    val category: String,
    val label: String,
    val fromLevel: String? = null,
    val toLevel: String? = null,
    val newOverall: Int = 0,
    val newLevel: String = "low",
    val reduction: Int = 0,
)

/** `POST /api/me/studies/{id}/evaluate` response. */
@Serializable
data class RiskEvaluation(
    val studyId: String,
    val patientId: String = "",
    val selections: List<Selection> = emptyList(),
    val population: Long = 0,
    val bitsNeeded: Double = 0.0,
    val baseline: RiskScores,
    val current: RiskScores,
    val delta: Int = 0,
    val summary: String = "",
    val items: List<RiskItem> = emptyList(),
    val drivers: List<Driver> = emptyList(),
    val suggestions: List<Suggestion> = emptyList(),
    val exposureLikelihood: String = "",
    val leakIncidentCount: Int = 0,
)

/**
 * Request body for evaluate. `selections = null` means "the minimum request" (required items only); it is
 * omitted from the JSON (encodeDefaults is off) which equals the `{}` body of the spec.
 */
@Serializable
data class EvaluateRequest(val selections: List<Selection>? = null)
