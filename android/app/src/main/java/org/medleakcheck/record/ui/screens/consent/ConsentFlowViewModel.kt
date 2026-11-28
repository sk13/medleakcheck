package org.medleakcheck.record.ui.screens.consent

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.medleakcheck.record.R
import org.medleakcheck.record.data.RecordRepository
import org.medleakcheck.record.data.api.ApiException
import org.medleakcheck.record.data.model.Consent
import org.medleakcheck.record.data.model.RiskEvaluation
import org.medleakcheck.record.data.model.RiskItem
import org.medleakcheck.record.data.model.Selection
import org.medleakcheck.record.data.model.Study
import org.medleakcheck.record.data.model.Suggestion
import org.medleakcheck.record.domain.ConsentSelections
import org.medleakcheck.record.domain.ItemChoice
import org.medleakcheck.record.domain.RiskLevel
import org.medleakcheck.record.ui.Resource
import org.medleakcheck.record.ui.UiText
import org.medleakcheck.record.ui.errorText

sealed interface SubmitState {
    data object Idle : SubmitState
    data object Submitting : SubmitState
    data class Done(val consent: Consent) : SubmitState

    /** [alreadyConsented] is the friendly 409 case ("you already gave consent to this study"). */
    data class Failed(val message: UiText, val alreadyConsented: Boolean = false) : SubmitState
}

/** "Applying the suggestion lowered your risk from [from] to [to]". */
data class Improvement(val from: Int, val to: Int)

data class ConsentFlowState(
    val study: Resource<Study> = Resource(loading = true),
    /** 0 = choose what to share, 1 = your risk, 2 = decide. */
    val step: Int = 0,
    val choices: List<ItemChoice> = emptyList(),
    /** Per category: has_data / leak status / preview, from the latest evaluations (including the all-items probe). */
    val itemInfo: Map<String, RiskItem> = emptyMap(),
    val evaluation: RiskEvaluation? = null,
    val evaluating: Boolean = false,
    val evalError: UiText? = null,
    val improvement: Improvement? = null,
    val understood: Boolean = false,
    val understoodStrong: Boolean = false,
    val submit: SubmitState = SubmitState.Idle,
) {
    val level: RiskLevel get() = RiskLevel.fromApi(evaluation?.current?.level)

    /** The evaluation on screen belongs to the current selection and is not stale or failed. */
    val canContinue: Boolean get() = study.data != null && evaluation != null && !evaluating && evalError == null

    val canSubmit: Boolean
        get() = canContinue && understood && (!level.needsStrongConfirmation || understoodStrong) &&
            submit !is SubmitState.Submitting && submit !is SubmitState.Done
}

/**
 * State of the 3-step consent flow of one study. It lives in the navigation back stack entry, so going back
 * and forth between the steps (or rotating the device) keeps every choice.
 *
 * Every change of the selection re-evaluates the risk on the server, debounced by [debounceMs]; a newer change
 * cancels the pending / running request (the HTTP call is cancelled too), so stale answers never overwrite fresh ones.
 */
class ConsentFlowViewModel(
    private val repo: RecordRepository,
    private val studyId: String,
    private val debounceMs: Long = 300,
) : ViewModel() {

    private val _state = MutableStateFlow(ConsentFlowState())
    val state: StateFlow<ConsentFlowState> = _state.asStateFlow()

    private var evalJob: Job? = null
    private var pendingImprovementFrom: Int? = null

    init {
        loadStudy()
    }

    fun loadStudy() {
        _state.update { it.copy(study = Resource(it.study.data, loading = true)) }
        viewModelScope.launch {
            try {
                val study = repo.study(studyId)
                _state.update { it.copy(study = Resource(study), choices = ConsentSelections.initial(study)) }
                evaluate(debounce = 0)
                probeAllItems(study)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(study = Resource(error = errorText(e))) }
            }
        }
    }

    /** One evaluation with every item switched on, only to learn has_data / leak status of the optional items. */
    private fun probeAllItems(study: Study) {
        viewModelScope.launch {
            try {
                val probe = repo.evaluate(study.id, ConsentSelections.all(study))
                _state.update { s -> s.copy(itemInfo = probe.items.associateBy { it.category } + s.itemInfo) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Optional information; the live evaluation still works without it.
            }
        }
    }

    // ------------------------------------------------------------------------------ step 1 actions
    fun setEnabled(category: String, enabled: Boolean) = changeSelection { study, choices ->
        // An item without data cannot be shared (nothing to share); the UI disables the switch too.
        val hasData = _state.value.itemInfo[category]?.hasData ?: true
        if (enabled && !hasData) choices else ConsentSelections.setEnabled(study, choices, category, enabled)
    }

    fun setLevel(category: String, level: String) = changeSelection { study, choices ->
        ConsentSelections.setLevel(study, choices, category, level)
    }

    /** Apply one of the server's suggestions and show the improvement once the new evaluation arrives. */
    fun applySuggestion(suggestion: Suggestion) {
        val before = _state.value.evaluation?.current?.overall
        changeSelection(debounce = 0) { study, choices -> ConsentSelections.applySuggestion(study, choices, suggestion) }
        pendingImprovementFrom = before
    }

    private fun changeSelection(debounce: Long = debounceMs, transform: (Study, List<ItemChoice>) -> List<ItemChoice>) {
        val study = _state.value.study.data ?: return
        val updated = transform(study, _state.value.choices)
        if (updated == _state.value.choices) return
        pendingImprovementFrom = null
        _state.update { it.copy(choices = updated, improvement = null, understood = false, understoodStrong = false) }
        evaluate(debounce)
    }

    /** Re-evaluate the current selection, e.g. after the leak state changed while the flow is open. */
    fun reevaluate() {
        val study = _state.value.study.data ?: return
        evaluate(0)
        probeAllItems(study)
    }

    private fun evaluate(debounce: Long) {
        val study = _state.value.study.data ?: return
        val request = ConsentSelections.toRequest(study, _state.value.choices)
        evalJob?.cancel()
        _state.update { it.copy(evaluating = true, evalError = null) }
        evalJob = viewModelScope.launch {
            try {
                if (debounce > 0) delay(debounce)
                val ev = repo.evaluate(study.id, request)
                val from = pendingImprovementFrom
                pendingImprovementFrom = null
                _state.update { s ->
                    s.copy(
                        evaluation = ev,
                        evaluating = false,
                        evalError = null,
                        itemInfo = s.itemInfo + ev.items.associateBy { it.category },
                        improvement = if (from != null && ev.current.overall < from) Improvement(from, ev.current.overall) else s.improvement,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(evaluating = false, evalError = errorText(e)) }
            }
        }
    }

    fun retryEvaluation() = evaluate(0)

    // ------------------------------------------------------------------------------ navigation between steps
    fun next() = _state.update { if (it.canContinue && it.step < 2) it.copy(step = it.step + 1) else it }

    /** Goes one step back; returns false when already at the first step (the caller then leaves the flow). */
    fun back(): Boolean {
        if (_state.value.step == 0) return false
        _state.update { it.copy(step = it.step - 1) }
        return true
    }

    // ------------------------------------------------------------------------------ step 3
    fun setUnderstood(value: Boolean) = _state.update { it.copy(understood = value) }
    fun setUnderstoodStrong(value: Boolean) = _state.update { it.copy(understoodStrong = value) }
    fun clearSubmitError() = _state.update { if (it.submit is SubmitState.Failed) it.copy(submit = SubmitState.Idle) else it }

    /** Stores the consent (the UI calls this after the simulated biometric / PIN confirmation). */
    fun submit() {
        val s = _state.value
        val study = s.study.data ?: return
        if (!s.canSubmit) return
        val request: List<Selection> = ConsentSelections.toRequest(study, s.choices)
        _state.update { it.copy(submit = SubmitState.Submitting) }
        viewModelScope.launch {
            val result = try {
                SubmitState.Done(repo.giveConsent(study.id, request))
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiException) {
                when (e.kind) {
                    ApiException.Kind.CONFLICT -> SubmitState.Failed(UiText.Res(R.string.consent_already_given), alreadyConsented = true)
                    else -> SubmitState.Failed(errorText(e))
                }
            } catch (e: Exception) {
                SubmitState.Failed(errorText(e))
            }
            _state.update { it.copy(submit = result) }
        }
    }
}
