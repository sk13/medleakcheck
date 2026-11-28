package org.medleakcheck.record.ui.screens.research

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.medleakcheck.record.R
import org.medleakcheck.record.data.model.Consent
import org.medleakcheck.record.data.model.Study
import org.medleakcheck.record.domain.RiskLevel
import org.medleakcheck.record.domain.crowdSentenceRes
import org.medleakcheck.record.domain.durationParts
import org.medleakcheck.record.domain.formatCount
import org.medleakcheck.record.ui.components.AppCard
import org.medleakcheck.record.ui.components.InfoPill
import org.medleakcheck.record.ui.components.LabeledText
import org.medleakcheck.record.ui.components.RiskChip
import org.medleakcheck.record.ui.components.ScreenScaffold
import org.medleakcheck.record.ui.components.SectionHeader
import org.medleakcheck.record.ui.components.SensitivityChip
import org.medleakcheck.record.ui.components.ErrorView
import org.medleakcheck.record.ui.components.LoadingView
import org.medleakcheck.record.ui.screens.main.MainViewModel
import org.medleakcheck.record.ui.screens.main.StudyRisk

@Composable
fun StudyDetailScreen(vm: MainViewModel, studyId: String, onBack: () -> Unit, onReview: () -> Unit, onOpenConsents: () -> Unit) {
    val studies by vm.studies.collectAsStateWithLifecycle()
    val risks by vm.studyRisk.collectAsStateWithLifecycle()
    val epoch by vm.riskEpoch.collectAsStateWithLifecycle()
    val consents by vm.consents.collectAsStateWithLifecycle()
    val study = studies.data?.firstOrNull { it.id == studyId }
    LaunchedEffect(study?.id, epoch) { study?.let { vm.ensureStudyRisk(it) } }

    if (study == null) {
        ScreenScaffold(title = stringResource(R.string.study), onBack = onBack) { padding ->
            if (studies.error != null) ErrorView(studies.error!!.asString(), vm::retryStudies, Modifier.padding(padding).fillMaxSize())
            else LoadingView(Modifier.padding(padding).fillMaxSize())
        }
        return
    }
    val activeConsent = consents.data?.firstOrNull { it.studyId == study.id && it.isActive }
    StudyDetailContent(study, risks[study.id], activeConsent, onBack, onReview, onOpenConsents, onRetryRisk = { vm.ensureStudyRisk(study, force = true) })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudyDetailContent(
    study: Study,
    risk: StudyRisk?,
    activeConsent: Consent?,
    onBack: () -> Unit,
    onReview: () -> Unit,
    onOpenConsents: () -> Unit,
    onRetryRisk: () -> Unit = {},
) {
    ScreenScaffold(
        title = study.displayName,
        onBack = onBack,
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)) {
                    if (activeConsent != null) {
                        OutlinedButton(onClick = onOpenConsents, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.see_my_consent)) }
                    } else {
                        Button(onClick = onReview, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.review_data_request)) }
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(study.title, style = MaterialTheme.typography.titleLarge)
                    Text(study.institution, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (study.principalInvestigator.isNotBlank()) {
                        Text(stringResource(R.string.study_pi, study.principalInvestigator), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (activeConsent != null) {
                item {
                    AppCard(containerColor = MaterialTheme.colorScheme.primaryContainer) {
                        Text(stringResource(R.string.study_already_consented), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
            }
            item { PersonalRiskCard(risk, onRetryRisk) }
            item { AppCard { SectionHeader(stringResource(R.string.study_purpose)); Text(study.purpose, style = MaterialTheme.typography.bodyMedium) } }
            item {
                AppCard {
                    SectionHeader(stringResource(R.string.study_facts))
                    val (years, value) = durationParts(study.durationMonths)
                    LabeledText(
                        stringResource(R.string.study_duration),
                        if (years) pluralStringResource(R.plurals.years, value, value) else pluralStringResource(R.plurals.months, value, value),
                    )
                    LabeledText(stringResource(R.string.study_retention), pluralStringResource(R.plurals.years, study.retentionYears, study.retentionYears))
                    LabeledText(stringResource(R.string.study_participants), formatCount(study.participantsTarget.toLong()))
                }
            }
            item {
                AppCard {
                    SectionHeader(stringResource(R.string.study_protection))
                    LabeledText(stringResource(R.string.study_pseudonymisation), study.pseudonymisation)
                    if (study.safeguards.isNotEmpty()) {
                        Text(stringResource(R.string.study_safeguards), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        study.safeguards.forEach { Text("•  $it", style = MaterialTheme.typography.bodyMedium) }
                    }
                    LabeledText(stringResource(R.string.study_third_party), study.thirdPartySharing ?: stringResource(R.string.study_no_third_party))
                    LabeledText(stringResource(R.string.study_legal_basis), study.legalBasis)
                    LabeledText(stringResource(R.string.study_ethics), study.ethicsApproval)
                }
            }
            item {
                AppCard {
                    SectionHeader(stringResource(R.string.study_requested))
                    study.requested.forEachIndexed { i, item ->
                        if (i > 0) HorizontalDivider()
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(item.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            InfoPill(stringResource(if (item.required) R.string.required else R.string.optional), emphasized = item.required)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            SensitivityChip(item.sensitivity)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonalRiskCard(risk: StudyRisk?, onRetry: () -> Unit) {
    AppCard {
        SectionHeader(stringResource(R.string.study_your_risk))
        StudyRiskChip(risk, onRetry)
        val ev = risk?.resource?.data
        if (ev != null) {
            Text(ev.summary, style = MaterialTheme.typography.bodyMedium)
            Text(
                stringResource(R.string.risk_without_leaks_score, ev.baseline.overall, stringResource(RiskLevel.fromApi(ev.baseline.level).labelRes)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(stringResource(R.string.study_minimum_explainer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
