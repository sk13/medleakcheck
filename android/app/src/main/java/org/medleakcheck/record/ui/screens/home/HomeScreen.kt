package org.medleakcheck.record.ui.screens.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.medleakcheck.record.R
import org.medleakcheck.record.data.model.AlertItem
import org.medleakcheck.record.data.model.ExposureReport
import org.medleakcheck.record.data.model.RecordItem
import org.medleakcheck.record.data.model.Study
import org.medleakcheck.record.domain.GroupSummary
import org.medleakcheck.record.domain.RecordGrouping
import org.medleakcheck.record.domain.RiskLevel
import org.medleakcheck.record.domain.formatDate
import org.medleakcheck.record.ui.Resource
import org.medleakcheck.record.ui.components.AppCard
import org.medleakcheck.record.ui.components.LeakedChip
import org.medleakcheck.record.ui.components.RiskChip
import org.medleakcheck.record.ui.components.RiskGauge
import org.medleakcheck.record.ui.components.SectionHeader
import org.medleakcheck.record.ui.screens.main.MainViewModel
import org.medleakcheck.record.ui.screens.record.groupLabel

data class HomeUiState(
    val firstName: String,
    val exposure: Resource<ExposureReport>,
    val alerts: Resource<List<AlertItem>>,
    val studies: Resource<List<Study>>,
    val records: Resource<List<RecordItem>>,
)

class HomeActions(
    val onPrivacy: () -> Unit,
    val onAlerts: () -> Unit,
    val onAlert: (AlertItem) -> Unit,
    val onStudies: () -> Unit,
    val onRecord: () -> Unit,
    val onRetryExposure: () -> Unit,
)

@Composable
fun HomeScreen(vm: MainViewModel, actions: HomeActions) {
    val session by vm.session.collectAsStateWithLifecycle()
    val exposure by vm.exposure.collectAsStateWithLifecycle()
    val alerts by vm.alerts.collectAsStateWithLifecycle()
    val studies by vm.studies.collectAsStateWithLifecycle()
    val records by vm.records.collectAsStateWithLifecycle()
    HomeContent(
        HomeUiState(session?.firstName.orEmpty(), exposure, alerts, studies, records),
        actions,
    )
}

@Composable
fun HomeContent(state: HomeUiState, actions: HomeActions) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(Modifier.padding(bottom = 4.dp)) {
                Text(
                    if (state.firstName.isBlank()) stringResource(R.string.home_greeting_anonymous) else stringResource(R.string.home_greeting, state.firstName),
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(stringResource(R.string.home_subtitle), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { LeakStatusCard(state.exposure, actions.onPrivacy, actions.onRetryExposure) }
        item { AlertsPreviewCard(state.alerts, actions.onAlerts, actions.onAlert) }
        item { StudiesCard(state.studies, actions.onStudies) }
        item { SectionHeader(stringResource(R.string.home_your_record)) }
        item { RecordTiles(state.records, actions.onRecord) }
    }
}

@Composable
private fun LeakStatusCard(exposure: Resource<ExposureReport>, onClick: () -> Unit, onRetry: () -> Unit) {
    val report = exposure.data
    AppCard(onClick = if (report != null) onClick else null) {
        when {
            report != null -> {
                val level = RiskLevel.fromApi(report.level)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RiskGauge(report.exposureIndex, level, size = 128.dp, strokeWidth = 12.dp, scoreStyle = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(stringResource(R.string.home_leak_status), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        RiskChip(level)
                        Text(
                            if (report.totals.incidents == 0) stringResource(R.string.home_no_leaks)
                            else pluralStringResource(R.plurals.home_leaks_count, report.totals.incidents, report.totals.incidents),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(stringResource(R.string.home_exposure_index, report.exposureIndex), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                }
                Text(stringResource(R.string.home_tap_privacy), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
            exposure.error != null -> {
                Text(stringResource(R.string.home_leak_status), style = MaterialTheme.typography.titleMedium)
                Text(exposure.error.asString(), color = MaterialTheme.colorScheme.error)
                TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
            }
            else -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.home_checking_leaks))
            }
        }
    }
}

@Composable
private fun AlertsPreviewCard(alerts: Resource<List<AlertItem>>, onAll: () -> Unit, onAlert: (AlertItem) -> Unit) {
    val unread = alerts.data.orEmpty().filter { !it.read }
    AppCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.alerts), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onAll) { Text(stringResource(R.string.see_all)) }
        }
        when {
            alerts.data == null && alerts.error != null -> Text(alerts.error.asString(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            alerts.data == null -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            unread.isEmpty() -> Text(stringResource(R.string.home_no_new_alerts), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> {
                unread.take(3).forEach { alert -> AlertRow(alert, onClick = { onAlert(alert) }) }
                if (unread.size > 3) {
                    Text(stringResource(R.string.home_more_alerts, unread.size - 3), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun AlertRow(alert: AlertItem, onClick: () -> Unit) {
    androidx.compose.material3.Surface(onClick = onClick, shape = MaterialTheme.shapes.small, color = androidx.compose.ui.graphics.Color.Transparent) {
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(alert.title, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(formatDate(alert.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StudiesCard(studies: Resource<List<Study>>, onClick: () -> Unit) {
    AppCard(onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val n = studies.data?.size
                Text(
                    if (n != null) pluralStringResource(R.plurals.home_studies_count, n, n) else stringResource(R.string.research),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(stringResource(R.string.home_studies_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

@Composable
private fun RecordTiles(records: Resource<List<RecordItem>>, onClick: () -> Unit) {
    val data = records.data
    when {
        data == null && records.error != null -> Text(records.error.asString(), color = MaterialTheme.colorScheme.error)
        data == null -> CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
        data.isEmpty() -> Text(stringResource(R.string.record_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
        else -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            RecordGrouping.group(data).chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { group -> GroupTile(group, onClick, Modifier.weight(1f)) }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun GroupTile(group: GroupSummary, onClick: () -> Unit, modifier: Modifier = Modifier) {
    AppCard(modifier = modifier, onClick = onClick) {
        Text(groupLabel(group.group), style = MaterialTheme.typography.titleSmall)
        Text(pluralStringResource(R.plurals.records_count, group.count, group.count), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (group.leakedCount > 0) LeakedChip(count = group.leakedCount)
    }
}
