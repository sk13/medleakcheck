package org.medleakcheck.record.data.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

/** One entry of the health record (`GET /api/me/records`). */
@Serializable
data class RecordItem(
    val id: String,
    val sourceId: String = "",
    val sourceName: String = "",
    val category: String,
    val categoryLabel: String = "",
    val group: String = "",
    val title: String,
    val value: String? = null,
    val detail: String? = null,
    val date: String = "",
    val meta: Map<String, JsonElement> = emptyMap(),
    val leaked: Boolean = false,
    val leakedIn: List<IncidentRef> = emptyList(),
) {
    /** Meta values are free-form JSON; show primitives as text and skip nested structures. */
    fun metaText(): List<Pair<String, String>> = meta.mapNotNull { (k, v) ->
        if (v is JsonPrimitive && v !is JsonNull) k to v.content else null
    }
}
