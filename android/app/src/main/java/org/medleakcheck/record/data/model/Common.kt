package org.medleakcheck.record.data.model

import kotlinx.serialization.Serializable

// DTOs mirror docs/openapi.json. JSON uses snake_case; the Json instance in ApiClient maps it to camelCase
// (JsonNamingStrategy.SnakeCase) and ignores unknown keys so the backend may grow without breaking the app.

/** A leak (incident) mentioned by another object: "was part of <title> (<date>)". */
@Serializable
data class IncidentRef(val id: String, val title: String, val date: String)

@Serializable
data class SourceInfo(
    val id: String,
    val name: String,
    val kind: String = "",
    val kindLabel: String = "",
    val city: String = "",
    val description: String = "",
)

/** One selected data category at one granularity level (request and response share this shape). */
@Serializable
data class Selection(val category: String, val level: String)
