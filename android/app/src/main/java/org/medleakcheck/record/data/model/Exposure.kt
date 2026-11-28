package org.medleakcheck.record.data.model

import kotlinx.serialization.Serializable

@Serializable
data class IdentifierInfo(
    val category: String,
    val label: String,
    val level: String = "",
    val levelLabel: String = "",
)

@Serializable
data class CategoryRef(
    val id: String,
    val label: String,
    val group: String = "",
    val sensitivity: Int = 0,
)

/** A known leak (`GET /api/incidents`, also embedded in the exposure report). */
@Serializable
data class Incident(
    val id: String,
    val title: String,
    val source: SourceInfo,
    val type: String = "",
    val typeLabel: String = "",
    val status: String = "",
    val breachDate: String = "",
    val discoveredDate: String = "",
    val publishedOn: String? = null,
    val description: String = "",
    val identifiability: String = "",
    val identifiers: List<IdentifierInfo> = emptyList(),
    val categoriesExposed: List<CategoryRef> = emptyList(),
    val reportedTotal: Int = 0,
    val demoAffected: Int = 0,
) {
    val isIdentified: Boolean get() = identifiability == "identified"
}

@Serializable
data class ExposureCategory(
    val category: String,
    val label: String,
    val group: String = "",
    val sensitivity: Int = 0,
    val recordsLeaked: Int = 0,
    val recordsTotal: Int = 0,
    val incidentIds: List<String> = emptyList(),
    val identified: Boolean = false,
)

@Serializable
data class ExposureTotals(
    val incidents: Int = 0,
    val identifiedIncidents: Int = 0,
    val pseudonymisedIncidents: Int = 0,
    val categories: Int = 0,
    val recordsLeaked: Int = 0,
    val recordsTotal: Int = 0,
    val firstLeak: String? = null,
    val latestLeak: String? = null,
)

@Serializable
data class ExposureIncident(
    val incident: Incident,
    val role: String = "",
    val impact: Int = 0,
    val recordsLeaked: Int = 0,
    val categories: List<ExposureCategory> = emptyList(),
    val identifiers: List<IdentifierInfo> = emptyList(),
    val addedAt: String = "",
    val meaning: String = "",
)

@Serializable
data class TimelinePoint(
    val date: String,
    val incidentId: String,
    val title: String,
    val exposureAfter: Int,
    val levelAfter: String = "",
    val newCategories: List<String> = emptyList(),
)

@Serializable
data class Linkage(
    val incidentId: String,
    val title: String,
    /** "linkable" (crowd <= 10), "possible" (<= 1000) or "unlikely". */
    val status: String,
    val crowdSize: Long = 0,
    val bits: Double = 0.0,
    val sharedCategories: List<String> = emptyList(),
    val linkedWith: List<IncidentRef> = emptyList(),
    val text: String = "",
)

@Serializable
data class Insight(
    val id: String,
    val title: String,
    val text: String,
    val severity: String = "",
    val incidents: List<IncidentRef> = emptyList(),
    val categories: List<String> = emptyList(),
)

@Serializable
data class ActionItem(
    val id: String,
    val title: String,
    val text: String,
    val priority: Int = 3,
)

/** `GET /api/me/exposure` - the "have I been pwned" report for the signed-in person. */
@Serializable
data class ExposureReport(
    val patient: Patient? = null,
    val generatedAt: String = "",
    val exposureIndex: Int = 0,
    val level: String = "low",
    val headline: String = "",
    val totals: ExposureTotals = ExposureTotals(),
    val incidents: List<ExposureIncident> = emptyList(),
    val categories: List<ExposureCategory> = emptyList(),
    val timeline: List<TimelinePoint> = emptyList(),
    val linkage: List<Linkage> = emptyList(),
    val insights: List<Insight> = emptyList(),
    val actions: List<ActionItem> = emptyList(),
) {
    /** Changes whenever something leak-related changed; used to invalidate cached risk evaluations. */
    val signature: String get() = "$exposureIndex/${totals.incidents}/${totals.recordsLeaked}/${incidents.joinToString(",") { it.incident.id + ":" + it.recordsLeaked }}"
}
