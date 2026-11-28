package org.medleakcheck.record.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.Dispatchers
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.medleakcheck.record.FakeRepository
import org.medleakcheck.record.Samples
import org.medleakcheck.record.data.api.ApiException
import org.medleakcheck.record.data.model.RiskEvaluation
import org.medleakcheck.record.data.model.RiskItem
import org.medleakcheck.record.data.model.Selection
import org.medleakcheck.record.data.model.Study
import org.medleakcheck.record.domain.ConsentSelections
import org.medleakcheck.record.ui.screens.consent.ConsentFlowViewModel
import org.medleakcheck.record.ui.screens.consent.SubmitState

@OptIn(ExperimentalCoroutinesApi::class)
class ConsentFlowViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After fun tearDown() = Dispatchers.resetMain()

    private fun ev(overall: Int, level: String, selections: List<Selection>, items: List<RiskItem>? = null): RiskEvaluation {
        val base = Samples.evaluation
        return base.copy(
            selections = selections,
            current = base.current.copy(overall = overall, level = level),
            items = items ?: base.items,
        )
    }

    private val diab: Study = Samples.study("STUDY-DIAB")

    @Test fun startsWithTheMinimumRequestAndProbesAllItems() = runTest {
        val repo = FakeRepository()
        val vm = ConsentFlowViewModel(repo, "STUDY-DIAB")
        advanceUntilIdle()
        val calls = repo.evaluateCalls
        assertEquals(2, calls.size)
        assertEquals(ConsentSelections.minimum(diab), calls[0]) // the live summary: required items only
        assertEquals(ConsentSelections.all(diab), calls[1]) // the probe: learn has_data / leaks of optional items
        val s = vm.state.value
        assertEquals(0, s.step)
        assertNotNull(s.evaluation)
        assertFalse(s.evaluating)
        assertTrue(s.canContinue)
        assertEquals(ConsentSelections.initial(diab), s.choices)
    }

    @Test fun rapidChangesAreDebouncedIntoASingleEvaluation() = runTest {
        val repo = FakeRepository()
        val vm = ConsentFlowViewModel(repo, "STUDY-DIAB", debounceMs = 300)
        advanceUntilIdle()
        repo.evaluateCalls.clear()

        vm.setEnabled("genetic", true)
        advanceTimeBy(100)
        vm.setEnabled("lifestyle", true)
        advanceTimeBy(100)
        vm.setLevel("wearable_activity", "full") // not enabled yet, but still a change of the choice (default is "daily")
        assertTrue(vm.state.value.evaluating)
        assertFalse(vm.state.value.canContinue)
        advanceTimeBy(250) // 300 ms after the last change has not passed ...
        assertEquals(0, repo.evaluateCalls.size)
        advanceTimeBy(100)
        advanceUntilIdle()
        assertEquals(1, repo.evaluateCalls.size)
        val sent = repo.evaluateCalls.single()!!
        assertEquals(8, sent.size)
        assertTrue(ConsentSelections.validate(diab, sent).isEmpty())
        assertTrue(sent.any { it.category == "genetic" } && sent.any { it.category == "lifestyle" })
        assertFalse(vm.state.value.evaluating)
        assertTrue(vm.state.value.canContinue)
    }

    @Test fun staleAnswersNeverOverwriteNewerOnes() = runTest {
        val repo = FakeRepository()
        repo.onEvaluate = { _, sel ->
            val request = sel.orEmpty()
            when {
                request.size == 7 -> { delay(5_000); ev(10, "low", request) } // slow answer for an outdated selection
                request.size == 8 -> ev(99, "critical", request)
                else -> ev(50, "high", request)
            }
        }
        val vm = ConsentFlowViewModel(repo, "STUDY-DIAB", debounceMs = 300)
        advanceUntilIdle()
        vm.setEnabled("genetic", true)
        advanceTimeBy(400) // the 7-item request is now in flight
        vm.setEnabled("lifestyle", true) // supersedes it
        advanceUntilIdle()
        assertEquals(99, vm.state.value.evaluation?.current?.overall)
        assertEquals(8, vm.state.value.evaluation?.selections?.size)
    }

    @Test fun itemsWithoutDataCannotBeSwitchedOn() = runTest {
        val repo = FakeRepository()
        repo.onEvaluate = { _, sel ->
            val request = sel.orEmpty()
            val items = Samples.evaluation.items.take(0) + request.map { s ->
                RiskItem(s.category, s.category, level = s.level, hasData = s.category != "genetic", preview = if (s.category == "genetic") "You have no data in this category" else "x")
            }
            ev(30, "moderate", request, items)
        }
        val vm = ConsentFlowViewModel(repo, "STUDY-DIAB")
        advanceUntilIdle()
        assertFalse(vm.state.value.itemInfo.getValue("genetic").hasData)
        val calls = repo.evaluateCalls.size
        vm.setEnabled("genetic", true)
        advanceUntilIdle()
        assertFalse(vm.state.value.choices.first { it.category == "genetic" }.enabled)
        assertEquals(calls, repo.evaluateCalls.size) // nothing changed, nothing re-evaluated
        vm.setEnabled("lifestyle", true) // an item with data still works
        advanceUntilIdle()
        assertTrue(vm.state.value.choices.first { it.category == "lifestyle" }.enabled)
    }

    @Test fun requiredItemsStayOnAndInvalidLevelsAreIgnored() = runTest {
        val repo = FakeRepository()
        val vm = ConsentFlowViewModel(repo, "STUDY-DIAB")
        advanceUntilIdle()
        val calls = repo.evaluateCalls.size
        vm.setEnabled("sex", false)
        vm.setLevel("birth_date", "exact")
        advanceUntilIdle()
        assertEquals(ConsentSelections.initial(diab), vm.state.value.choices)
        assertEquals(calls, repo.evaluateCalls.size)
    }

    @Test fun stepsCanOnlyAdvanceWithACurrentEvaluationAndKeepTheirState() = runTest {
        val repo = FakeRepository()
        val vm = ConsentFlowViewModel(repo, "STUDY-DIAB")
        advanceUntilIdle()
        vm.setEnabled("genetic", true)
        vm.next() // still evaluating -> ignored
        assertEquals(0, vm.state.value.step)
        advanceUntilIdle()
        vm.next(); vm.next()
        assertEquals(2, vm.state.value.step)
        vm.next()
        assertEquals(2, vm.state.value.step)
        assertTrue(vm.back())
        assertEquals(1, vm.state.value.step)
        assertTrue(vm.back())
        assertFalse(vm.back()) // first step: the screen leaves the flow
        assertTrue(vm.state.value.choices.first { it.category == "genetic" }.enabled) // state preserved
    }

    @Test fun applyingASuggestionReEvaluatesAndReportsTheImprovement() = runTest {
        val repo = FakeRepository()
        repo.onEvaluate = { _, sel ->
            val region = sel.orEmpty().firstOrNull { it.category == "region" }?.level
            if (region == "state") ev(85, "critical", sel.orEmpty()) else ev(100, "critical", sel.orEmpty())
        }
        val vm = ConsentFlowViewModel(repo, "STUDY-DIAB")
        advanceUntilIdle()
        val suggestion = Samples.evaluation.suggestions.first()
        vm.applySuggestion(suggestion)
        advanceUntilIdle()
        val s = vm.state.value
        assertEquals("state", s.choices.first { it.category == "region" }.level)
        assertEquals(85, s.evaluation?.current?.overall)
        assertEquals(100, s.improvement?.from)
        assertEquals(85, s.improvement?.to)
        // any manual change clears the banner
        vm.setLevel("birth_date", "month")
        assertNull(vm.state.value.improvement)
    }

    @Test fun veryHighRiskNeedsTheExtraConfirmation() = runTest {
        val repo = FakeRepository()
        repo.onEvaluate = { _, sel -> ev(100, "critical", sel.orEmpty()) }
        val vm = ConsentFlowViewModel(repo, "STUDY-DIAB")
        advanceUntilIdle()
        assertFalse(vm.state.value.canSubmit)
        vm.setUnderstood(true)
        assertFalse(vm.state.value.canSubmit) // critical: one checkbox is not enough
        vm.setUnderstoodStrong(true)
        assertTrue(vm.state.value.canSubmit)
        // changing the selection resets both confirmations
        vm.setEnabled("genetic", true)
        assertFalse(vm.state.value.understood || vm.state.value.understoodStrong)
    }

    @Test fun lowRiskNeedsOnlyTheBasicConfirmation() = runTest {
        val repo = FakeRepository()
        repo.onEvaluate = { _, sel -> ev(12, "low", sel.orEmpty()) }
        val vm = ConsentFlowViewModel(repo, "STUDY-DIAB")
        advanceUntilIdle()
        vm.setUnderstood(true)
        assertTrue(vm.state.value.canSubmit)
    }

    @Test fun submitMapsServerAnswers() = runTest {
        val repo = FakeRepository()
        repo.onEvaluate = { _, sel -> ev(12, "low", sel.orEmpty()) }
        val vm = ConsentFlowViewModel(repo, "STUDY-DIAB")
        advanceUntilIdle()
        vm.setUnderstood(true)

        repo.onGiveConsent = { _, _ -> throw ApiException(ApiException.Kind.CONFLICT, 409, "already") }
        vm.submit(); advanceUntilIdle()
        val conflict = vm.state.value.submit as SubmitState.Failed
        assertTrue(conflict.alreadyConsented)

        vm.clearSubmitError()
        repo.onGiveConsent = { _, _ -> throw ApiException(ApiException.Kind.UNPROCESSABLE, 422, "Missing required category: sex") }
        vm.submit(); advanceUntilIdle()
        val unprocessable = vm.state.value.submit as SubmitState.Failed
        assertFalse(unprocessable.alreadyConsented)
        assertEquals(UiText.Raw("Missing required category: sex"), unprocessable.message)

        vm.clearSubmitError()
        assertEquals(SubmitState.Idle, vm.state.value.submit)
        repo.onGiveConsent = { _, _ -> Samples.consents.first() }
        vm.submit(); advanceUntilIdle()
        assertTrue(vm.state.value.submit is SubmitState.Done)
        assertEquals(ConsentSelections.minimum(diab), repo.consentCalls.last())
        assertFalse(vm.state.value.canSubmit) // cannot submit twice
    }

    @Test fun anEvaluationErrorBlocksContinueUntilRetried() = runTest {
        val repo = FakeRepository()
        val gate = CompletableDeferred<Unit>()
        var fail = false
        repo.onEvaluate = { _, sel ->
            if (fail) throw ApiException(ApiException.Kind.NETWORK, 0, "offline")
            gate.await()
            ev(40, "moderate", sel.orEmpty())
        }
        val vm = ConsentFlowViewModel(repo, "STUDY-DIAB")
        gate.complete(Unit)
        advanceUntilIdle()
        fail = true
        vm.setEnabled("genetic", true)
        advanceUntilIdle()
        assertNotNull(vm.state.value.evalError)
        assertFalse(vm.state.value.canContinue)
        fail = false
        vm.retryEvaluation()
        advanceUntilIdle()
        assertNull(vm.state.value.evalError)
        assertTrue(vm.state.value.canContinue)
    }

    @Test fun studyLoadFailureCanBeRetried() = runTest {
        var failing = true
        val repo = object : FakeRepository() {
            override suspend fun study(id: String): Study {
                if (failing) throw ApiException(ApiException.Kind.NETWORK, 0, "offline")
                return super.study(id)
            }
        }
        val vm = ConsentFlowViewModel(repo, "STUDY-DIAB")
        advanceUntilIdle()
        assertNotNull(vm.state.value.study.error)
        assertNull(vm.state.value.study.data)
        failing = false
        vm.loadStudy()
        advanceUntilIdle()
        assertNotNull(vm.state.value.study.data)
        assertNotNull(vm.state.value.evaluation)
    }

}
