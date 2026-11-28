package org.medleakcheck.record.ui.screens.research

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.medleakcheck.record.R
import org.medleakcheck.record.data.model.Consent
import org.medleakcheck.record.data.model.RiskScores
import org.medleakcheck.record.domain.RiskLevel
import org.medleakcheck.record.domain.RiskTrend
import org.medleakcheck.record.domain.formatDate
import org.medleakcheck.record.ui.Resource
import org.medleakcheck.record.ui.components.AppCard
import org.medleakcheck.record.ui.components.EmptyView
import org.medleakcheck.record.ui.components.InfoPill
import org.medleakcheck.record.ui.components.ResourceContent
import org.medleakcheck.record.ui.components.RiskChip
import org.medleakcheck.record.ui.components.TrendIndicator
import org.medleakcheck.record.ui.components.WarningBanner
import org.medleakcheck.record.ui.screens.main.MainViewModel

@Composable
fun ConsentsTab(vm: MainViewModel, onStudy: (String) -> Unit) {
    val consents by vm.consents.collectAsStateWithLifecycle()
    val withdrawing by vm.withdrawing.collectAsStateWithLifecycle()
    ConsentsContent(consents, withdrawing, onWithdraw = vm::withdraw, onStudy = onStudy, onRetry = vm::retryConsents)
}

@Composable
fun ConsentsContent(
    consents: Resource<List<Consent>>,
    withdrawing: Set<String>,
    onWithdraw: (Consent) -> Unit,
    onStudy: (String) -> Unit,
    onRetry: () -> Unit,
) {
    var confirm by rememberSaveable { mutableStateOf<String?>(null) }
    ResourceContent(consents, onRetry, Modifier.fillMaxSize()) { list ->
        if (list.isEmpty()) {
            EmptyView(stringResource(R.string.consents_empty))
        } else {
            // Active consents first, then withdrawn ones.
            val sorted = list.sortedWith(compareByDescending<Consent> { it.isActive }.thenByDescending { it.grantedAt })
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(sorted, key = { it.id }) { consent ->
                    ConsentCard(consent, withdrawing = consent.id in withdrawing, onWithdraw = { confirm = consent.id }, onStudy = { onStudy(consent.studyId) })
                }
            }
        }
    }
    val target = consents.data?.firstOrNull { it.id == confirm }
    if (target != null) {
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(stringResource(R.string.withdraw_title)) },
            text = { Text(stringResource(R.string.withdraw_message, target.studyTitle)) },
            confirmButton = {
                TextButton(onClick = { confirm = null; onWithdraw(target) }) {
                    Text(stringResource(R.string.withdraw), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ConsentCard(consent: Consent, withdrawing: Boolean, onWithdraw: () -> Unit, onStudy: () -> Unit) {
    val trend = RiskTrend.fromApi(consent.riskChange)
    AppCard(onClick = onStudy) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(consent.studyTitle, style = MaterialTheme.typography.titleMedium)
                Text(consent.institution, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            InfoPill(stringResource(if (consent.isActive) R.string.status_active else R.string.status_withdrawn), emphasized = consent.isActive)
        }
        Text(
            if (consent.isActive || consent.withdrawnAt == null) stringResource(R.string.consent_granted_on, formatDate(consent.grantedAt))
            else stringResource(R.string.consent_granted_withdrawn, formatDate(consent.grantedAt), formatDate(consent.withdrawnAt)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (consent.isActive && trend == RiskTrend.UP) {
            WarningBanner(
                level = RiskLevel.CRITICAL,
                title = stringResource(R.string.consent_risk_up_title),
                text = if (consent.newLeaksSince.isEmpty()) stringResource(R.string.consent_risk_up_text)
                else pluralStringResource(R.plurals.consent_risk_up_leaks, consent.newLeaksSince.size, consent.newLeaksSince.size),
            )
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RiskColumn(stringResource(R.string.risk_at_consent), consent.riskAtConsent, Modifier.weight(1f))
            RiskColumn(stringResource(R.string.risk_now), consent.riskNow, Modifier.weight(1f))
        }
        if (consent.isActive) TrendIndicator(trend)

        if (consent.newLeaksSince.isNotEmpty()) {
            Text(stringResource(R.string.new_leaks_since), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                consent.newLeaksSince.forEach { InfoPill(it.title, icon = Icons.Filled.Warning) }
            }
        }
        if (consent.isActive) {
            OutlinedButton(onClick = onWithdraw, enabled = !withdrawing, modifier = Modifier.fillMaxWidth()) {
                if (withdrawing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text(stringResource(R.string.withdraw))
            }
        }
    }
}

@Composable
private fun RiskColumn(label: String, scores: RiskScores, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        RiskChip(RiskLevel.fromApi(scores.level))
        Text(stringResource(R.string.score_of_100, scores.overall), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
