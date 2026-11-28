package org.medleakcheck.record.domain

import org.medleakcheck.record.data.model.RecordItem

data class CategorySummary(val category: String, val label: String, val count: Int, val leakedCount: Int)

data class GroupSummary(val group: String, val categories: List<CategorySummary>) {
    val count: Int get() = categories.sumOf { it.count }
    val leakedCount: Int get() = categories.sumOf { it.leakedCount }
}

object RecordGrouping {
    /** Display order of the record groups; unknown groups follow alphabetically. */
    val groupOrder = listOf("clinical", "sensitive", "wearable", "administrative", "demographic", "identity")

    /** Groups records by `group` then `category` (label from `category_label`), with record and leaked counts. */
    fun group(records: List<RecordItem>): List<GroupSummary> =
        records.groupBy { it.group }
            .map { (group, inGroup) ->
                val categories = inGroup.groupBy { it.category }.map { (cat, recs) ->
                    CategorySummary(cat, recs.first().categoryLabel.ifBlank { cat }, recs.size, recs.count { it.leaked })
                }.sortedBy { it.label.lowercase() }
                GroupSummary(group, categories)
            }
            .sortedWith(compareBy({ groupRank(it.group) }, { it.group }))

    /** Records of one category, newest first. */
    fun inCategory(records: List<RecordItem>, category: String): List<RecordItem> =
        records.filter { it.category == category }.sortedByDescending { it.date }

    fun leakedCount(records: List<RecordItem>): Int = records.count { it.leaked }

    private fun groupRank(group: String): Int = groupOrder.indexOf(group).let { if (it < 0) groupOrder.size else it }
}
