package org.medleakcheck.record.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.medleakcheck.record.Samples

class RecordGroupingTest {
    private val records = Samples.records
    private val groups = RecordGrouping.group(records)

    @Test fun everyRecordIsCountedExactlyOnce() {
        assertEquals(records.size, groups.sumOf { it.count })
        assertEquals(records.count { it.leaked }, groups.sumOf { it.leakedCount })
    }

    @Test fun groupsFollowTheDisplayOrderAndUseCategoryLabels() {
        assertEquals(listOf("clinical", "sensitive", "wearable", "administrative"), groups.map { it.group })
        val clinical = groups.first { it.group == "clinical" }
        val lab = clinical.categories.first { it.category == "lab_results" }
        assertEquals("Laboratory results", lab.label)
        assertEquals(14, lab.count)
        assertEquals(clinical.categories.map { it.label.lowercase() }, clinical.categories.map { it.label.lowercase() }.sorted())
    }

    @Test fun leakedCountsPerCategory() {
        val lab = groups.flatMap { it.categories }.first { it.category == "lab_results" }
        assertTrue(lab.leakedCount in 1..lab.count)
        assertEquals(records.count { it.category == "lab_results" && it.leaked }, lab.leakedCount)
    }

    @Test fun recordsOfACategoryAreNewestFirst() {
        val labs = RecordGrouping.inCategory(records, "lab_results")
        assertEquals(14, labs.size)
        assertEquals(labs.map { it.date }.sortedDescending(), labs.map { it.date })
    }

    @Test fun emptyRecordList() {
        assertTrue(RecordGrouping.group(emptyList()).isEmpty())
        assertEquals(0, RecordGrouping.leakedCount(emptyList()))
    }
}
