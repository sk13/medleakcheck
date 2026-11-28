package org.medleakcheck.record.ui.screens.consent

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.medleakcheck.record.R
import org.medleakcheck.record.data.model.Consent
import org.medleakcheck.record.data.model.Study
import org.medleakcheck.record.data.model.Suggestion
import org.medleakcheck.record.domain.RiskLevel
import org.medleakcheck.record.ui.components.AppCard
import org.medleakcheck.record.ui.components.ErrorView
import org.medleakcheck.record.ui.components.LoadingView
import org.medleakcheck.record.ui.components.PinDialog
import org.medleakcheck.record.ui.components.RiskChip
import org.medleakcheck.record.ui.components.RiskGauge
import org.medleakcheck.record.ui.components.ScreenScaffold
import org.medleakcheck.record.ui.components.WarningBanner
import org.medleakcheck.record.ui.components.crowdText
import org.medleakcheck.record.ui.screens.main.MainViewModel
import org.medleakcheck.record.ui.theme.LocalAnimationsEnabled

/** Everything the three steps can do; the screen composables stay stateless (and renderable in screenshot tests). */
class ConsentFlowActions(
    val onToggle: (category: String, enabled: Boolean) -> Unit = { _, _ -> },
    val onLevel: (category: String, level: String) -> Unit = { _, _ -> },
    val onApplySuggestion: (Suggestion) -> Unit = {},
    val onRetryEvaluation: () -> Unit = {},
    val onRetryStudy: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onBack: () -> Unit = {},
    val onSetUnderstood: (Boolean) -> Unit = {},
    val onSetUnderstoodStrong: (Boolean) -> Unit = {},
    val onGiveConsent: () -> Unit = {},
    val onDecline: () -> Unit = {},
    val onClearError: () -> Unit = {},
    val onOpenConsents: () -> Unit = {},
    val onFinish: () -> Unit = {},
)

@Composable
fun ConsentFlowScreen(
    vm: ConsentFlowViewModel,
    main: MainViewModel,
    onExit: () -> Unit,
    onFinish: () -> Unit,
    onDecline: () -> Unit,
    onOpenConsents: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val epoch by main.riskEpoch.collectAsStateWithLifecycle()

    // Step navigation: back goes to the previous step; at step 1 it leaves the flow.
    BackHandler { if (state.submit is SubmitState.Done) onFinish() else if (!vm.back()) onExit() }

    // A leak was added/retracted while the flow is open: re-evaluate so the numbers stay true.
    var firstEpoch by remember { mutableStateOf(true) }
    LaunchedEffect(epoch) {
        if (firstEpoch) firstEpoch = false else vm.reevaluate()
    }
    LaunchedEffect(state.submit) {
        if (state.submit is SubmitState.Done) main.onConsentGiven()
    }

    val actions = remember(vm, state.submit is SubmitState.Done) {
        ConsentFlowActions(
            onToggle = vm::setEnabled,
            onLevel = vm::setLevel,
            onApplySuggestion = vm::applySuggestion,
            onRetryEvaluation = vm::retryEvaluation,
            onRetryStudy = vm::loadStudy,
            onNext = vm::next,
            onBack = { if (state.submit is SubmitState.Done) onFinish() else if (!vm.back()) onExit() },
            onSetUnderstood = vm::setUnderstood,
            onSetUnderstoodStrong = vm::setUnderstoodStrong,
            onGiveConsent = vm::submit,
            onDecline = onDecline,
            onClearError = vm::clearSubmitError,
            onOpenConsents = onOpenConsents,
            onFinish = onFinish,
        )
    }
    ConsentFlowContent(state, actions)
}

@Composable
fun ConsentFlowContent(
    state: ConsentFlowState,
    actions: ConsentFlowActions,
    initialPinDialog: Boolean = false,
    /** Screenshot tests: scroll the current step to this item. */
    initialScrollIndex: Int = 0,
) {
    val study = state.study.data
    val done = state.submit as? SubmitState.Done
    var showPin by rememberSaveable { mutableStateOf(initialPinDialog) }
    val animationsEnabled = LocalAnimationsEnabled.current
    // One scroll state per step, so going back and forth keeps the scroll position of every step.
    val step1List = rememberLazyListState(if (state.step == 0) initialScrollIndex else 0)
    val step2List = rememberLazyListState(if (state.step == 1) initialScrollIndex else 0)
    val step3List = rememberLazyListState(if (state.step == 2) initialScrollIndex else 0)

    ScreenScaffold(
        title = if (study != null) stringResource(R.string.consent_title, study.displayName) else stringResource(R.string.consent_title_generic),
        onBack = actions.onBack,
        bottomBar = {
            if (study != null && done == null) FlowBottomBar(state, actions, onGiveConsent = { showPin = true })
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            when {
                study == null && state.study.error != null -> ErrorView(state.study.error.asString(), actions.onRetryStudy)
                study == null -> LoadingView()
                done != null -> ConsentSuccess(study, done.consent, actions)
                else -> {
                    Stepper(state.step)
                    if (state.step != 1) {
                        LiveRiskSummary(state.evaluation, state.evaluating, state.evalError, actions.onRetryEvaluation)
                    } else if (state.evalError != null) {
                        LiveRiskSummary(state.evaluation, state.evaluating, state.evalError, actions.onRetryEvaluation)
                    }
                    AnimatedContent(
                        targetState = state.step,
                        modifier = Modifier.weight(1f),
                        transitionSpec = {
                            if (!animationsEnabled) {
                                EnterTransition.None togetherWith ExitTransition.None
                            } else if (targetState > initialState) {
                                (slideInHorizontally { it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 4 } + fadeOut())
                            } else {
                                (slideInHorizontally { -it / 4 } + fadeIn()) togetherWith (slideOutHorizontally { it / 4 } + fadeOut())
                            }
                        },
                        label = "consent-step",
                    ) { step ->
                        when (step) {
                            0 -> Step1Choose(state, actions, listState = step1List)
                            1 -> Step2Risk(state, actions, listState = step2List)
                            else -> Step3Decide(state, actions, listState = step3List)
                        }
                    }
                }
            }
        }
    }

    if (showPin) {
        PinDialog(
            title = stringResource(R.string.confirm_title),
            message = stringResource(R.string.confirm_message),
            confirmLabel = stringResource(R.string.confirm_action),
            allowFingerprint = true,
            onConfirm = { showPin = false; actions.onGiveConsent() },
            onDismiss = { showPin = false },
        )
    }
    (state.submit as? SubmitState.Failed)?.let { failed ->
        AlertDialog(
            onDismissRequest = actions.onClearError,
            title = { Text(stringResource(if (failed.alreadyConsented) R.string.consent_already_title else R.string.consent_failed_title)) },
            text = { Text(failed.message.asString()) },
            confirmButton = {
                if (failed.alreadyConsented) {
                    TextButton(onClick = { actions.onClearError(); actions.onOpenConsents() }) { Text(stringResource(R.string.go_to_consents)) }
                } else {
                    TextButton(onClick = actions.onClearError) { Text(stringResource(R.string.ok)) }
                }
            },
            dismissButton = if (failed.alreadyConsented) ({ TextButton(onClick = actions.onClearError) { Text(stringResource(R.string.ok)) } }) else null,
        )
    }
}

@Composable
private fun FlowBottomBar(state: ConsentFlowState, actions: ConsentFlowActions, onGiveConsent: () -> Unit) {
    Surface(tonalElevation = 3.dp, shadowElevation = 4.dp) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            when (state.step) {
                0 -> {
                    TextButton(onClick = actions.onBack) { Text(stringResource(R.string.cancel)) }
                    Box(Modifier.weight(1f))
                    Button(onClick = actions.onNext, enabled = state.canContinue) { Text(stringResource(R.string.continue_label)) }
                }
                1 -> {
                    OutlinedButton(onClick = actions.onBack) { Text(stringResource(R.string.back)) }
                    Box(Modifier.weight(1f))
                    Button(onClick = actions.onNext, enabled = state.canContinue) { Text(stringResource(R.string.continue_label)) }
                }
                else -> {
                    OutlinedButton(
                        onClick = actions.onDecline,
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) { Text(stringResource(R.string.decline)) }
                    Box(Modifier.weight(1f))
                    Button(onClick = onGiveConsent, enabled = state.canSubmit) {
                        if (state.submit is SubmitState.Submitting) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        } else {
                            Text(stringResource(R.string.give_consent))
                        }
                    }
                }
            }
        }
    }
}

/** Three-step progress indicator: done steps show a check, the current one is filled, later ones are outlined. */
@Composable
fun Stepper(current: Int, modifier: Modifier = Modifier) {
    val labels = listOf(R.string.step1_label, R.string.step2_label, R.string.step3_label).map { stringResource(it) }
    val description = stringResource(R.string.step_description, current + 1, labels.size, labels[current.coerceIn(0, labels.lastIndex)])
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).semantics(mergeDescendants = true) { contentDescription = description },
        verticalAlignment = Alignment.Top,
    ) {
        labels.forEachIndexed { i, label ->
            if (i > 0) {
                Box(
                    Modifier.weight(1f).padding(top = 13.dp, start = 4.dp, end = 4.dp).height(2.dp)
                        .background(if (i <= current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthForLabel()) {
                val reached = i <= current
                Box(
                    Modifier.size(28.dp)
                        .background(if (reached) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface, CircleShape)
                        .border(2.dp, if (reached) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (i < current) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(16.dp))
                    } else {
                        Text((i + 1).toString(), style = MaterialTheme.typography.labelMedium, color = if (reached) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (i == current) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

private fun Modifier.widthForLabel(): Modifier = this.then(Modifier.width(88.dp))

@Composable
private fun ConsentSuccess(study: Study, consent: Consent, actions: ConsentFlowActions) {
    val level = RiskLevel.fromApi(consent.riskAtConsent.level)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(72.dp))
        Text(stringResource(R.string.success_title), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Text(stringResource(R.string.success_text, study.displayName), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        AppCard {
            Text(stringResource(R.string.success_risk_title), style = MaterialTheme.typography.titleSmall)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                RiskGauge(consent.riskAtConsent.overall, level, size = 140.dp, strokeWidth = 13.dp, scoreStyle = MaterialTheme.typography.headlineMedium)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    RiskChip(level)
                    Text(crowdText(consent.riskAtConsent.crowdSize), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (level.needsStrongConfirmation) {
            WarningBanner(text = stringResource(R.string.success_watch_hint), level = RiskLevel.HIGH)
        } else {
            Text(stringResource(R.string.success_monitor_hint), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Button(onClick = actions.onOpenConsents, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.go_to_consents)) }
        OutlinedButton(onClick = actions.onFinish, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.back_to_studies)) }
    }
}
