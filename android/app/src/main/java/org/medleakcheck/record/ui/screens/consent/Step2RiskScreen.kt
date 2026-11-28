package org.medleakcheck.record.ui.screens.consent

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.medleakcheck.record.R
import org.medleakcheck.record.data.model.Driver
import org.medleakcheck.record.data.model.RiskEvaluation
import org.medleakcheck.record.data.model.RiskScores
import org.medleakcheck.record.data.model.Suggestion
import org.medleakcheck.record.domain.RiskLevel
import org.medleakcheck.record.domain.formatBits
import org.medleakcheck.record.domain.formatCount
import org.medleakcheck.record.domain.formatDate
import org.medleakcheck.record.ui.components.AppCard
import org.medleakcheck.record.ui.components.AppIcons
import org.medleakcheck.record.ui.components.InfoPill
import org.medleakcheck.record.ui.components.RiskChip
import org.medleakcheck.record.ui.components.RiskGauge
import org.medleakcheck.record.ui.components.SectionHeader
import org.medleakcheck.record.ui.components.WarningBanner
import org.medleakcheck.record.ui.components.crowdText
import org.medleakcheck.record.ui.theme.colors

/** Step 2: the message of the app - risk without your leaks vs. with them, why, and what you can do about it. */
@Composable
fun Step2Risk(
    state: ConsentFlowState,
    actions: ConsentFlowActions,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
) {
    val ev = state.evaluation ?: return
    LazyColumn(modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        state.improvement?.let { imp ->
            item {
                WarningBanner(
                    level = RiskLevel.LOW,
                    icon = Icons.Filled.CheckCircle,
                    title = stringResource(R.string.improvement_title),
                    text = stringResource(R.string.improvement_text, imp.from, imp.to, imp.from - imp.to),
                )
            }
        }
        item { ComparisonCard(ev) }
        item {
            AppCard {
                Text(ev.summary, style = MaterialTheme.typography.bodyLarge)
            }
        }
        item { CrowdCard(ev) }
        item { SectionHeader(stringResource(R.string.drivers_title)) }
        if (ev.drivers.isEmpty()) {
            item { Text(stringResource(R.string.drivers_none), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            items(ev.drivers, key = { it.id }) { DriverCard(it) }
        }
        item { SectionHeader(stringResource(R.string.suggestions_title)) }
        if (ev.suggestions.isEmpty()) {
            item { Text(stringResource(R.string.suggestions_none), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else {
            item { Text(stringResource(R.string.suggestions_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(ev.suggestions, key = { it.kind + it.category }) { s ->
                SuggestionCard(s, current = ev.current.overall, enabled = !state.evaluating, onApply = { actions.onApplySuggestion(s) })
            }
        }
        item { HowCalculatedCard() }
    }
}

@Composable
private fun ComparisonCard(ev: RiskEvaluation) {
    AppCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
            CompareColumn(stringResource(R.string.compare_without), ev.baseline, Modifier.weight(1f))
            CompareColumn(stringResource(R.string.compare_with), ev.current, Modifier.weight(1f))
        }
        val c = RiskLevel.fromApi(ev.current.level).colors()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            if (ev.delta > 0) {
                Icon(AppIcons.ArrowUp, contentDescription = null, tint = c.accent, modifier = Modifier.size(22.dp))
                Text(stringResource(R.string.delta_up, ev.delta), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(start = 6.dp))
            } else {
                Text(stringResource(R.string.delta_none), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun CompareColumn(label: String, scores: RiskScores, modifier: Modifier = Modifier) {
    val level = RiskLevel.fromApi(scores.level)
    BoxWithConstraints(modifier) {
        val gauge: Dp = maxWidth.coerceAtMost(190.dp)
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, modifier = Modifier.heightIn(min = 40.dp))
            RiskGauge(scores.overall, level, size = gauge, strokeWidth = 14.dp, scoreStyle = MaterialTheme.typography.headlineLarge)
            RiskChip(level)
        }
    }
}

@Composable
private fun CrowdCard(ev: RiskEvaluation) {
    AppCard {
        SectionHeader(stringResource(R.string.crowd_title))
        Text(stringResource(R.string.crowd_without, crowdText(ev.baseline.crowdSize)), style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.crowd_with, crowdText(ev.current.crowdSize)), style = MaterialTheme.typography.bodyMedium)
        Text(
            stringResource(
                R.string.crowd_bits_explainer,
                formatCount(ev.population), formatBits(ev.bitsNeeded), formatBits(ev.baseline.bits), formatBits(ev.current.bits),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Server severity words ("high", "medium", "low") as a risk level for the chip. */
fun severityLevel(severity: String): RiskLevel = when (severity.lowercase()) {
    "critical" -> RiskLevel.CRITICAL
    "high" -> RiskLevel.HIGH
    "medium", "moderate" -> RiskLevel.MODERATE
    else -> RiskLevel.LOW
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DriverCard(driver: Driver, modifier: Modifier = Modifier) {
    val level = severityLevel(driver.severity)
    AppCard(modifier) {
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(driver.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            RiskChip(level, label = stringResource(R.string.severity_format, stringResource(level.labelRes)))
        }
        Text(driver.text, style = MaterialTheme.typography.bodyMedium)
        if (driver.incidents.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                driver.incidents.forEach { InfoPill(stringResource(R.string.incident_chip, it.title, formatDate(it.date)), icon = Icons.Filled.Warning) }
            }
        }
    }
}

@Composable
private fun SuggestionCard(s: Suggestion, current: Int, enabled: Boolean, onApply: () -> Unit) {
    AppCard {
        Text(s.label, style = MaterialTheme.typography.titleSmall)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RiskChip(RiskLevel.fromApi(s.newLevel))
            Text(stringResource(R.string.suggestion_result, current, s.newOverall, s.reduction), style = MaterialTheme.typography.bodyMedium)
        }
        Button(onClick = onApply, enabled = enabled) { Text(stringResource(R.string.apply)) }
    }
}

/** Collapsible "How is this calculated?" (DESIGN.md section 2 in plain words). */
@Composable
private fun HowCalculatedCard() {
    var expanded by rememberSaveable { mutableStateOf(false) }
    AppCard {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = { expanded = !expanded }),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.how_title), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Icon(
                if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = stringResource(if (expanded) R.string.collapse else R.string.expand),
            )
        }
        if (expanded) {
            listOf(R.string.how_crowd, R.string.how_harm, R.string.how_overall, R.string.how_leaks, R.string.how_limits).forEach {
                Text(stringResource(it), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

