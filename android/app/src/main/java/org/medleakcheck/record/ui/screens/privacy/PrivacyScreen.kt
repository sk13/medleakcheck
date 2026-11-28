package org.medleakcheck.record.ui.screens.privacy

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.medleakcheck.record.R
import org.medleakcheck.record.data.model.ActionItem
import org.medleakcheck.record.data.model.ExposureCategory
import org.medleakcheck.record.data.model.ExposureIncident
import org.medleakcheck.record.data.model.ExposureReport
import org.medleakcheck.record.data.model.Insight
import org.medleakcheck.record.data.model.Linkage
import org.medleakcheck.record.domain.RiskLevel
import org.medleakcheck.record.domain.formatDate
import org.medleakcheck.record.ui.Resource
import org.medleakcheck.record.ui.components.AppCard
import org.medleakcheck.record.ui.components.InfoPill
import org.medleakcheck.record.ui.components.ResourceContent
import org.medleakcheck.record.ui.components.RiskChip
import org.medleakcheck.record.ui.components.RiskGauge
import org.medleakcheck.record.ui.components.SectionHeader
import org.medleakcheck.record.ui.components.SensitivityChip
import org.medleakcheck.record.ui.components.crowdText
import org.medleakcheck.record.ui.screens.consent.severityLevel
import org.medleakcheck.record.ui.screens.main.MainViewModel

/** The rows of the Privacy list, in order; incident rows can be scrolled to by id (alert deep link). */
private sealed interface PrivacyRow {
    val key: String

    data object Overview : PrivacyRow { override val key = "overview" }
    data object Totals : PrivacyRow { override val key = "totals" }
    data object Timeline : PrivacyRow { override val key = "timeline" }
    data class Header(val id: String, val titleRes: Int) : PrivacyRow { override val key get() = "h-$id" }
    data class Incident(val item: ExposureIncident) : PrivacyRow { override val key get() = "i-${item.incident.id}" }
    data class LinkageRow(val item: Linkage) : PrivacyRow { override val key get() = "l-${item.incidentId}" }
    data class InsightRow(val item: Insight) : PrivacyRow { override val key get() = "n-${item.id}" }
    data class ActionRow(val item: ActionItem) : PrivacyRow { override val key get() = "a-${item.id}" }
    data object Note : PrivacyRow { override val key = "note" }
}

private fun rowsOf(report: ExposureReport): List<PrivacyRow> = buildList {
    add(PrivacyRow.Overview)
    if (report.totals.incidents > 0) {
        add(PrivacyRow.Totals)
        if (report.timeline.isNotEmpty()) add(PrivacyRow.Timeline)
        add(PrivacyRow.Header("incidents", R.string.privacy_incidents))
        report.incidents.forEach { add(PrivacyRow.Incident(it)) }
        if (report.linkage.isNotEmpty()) {
            add(PrivacyRow.Header("linkage", R.string.privacy_linkage))
            report.linkage.forEach { add(PrivacyRow.LinkageRow(it)) }
        }
        if (report.insights.isNotEmpty()) {
            add(PrivacyRow.Header("insights", R.string.privacy_insights))
            report.insights.forEach { add(PrivacyRow.InsightRow(it)) }
        }
        if (report.actions.isNotEmpty()) {
            add(PrivacyRow.Header("actions", R.string.privacy_actions))
            report.actions.sortedBy { it.priority }.forEach { add(PrivacyRow.ActionRow(it)) }
        }
    }
    add(PrivacyRow.Note)
}

@Composable
fun PrivacyScreen(vm: MainViewModel, focusIncident: String?) {
    val exposure by vm.exposure.collectAsStateWithLifecycle()
    PrivacyContent(exposure, focusIncident, vm::retryExposure)
}

/** Privacy tab: compact version of the web app's report (gauge, totals, timeline, leaks, linkage, insights, actions). */
@Composable
fun PrivacyContent(
    exposure: Resource<ExposureReport>,
    focusIncident: String?,
    onRetry: () -> Unit,
    /** Screenshot tests: start scrolled to this row. */
    initialScrollIndex: Int = 0,
) {
    ResourceContent(exposure, onRetry, Modifier.fillMaxSize()) { report ->
        val rows = rowsOf(report)
        val listState = rememberLazyListState(initialScrollIndex)
        // Expanded incident cards are remembered as comma-separated ids (saveable on rotation).
        var expandedIds by rememberSaveable(focusIncident) { mutableStateOf(focusIncident.orEmpty()) }
        val expanded = expandedIds.split(',').filter { it.isNotEmpty() }.toSet()

        // Deep link from an alert: scroll to the incident once its row exists.
        LaunchedEffect(focusIncident, rows.size) {
            if (focusIncident != null) {
                val index = rows.indexOfFirst { it is PrivacyRow.Incident && it.item.incident.id == focusIncident }
                if (index >= 0) listState.scrollToItem(index)
            }
        }

        LazyColumn(
            Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(rows.size, key = { rows[it].key }) { i ->
                when (val row = rows[i]) {
                    PrivacyRow.Overview -> OverviewCard(report)
                    PrivacyRow.Totals -> TotalsCard(report)
                    PrivacyRow.Timeline -> TimelineCard(report)
                    is PrivacyRow.Header -> SectionHeader(stringResource(row.titleRes))
                    is PrivacyRow.Incident -> IncidentCard(
                        row.item,
                        expanded = row.item.incident.id in expanded,
                        highlighted = row.item.incident.id == focusIncident,
                        onToggle = {
                            val id = row.item.incident.id
                            expandedIds = (if (id in expanded) expanded - id else expanded + id).joinToString(",")
                        },
                    )
                    is PrivacyRow.LinkageRow -> LinkageCard(row.item, report)
                    is PrivacyRow.InsightRow -> InsightCard(row.item)
                    is PrivacyRow.ActionRow -> ActionCard(row.item)
                    PrivacyRow.Note -> Text(
                        stringResource(R.string.privacy_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun OverviewCard(report: ExposureReport) {
    val level = RiskLevel.fromApi(report.level)
    AppCard {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.privacy_exposure_index), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            RiskGauge(report.exposureIndex, level, size = 220.dp)
            RiskChip(level)
            Text(report.headline, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TotalsCard(report: ExposureReport) {
    val t = report.totals
    AppCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat(t.incidents.toString(), stringResource(R.string.stat_leaks), Modifier.weight(1f))
            Stat(t.identifiedIncidents.toString(), stringResource(R.string.stat_named), Modifier.weight(1f))
            Stat(t.pseudonymisedIncidents.toString(), stringResource(R.string.stat_pseudonymised), Modifier.weight(1f))
        }
        HorizontalDivider()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat(t.categories.toString(), stringResource(R.string.stat_data_types), Modifier.weight(1f))
            Stat("${t.recordsLeaked}/${t.recordsTotal}", stringResource(R.string.stat_records), Modifier.weight(2f))
        }
        if (t.firstLeak != null && t.latestLeak != null) {
            Text(
                stringResource(R.string.stat_period, formatDate(t.firstLeak), formatDate(t.latestLeak)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.headlineSmall)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

@Composable
private fun TimelineCard(report: ExposureReport) {
    AppCard {
        SectionHeader(stringResource(R.string.privacy_timeline))
        Text(stringResource(R.string.privacy_timeline_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        ExposureTimeline(report.timeline)
        // The same information as text, for screen readers and as a legend for the markers.
        report.timeline.sortedBy { it.date }.forEach { p ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(p.title, style = MaterialTheme.typography.bodyMedium)
                    Text(formatDate(p.date), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Column(horizontalAlignment = Alignment.End) {
                    RiskChip(RiskLevel.fromApi(p.levelAfter))
                    Text(stringResource(R.string.score_of_100, p.exposureAfter), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IncidentCard(item: ExposureIncident, expanded: Boolean, highlighted: Boolean, onToggle: () -> Unit) {
    val inc = item.incident
    AppCard(
        onClick = onToggle,
        containerColor = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(inc.title, style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(R.string.incident_source, inc.source.name, inc.typeLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(R.string.incident_dates, formatDate(inc.breachDate), formatDate(inc.discoveredDate)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = stringResource(if (expanded) R.string.collapse else R.string.expand),
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (item.role == "identified") {
                InfoPill(stringResource(R.string.incident_named), icon = Icons.Filled.Warning)
            } else {
                InfoPill(stringResource(R.string.incident_pseudonymised))
            }
            InfoPill(pluralStringResource(R.plurals.records_count, item.recordsLeaked, item.recordsLeaked))
            InfoPill(stringResource(R.string.incident_impact, item.impact))
        }
        if (expanded) {
            Text(inc.description, style = MaterialTheme.typography.bodyMedium)
            if (!inc.publishedOn.isNullOrBlank()) {
                Text(stringResource(R.string.incident_published, inc.publishedOn), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (item.meaning.isNotBlank()) {
                Text(stringResource(R.string.incident_meaning), style = MaterialTheme.typography.labelLarge)
                Text(item.meaning, style = MaterialTheme.typography.bodyMedium)
            }
            if (item.identifiers.isNotEmpty()) {
                Text(stringResource(R.string.incident_identity_fields), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    item.identifiers.forEach { InfoPill(stringResource(R.string.identifier_format, it.label, it.levelLabel)) }
                }
            }
            if (item.categories.isNotEmpty()) {
                Text(stringResource(R.string.incident_your_data), style = MaterialTheme.typography.labelLarge)
                item.categories.forEach { CategoryLine(it) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryLine(cat: ExposureCategory) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(cat.label, style = MaterialTheme.typography.bodyMedium)
            SensitivityChip(cat.sensitivity)
        }
        Text(
            stringResource(R.string.records_of_total, cat.recordsLeaked, cat.recordsTotal),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LinkageCard(link: Linkage, report: ExposureReport) {
    val (level, labelRes) = when (link.status) {
        "linkable" -> RiskLevel.CRITICAL to R.string.linkage_linkable
        "possible" -> RiskLevel.HIGH to R.string.linkage_possible
        else -> RiskLevel.LOW to R.string.linkage_unlikely
    }
    val labels = report.categories.associate { it.category to it.label }
    AppCard {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(link.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            RiskChip(level, label = stringResource(labelRes))
        }
        Text(link.text, style = MaterialTheme.typography.bodyMedium)
        if (link.status != "unlikely") {
            Text(crowdText(link.crowdSize), style = MaterialTheme.typography.bodyMedium)
            if (link.sharedCategories.isNotEmpty()) {
                Text(stringResource(R.string.linkage_shared), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    link.sharedCategories.forEach { InfoPill(labels[it] ?: it) }
                }
            }
            if (link.linkedWith.isNotEmpty()) {
                Text(stringResource(R.string.linkage_with), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    link.linkedWith.forEach { InfoPill(stringResource(R.string.incident_chip, it.title, formatDate(it.date)), icon = Icons.Filled.Warning) }
                }
            }
            Text(stringResource(R.string.linkage_explainer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InsightCard(insight: Insight) {
    val level = severityLevel(insight.severity)
    AppCard {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(insight.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            RiskChip(level, label = stringResource(R.string.severity_format, stringResource(level.labelRes)))
        }
        Text(insight.text, style = MaterialTheme.typography.bodyMedium)
        if (insight.incidents.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                insight.incidents.forEach { InfoPill(stringResource(R.string.incident_chip, it.title, formatDate(it.date)), icon = Icons.Filled.Warning) }
            }
        }
    }
}

@Composable
private fun ActionCard(action: ActionItem) {
    AppCard {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(action.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            InfoPill(stringResource(R.string.priority_format, action.priority), emphasized = action.priority <= 1)
        }
        Text(action.text, style = MaterialTheme.typography.bodyMedium)
    }
}
