package org.medleakcheck.record.domain

import org.medleakcheck.record.data.model.Selection
import org.medleakcheck.record.data.model.Study
import org.medleakcheck.record.data.model.StudyItem
import org.medleakcheck.record.data.model.Suggestion

/** The user's choice for one requested item of a study. */
data class ItemChoice(val category: String, val enabled: Boolean, val level: String)

/**
 * Pure logic of step 1 of the consent flow: turns the UI state into the request the server accepts and keeps
 * the state valid (required items cannot be switched off, only allowed levels can be chosen).
 * The server answers 422 for anything else, so the app never sends such a payload.
 */
object ConsentSelections {

    /** Required items on, optional items **off** (opt-in), every item at its default level. */
    fun initial(study: Study): List<ItemChoice> =
        study.requested.map { ItemChoice(it.category, enabled = it.required, level = it.defaultLevel) }

    /** Every item switched on at its default level; used once to learn has_data / leak status of all items. */
    fun all(study: Study): List<Selection> =
        study.requested.map { Selection(it.category, it.defaultLevel) }

    /** The request body: all required categories + the enabled optional ones, levels forced into `allowed_levels`. */
    fun toRequest(study: Study, choices: List<ItemChoice>): List<Selection> {
        val byCategory = choices.associateBy { it.category }
        return study.requested.mapNotNull { item ->
            val choice = byCategory[item.category]
            if (!item.required && choice?.enabled != true) return@mapNotNull null
            Selection(item.category, validLevel(item, choice?.level))
        }
    }

    /** The study's minimum request (required items at their default level) - what the list screen evaluates. */
    fun minimum(study: Study): List<Selection> = toRequest(study, initial(study))

    fun setEnabled(study: Study, choices: List<ItemChoice>, category: String, enabled: Boolean): List<ItemChoice> {
        val item = study.requested.firstOrNull { it.category == category } ?: return choices
        if (item.required) return choices // cannot be switched off
        return choices.map { if (it.category == category) it.copy(enabled = enabled) else it }
    }

    fun setLevel(study: Study, choices: List<ItemChoice>, category: String, level: String): List<ItemChoice> {
        val item = study.requested.firstOrNull { it.category == category } ?: return choices
        if (item.allowedLevels.none { it.id == level }) return choices
        return choices.map { if (it.category == category) it.copy(level = level) else it }
    }

    /** "coarsen" sets a coarser level, "drop" switches an optional item off. Unknown kinds change nothing. */
    fun applySuggestion(study: Study, choices: List<ItemChoice>, suggestion: Suggestion): List<ItemChoice> =
        when (suggestion.kind) {
            "coarsen" -> suggestion.toLevel?.let { setLevel(study, choices, suggestion.category, it) } ?: choices
            "drop" -> setEnabled(study, choices, suggestion.category, false)
            else -> choices
        }

    /** Returns human-readable problems of [request]; an empty list means the server will accept it. */
    fun validate(study: Study, request: List<Selection>): List<String> {
        val problems = mutableListOf<String>()
        val byCategory = request.groupBy { it.category }
        for (item in study.requested) {
            val sel = byCategory[item.category]
            if (item.required && sel == null) problems += "missing required category ${item.category}"
            if (sel != null && sel.size > 1) problems += "duplicate category ${item.category}"
            sel?.forEach { s -> if (item.allowedLevels.none { it.id == s.level }) problems += "level ${s.level} not allowed for ${item.category}" }
        }
        request.forEach { s -> if (study.requested.none { it.category == s.category }) problems += "category ${s.category} was not requested" }
        return problems
    }

    /** Which categories will be shared, with their level, in study order. */
    fun enabledItems(study: Study, choices: List<ItemChoice>): List<Pair<StudyItem, String>> {
        val request = toRequest(study, choices).associateBy { it.category }
        return study.requested.mapNotNull { item -> request[item.category]?.let { item to it.level } }
    }

    private fun validLevel(item: StudyItem, level: String?): String =
        if (level != null && item.allowedLevels.any { it.id == level }) level else item.defaultLevel
}
