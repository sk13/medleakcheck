package org.medleakcheck.record.ui.screens.research

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.medleakcheck.record.R
import org.medleakcheck.record.data.model.Study
import org.medleakcheck.record.domain.RiskLevel
import org.medleakcheck.record.ui.Resource
import org.medleakcheck.record.ui.components.AppCard
import org.medleakcheck.record.ui.components.EmptyView
import org.medleakcheck.record.ui.components.InfoPill
import org.medleakcheck.record.ui.components.ResourceContent
import org.medleakcheck.record.ui.screens.main.MainViewModel
import org.medleakcheck.record.ui.screens.main.StudyRisk

@Composable
fun StudiesTab(vm: MainViewModel, onStudy: (String) -> Unit) {
    val studies by vm.studies.collectAsStateWithLifecycle()
    val risks by vm.studyRisk.collectAsStateWithLifecycle()
    val epoch by vm.riskEpoch.collectAsStateWithLifecycle()
    StudiesContent(studies, risks, epoch, onStudy, onEnsureRisk = { vm.ensureStudyRisk(it) }, onRetryRisk = { vm.ensureStudyRisk(it, force = true) }, onRetry = vm::retryStudies)
}

@Composable
fun StudiesContent(
    studies: Resource<List<Study>>,
    risks: Map<String, StudyRisk>,
    epoch: Int,
    onStudy: (String) -> Unit,
    onEnsureRisk: (Study) -> Unit,
    onRetryRisk: (Study) -> Unit,
    onRetry: () -> Unit,
) {
    ResourceContent(studies, onRetry, Modifier.fillMaxSize()) { list ->
        if (list.isEmpty()) {
            EmptyView(stringResource(R.string.studies_empty))
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Text(stringResource(R.string.studies_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(list, key = { it.id }) { study ->
                    // Lazy: each card asks for its own risk once per leak epoch (new / retracted leaks bump the epoch).
                    LaunchedEffect(study.id, epoch) { onEnsureRisk(study) }
                    StudyCard(study, risks[study.id], onClick = { onStudy(study.id) }, onRetryRisk = { onRetryRisk(study) })
                }
            }
        }
    }
}

@Composable
private fun StudyCard(study: Study, risk: StudyRisk?, onClick: () -> Unit, onRetryRisk: () -> Unit) {
    AppCard(onClick = onClick) {
        Text(study.title, style = MaterialTheme.typography.titleMedium)
        Text(study.institution, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(study.summary, style = MaterialTheme.typography.bodyMedium)
        val required = study.requested.count { it.required }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            InfoPill(pluralStringResource(R.plurals.data_types_count, study.requested.size, study.requested.size))
            InfoPill(stringResource(R.string.required_count, required))
        }
        Text(stringResource(R.string.your_risk_minimum), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        StudyRiskChip(risk, onRetryRisk)
        val ev = risk?.resource?.data
        if (ev != null && RiskLevel.fromApi(ev.baseline.level) != RiskLevel.fromApi(ev.current.level)) {
            Text(
                stringResource(R.string.risk_without_leaks_hint, stringResource(RiskLevel.fromApi(ev.baseline.level).labelRes)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
