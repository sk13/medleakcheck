package org.medleakcheck.record.data.model

import kotlinx.serialization.Serializable

@Serializable
data class LevelOption(
    val id: String,
    val label: String,
    val bits: Double = 0.0,
    val sensFactor: Double = 1.0,
)

/** One data category a study asks for. */
@Serializable
data class StudyItem(
    val category: String,
    val label: String,
    val group: String = "",
    val sensitivity: Int = 0,
    val required: Boolean = false,
    val defaultLevel: String,
    val allowedLevels: List<LevelOption> = emptyList(),
    val reason: String = "",
)

@Serializable
data class Study(
    val id: String,
    val title: String,
    val shortTitle: String = "",
    val institution: String = "",
    val principalInvestigator: String = "",
    val summary: String = "",
    val purpose: String = "",
    val durationMonths: Int = 0,
    val retentionYears: Int = 0,
    val participantsTarget: Int = 0,
    val pseudonymisation: String = "",
    val safeguards: List<String> = emptyList(),
    val thirdPartySharing: String? = null,
    val legalBasis: String = "",
    val ethicsApproval: String = "",
    val exposureLikelihood: String = "",
    val requested: List<StudyItem> = emptyList(),
    val tags: List<String> = emptyList(),
) {
    val displayName: String get() = shortTitle.ifBlank { title }
}
