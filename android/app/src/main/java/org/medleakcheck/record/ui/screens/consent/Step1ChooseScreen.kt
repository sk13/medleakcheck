package org.medleakcheck.record.ui.screens.consent

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.medleakcheck.record.R
import org.medleakcheck.record.data.model.RiskItem
import org.medleakcheck.record.data.model.StudyItem
import org.medleakcheck.record.domain.ItemChoice
import org.medleakcheck.record.domain.RiskLevel
import org.medleakcheck.record.domain.formatDate
import org.medleakcheck.record.ui.components.AppCard
import org.medleakcheck.record.ui.components.InfoPill
import org.medleakcheck.record.ui.components.SensitivityChip
import org.medleakcheck.record.ui.components.WarningBanner

/** Step 1: one card per requested item - required badge or opt-in switch, granularity, preview, leak warnings. */
@Composable
fun Step1Choose(
    state: ConsentFlowState,
    actions: ConsentFlowActions,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
) {
    val study = state.study.data ?: return
    LazyColumn(modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(stringResource(R.string.step1_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(study.requested, key = { it.category }) { item ->
            val choice = state.choices.firstOrNull { it.category == item.category }
            ItemCard(item, choice, state.itemInfo[item.category], actions)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemCard(item: StudyItem, choice: ItemChoice?, info: RiskItem?, actions: ConsentFlowActions) {
    val hasData = info?.hasData ?: true
    val enabled = item.required || choice?.enabled == true
    val level = choice?.level ?: item.defaultLevel
    AppCard(modifier = Modifier.alpha(if (hasData) 1f else 0.6f)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(item.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (item.required) InfoPill(stringResource(R.string.required), icon = Icons.Filled.Lock, emphasized = true)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SensitivityChip(item.sensitivity)
            if (!item.required) InfoPill(stringResource(R.string.optional))
        }
        Text(
            stringResource(R.string.why_needed, item.reason),
            style = MaterialTheme.typography.bodyMedium,
        )

        if (!hasData) {
            Text(stringResource(R.string.no_data_in_category), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (item.required) {
            Text(stringResource(R.string.required_explainer), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            val toggleable = hasData
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(value = enabled, enabled = toggleable, role = Role.Switch, onValueChange = { actions.onToggle(item.category, it) }),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.share_this_item), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Switch(checked = enabled && hasData, onCheckedChange = null, enabled = toggleable)
            }
        }

        if (enabled && hasData) {
            if (item.allowedLevels.size > 1) {
                Text(stringResource(R.string.granularity), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item.allowedLevels.forEach { option ->
                        FilterChip(
                            selected = option.id == level,
                            onClick = { actions.onLevel(item.category, option.id) },
                            label = { Text(option.label) },
                            leadingIcon = if (option.id == level) ({ Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }) else null,
                        )
                    }
                }
            } else if (item.allowedLevels.size == 1) {
                Text(
                    stringResource(R.string.granularity_fixed, item.allowedLevels.first().label),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // The preview belongs to the granularity that was evaluated; skip it while a new level is pending.
            if (info != null && info.level == level && info.preview.isNotBlank()) {
                Text(stringResource(R.string.will_share, info.preview), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
            }
        }

        if (info != null && info.hasData && info.leaked) LeakWarning(info)
    }
}

/** "Already leaked in <incident>" (and a hint when only part of the category leaked). */
@Composable
fun LeakWarning(info: RiskItem, modifier: Modifier = Modifier) {
    val first = info.leakedIn.firstOrNull()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        WarningBanner(
            level = RiskLevel.CRITICAL,
            text = if (first == null) stringResource(R.string.already_leaked)
            else {
                val extra = info.leakedIn.size - 1
                if (extra <= 0) stringResource(R.string.already_leaked_in, first.title, formatDate(first.date))
                else pluralStringResource(R.plurals.already_leaked_in_more, extra, first.title, formatDate(first.date), extra)
            },
        )
        if (info.leakCoverage < 1.0) {
            Text(
                stringResource(R.string.partly_leaked, (info.leakCoverage * 100).toInt()),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
