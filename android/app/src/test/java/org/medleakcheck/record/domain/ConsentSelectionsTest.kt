package org.medleakcheck.record.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.medleakcheck.record.Samples
import org.medleakcheck.record.data.model.Selection
import org.medleakcheck.record.data.model.Suggestion

class ConsentSelectionsTest {
    private val diab = Samples.study("STUDY-DIAB")

    @Test fun initialStateIsOptInRequiredOnOptionalOff() {
        val choices = ConsentSelections.initial(diab)
        assertEquals(9, choices.size)
        diab.requested.forEach { item ->
            val c = choices.first { it.category == item.category }
            assertEquals("${item.category} enabled", item.required, c.enabled)
            assertEquals(item.defaultLevel, c.level)
        }
        assertTrue(choices.filter { !it.enabled }.map { it.category }.containsAll(listOf("wearable_activity", "lifestyle", "genetic")))
    }

    @Test fun minimumRequestContainsExactlyTheRequiredItems() {
        val request = ConsentSelections.minimum(diab)
        assertEquals(diab.requested.filter { it.required }.map { it.category }, request.map { it.category })
        assertTrue(ConsentSelections.validate(diab, request).isEmpty())
    }

    @Test fun everyStudyMinimumAndFullRequestIsValid() {
        Samples.studies.forEach { study ->
            assertTrue(study.id, ConsentSelections.validate(study, ConsentSelections.minimum(study)).isEmpty())
            assertTrue(study.id, ConsentSelections.validate(study, ConsentSelections.all(study)).isEmpty())
            assertEquals(study.requested.size, ConsentSelections.all(study).size)
        }
    }

    @Test fun enablingAnOptionalItemAddsItToTheRequestAtItsLevel() {
        var choices = ConsentSelections.initial(diab)
        choices = ConsentSelections.setEnabled(diab, choices, "wearable_activity", true)
        choices = ConsentSelections.setLevel(diab, choices, "wearable_activity", "full")
        val request = ConsentSelections.toRequest(diab, choices)
        assertEquals(7, request.size)
        assertEquals(Selection("wearable_activity", "full"), request.last())
        assertTrue(ConsentSelections.validate(diab, request).isEmpty())
        // ... and switching it off again removes it
        choices = ConsentSelections.setEnabled(diab, choices, "wearable_activity", false)
        assertEquals(6, ConsentSelections.toRequest(diab, choices).size)
    }

    @Test fun requiredItemsCannotBeSwitchedOff() {
        val choices = ConsentSelections.initial(diab)
        val after = ConsentSelections.setEnabled(diab, choices, "birth_date", false)
        assertEquals(choices, after)
        // even if the UI state were corrupted the request still contains every required category
        val corrupted = choices.map { it.copy(enabled = false) }
        assertEquals(6, ConsentSelections.toRequest(diab, corrupted).size)
    }

    @Test fun onlyAllowedLevelsCanBeChosen() {
        val choices = ConsentSelections.initial(diab)
        assertEquals(choices, ConsentSelections.setLevel(diab, choices, "birth_date", "exact")) // not allowed in DIAB-NET
        assertEquals(choices, ConsentSelections.setLevel(diab, choices, "birth_date", "nonsense"))
        assertEquals(choices, ConsentSelections.setLevel(diab, choices, "unknown_category", "full"))
        val month = ConsentSelections.setLevel(diab, choices, "birth_date", "month")
        assertEquals("month", month.first { it.category == "birth_date" }.level)
    }

    @Test fun invalidLevelInUiStateIsReplacedByDefaultInRequest() {
        val bad = ConsentSelections.initial(diab).map { if (it.category == "region") it.copy(level = "postal5") else it }
        val request = ConsentSelections.toRequest(diab, bad)
        assertEquals("postal3", request.first { it.category == "region" }.level) // postal5 is not allowed for DIAB-NET
        assertTrue(ConsentSelections.validate(diab, request).isEmpty())
    }

    @Test fun suggestionsCoarsenOrDrop() {
        val choices = ConsentSelections.initial(diab)
        val coarsen = Suggestion("coarsen", "region", "x", "postal3", "state", 85, "critical", 15)
        val afterCoarsen = ConsentSelections.applySuggestion(diab, choices, coarsen)
        assertEquals("state", afterCoarsen.first { it.category == "region" }.level)

        val withGenetic = ConsentSelections.setEnabled(diab, choices, "genetic", true)
        val drop = Suggestion("drop", "genetic", "Do not share genetic data", "panel", null, 50, "high", 40)
        val afterDrop = ConsentSelections.applySuggestion(diab, withGenetic, drop)
        assertFalse(afterDrop.first { it.category == "genetic" }.enabled)

        // dropping a required item is not possible; unknown kinds change nothing
        val dropRequired = Suggestion("drop", "sex", "x", "full", null, 1, "low", 1)
        assertEquals(choices, ConsentSelections.applySuggestion(diab, choices, dropRequired))
        assertEquals(choices, ConsentSelections.applySuggestion(diab, choices, Suggestion("magic", "sex", "x", null, null, 1, "low", 1)))
    }

    @Test fun validateFindsServerSideProblems() {
        val missing = ConsentSelections.minimum(diab).filter { it.category != "sex" }
        assertTrue(ConsentSelections.validate(diab, missing).any { it.contains("missing required") })
        val badLevel = ConsentSelections.minimum(diab).map { if (it.category == "sex") it.copy(level = "x") else it }
        assertTrue(ConsentSelections.validate(diab, badLevel).any { it.contains("not allowed") })
        val extra = ConsentSelections.minimum(diab) + Selection("claims", "full")
        assertTrue(ConsentSelections.validate(diab, extra).any { it.contains("not requested") })
        val dup = ConsentSelections.minimum(diab) + Selection("sex", "full")
        assertTrue(ConsentSelections.validate(diab, dup).any { it.contains("duplicate") })
    }

    @Test fun enabledItemsListsWhatWillBeShared() {
        var choices = ConsentSelections.initial(diab)
        choices = ConsentSelections.setEnabled(diab, choices, "genetic", true)
        val shared = ConsentSelections.enabledItems(diab, choices)
        assertEquals(7, shared.size)
        assertEquals("genetic", shared.last().first.category)
        assertEquals("panel", shared.last().second)
    }
}
